package com.farmers2customers.cart.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.cart.entity.StockReservation;

public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {
    List<StockReservation> findByStoreIdAndProductIdAndVariantIdAndStatus(
            Long storeId, Long productId, Long variantId, String status);
    List<StockReservation> findByStatusAndExpiresAtBefore(String status, Instant before);
    List<StockReservation> findByReferenceTypeAndReferenceIdAndStatus(String refType, Long refId, String status);
}
