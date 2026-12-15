package com.farmers2customers.auth.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.farmers2customers.auth.entity.OtpChallenge;
import com.farmers2customers.auth.entity.OtpSendAttempt;
import com.farmers2customers.auth.repository.OtpChallengeRepository;
import com.farmers2customers.auth.repository.OtpSendAttemptRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.LoginThrottle;
import com.farmers2customers.common.security.SecurityProperties;

/**
 * Customer OTP issue/verify per SECURITY_ARCHITECTURE §1.1, generalized to
 * SMS (Indian mobile) and EMAIL channels. Codes are 6-digit cryptographic,
 * BCrypt-hashed, ≤5 min TTL, max 5 attempts, single-use, per-identifier rate
 * limited. The same challenge model serves both channels — there is no
 * second authentication system.
 */
@Service
public class OtpService {

    public static final String CHANNEL_SMS = OtpChallenge.CHANNEL_SMS;
    public static final String CHANNEL_EMAIL = OtpChallenge.CHANNEL_EMAIL;

    private static final String INDIAN_MOBILE = "^\\+91[6-9]\\d{9}$";
    private static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(OtpService.class);

    private final OtpChallengeRepository repository;
    private final OtpSendAttemptRepository attemptRepository;
    private final OtpSender smsSender;
    private final EmailSender emailSender;
    private final PasswordEncoder passwordEncoder;
    private final SecurityProperties properties;
    private final AuditService auditService;
    private final LoginThrottle loginThrottle;
    private final TransactionTemplate requiresNewTx;

    public OtpService(OtpChallengeRepository repository, OtpSendAttemptRepository attemptRepository,
                      OtpSender smsSender,
                      EmailSender emailSender, PasswordEncoder passwordEncoder,
                      SecurityProperties properties, AuditService auditService,
                      LoginThrottle loginThrottle,
                      PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.attemptRepository = attemptRepository;
        this.smsSender = smsSender;
        this.emailSender = emailSender;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.auditService = auditService;
        this.loginThrottle = loginThrottle;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public int requestOtp(String channel, String destination, String requestIp, String userAgent) {
        String normalized = validateDestination(channel, destination);
        SecurityProperties.Otp otp = properties.getOtp();

        Instant since = Instant.now().minus(otp.getRequestWindow());
        long recent = repository.countByIdentifierAndChannelAndPurposeAndCreatedAtAfter(
                normalized, channel, OtpChallenge.PURPOSE_LOGIN, since);
        if (recent >= otp.getRequestLimitPerPhone()) {
            auditService.recordAuth("OTP_REQUEST_RATE_LIMITED", null, requestIp, userAgent, channel);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.OTP_RATE_LIMITED,
                    "Too many OTP requests for this destination. Try again later.");
        }

        // Invalidate any open challenges so only the newest code is usable.
        repository.invalidateOpenChallenges(normalized, channel,
                OtpChallenge.PURPOSE_LOGIN, Instant.now());

        String code = generateCode(otp.getLength());
        OtpChallenge challenge = new OtpChallenge(
                normalized, channel,
                passwordEncoder.encode(code),
                otp.getMaxAttempts(),
                Instant.now().plus(otp.getTtl()),
                requestIp);
        repository.save(challenge);
        deliver(channel, normalized, code);
        auditService.recordAuth("OTP_REQUESTED", null, requestIp, userAgent, channel);
        return (int) otp.getTtl().toSeconds();
    }

    /**
     * Verifies the OTP for the given channel+destination. Throws ApiException
     * on failure; the caller then provisions/authenticates the user.
     */
    @Transactional
    public OtpChallenge verifyOtp(String channel, String destination, String code,
                                  String requestIp, String userAgent) {
        String normalized = validateDestination(channel, destination);
        // Per-identifier verify throttle (SEC-03): independent of source IP,
        // so distributed guessing against one destination is still bounded.
        String throttleKey = "otpverify:" + channel + ":" + normalized;
        SecurityProperties.Otp otpCfg = properties.getOtp();
        if (loginThrottle.isLocked(throttleKey)) {
            auditService.recordAuth("OTP_VERIFY_RATE_LIMITED", null, requestIp, userAgent, channel);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.OTP_RATE_LIMITED,
                    "Too many verification attempts for this destination. Try again later.");
        }
        Optional<OtpChallenge> found = repository
                .findTopByIdentifierAndChannelAndPurposeAndConsumedAtIsNullOrderByIdDesc(
                        normalized, channel, OtpChallenge.PURPOSE_LOGIN);

        if (found.isEmpty()) {
            recordVerifyFailure(throttleKey, otpCfg, requestIp, userAgent, "no_challenge");
            throw ApiException.unauthorized(ErrorCode.OTP_INVALID, "Invalid or expired OTP");
        }
        OtpChallenge challenge = found.get();

        if (challenge.getExpiresAt().isBefore(Instant.now())) {
            recordVerifyFailure(throttleKey, otpCfg, requestIp, userAgent, "expired");
            throw ApiException.unauthorized(ErrorCode.OTP_EXPIRED, "OTP has expired. Request a new one.");
        }
        if (challenge.getAttempts() >= challenge.getMaxAttempts()) {
            recordVerifyFailure(throttleKey, otpCfg, requestIp, userAgent, "attempts_exceeded");
            throw ApiException.unauthorized(ErrorCode.OTP_ATTEMPTS_EXCEEDED,
                    "Too many incorrect attempts. Request a new OTP.");
        }
        if (!passwordEncoder.matches(code, challenge.getCodeHash())) {
            // Attempt counter must survive the 401 response — persist it in a
            // separate transaction before throwing (the outer TX rolls back).
            requiresNewTx.executeWithoutResult(s -> {
                repository.findById(challenge.getId()).ifPresent(c -> {
                    c.incrementAttempts();
                    repository.save(c);
                });
            });
            recordVerifyFailure(throttleKey, otpCfg, requestIp, userAgent, "wrong_code");
            throw ApiException.unauthorized(ErrorCode.OTP_INVALID, "Invalid or expired OTP");
        }

        challenge.consume();
        repository.save(challenge);
        loginThrottle.reset(throttleKey);
        auditService.recordAuth("OTP_VERIFIED", null, requestIp, userAgent, channel);
        return challenge;
    }

    private void recordVerifyFailure(String throttleKey, SecurityProperties.Otp otpCfg,
                                     String requestIp, String userAgent, String reason) {
        loginThrottle.recordFailure(throttleKey, otpCfg.getVerifyMaxAttempts(),
                otpCfg.getVerifyWindow().getSeconds());
        auditService.recordAuth("OTP_VERIFY_FAILED", null, requestIp, userAgent, reason);
    }

    /** Normalizes and validates the destination for the channel; returns it normalized. */
    public static String validateDestination(String channel, String destination) {
        if (CHANNEL_SMS.equals(channel)) {
            if (destination == null || !destination.matches(INDIAN_MOBILE)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Phone must be a valid Indian mobile number in E.164 format (+91XXXXXXXXXX)");
            }
            return destination;
        }
        if (CHANNEL_EMAIL.equals(channel)) {
            if (destination == null || destination.isBlank() || destination.length() > 190
                    || !destination.trim().matches(EMAIL)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "A valid email address is required");
            }
            return destination.trim().toLowerCase();
        }
        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                "channel must be SMS or EMAIL");
    }

    private void deliver(String channel, String destination, String code) {
        // CRM-40: every send attempt is recorded in its own transaction so the
        // health sweep sees failures even when the request TX rolls back.
        try {
            if (CHANNEL_EMAIL.equals(channel)) {
                int ttlMinutes = (int) properties.getOtp().getTtl().toMinutes();
                emailSender.send(EmailSender.Message.of(destination,
                        "Your Farmers2Customers verification code",
                        "Your verification code is " + code + ". It is valid for "
                                + ttlMinutes + " minutes. If you did not request this, ignore this email."));
            } else {
                smsSender.sendOtp(destination, code);
            }
            recordAttempt(channel, true, null);
        } catch (RuntimeException e) {
            recordAttempt(channel, false, e.getMessage());
            throw e;
        }
    }

    private void recordAttempt(String channel, boolean success, String error) {
        try {
            requiresNewTx.executeWithoutResult(s -> attemptRepository.save(
                    OtpSendAttempt.of(channel, success, error)));
        } catch (Exception e) {
            log.warn("Failed to record OTP send attempt ({}): {}", channel, e.getMessage());
        }
    }

    private String generateCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
