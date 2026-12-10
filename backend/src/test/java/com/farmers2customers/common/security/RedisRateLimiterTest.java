package com.farmers2customers.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisRateLimiterTest {

    @Test
    @SuppressWarnings("unchecked")
    void usesAtomicLuaScript_andConcurrentCallsShareCounter() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AtomicLong counter = new AtomicLong();
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenAnswer(inv -> {
            long c = counter.incrementAndGet();
            return List.of(c, 60L);
        });

        RedisRateLimiter limiter = new RedisRateLimiter(redis);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<RateLimiter.Result>>();
        for (int i = 0; i < 6; i++) {
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return limiter.tryAcquireStrict("discovery|1.2.3.4", 4, 60);
            }));
        }
        start.countDown();
        int allowed = 0;
        int denied = 0;
        for (var f : futures) {
            if (f.get(5, TimeUnit.SECONDS).allowed()) {
                allowed++;
            } else {
                denied++;
            }
        }
        pool.shutdown();

        assertThat(allowed).isEqualTo(4);
        assertThat(denied).isEqualTo(2);
        verify(redis, times(6)).execute(any(RedisScript.class), anyList(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void strictBucket_failsClosedOnRedisErrorOrNullScriptResult() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), anyString()))
                .thenThrow(new RuntimeException("redis down"))
                .thenReturn(null);

        RedisRateLimiter limiter = new RedisRateLimiter(redis);
        assertThat(limiter.tryAcquireStrict("otp|1.2.3.4", 5, 60).allowed()).isFalse();
        assertThat(limiter.tryAcquireStrict("otp|1.2.3.4", 5, 60).allowed()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void ordinaryBucket_failsOpenOnRedisError() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), anyString()))
                .thenThrow(new RuntimeException("redis timeout"));

        RedisRateLimiter limiter = new RedisRateLimiter(redis);
        assertThat(limiter.tryAcquire("ordinary|1.2.3.4", 5, 60).allowed()).isTrue();
    }
}
