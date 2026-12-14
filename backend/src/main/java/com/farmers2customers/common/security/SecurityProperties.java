package com.farmers2customers.common.security;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "f2c.security")
public class SecurityProperties {

    private final Jwt jwt = new Jwt();
    private final Otp otp = new Otp();
    private Cors cors = new Cors();
    private boolean rateLimitEnabled = true;
    /**
     * Trusted reverse-proxy addresses whose X-Forwarded-For header is honored
     * for client-IP derivation. Empty (default) = never trust the header —
     * the direct peer address is used. Set to the ALB/ingress IPs in prod.
     */
    private List<String> trustedProxies = List.of();
    /** Secure flag on the web refresh-token cookie. Disable only for plain-HTTP local dev. */
    private boolean cookieSecure = true;
    /** Per-account staff-login failure threshold before temporary lockout. */
    private int loginLockoutMaxFailures = 5;
    /** How long a staff account stays locked after exceeding the failure threshold. */
    private Duration loginLockoutWindow = Duration.ofMinutes(15);
    /**
     * Grace window for retrying a just-rotated refresh token (aborted-response
     * recovery). 0 disables — rotated-token reuse immediately revokes the family.
     */
    private Duration refreshRotationGrace = Duration.ofSeconds(30);
    /** Base64 or raw passphrase for AES-256-GCM encryption of staff TOTP secrets at rest. */
    private String mfaEncryptionKey = "";
    /** Require TOTP MFA enrollment for SUPER_ADMIN and BUSINESS_OWNER logins. */
    private boolean mfaRequiredForPrivileged = true;

    public Jwt getJwt() { return jwt; }
    public Otp getOtp() { return otp; }
    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }
    public boolean isRateLimitEnabled() { return rateLimitEnabled; }
    public void setRateLimitEnabled(boolean rateLimitEnabled) { this.rateLimitEnabled = rateLimitEnabled; }
    public List<String> getTrustedProxies() { return trustedProxies; }
    public void setTrustedProxies(List<String> trustedProxies) { this.trustedProxies = trustedProxies; }
    public boolean isCookieSecure() { return cookieSecure; }
    public void setCookieSecure(boolean cookieSecure) { this.cookieSecure = cookieSecure; }
    public int getLoginLockoutMaxFailures() { return loginLockoutMaxFailures; }
    public void setLoginLockoutMaxFailures(int loginLockoutMaxFailures) { this.loginLockoutMaxFailures = loginLockoutMaxFailures; }
    public Duration getLoginLockoutWindow() { return loginLockoutWindow; }
    public void setLoginLockoutWindow(Duration loginLockoutWindow) { this.loginLockoutWindow = loginLockoutWindow; }
    public Duration getRefreshRotationGrace() { return refreshRotationGrace; }
    public void setRefreshRotationGrace(Duration refreshRotationGrace) { this.refreshRotationGrace = refreshRotationGrace; }
    public String getMfaEncryptionKey() { return mfaEncryptionKey; }
    public void setMfaEncryptionKey(String mfaEncryptionKey) { this.mfaEncryptionKey = mfaEncryptionKey; }
    public boolean isMfaRequiredForPrivileged() { return mfaRequiredForPrivileged; }
    public void setMfaRequiredForPrivileged(boolean mfaRequiredForPrivileged) { this.mfaRequiredForPrivileged = mfaRequiredForPrivileged; }

    public static class Jwt {
        private String issuer = "f2c-api";
        private String audience = "f2c-clients";
        private Duration accessTokenTtl = Duration.ofMinutes(15);
        private Duration refreshTokenTtl = Duration.ofDays(30);
        /** PEM-encoded RSA private key (PKCS#8). Required outside dev/test. */
        private String privateKeyPem;
        /** PEM-encoded RSA public key (X.509). Required outside dev/test. */
        private String publicKeyPem;
        /** Key id placed in the JWT header for future key rotation. */
        private String keyId = "f2c-key-1";

        public String getIssuer() { return issuer; }
        public void setIssuer(String issuer) { this.issuer = issuer; }
        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
        public Duration getAccessTokenTtl() { return accessTokenTtl; }
        public void setAccessTokenTtl(Duration accessTokenTtl) { this.accessTokenTtl = accessTokenTtl; }
        public Duration getRefreshTokenTtl() { return refreshTokenTtl; }
        public void setRefreshTokenTtl(Duration refreshTokenTtl) { this.refreshTokenTtl = refreshTokenTtl; }
        public String getPrivateKeyPem() { return privateKeyPem; }
        public void setPrivateKeyPem(String privateKeyPem) { this.privateKeyPem = privateKeyPem; }
        public String getPublicKeyPem() { return publicKeyPem; }
        public void setPublicKeyPem(String publicKeyPem) { this.publicKeyPem = publicKeyPem; }
        public String getKeyId() { return keyId; }
        public void setKeyId(String keyId) { this.keyId = keyId; }
    }

    public static class Otp {
        private Duration ttl = Duration.ofMinutes(5);
        private int maxAttempts = 5;
        private int length = 6;
        private int requestLimitPerPhone = 3;
        private Duration requestWindow = Duration.ofMinutes(10);
        /** Failed verifications allowed per destination within verifyWindow (SEC-03). */
        private int verifyMaxAttempts = 30;
        private Duration verifyWindow = Duration.ofMinutes(10);

        public Duration getTtl() { return ttl; }
        public void setTtl(Duration ttl) { this.ttl = ttl; }
        public int getMaxAttempts() { return maxAttempts; }
        public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
        public int getLength() { return length; }
        public void setLength(int length) { this.length = length; }
        public int getRequestLimitPerPhone() { return requestLimitPerPhone; }
        public void setRequestLimitPerPhone(int requestLimitPerPhone) { this.requestLimitPerPhone = requestLimitPerPhone; }
        public Duration getRequestWindow() { return requestWindow; }
        public void setRequestWindow(Duration requestWindow) { this.requestWindow = requestWindow; }
        public int getVerifyMaxAttempts() { return verifyMaxAttempts; }
        public void setVerifyMaxAttempts(int verifyMaxAttempts) { this.verifyMaxAttempts = verifyMaxAttempts; }
        public Duration getVerifyWindow() { return verifyWindow; }
        public void setVerifyWindow(Duration verifyWindow) { this.verifyWindow = verifyWindow; }
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://localhost:5174");

        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    }
}
