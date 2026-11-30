package com.farmers2customers.common.security;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-memory fixed-window rate limiter; the default backend for single
 * instance deployments. {@link RedisRateLimiter} takes over when
 * {@code f2c.security.rate-limit-backend=redis}.
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "local", matchIfMissing = true)
public class LocalRateLimiter implements RateLimiter {

    private record Window(int count, long resetEpochSeconds) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    public Result tryAcquire(String bucketKey, int maxRequests, int windowSeconds) {
        long now = System.currentTimeMillis() / 1000;
        long resetEpoch = now + windowSeconds;
        // Fixed window aligned to wall-clock boundaries of windowSeconds.
        long windowStart = (now / windowSeconds) * windowSeconds;
        long reset = windowStart + windowSeconds;
        Window w = windows.compute(bucketKey, (k, existing) -> {
            if (existing == null || existing.resetEpochSeconds() <= now) {
                return new Window(1, reset);
            }
            return new Window(existing.count() + 1, existing.resetEpochSeconds());
        });
        if (w.count() > maxRequests) {
            return Result.denied(maxRequests, w.resetEpochSeconds());
        }
        return Result.allowed((int) Math.max(0, maxRequests - w.count()), w.resetEpochSeconds());
    }
}
