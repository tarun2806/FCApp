package com.farmers2customers.order.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.order.entity.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderId(Long orderId);

    /** ORD-09 duplicate-anomaly sweep: batch item fetch for candidate orders. */
    List<OrderItem> findByOrderIdIn(java.util.Collection<Long> orderIds);

    /** ORD-04 timeout sweep: exceptions awaiting a customer decision since before {@code before}. */
    List<OrderItem> findByCustomerDecisionAndExceptionAtBefore(String customerDecision,
                                                             java.time.Instant before);

    /** Batch item counts for order-list pages — avoids per-order N+1 (REL-05). */
    @org.springframework.data.jpa.repository.Query(
            "select i.orderId, count(i) from OrderItem i where i.orderId in :orderIds group by i.orderId")
    List<Object[]> countByOrderIds(@org.springframework.data.repository.query.Param("orderIds") List<Long> orderIds);
    Optional<OrderItem> findByIdAndOrderId(Long id, Long orderId);
}
