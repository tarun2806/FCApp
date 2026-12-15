package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.Cart;
import jakarta.persistence.LockModeType;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByUserId(Long userId);

    Optional<Cart> findByGuestToken(String guestToken);

    /** CRM-41: ACTIVE user carts untouched since {@code cutoff}. */
    List<Cart> findTop200ByStatusAndUserIdIsNotNullAndUpdatedAtBeforeOrderByUpdatedAtAsc(
            String status, java.time.Instant cutoff);

    /**
     * Locking reads (SELECT ... FOR UPDATE) are current reads in InnoDB, so
     * they see rows committed after this transaction's repeatable-read
     * snapshot — required after insertIfAbsent loses the create race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.userId = :userId")
    Optional<Cart> findByUserIdForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.guestToken = :guestToken")
    Optional<Cart> findByGuestTokenForUpdate(@Param("guestToken") String guestToken);

    /**
     * Atomic get-or-create for the cart row. ON DUPLICATE KEY UPDATE turns a
     * concurrent first-write on uk_carts_user / uk_carts_guest into a no-op
     * instead of a DataIntegrityViolationException that would poison the
     * caller's transaction; the caller then re-reads via the ForUpdate
     * finders above. Keep the column list in sync with the carts schema.
     */
    @Modifying
    @Query(value = "INSERT INTO carts (user_id, guest_token, status, expires_at, created_at, updated_at, version) "
            + "VALUES (:userId, :guestToken, 'ACTIVE', :expiresAt, :now, :now, 0) "
            + "ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)", nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("guestToken") String guestToken,
                       @Param("expiresAt") Instant expiresAt, @Param("now") Instant now);

    /** Re-points carts referencing an address (e.g. after dedupe/delete). */
    @Modifying
    @Query("update Cart c set c.addressId = :toId where c.addressId = :fromId")
    int reassignAddress(@Param("fromId") Long fromId, @Param("toId") Long toId);

    long countByAddressId(Long addressId);
}
