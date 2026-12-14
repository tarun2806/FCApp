package com.farmers2customers.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.auth.entity.StaffMfaChallenge;
import com.farmers2customers.auth.entity.UserMfaRecoveryCode;
import com.farmers2customers.auth.repository.StaffMfaChallengeRepository;
import com.farmers2customers.auth.repository.UserMfaRecoveryCodeRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.LoginThrottle;
import com.farmers2customers.common.security.SecurityProperties;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccount;
import com.farmers2customers.user.service.UserAccountService;

/**
 * TOTP MFA enrollment, QR provisioning, AES-256-GCM secret storage,
 * single-use recovery codes, and login challenge verification for
 * {@code SUPER_ADMIN} and {@code BUSINESS_OWNER}.
 */
@Service
public class StaffMfaService {

    public static final Set<String> MFA_ELIGIBLE_ROLES = Set.of("SUPER_ADMIN", "BUSINESS_OWNER");
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private static final int RECOVERY_CODE_COUNT = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserAccountService userAccountService;
    private final UserMfaRecoveryCodeRepository recoveryCodeRepository;
    private final StaffMfaChallengeRepository challengeRepository;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle loginThrottle;
    private final SecurityProperties properties;
    private final AuditService auditService;
    private final byte[] aesKey;

    public StaffMfaService(UserRepository userRepository,
                           UserAccountService userAccountService,
                           UserMfaRecoveryCodeRepository recoveryCodeRepository,
                           StaffMfaChallengeRepository challengeRepository,
                           TokenService tokenService,
                           PasswordEncoder passwordEncoder,
                           LoginThrottle loginThrottle,
                           SecurityProperties properties,
                           AuditService auditService,
                           Environment environment) {
        this.userRepository = userRepository;
        this.userAccountService = userAccountService;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.challengeRepository = challengeRepository;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.loginThrottle = loginThrottle;
        this.properties = properties;
        this.auditService = auditService;
        this.aesKey = deriveAesKey(properties, environment);
    }

    public record EnrollResult(String secret, String otpauthUri) {}

    public record ConfirmResult(boolean mfaEnabled, List<String> recoveryCodes,
                                TokenService.IssuedTokens tokens, UserAccount user) {}

    public record MfaStatus(boolean mfaEnabled, Instant mfaEnrolledAt, long remainingRecoveryCodes, boolean required) {}

    public record ChallengeResult(String challengeToken, long expiresInSeconds) {}

    public record VerifyResult(TokenService.IssuedTokens tokens, UserAccount user) {}

    private static byte[] deriveAesKey(SecurityProperties properties, Environment env) {
        String configured = properties.getMfaEncryptionKey();
        if (configured == null || configured.isBlank()) {
            if (env != null && env.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("f2c.security.mfa-encryption-key must be configured in prod");
            }
            configured = "f2c-dev-mfa-key:" + properties.getJwt().getKeyId();
        }
        try {
            return MessageDigest.getInstance("SHA-256").digest(configured.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public EnrollResult enroll(Long userId, String ipAddress, String userAgent) {
        User user = requireEligibleStaff(userId);
        String secret = null;
        if (!user.isMfaEnabled()
                && user.getMfaPendingSecretEnc() != null
                && !user.getMfaPendingSecretEnc().isBlank()) {
            try {
                secret = TotpUtil.decryptAesGcm(user.getMfaPendingSecretEnc(), aesKey);
            } catch (Exception ignored) {
                secret = null;
            }
        }
        if (secret == null || secret.isBlank()) {
            secret = TotpUtil.generateBase32Secret(20);
            user.setMfaPendingSecretEnc(TotpUtil.encryptAesGcm(secret, aesKey));
            userRepository.save(user);
            auditService.recordAuth("STAFF_MFA_ENROLL_STARTED", user.getId(), ipAddress, userAgent, null);
        }
        String label = user.getEmail() != null ? user.getEmail() : "staff-" + user.getId();
        return new EnrollResult(secret, TotpUtil.buildOtpAuthUri("Farmers2Customers", label, secret));
    }

    @Transactional
    public ConfirmResult confirm(Long userId, String code, boolean issueSession, String ipAddress, String userAgent) {
        User user = requireEligibleStaff(userId);
        if (user.getMfaPendingSecretEnc() == null || user.getMfaPendingSecretEnc().isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "No pending MFA enrollment");
        }
        checkThrottle(userId, ipAddress, userAgent);
        String secret = TotpUtil.decryptAesGcm(user.getMfaPendingSecretEnc(), aesKey);
        long matchedStep = TotpUtil.verifyCode(secret, code, Instant.now(), 1, null);
        if (matchedStep < 0) {
            recordFailure(userId, ipAddress, userAgent, "confirm_invalid_code");
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid verification code");
        }
        loginThrottle.reset(throttleKey(userId));
        user.setMfaSecretEnc(user.getMfaPendingSecretEnc());
        user.setMfaPendingSecretEnc(null);
        user.setMfaEnabled(true);
        user.setMfaLastUsedStep(matchedStep);
        user.setMfaEnrolledAt(Instant.now());
        userRepository.save(user);

        recoveryCodeRepository.deleteByUserId(user.getId());
        List<String> plaintextCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            String raw = TotpUtil.generateRecoveryCode();
            plaintextCodes.add(raw);
            String hash = TotpUtil.sha256Hex(TotpUtil.normalizeRecoveryCode(raw));
            recoveryCodeRepository.save(new UserMfaRecoveryCode(user.getId(), hash));
        }
        auditService.recordAuth("STAFF_MFA_ENABLED", user.getId(), ipAddress, userAgent, null);
        if (issueSession) {
            UserAccount account = userAccountService.findById(user.getId())
                    .orElseThrow(() -> ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Account not found"));
            TokenService.IssuedTokens tokens = tokenService.issuePair(account, userAgent, ipAddress);
            return new ConfirmResult(true, plaintextCodes, tokens, account);
        }
        return new ConfirmResult(true, plaintextCodes, null, null);
    }

    @Transactional(readOnly = true)
    public MfaStatus status(Long userId) {
        User user = requireEligibleStaff(userId);
        long remaining = recoveryCodeRepository.findByUserIdAndUsedAtIsNull(userId).size();
        return new MfaStatus(user.isMfaEnabled(), user.getMfaEnrolledAt(), remaining,
                properties.isMfaRequiredForPrivileged());
    }

    @Transactional
    public ChallengeResult createChallenge(Long userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        StaffMfaChallenge challenge = new StaffMfaChallenge(
                userId, TotpUtil.sha256Hex(rawToken), Instant.now().plus(CHALLENGE_TTL));
        challengeRepository.save(challenge);
        return new ChallengeResult(rawToken, CHALLENGE_TTL.toSeconds());
    }

    @Transactional
    public VerifyResult verifyChallenge(String challengeToken, String code, String recoveryCode,
                                        String ipAddress, String userAgent) {
        if (challengeToken == null || challengeToken.isBlank()) {
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid MFA challenge");
        }
        StaffMfaChallenge challenge = challengeRepository.findByTokenHash(TotpUtil.sha256Hex(challengeToken.trim()))
                .orElseThrow(() -> ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid MFA challenge"));
        Instant now = Instant.now();
        if (challenge.getConsumedAt() != null || challenge.getExpiresAt().isBefore(now)) {
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "MFA challenge expired or used");
        }
        User user = userRepository.findById(challenge.getUserId())
                .orElseThrow(() -> ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid MFA challenge"));
        if (!user.isActive()) {
            throw ApiException.forbidden(ErrorCode.ACCOUNT_DISABLED, "Account is disabled");
        }
        if (!user.isMfaEnabled() || user.getMfaSecretEnc() == null) {
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "MFA is not enabled");
        }
        checkThrottle(user.getId(), ipAddress, userAgent);
        verifySecondFactor(user, code, recoveryCode, now, ipAddress, userAgent);

        challenge.setConsumedAt(now);
        challengeRepository.save(challenge);
        loginThrottle.reset(throttleKey(user.getId()));
        auditService.recordAuth("STAFF_MFA_VERIFY_SUCCESS", user.getId(), ipAddress, userAgent, null);

        UserAccount account = userAccountService.findById(user.getId())
                .orElseThrow(() -> ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Account not found"));
        TokenService.IssuedTokens tokens = tokenService.issuePair(account, userAgent, ipAddress);
        return new VerifyResult(tokens, account);
    }

    @Transactional
    public void disable(Long userId, String password, String code, String recoveryCode,
                        String ipAddress, String userAgent) {
        User user = requireEligibleStaff(userId);
        if (!user.isMfaEnabled() || user.getMfaSecretEnc() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "MFA is not enabled");
        }
        if (password == null || user.getPasswordHash() == null
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            recordFailure(userId, ipAddress, userAgent, "disable_bad_password");
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid password");
        }
        checkThrottle(userId, ipAddress, userAgent);
        verifySecondFactor(user, code, recoveryCode, Instant.now(), ipAddress, userAgent);

        loginThrottle.reset(throttleKey(userId));
        user.setMfaEnabled(false);
        user.setMfaSecretEnc(null);
        user.setMfaPendingSecretEnc(null);
        user.setMfaLastUsedStep(null);
        user.setMfaEnrolledAt(null);
        userRepository.save(user);
        recoveryCodeRepository.deleteByUserId(userId);
        auditService.recordAuth("STAFF_MFA_DISABLED", userId, ipAddress, userAgent, null);
    }

    public boolean isMfaEnabled(Long userId) {
        return userRepository.findById(userId).map(User::isMfaEnabled).orElse(false);
    }

    private void verifySecondFactor(User user, String code, String recoveryCode, Instant now,
                                    String ipAddress, String userAgent) {
        if (code != null && !code.isBlank()) {
            String secret = TotpUtil.decryptAesGcm(user.getMfaSecretEnc(), aesKey);
            long matchedStep = TotpUtil.verifyCode(secret, code, now, 1, user.getMfaLastUsedStep());
            if (matchedStep < 0) {
                recordFailure(user.getId(), ipAddress, userAgent, "invalid_totp");
                throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid verification code");
            }
            user.setMfaLastUsedStep(matchedStep);
            userRepository.save(user);
            return;
        }
        if (recoveryCode != null && !recoveryCode.isBlank()) {
            String hash = TotpUtil.sha256Hex(TotpUtil.normalizeRecoveryCode(recoveryCode));
            UserMfaRecoveryCode rec = recoveryCodeRepository
                    .findByUserIdAndCodeHashAndUsedAtIsNull(user.getId(), hash)
                    .orElse(null);
            if (rec == null) {
                recordFailure(user.getId(), ipAddress, userAgent, "invalid_recovery_code");
                throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid recovery code");
            }
            rec.setUsedAt(now);
            recoveryCodeRepository.save(rec);
            auditService.recordAuth("STAFF_MFA_RECOVERY_USED", user.getId(), ipAddress, userAgent, null);
            return;
        }
        recordFailure(user.getId(), ipAddress, userAgent, "missing_mfa_code");
        throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Verification code or recovery code is required");
    }

    private User requireEligibleStaff(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "User not found"));
        boolean eligible = user.getRoles().stream()
                .map(r -> r.getCode())
                .anyMatch(MFA_ELIGIBLE_ROLES::contains);
        if (!eligible) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN,
                    "MFA is restricted to SUPER_ADMIN and BUSINESS_OWNER");
        }
        return user;
    }

    private void checkThrottle(Long userId, String ipAddress, String userAgent) {
        if (loginThrottle.isLocked(throttleKey(userId))) {
            auditService.recordAuth("STAFF_MFA_LOCKED", userId, ipAddress, userAgent, null);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED,
                    "Too many failed MFA attempts. Try again later.");
        }
    }

    private void recordFailure(Long userId, String ipAddress, String userAgent, String reason) {
        loginThrottle.recordFailure(throttleKey(userId),
                properties.getLoginLockoutMaxFailures(),
                properties.getLoginLockoutWindow().getSeconds());
        auditService.recordAuth("STAFF_MFA_VERIFY_FAILED", userId, ipAddress, userAgent, reason);
    }

    private static String throttleKey(Long userId) {
        return "mfa:" + userId;
    }
}
