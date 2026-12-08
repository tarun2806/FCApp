package com.farmers2customers.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.farmers2customers.auth.entity.RefreshToken;
import com.farmers2customers.auth.repository.RefreshTokenRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.JwtTokenProvider;
import com.farmers2customers.common.security.SecurityProperties;
import com.farmers2customers.user.service.UserAccount;
import com.farmers2customers.user.service.UserAccountService;

/**
 * Issues access JWTs and manages opaque refresh tokens with rotation and
 * family-based reuse detection (security-architecture.md §1.3).
 */
@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Fallback when no SecurityProperties grace is configured (tests may set 0). */
    private static final Duration ROTATION_GRACE_FALLBACK = Duration.ofSeconds(30);

    private final JwtTokenProvider jwtProvider;
    private final RefreshTokenRepository refreshRepository;
    private final UserAccountService userAccountService;
    private final SecurityProperties properties;
    private final AuditService auditService;
    private final RefreshRotationReplayStore replayStore;
    private final TransactionTemplate requiresNewTx;
    private final TransactionTemplate txTemplate;

    public TokenService(JwtTokenProvider jwtProvider, RefreshTokenRepository refreshRepository,
                        UserAccountService userAccountService, SecurityProperties properties,
                        AuditService auditService, RefreshRotationReplayStore replayStore,
                        PlatformTransactionManager transactionManager) {
        this.jwtProvider = jwtProvider;
        this.refreshRepository = refreshRepository;
        this.userAccountService = userAccountService;
        this.properties = properties;
        this.auditService = auditService;
        this.replayStore = replayStore;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    public record IssuedTokens(String accessToken, String refreshToken, long expiresInSeconds) {}

    public record RefreshResult(IssuedTokens tokens, UserAccount user) {}

    private record NewRefresh(String rawToken, RefreshToken entity) {}

    /** Issue a fresh token pair (new refresh-token family). */
    @Transactional
    public IssuedTokens issuePair(UserAccount user, String userAgent, String ipAddress) {
        String accessToken = jwtProvider.issueAccessToken(user.id(), user.userType(), user.roles());
        NewRefresh refresh = newRefresh(user.id(), UUID.randomUUID().toString(), userAgent);
        refreshRepository.save(refresh.entity());
        userAccountService.touchLastLogin(user.id());
        auditService.recordAuth("LOGIN_SUCCESS", user.id(), ipAddress, userAgent, null);
        return new IssuedTokens(accessToken, refresh.rawToken(),
                properties.getJwt().getAccessTokenTtl().toSeconds());
    }

    /** Carries reuse-detection context out of the rotation TX for post-rollback handling. */
    private static final class ReuseDetected extends RuntimeException {
        final String familyId;
        final Long userId;
        ReuseDetected(String familyId, Long userId) {
            super(null, null, false, false);
            this.familyId = familyId;
            this.userId = userId;
        }
    }

    private record Rotation(UserAccount user, String successorRawToken, String familyId,
                            String replayHash, Long replayUserId, java.time.Duration replayTtl) {}

    /**
     * Rotate a refresh token. Reuse of a revoked token revokes the entire
     * family (theft detection). Returns a new token pair.
     *
     * The DB-critical section (validate → insert successor → conditional
     * revoke) runs in a short transaction that commits immediately, releasing
     * row locks before JWT signing and family revocation. Previously the whole
     * method was one TX: every concurrent loser queued on the presented row's
     * lock — held until JWT issue + audit + family revocation completed —
     * producing 50s innodb_lock_wait_timeout stalls (Group 3A finding).
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public RefreshResult refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        String hash = sha256Hex(rawRefreshToken);
        Instant requestedAt = Instant.now();
        Rotation rotation;
        try {
            rotation = txTemplate.execute(status -> {
                RefreshToken presented = refreshRepository.findByTokenHash(hash)
                        .orElseThrow(() -> invalidToken(ipAddress, userAgent, "unknown"));

                // A token revoked by rotation (replacedBy set) may be retried
                // within the grace window — but only by a request that started
                // after the rotation committed. Requests already in flight when
                // the winner committed are concurrent losers, not retries.
                boolean alreadyRotated = presented.getRevokedAt() != null;
                if (alreadyRotated) {
                    boolean inGrace = presented.getReplacedBy() != null
                            && presented.getRevokedAt().isAfter(Instant.now().minus(rotationGrace()));
                    if (!inGrace) {
                        // Reuse of a rotated/revoked token -> compromise assumed.
                        throw new ReuseDetected(presented.getFamilyId(), presented.getUserId());
                    }
                    UserAccount replayUser = userAccountService.findById(presented.getUserId())
                            .orElseThrow(() -> invalidToken(ipAddress, userAgent, "user_missing"));
                    if (!replayUser.isActive()) {
                        throw ApiException.forbidden(ErrorCode.ACCOUNT_DISABLED, "Account is disabled");
                    }
                    RefreshRotationReplayStore.Replay replay = replayStore.get(hash).orElse(null);
                    if (replay == null || !replay.userId().equals(presented.getUserId())
                            || replay.availableAt().isAfter(requestedAt)) {
                        throw invalidToken(ipAddress, userAgent, "concurrent_rotation");
                    }
                    RefreshToken successor = refreshRepository
                            .findByTokenHash(sha256Hex(replay.rawRefreshToken())).orElse(null);
                    if (successor == null || !successor.isActive()
                            || !successor.getFamilyId().equals(presented.getFamilyId())) {
                        throw invalidToken(ipAddress, userAgent, "rotation_replay_invalid");
                    }
                    return new Rotation(replayUser, replay.rawRefreshToken(), presented.getFamilyId(),
                            null, null, null);
                }
                if (!presented.getExpiresAt().isAfter(Instant.now())) {
                    throw invalidToken(ipAddress, userAgent, "expired");
                }

                UserAccount user = userAccountService.findById(presented.getUserId())
                        .orElseThrow(() -> invalidToken(ipAddress, userAgent, "user_missing"));
                if (!user.isActive()) {
                    throw ApiException.forbidden(ErrorCode.ACCOUNT_DISABLED, "Account is disabled");
                }

                // Rotate: revoke presented token, issue successor in the same
                // family. Conditional UPDATE — two concurrent refreshes cannot
                // both succeed; the loser sees 0 rows and is treated as reuse.
                NewRefresh successor = newRefresh(user.id(), presented.getFamilyId(), userAgent);
                successor = new NewRefresh(successor.rawToken(), refreshRepository.save(successor.entity()));
                int revoked;
                try {
                    revoked = refreshRepository.revokeIfActive(presented.getId(),
                            successor.entity().getId(), Instant.now());
                } catch (Exception e) {
                    // Lock-wait timeout under contention -> treat as reuse; the
                    // TX rolls back (successor INSERT undone) and the family is
                    // revoked below with no locks held.
                    throw new ReuseDetected(presented.getFamilyId(), presented.getUserId());
                }
                if (revoked == 0) {
                    throw new ReuseDetected(presented.getFamilyId(), presented.getUserId());
                }
                return new Rotation(user, successor.rawToken(), presented.getFamilyId(),
                        hash, user.id(), rotationGrace());
            });
        } catch (ReuseDetected reuse) {
            // A concurrent rotation may have just succeeded (revoked==0 loser
            // or a stale read). Only a post-commit retry may replay the stored
            // successor; in-flight losers are rejected without family revocation.
            RefreshToken fresh = refreshRepository.findByTokenHash(hash).orElse(null);
            RefreshRotationReplayStore.Replay replay = replayStore.get(hash).orElse(null);
            if (fresh != null && fresh.getRevokedAt() != null && fresh.getReplacedBy() != null
                    && fresh.getRevokedAt().isAfter(Instant.now().minus(rotationGrace()))
                    && replay != null && !replay.availableAt().isAfter(requestedAt)) {
                return refresh(rawRefreshToken, userAgent, ipAddress);
            }
            if (fresh != null && fresh.getRevokedAt() != null && fresh.getReplacedBy() != null
                    && fresh.getRevokedAt().isAfter(Instant.now().minus(rotationGrace()))) {
                throw invalidToken(ipAddress, userAgent, "concurrent_rotation");
            }
            // Runs AFTER the rotation TX rolled back — no row locks held, so
            // the family-wide UPDATE cannot convoy behind other contenders.
            revokeFamilyQuietly(reuse.familyId);
            auditService.recordAuth("REFRESH_TOKEN_REUSE", reuse.userId, ipAddress, userAgent,
                    "family=" + reuse.familyId);
            throw ApiException.unauthorized(ErrorCode.REFRESH_TOKEN_REUSE,
                    "Refresh token reuse detected; all sessions revoked");
        }

        if (rotation.replayHash() != null) {
            // Store only after the rotation TX committed — availableAt marks
            // the earliest instant a retry may legitimately replay.
            replayStore.put(rotation.replayHash(), rotation.successorRawToken(),
                    rotation.replayUserId(), rotation.replayTtl());
        }

        // Post-commit: JWT signing and audit no longer extend lock hold time.
        String accessToken = jwtProvider.issueAccessToken(
                rotation.user().id(), rotation.user().userType(), rotation.user().roles());
        auditService.recordAuth("TOKEN_REFRESHED", rotation.user().id(), ipAddress, userAgent, null);
        IssuedTokens tokens = new IssuedTokens(accessToken, rotation.successorRawToken(),
                properties.getJwt().getAccessTokenTtl().toSeconds());
        return new RefreshResult(tokens, rotation.user());
    }

    private Duration rotationGrace() {
        Duration g = properties.getRefreshRotationGrace();
        return g != null ? g : ROTATION_GRACE_FALLBACK;
    }

    /** Family revocation in its own TX; failures are logged, never propagated. */
    private void revokeFamilyQuietly(String familyId) {
        try {
            requiresNewTx.executeWithoutResult(s ->
                    refreshRepository.revokeFamily(familyId, Instant.now()));
        } catch (Exception e) {
            log.warn("Refresh-token family revocation failed for family {}: {}",
                    familyId, e.toString());
        }
    }

    /** Revoke the family containing the presented refresh token (logout). */
    @Transactional
    public void logout(String rawRefreshToken, String ipAddress, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshRepository.findByTokenHash(sha256Hex(rawRefreshToken)).ifPresent(t -> {
            refreshRepository.revokeFamily(t.getFamilyId(), Instant.now());
            auditService.recordAuth("LOGOUT", t.getUserId(), ipAddress, userAgent, null);
        });
    }

    /** Revoke every active refresh token for a user (e.g. account disable). */
    @Transactional
    public void revokeAllForUser(Long userId) {
        refreshRepository.findByUserIdAndRevokedAtIsNull(userId)
                .forEach(t -> {
                    t.revoke();
                    refreshRepository.save(t);
                });
    }

    private NewRefresh newRefresh(Long userId, String familyId, String userAgent) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken entity = new RefreshToken(userId, sha256Hex(raw), familyId,
                Instant.now().plus(properties.getJwt().getRefreshTokenTtl()), userAgent);
        return new NewRefresh(raw, entity);
    }

    private ApiException invalidToken(String ip, String ua, String reason) {
        auditService.recordAuth("TOKEN_INVALID", null, ip, ua, reason);
        return ApiException.unauthorized(ErrorCode.TOKEN_INVALID, "Invalid or expired refresh token");
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
