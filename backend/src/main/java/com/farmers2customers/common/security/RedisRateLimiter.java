package com.farmers2customers.common.security;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis-backed fixed-window limiter for horizontally scaled deployments.
 * Uses an atomic Lua script (INCR + conditional EXPIRE + TTL) so every
 * window key always has a TTL and no separate EXPIRE race can leak keys.
 * Requires spring.data.redis.* to be configured.
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "redis")
public class RedisRateLimiter implements RateLimiter {

    private static final String KEY_PREFIX = "f2c:rl:";

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> ATOMIC_WINDOW_SCRIPT = createScript();

    @SuppressWarnings("rawtypes")
    private static DefaultRedisScript<List> createScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptText("""
                local current = redis.call('INCR', KEYS[1])
                local ttl = redis.call('TTL', KEYS[1])
                if current == 1 or ttl < 0 then
                  redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
                  ttl = tonumber(ARGV[1])
                end
                return {current, ttl}
                """);
        script.setResultType(List.class);
        return script;
    }

    private final StringRedisTemplate redis;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Result tryAcquire(String bucketKey, int maxRequests, int windowSeconds) {
        long now = System.currentTimeMillis() / 1000;
        try {
            Result res = executeAtomic(bucketKey, maxRequests, windowSeconds, now);
            return res != null ? res : Result.allowed(maxRequests, now + windowSeconds);
        } catch (RuntimeException e) {
            // Redis hiccup — fail open for ordinary buckets.
            return Result.allowed(maxRequests, now + windowSeconds);
        }
    }

    /**
     * Auth endpoints fail CLOSED on Redis errors (SEC-06): a backend outage
     * must not silently disable brute-force protection.
     */
    @Override
    public Result tryAcquireStrict(String bucketKey, int maxRequests, int windowSeconds) {
        long now = System.currentTimeMillis() / 1000;
        try {
            Result res = executeAtomic(bucketKey, maxRequests, windowSeconds, now);
            return res != null ? res : Result.denied(maxRequests, now + windowSeconds);
        } catch (RuntimeException e) {
            return Result.denied(maxRequests, now + windowSeconds);
        }
    }

    @SuppressWarnings("unchecked")
    private Result executeAtomic(String bucketKey, int maxRequests, int windowSeconds, long now) {
        String key = KEY_PREFIX + bucketKey;
        List<Object> raw = redis.execute(ATOMIC_WINDOW_SCRIPT, List.of(key), String.valueOf(windowSeconds));
        if (raw == null || raw.size() < 2 || raw.get(0) == null) {
            return null;
        }
        long count = ((Number) raw.get(0)).longValue();
        long ttl = raw.get(1) instanceof Number n && n.longValue() > 0 ? n.longValue() : windowSeconds;
        long resetEpoch = now + ttl;
        if (count > maxRequests) {
            return Result.denied(maxRequests, resetEpoch);
        }
        return Result.allowed((int) Math.max(0, maxRequests - count), resetEpoch);
    }
}
