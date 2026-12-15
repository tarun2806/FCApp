package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.StockMovement;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    Page<StockMovement> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    @Query("select m from StockMovement m where m.storeId = :storeId "
            + "and (:from is null or m.createdAt >= :from) and (:to is null or m.createdAt <= :to) "
            + "and (:type is null or m.movementType = :type) order by m.createdAt desc")
    Page<StockMovement> search(@Param("storeId") Long storeId, @Param("from") Instant from,
                               @Param("to") Instant to, @Param("type") String type, Pageable pageable);

    /** Negative-quantity outflow per item in [from,to): {storeId, productId, variantId, sum(quantity)}. */
    @Query("select m.storeId, m.productId, m.variantId, coalesce(sum(m.quantity),0) "
            + "from StockMovement m where m.storeId = :storeId and m.quantity < 0 "
            + "and m.createdAt >= :from and m.createdAt < :to "
            + "group by m.storeId, m.productId, m.variantId")
    List<Object[]> outflowByItem(@Param("storeId") Long storeId,
                                 @Param("from") Instant from, @Param("to") Instant to);

    /** SALE outflow per item since {@code since}: {productId, variantId, sum(quantity)}. */
    @Query("select m.productId, m.variantId, coalesce(sum(m.quantity),0) "
            + "from StockMovement m where m.storeId = :storeId and m.movementType = 'SALE' "
            + "and m.quantity < 0 and m.createdAt >= :since "
            + "group by m.productId, m.variantId")
    List<Object[]> salesByItem(@Param("storeId") Long storeId, @Param("since") Instant since);
}
