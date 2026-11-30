package com.farmers2customers.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.payment.entity.Refund;

public interface RefundRepository extends JpaRepository<Refund, Long> {
    Optional<Refund> findByIdempotencyKey(String idempotencyKey);
    Page<Refund> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<Refund> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<Refund> findByOrderId(Long orderId);
    List<Refund> findByPaymentId(Long paymentId);
    List<Refund> findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(String status, java.time.Instant createdAt);
}
