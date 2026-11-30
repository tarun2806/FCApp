package com.farmers2customers.common.security;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-memory per-key failure counter + lockout for single-instance
 * deployments; {@link RedisLoginThrottle} takes over when
 * {@code f2c.security.rate-limit-backend=redis}. Fixed window: once
 * {@code maxFailures} is reached the key stays locked until
 * {@code windowSeconds} elapse from the first failure in the window.
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "local", matchIfMissing = true)
public class LocalLoginThrottle implements LoginThrottle {

    private record Entry(int failures, int maxFailures, long windowSeconds,
                         long windowStartEpochSeconds) {}

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public boolean isLocked(String key) {
        Entry e = entries.get(key);
        if (e == null) {
            return false;
        }
        long now = nowSeconds();
        if (now - e.windowStartEpochSeconds() >= e.windowSeconds()) {
            entries.remove(key, e);
            return false;
        }
        return e.failures() >= e.maxFailures();
    }

    @Override
    public void recordFailure(String key, int maxFailures, long windowSeconds) {
        long now = nowSeconds();
        entries.compute(key, (k, e) -> {
            if (e == null || now - e.windowStartEpochSeconds() >= windowSeconds) {
                return new Entry(1, maxFailures, windowSeconds, now);
            }
            return new Entry(e.failures() + 1, maxFailures, windowSeconds,
                    e.windowStartEpochSeconds());
        });
    }

    @Override
    public void reset(String key) {
        entries.remove(key);
    }

    private static long nowSeconds() {
        return System.currentTimeMillis() / 1000;
    }
}
