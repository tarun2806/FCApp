package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.Wishlist;
import jakarta.persistence.LockModeType;

public interface WishlistRepository extends JpaRepository<Wishlist, Long> {
    Optional<Wishlist> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wishlist w where w.userId = :userId")
    Optional<Wishlist> findByUserIdForUpdate(@Param("userId") Long userId);

    /**
     * Atomic get-or-create on uk_wishlists_user — same rationale as
     * CartRepository.insertIfAbsent. Defaults match Wishlist.forUser.
     */
    @Modifying
    @Query(value = "INSERT INTO wishlists (user_id, name, is_default, created_at, updated_at) "
            + "VALUES (:userId, 'My Wishlist', TRUE, :now, :now) "
            + "ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)", nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("now") Instant now);
}
