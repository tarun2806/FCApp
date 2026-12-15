package com.farmers2customers.cart.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.CartItem;
import jakarta.persistence.LockModeType;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    List<CartItem> findByCartId(Long cartId);

    boolean existsByCartId(Long cartId);

    Optional<CartItem> findByCartIdAndProductIdAndVariantId(Long cartId, Long productId, Long variantId);

    Optional<CartItem> findByCartIdAndProductIdAndVariantIdIsNull(Long cartId, Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CartItem i where i.cartId = :cartId and i.productId = :productId and i.variantId = :variantId")
    Optional<CartItem> findForUpdateByCartIdAndProductIdAndVariantId(@Param("cartId") Long cartId,
            @Param("productId") Long productId, @Param("variantId") Long variantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CartItem i where i.cartId = :cartId and i.productId = :productId and i.variantId is null")
    Optional<CartItem> findForUpdateByCartIdAndProductIdAndVariantIdIsNull(@Param("cartId") Long cartId,
            @Param("productId") Long productId);

    /**
     * Atomic insert-or-update on uk_cart_items (cart_id, product_id,
     * item_scope). Concurrent adds of the same line can no longer fail with a
     * duplicate-key error; the locking re-read then returns the managed row.
     */
    @Modifying
    @Query(value = "INSERT INTO cart_items (cart_id, product_id, variant_id, quantity, created_at, updated_at) "
            + "VALUES (:cartId, :productId, :variantId, :quantity, :now, :now) "
            + "ON DUPLICATE KEY UPDATE quantity = VALUES(quantity), updated_at = VALUES(updated_at)",
            nativeQuery = true)
    int insertOrUpdateQuantity(@Param("cartId") Long cartId, @Param("productId") Long productId,
                               @Param("variantId") Long variantId, @Param("quantity") BigDecimal quantity,
                               @Param("now") Instant now);

    void deleteByCartId(Long cartId);
}
