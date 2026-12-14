package com.farmers2customers.inventory.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.inventory.entity.StockSubscription;

public interface StockSubscriptionRepository extends JpaRepository<StockSubscription, Long> {

    /** Null-safe variant match (variantId NULL is a real pool value, not "any"). */
    @Query("select s from StockSubscription s where s.userId = :userId and s.storeId = :storeId "
            + "and s.productId = :productId "
            + "and ((:variantId is null and s.variantId is null) or s.variantId = :variantId)")
    Optional<StockSubscription> findFor(
            @Param("userId") Long userId, @Param("storeId") Long storeId,
            @Param("productId") Long productId, @Param("variantId") Long variantId);

    /** Active subscribers eligible for a restock notification. */
    @Query("select s from StockSubscription s where s.storeId = :storeId and s.productId = :productId "
            + "and ((:variantId is null and s.variantId is null) or s.variantId = :variantId) "
            + "and s.unsubscribedAt is null")
    List<StockSubscription> findActiveForItem(
            @Param("storeId") Long storeId, @Param("productId") Long productId,
            @Param("variantId") Long variantId);

    List<StockSubscription> findByUserId(Long userId);
}
