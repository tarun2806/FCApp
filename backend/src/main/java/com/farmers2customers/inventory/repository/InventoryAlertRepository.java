package com.farmers2customers.inventory.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.inventory.entity.InventoryAlert;

public interface InventoryAlertRepository extends JpaRepository<InventoryAlert, Long> {

    Optional<InventoryAlert> findByDedupeKey(String dedupeKey);

    List<InventoryAlert> findByStoreIdAndStatusOrderByCreatedAtDesc(Long storeId, String status);

    /** OPEN alerts for a store — used by the admin ops view. */
    List<InventoryAlert> findByStoreIdAndStatusInOrderByCreatedAtDesc(Long storeId, List<String> statuses);
}
