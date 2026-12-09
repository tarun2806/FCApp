package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.WishlistItem;
import jakarta.persistence.LockModeType;

public interface WishlistItemRepository extends JpaRepository<WishlistItem, Long> {

    List<WishlistItem> findByWishlistId(Long wishlistId);

    Optional<WishlistItem> findByWishlistIdAndProductIdAndVariantId(Long wishlistId, Long productId, Long variantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from WishlistItem i where i.wishlistId = :wishlistId and i.productId = :productId and i.variantId = :variantId")
    Optional<WishlistItem> findForUpdateByWishlistIdAndProductIdAndVariantId(@Param("wishlistId") Long wishlistId,
            @Param("productId") Long productId, @Param("variantId") Long variantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from WishlistItem i where i.wishlistId = :wishlistId and i.productId = :productId and i.variantId is null")
    Optional<WishlistItem> findForUpdateByWishlistIdAndProductIdAndVariantIdIsNull(@Param("wishlistId") Long wishlistId,
            @Param("productId") Long productId);

    /** Atomic insert-if-absent on uk_wishlist_items; duplicate is a no-op. */
    @Modifying
    @Query(value = "INSERT INTO wishlist_items (wishlist_id, product_id, variant_id, created_at) "
            + "VALUES (:wishlistId, :productId, :variantId, :now) "
            + "ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)", nativeQuery = true)
    int insertIfAbsent(@Param("wishlistId") Long wishlistId, @Param("productId") Long productId,
                       @Param("variantId") Long variantId, @Param("now") Instant now);
}
