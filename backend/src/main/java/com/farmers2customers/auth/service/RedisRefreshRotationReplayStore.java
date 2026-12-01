package com.farmers2customers.auth.service;

import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Redis-backed replay store for horizontally scaled deployments. */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "redis")
public class RedisRefreshRotationReplayStore implements RefreshRotationReplayStore {

    private static final Logger log = LoggerFactory.getLogger(RedisRefreshRotationReplayStore.class);
    private static final String PREFIX = "f2c:refresh-replay:";

    private final StringRedisTemplate redis;

    public RedisRefreshRotationReplayStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void put(String presentedTokenHash, String rawRefreshToken, Long userId, Duration ttl) {
        if (presentedTokenHash == null || rawRefreshToken == null || userId == null
                || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            long seconds = Math.max(1, ttl.toSeconds());
            long availableAt = System.currentTimeMillis();
            redis.opsForValue().set(PREFIX + presentedTokenHash,
                    userId + "|" + availableAt + "|" + rawRefreshToken,
                    Duration.ofSeconds(seconds));
        } catch (RuntimeException e) {
            log.warn("Refresh rotation replay store write failed: {}", e.toString());
        }
    }

    @Override
    public Optional<Replay> get(String presentedTokenHash) {
        if (presentedTokenHash == null) {
            return Optional.empty();
        }
        try {
            String value = redis.opsForValue().get(PREFIX + presentedTokenHash);
            if (value == null) {
                return Optional.empty();
            }
            int first = value.indexOf('|');
            int second = first < 0 ? -1 : value.indexOf('|', first + 1);
            if (first <= 0 || second <= first + 1 || second == value.length() - 1) {
                return Optional.empty();
            }
            return Optional.of(new Replay(value.substring(second + 1),
                    Long.valueOf(value.substring(0, first)),
                    java.time.Instant.ofEpochMilli(Long.parseLong(value.substring(first + 1, second)))));
        } catch (RuntimeException e) {
            log.warn("Refresh rotation replay store read failed: {}", e.toString());
            return Optional.empty();
        }
    }
}
