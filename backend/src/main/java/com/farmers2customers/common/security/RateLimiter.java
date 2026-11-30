package com.farmers2customers.common.security;

/**
 * Distributed-aware fixed-window rate limiter. Implementations:
 * {@link LocalRateLimiter} (single instance, default) and
 * {@link RedisRateLimiter} (multi-instance, activated via
 * f2c.security.rate-limit-backend=redis).
 */
public interface RateLimiter {

    /**
     * Attempts to consume one request from the bucket.
     *
     * @param bucketKey       unique bucket identity (e.g. "ip|limit-name")
     * @param maxRequests     allowed requests per window
     * @param windowSeconds   fixed window length in seconds
     */
    Result tryAcquire(String bucketKey, int maxRequests, int windowSeconds);

    /**
     * Strict variant for security-critical buckets (auth endpoints): a backend
     * failure must deny rather than silently disable protection (SEC-06).
     * Defaults to {@link #tryAcquire}; {@link RedisRateLimiter} overrides to
     * fail closed when Redis is unavailable.
     */
    default Result tryAcquireStrict(String bucketKey, int maxRequests, int windowSeconds) {
        return tryAcquire(bucketKey, maxRequests, windowSeconds);
    }

    record Result(boolean allowed, int remaining, long resetEpochSeconds, long retryAfterSeconds) {
        static Result allowed(int remaining, long resetEpochSeconds) {
            return new Result(true, remaining, resetEpochSeconds, 0);
        }

        static Result denied(int maxRequests, long resetEpochSeconds) {
            long now = System.currentTimeMillis() / 1000;
            return new Result(false, 0, resetEpochSeconds, Math.max(1, resetEpochSeconds - now));
        }
    }
}
