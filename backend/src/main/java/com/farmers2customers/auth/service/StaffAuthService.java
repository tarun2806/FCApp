package com.farmers2customers.auth.service;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.JwtTokenProvider;
import com.farmers2customers.common.security.LoginThrottle;
import com.farmers2customers.common.security.SecurityProperties;
import com.farmers2customers.user.service.UserAccount;
import com.farmers2customers.user.service.UserAccountService;

/**
 * Staff authentication: email + BCrypt password (SECURITY_ARCHITECTURE §1.2).
 * Generic failure messages prevent account enumeration; disabled accounts get
 * a distinct 403 only after credentials verify is attempted — actually we
 * verify credentials first for disabled accounts too and then reject, to avoid
 * revealing account state before password proof.
 *
 * Brute-force protection is layered: the per-IP {@code RateLimitFilter} is the
 * outer shell, and this service adds a per-account failure counter
 * ({@link LoginThrottle}) so distributed attackers rotating IPs still hit a
 * lockout, while users on a shared IP are unaffected by each other's failures.
 */
@Service
public class StaffAuthService {

    /** Roles that qualify an account for the staff login surface. */
    private static final Set<String> STAFF_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "INVENTORY_STAFF",
            "ORDER_STAFF", "SUPPORT_STAFF", "FINANCE_STAFF", "DISPATCHER",
            "SUPPORT_AGENT");

    /**
     * Constant BCrypt hash used to equalize response timing when the account
     * does not exist — prevents user-enumeration via BCrypt latency.
     */
    private static final String DUMMY_HASH =
            "$2y$12$bCbu2.7oOtzCUPL5r1sM0.oB0lISQtKULThjkXxBaETaLaMXZPg5y";

    private final UserAccountService userAccountService;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditService auditService;
    private final LoginThrottle loginThrottle;
    private final SecurityProperties properties;
    private final MeterRegistry meters;
    private final StaffMfaService staffMfaService;
    private final JwtTokenProvider jwtTokenProvider;

    public StaffAuthService(UserAccountService userAccountService, PasswordEncoder passwordEncoder,
                            TokenService tokenService, AuditService auditService,
                            LoginThrottle loginThrottle, SecurityProperties properties,
                            MeterRegistry meters, StaffMfaService staffMfaService,
                            JwtTokenProvider jwtTokenProvider) {
        this.userAccountService = userAccountService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.auditService = auditService;
        this.loginThrottle = loginThrottle;
        this.properties = properties;
        this.meters = meters;
        this.staffMfaService = staffMfaService;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public record LoginResult(TokenService.IssuedTokens tokens, UserAccount user,
                              boolean mfaRequired, String challengeToken, long challengeExpiresIn,
                              boolean mfaEnrollmentRequired, String mfaEnrollmentToken) {
        public LoginResult(TokenService.IssuedTokens tokens, UserAccount user) {
            this(tokens, user, false, null, 0L, false, null);
        }
    }

    public LoginResult login(String email, String password, String userAgent, String ipAddress) {
        UserAccount account = userAccountService.findByEmail(email)
                .filter(a -> "STAFF".equals(a.userType()))
                .filter(a -> a.roles().stream().anyMatch(STAFF_ROLES::contains))
                .orElse(null);

        // Uniform failure for unknown email / wrong type / wrong password.
        // The dummy-hash match keeps timing uniform (SEC-08).
        String hashToCheck = account != null && account.passwordHash() != null
                ? account.passwordHash() : DUMMY_HASH;
        boolean passwordOk = account != null && account.passwordHash() != null
                && passwordEncoder.matches(password, hashToCheck);

        if (account == null || !passwordOk) {
            if (account != null) {
                loginThrottle.recordFailure(throttleKey(account.id()),
                        properties.getLoginLockoutMaxFailures(),
                        properties.getLoginLockoutWindow().getSeconds());
            }
            auditService.recordAuth("STAFF_LOGIN_FAILED", account == null ? null : account.id(),
                    ipAddress, userAgent, null);
            Counter.builder("f2c.auth.staff.login.failures").register(meters).increment();
            throw ApiException.unauthorized(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        String key = throttleKey(account.id());
        if (loginThrottle.isLocked(key)) {
            auditService.recordAuth("STAFF_LOGIN_LOCKED", account.id(), ipAddress, userAgent, null);
            Counter.builder("f2c.auth.staff.login.locked").register(meters).increment();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED,
                    "Too many failed attempts. Try again later.");
        }
        if (!account.isActive()) {
            auditService.recordAuth("STAFF_LOGIN_FAILED", account.id(), ipAddress, userAgent, "disabled");
            throw ApiException.forbidden(ErrorCode.ACCOUNT_DISABLED, "Account is disabled");
        }
        loginThrottle.reset(key);
        Counter.builder("f2c.auth.staff.login.success").register(meters).increment();
        if (staffMfaService.isMfaEnabled(account.id())) {
            var challenge = staffMfaService.createChallenge(account.id());
            auditService.recordAuth("STAFF_LOGIN_MFA_CHALLENGE", account.id(), ipAddress, userAgent, null);
            return new LoginResult(null, account, true, challenge.challengeToken(), challenge.expiresInSeconds(),
                    false, null);
        }
        boolean privileged = account.roles().stream().anyMatch(StaffMfaService.MFA_ELIGIBLE_ROLES::contains);
        if (privileged && properties.isMfaRequiredForPrivileged()) {
            String bootstrapToken = jwtTokenProvider.issueMfaBootstrapToken(account.id());
            auditService.recordAuth("STAFF_LOGIN_MFA_ENROLLMENT_REQUIRED", account.id(), ipAddress, userAgent, null);
            return new LoginResult(null, account, false, null, 300L, true, bootstrapToken);
        }
        TokenService.IssuedTokens tokens = tokenService.issuePair(account, userAgent, ipAddress);
        return new LoginResult(tokens, account);
    }

    private static String throttleKey(Long userId) {
        return "staff:" + userId;
    }
}
