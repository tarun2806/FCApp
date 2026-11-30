package com.farmers2customers.common.security;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis-backed fixed-window limiter for horizontally scaled deployments.
 * Uses INCR + EXPIRE on a shared key so all instances share one counter.
 * Requires spring.data.redis.* to be configured.
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "redis")
public class RedisRateLimiter implements RateLimiter {

    private static final String KEY_PREFIX = "f2c:rl:";

    private final StringRedisTemplate redis;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Result tryAcquire(String bucketKey, int maxRequests, int windowSeconds) {
        String key = KEY_PREFIX + bucketKey;
        Long count = redis.opsForValue().increment(key);
        if (count == null) {
            // Redis hiccup — fail open for ordinary buckets.
            return Result.allowed(maxRequests, System.currentTimeMillis() / 1000 + windowSeconds);
        }
        if (count == 1L) {
            redis.expire(key, Duration.ofSeconds(windowSeconds));
        }
        Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
        long resetEpoch = System.currentTimeMillis() / 1000 + (ttl != null && ttl > 0 ? ttl : windowSeconds);
        if (count > maxRequests) {
            return Result.denied(maxRequests, resetEpoch);
        }
        return Result.allowed((int) Math.max(0, maxRequests - count), resetEpoch);
    }

    /**
     * Auth endpoints fail CLOSED on Redis errors (SEC-06): a backend outage
     * must not silently disable brute-force protection.
     */
    @Override
    public Result tryAcquireStrict(String bucketKey, int maxRequests, int windowSeconds) {
        try {
            String key = KEY_PREFIX + bucketKey;
            Long count = redis.opsForValue().increment(key);
            if (count == null) {
                return Result.denied(maxRequests,
                        System.currentTimeMillis() / 1000 + windowSeconds);
            }
            if (count == 1L) {
                redis.expire(key, Duration.ofSeconds(windowSeconds));
            }
            Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
            long resetEpoch = System.currentTimeMillis() / 1000
                    + (ttl != null && ttl > 0 ? ttl : windowSeconds);
            return count > maxRequests
                    ? Result.denied(maxRequests, resetEpoch)
                    : Result.allowed((int) Math.max(0, maxRequests - count), resetEpoch);
        } catch (RuntimeException e) {
            return Result.denied(maxRequests,
                    System.currentTimeMillis() / 1000 + windowSeconds);
        }
    }
}
