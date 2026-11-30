package com.farmers2customers.store.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.StoreOperatingHour;

public interface StoreOperatingHoursRepository extends JpaRepository<StoreOperatingHour, Long> {

    List<StoreOperatingHour> findByStoreId(Long storeId);

    void deleteByStoreId(Long storeId);
}
