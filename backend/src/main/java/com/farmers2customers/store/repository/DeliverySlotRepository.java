package com.farmers2customers.store.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.DeliverySlot;

public interface DeliverySlotRepository extends JpaRepository<DeliverySlot, Long> {

    List<DeliverySlot> findByStoreId(Long storeId);
}
