package com.farmers2customers.delivery.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.delivery.entity.DeliveryEvent;

public interface DeliveryEventRepository extends JpaRepository<DeliveryEvent, Long> {
    List<DeliveryEvent> findByBookingIdOrderByOccurredAtAsc(Long bookingId);
}
