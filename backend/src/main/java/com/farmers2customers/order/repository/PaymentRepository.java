package com.farmers2customers.order.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.farmers2customers.order.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findFirstByOrderIdOrderByIdDesc(Long orderId);

    /** Pessimistic row lock — serializes refund initiation against a payment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);
    Optional<Payment> findByProviderOrderId(String providerOrderId);
    Optional<Payment> findByProviderAndProviderPaymentId(String provider, String providerPaymentId);
    List<Payment> findByOrderId(Long orderId);

    /** Latest-payment lookup for list pages — callers take max id per order. */
    List<Payment> findByOrderIdIn(java.util.Collection<Long> orderIds);
    List<Payment> findTop50ByStatusAndMethodAndProviderOrderIdIsNotNullAndCreatedAtBeforeOrderByCreatedAtAsc(
            String status, String method, java.time.Instant createdAt);
    List<Payment> findTop50ByStatusAndMethodAndProviderOrderIdIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
            String status, String method, java.time.Instant createdAt);

    @Query("select p from Payment p join Order o on o.id = p.orderId "
            + "where (:storeId is null or o.storeId = :storeId) "
            + "and (:status is null or p.status = :status) "
            + "and (:from is null or p.createdAt >= :from) "
            + "and (:to is null or p.createdAt <= :to) "
            + "order by p.id desc")
    Page<Payment> search(@Param("storeId") Long storeId, @Param("status") String status,
                         @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                         Pageable pageable);
}
