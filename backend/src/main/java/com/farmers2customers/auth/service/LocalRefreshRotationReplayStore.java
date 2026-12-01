package com.farmers2customers.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** In-memory replay store for single-instance deployments (default). */
@Component
@ConditionalOnProperty(name = "f2c.security.rate-limit-backend", havingValue = "local", matchIfMissing = true)
public class LocalRefreshRotationReplayStore implements RefreshRotationReplayStore {

    private record Entry(String rawRefreshToken, Long userId, Instant availableAt, Instant expiresAt) {}

    private static final int MAX_ENTRIES = 10_000;

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public void put(String presentedTokenHash, String rawRefreshToken, Long userId, Duration ttl) {
        if (presentedTokenHash == null || rawRefreshToken == null || userId == null
                || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        Instant now = Instant.now();
        entries.put(presentedTokenHash,
                new Entry(rawRefreshToken, userId, now, now.plus(ttl)));
        if (entries.size() > MAX_ENTRIES) {
            entries.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
        }
    }

    @Override
    public Optional<Replay> get(String presentedTokenHash) {
        Entry e = entries.get(presentedTokenHash);
        if (e == null) {
            return Optional.empty();
        }
        if (e.expiresAt().isBefore(Instant.now())) {
            entries.remove(presentedTokenHash, e);
            return Optional.empty();
        }
        return Optional.of(new Replay(e.rawRefreshToken(), e.userId(), e.availableAt()));
    }
}
