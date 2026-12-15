package com.farmers2customers.delivery.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.delivery.entity.DeliveryBooking;

public interface DeliveryBookingRepository extends JpaRepository<DeliveryBooking, Long> {
    List<DeliveryBooking> findByOrderIdOrderByIdDesc(Long orderId);

    /** Batch fetch for list pages — newest booking per order wins in the service. */
    List<DeliveryBooking> findByOrderIdInOrderByIdDesc(Collection<Long> orderIds);
    Optional<DeliveryBooking> findByProviderIdAndProviderBookingId(Long providerId,
                                                                  String providerBookingId);

    /** Bookings in any of the given statuses created before the cutoff — SLA reaper scan. */
    List<DeliveryBooking> findByStatusInAndCreatedAtBefore(Collection<String> statuses, Instant before);

    /** Latest booking for an order (proof-of-delivery / failure resolution target). */
    Optional<DeliveryBooking> findFirstByOrderIdOrderByIdDesc(Long orderId);

    /** Bookings still consuming capacity for a pickup outlet. */
    long countByPickupStoreIdAndStatusIn(Long pickupStoreId, Collection<String> statuses);

    /** Bookings still consuming capacity for a provider. */
    long countByProviderIdAndStatusIn(Long providerId, Collection<String> statuses);

    /** ETA-tracked bookings whose promised ETA is older than the cutoff — delay sweep. */
    List<DeliveryBooking> findByStatusInAndEtaAtBefore(Collection<String> statuses, Instant before);
}
