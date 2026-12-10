package com.farmers2customers.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class LocalRateLimiterTest {

    @Test
    void evictsExpiredWindows_whenCleanupIntervalOrMaxEntriesReached() {
        AtomicLong now = new AtomicLong(1_000L);
        LocalRateLimiter limiter = new LocalRateLimiter(now::get, 4, 3, 100);

        // Fill 3 distinct client buckets in window [1000, 1060).
        assertThat(limiter.tryAcquire("ip-1", 5, 60).allowed()).isTrue();
        assertThat(limiter.tryAcquire("ip-2", 5, 60).allowed()).isTrue();
        assertThat(limiter.tryAcquire("ip-3", 5, 60).allowed()).isTrue();
        assertThat(limiter.size()).isEqualTo(3);

        // Advance past window expiry; next call triggers cleanup (op #4) and evicts expired buckets.
        now.set(1_061L);
        assertThat(limiter.tryAcquire("ip-4", 5, 60).allowed()).isTrue();
        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void activeWindows_arePreservedDuringCleanup() {
        AtomicLong now = new AtomicLong(1_000L);
        LocalRateLimiter limiter = new LocalRateLimiter(now::get, 2, 100, 100);

        assertThat(limiter.tryAcquire("active-1", 2, 60).allowed()).isTrue();
        assertThat(limiter.tryAcquire("active-1", 2, 60).allowed()).isTrue();
        assertThat(limiter.tryAcquire("active-1", 2, 60).allowed()).isFalse();
        assertThat(limiter.size()).isEqualTo(1);
    }
}
