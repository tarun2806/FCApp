package com.farmers2customers.inventory.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.inventory.entity.InventoryCount;

public interface InventoryCountRepository extends JpaRepository<InventoryCount, Long> {

    List<InventoryCount> findByStoreIdOrderByCreatedAtDesc(Long storeId);

    Optional<InventoryCount> findByIdAndStoreId(Long id, Long storeId);
}
