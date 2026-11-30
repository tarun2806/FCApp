package com.farmers2customers.delivery.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.delivery.entity.DeliveryBooking;

public interface DeliveryBookingRepository extends JpaRepository<DeliveryBooking, Long> {
    List<DeliveryBooking> findByOrderIdOrderByIdDesc(Long orderId);
    Optional<DeliveryBooking> findByProviderIdAndProviderBookingId(Long providerId,
                                                                  String providerBookingId);
}
