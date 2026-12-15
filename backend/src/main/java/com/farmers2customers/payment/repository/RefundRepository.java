package com.farmers2customers.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.payment.entity.Refund;

public interface RefundRepository extends JpaRepository<Refund, Long> {
    Optional<Refund> findByIdempotencyKey(String idempotencyKey);
    Page<Refund> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<Refund> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<Refund> findByOrderId(Long orderId);
    List<Refund> findByPaymentId(Long paymentId);
    List<Refund> findByPaymentIdIn(java.util.Collection<Long> paymentIds);
    List<Refund> findByStatusAndProcessedAtAfter(String status, java.time.Instant processedAt);
    List<Refund> findByStatusAndCreatedAtAfter(String status, java.time.Instant createdAt);

    /** PAY-38: PROCESSED refund count + amount per store inside a window. */
    @org.springframework.data.jpa.repository.Query(
            "select o.storeId, count(r), coalesce(sum(r.amount), 0) from Refund r "
            + "join Payment p on p.id = r.paymentId join Order o on o.id = p.orderId "
            + "where r.status = 'PROCESSED' and r.processedAt >= :from and r.processedAt < :to "
            + "group by o.storeId")
    List<Object[]> processedRefundsByStore(@Param("from") java.time.Instant from,
                                           @Param("to") java.time.Instant to);

    List<Refund> findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(String status, java.time.Instant createdAt);
}
