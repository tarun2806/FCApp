package com.farmers2customers.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Short-lived store for the successor token produced by a refresh rotation.
 * It exists only to let a client retry /auth/refresh after the rotation
 * response was lost; entries expire with the configured grace window.
 * {@code availableAt} is when the rotation committed — requests that were
 * already in flight before then are concurrent losers, not retries.
 */
public interface RefreshRotationReplayStore {

    record Replay(String rawRefreshToken, Long userId, Instant availableAt) {}

    void put(String presentedTokenHash, String rawRefreshToken, Long userId, Duration ttl);

    Optional<Replay> get(String presentedTokenHash);
}
