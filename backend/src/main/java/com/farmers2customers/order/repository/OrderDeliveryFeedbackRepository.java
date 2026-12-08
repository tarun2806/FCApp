package com.farmers2customers.order.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.order.entity.OrderDeliveryFeedback;

public interface OrderDeliveryFeedbackRepository extends JpaRepository<OrderDeliveryFeedback, Long> {

    Optional<OrderDeliveryFeedback> findByOrderId(Long orderId);

    Optional<OrderDeliveryFeedback> findByTokenHash(String tokenHash);

    boolean existsByOrderId(Long orderId);
}
