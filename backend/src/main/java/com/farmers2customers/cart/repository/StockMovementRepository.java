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
}
