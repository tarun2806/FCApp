package com.farmers2customers.auth.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.auth.entity.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByFamilyIdAndRevokedAtIsNull(String familyId);

    List<RefreshToken> findByUserIdAndRevokedAtIsNull(Long userId);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :familyId and t.revokedAt is null")
    int revokeFamily(@Param("familyId") String familyId, @Param("now") java.time.Instant now);

    /**
     * Atomically revokes a single token only if it is still active.
     * Returns 1 when this call performed the revocation, 0 when the token was
     * already revoked/rotated — closes the concurrent-refresh race (SEC-02).
     */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now, t.replacedBy = :replacedBy "
            + "where t.id = :id and t.revokedAt is null")
    int revokeIfActive(@Param("id") Long id, @Param("replacedBy") Long replacedBy,
                       @Param("now") java.time.Instant now);
}
