package com.farmers2customers.common.security;

/**
 * Per-account (or per-identifier) failure throttle for credential endpoints.
 * Complements the per-IP {@link RateLimiter}: distributed attackers rotating
 * IPs still hit a lockout, while users sharing an IP are unaffected by each
 * other's failures. Implementations: {@link LocalLoginThrottle} (single
 * instance) and {@link RedisLoginThrottle} (multi-instance via
 * {@code f2c.security.rate-limit-backend=redis}).
 */
public interface LoginThrottle {

    /** True when the key is currently locked out. */
    boolean isLocked(String key);

    /** Records one failed attempt; locks the key once maxFailures is reached
     *  within windowSeconds. */
    void recordFailure(String key, int maxFailures, long windowSeconds);

    /** Clears counters/locks for the key after a successful login. */
    void reset(String key);
}
