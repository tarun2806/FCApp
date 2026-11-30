package com.farmers2customers.common.security;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis-backed per-account login throttle for horizontally scaled deployments.
 * INCR counter + explicit lock key so all instances share one failure count.
 *
 * SEC-06: auth-sensitive — a Redis outage must not silently disable
 * brute-force protection. On Redis errors the throttle degrades to a
 * per-instance in-memory window ({@link LocalLoginThrottle} semantics):
 * weaker than the shared counter but still bounds credential stuffing,
 * and it recovers automatically when Redis returns.
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "redis")
public class RedisLoginThrottle implements LoginThrottle {

    private static final Logger log = LoggerFactory.getLogger(RedisLoginThrottle.class);

    private static final String COUNT_PREFIX = "f2c:loginfail:";
    private static final String LOCK_PREFIX = "f2c:loginlock:";

    private final StringRedisTemplate redis;
    private final LoginThrottle fallback = new LocalLoginThrottle();

    public RedisLoginThrottle(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean isLocked(String key) {
        try {
            return Boolean.TRUE.equals(redis.hasKey(LOCK_PREFIX + key));
        } catch (RuntimeException e) {
            log.warn("LoginThrottle Redis read failed; using local fallback: {}", e.toString());
            return fallback.isLocked(key);
        }
    }

    @Override
    public void recordFailure(String key, int maxFailures, long windowSeconds) {
        try {
            String counterKey = COUNT_PREFIX + key;
            Long count = redis.opsForValue().increment(counterKey);
            if (count == null) {
                fallback.recordFailure(key, maxFailures, windowSeconds);
                return;
            }
            if (count == 1L) {
                redis.expire(counterKey, Duration.ofSeconds(windowSeconds));
            }
            if (count >= maxFailures) {
                redis.opsForValue().set(LOCK_PREFIX + key, "1", Duration.ofSeconds(windowSeconds));
            }
        } catch (RuntimeException e) {
            log.warn("LoginThrottle Redis write failed; using local fallback: {}", e.toString());
            fallback.recordFailure(key, maxFailures, windowSeconds);
        }
    }

    @Override
    public void reset(String key) {
        try {
            redis.delete(COUNT_PREFIX + key);
            redis.delete(LOCK_PREFIX + key);
        } catch (RuntimeException e) {
            log.warn("LoginThrottle Redis reset failed; clearing local fallback: {}", e.toString());
        }
        fallback.reset(key);
    }
}
