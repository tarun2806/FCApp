package com.farmers2customers.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.StoreServiceArea;

public interface StoreServiceAreaRepository extends JpaRepository<StoreServiceArea, Long> {
    List<StoreServiceArea> findByStoreIdAndActiveTrue(Long storeId);
    List<StoreServiceArea> findByStoreId(Long storeId);
    List<StoreServiceArea> findByStoreIdAndPincode(Long storeId, String pincode);
    Optional<StoreServiceArea> findByIdAndStoreId(Long id, Long storeId);
}
