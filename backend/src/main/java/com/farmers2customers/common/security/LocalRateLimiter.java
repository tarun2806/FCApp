package com.farmers2customers.common.security;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-memory fixed-window rate limiter; the default backend for single
 * instance deployments. {@link RedisRateLimiter} takes over when
 * {@code f2c.security.rate-limit-backend=redis}.
 *
 * <p>Performs periodic, bounded eviction of expired windows so abandoned client
 * keys cannot grow heap memory unboundedly without scanning the map on every
 * request.</p>
 */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "local", matchIfMissing = true)
public class LocalRateLimiter implements RateLimiter {

    private static final int DEFAULT_CLEANUP_INTERVAL = 256;
    private static final int DEFAULT_MAX_ENTRIES = 10_000;
    private static final int DEFAULT_MAX_EVICT_SCAN = 512;

    private record Window(int count, long resetEpochSeconds) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicInteger opCounter = new AtomicInteger();
    private final LongSupplier epochSecondsClock;
    private final int cleanupInterval;
    private final int maxEntries;
    private final int maxEvictScan;

    @Autowired
    public LocalRateLimiter() {
        this(() -> System.currentTimeMillis() / 1000,
                DEFAULT_CLEANUP_INTERVAL, DEFAULT_MAX_ENTRIES, DEFAULT_MAX_EVICT_SCAN);
    }

    LocalRateLimiter(LongSupplier epochSecondsClock, int cleanupInterval, int maxEntries, int maxEvictScan) {
        this.epochSecondsClock = epochSecondsClock;
        this.cleanupInterval = Math.max(1, cleanupInterval);
        this.maxEntries = Math.max(1, maxEntries);
        this.maxEvictScan = Math.max(1, maxEvictScan);
    }

    @Override
    public Result tryAcquire(String bucketKey, int maxRequests, int windowSeconds) {
        long now = epochSecondsClock.getAsLong();
        // Fixed window aligned to wall-clock boundaries of windowSeconds.
        long windowStart = (now / windowSeconds) * windowSeconds;
        long reset = windowStart + windowSeconds;
        Window w = windows.compute(bucketKey, (k, existing) -> {
            if (existing == null || existing.resetEpochSeconds() <= now) {
                return new Window(1, reset);
            }
            return new Window(existing.count() + 1, existing.resetEpochSeconds());
        });
        if (opCounter.incrementAndGet() % cleanupInterval == 0 || windows.size() > maxEntries) {
            evictExpired(now);
        }
        if (w.count() > maxRequests) {
            return Result.denied(maxRequests, w.resetEpochSeconds());
        }
        return Result.allowed((int) Math.max(0, maxRequests - w.count()), w.resetEpochSeconds());
    }

    private void evictExpired(long now) {
        int scanned = 0;
        Iterator<Map.Entry<String, Window>> it = windows.entrySet().iterator();
        while (it.hasNext() && scanned < maxEvictScan) {
            Map.Entry<String, Window> entry = it.next();
            scanned++;
            Window val = entry.getValue();
            if (val != null && val.resetEpochSeconds() <= now) {
                windows.remove(entry.getKey(), val);
            }
        }
    }

    int size() {
        return windows.size();
    }
}
