package com.farmers2customers.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.DeliveryZone;

public interface DeliveryZoneRepository extends JpaRepository<DeliveryZone, Long> {

    List<DeliveryZone> findByStoreIdOrderByPriorityDescNameAsc(Long storeId);

    List<DeliveryZone> findByStoreIdAndActiveTrue(Long storeId);

    Optional<DeliveryZone> findByIdAndStoreId(Long id, Long storeId);
}
