package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.cart.entity.StockReservation;

public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {
    List<StockReservation> findByStoreIdAndProductIdAndVariantIdAndStatus(
            Long storeId, Long productId, Long variantId, String status);
    List<StockReservation> findByStatusAndExpiresAtBefore(String status, Instant before);
    List<StockReservation> findByReferenceTypeAndReferenceIdAndStatus(String refType, Long refId, String status);

    /**
     * Expired ACTIVE reservations locked FOR UPDATE SKIP LOCKED, oldest first,
     * capped at {@code batchSize}. Rows already locked by a sibling
     * application instance are skipped, so concurrent reapers on multiple
     * ECS tasks never process (and double-decrement) the same reservation.
     */
    @org.springframework.data.jpa.repository.Query(
            value = "SELECT * FROM stock_reservations "
                    + "WHERE status = 'ACTIVE' AND expires_at < :now "
                    + "ORDER BY id LIMIT :batchSize FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<StockReservation> findExpiredActiveForUpdate(@Param("now") Instant now,
                                                      @Param("batchSize") int batchSize);
}
