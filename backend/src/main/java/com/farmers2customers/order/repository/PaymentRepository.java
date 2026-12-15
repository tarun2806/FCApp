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

    /** COD payments captured for one store inside a window (settlement drafts). */
    @Query("select p from Payment p join Order o on o.id = p.orderId "
            + "where o.storeId = :storeId and p.method = 'COD' "
            + "and p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') "
            + "and p.paidAt >= :from and p.paidAt < :to")
    List<Payment> findCodCapturedForStore(@Param("storeId") Long storeId,
                                          @Param("from") java.time.Instant from,
                                          @Param("to") java.time.Instant to);

    /**
     * ORD-06: ONLINE payments still unpaid (INITIATED/FAILED) past the cutoff
     * whose order is still PLACED — candidates for payment-timeout expiry.
     */
    @Query("select p from Payment p join Order o on o.id = p.orderId "
            + "where o.status = 'PLACED' and p.method = 'ONLINE' "
            + "and p.status in ('INITIATED','FAILED') and p.createdAt < :cutoff "
            + "order by p.createdAt asc")
    List<Payment> findStaleUnpaidOnline(@Param("cutoff") java.time.Instant cutoff, Pageable pageable);

    /** PAY-38: failed ONLINE charges per store inside a window. */
    @Query("select o.storeId, count(p) from Payment p join Order o on o.id = p.orderId "
            + "where p.status = 'FAILED' and p.createdAt >= :from and p.createdAt < :to "
            + "group by o.storeId")
    List<Object[]> failedPaymentsByStore(@Param("from") java.time.Instant from,
                                         @Param("to") java.time.Instant to);

    /** PAY-38: captured ONLINE payment count + amount per store per day window. */
    @Query("select o.storeId, count(p), coalesce(sum(p.amount), 0) from Payment p "
            + "join Order o on o.id = p.orderId "
            + "where p.method = 'ONLINE' and p.status in ('CAPTURED','PARTIALLY_REFUNDED','REFUNDED') "
            + "and p.paidAt >= :from and p.paidAt < :to group by o.storeId")
    List<Object[]> capturedOnlineByStore(@Param("from") java.time.Instant from,
                                         @Param("to") java.time.Instant to);

    /** CRM-42: delivered-order id/user/store + captured-payment timestamp, per user. */
    @Query("select o.id, o.userId, o.storeId, p.paidAt from Payment p join Order o on o.id = p.orderId "
            + "where o.status = 'DELIVERED' and p.status = 'CAPTURED' and p.paidAt is not null "
            + "order by o.userId, p.paidAt")
    List<Object[]> deliveredCaptureTimes();

    /** PAY-38: provider_payment_id captured by more than one payment. */
    @Query("select p.provider, p.providerPaymentId, count(p) from Payment p "
            + "where p.providerPaymentId is not null and p.status = 'CAPTURED' "
            + "group by p.provider, p.providerPaymentId having count(p) > 1")
    List<Object[]> duplicateCaptures();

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
