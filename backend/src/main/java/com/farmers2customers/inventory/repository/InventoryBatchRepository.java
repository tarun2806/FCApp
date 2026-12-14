package com.farmers2customers.inventory.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.inventory.entity.InventoryBatch;

public interface InventoryBatchRepository extends JpaRepository<InventoryBatch, Long> {

    List<InventoryBatch> findByStoreIdAndProductIdAndVariantIdOrderByExpiryDateAsc(
            Long storeId, Long productId, Long variantId);

    /** Batches expiring within the warning window or already past expiry. */
    List<InventoryBatch> findByStoreIdAndStatusAndExpiryDateLessThanEqual(
            Long storeId, String status, LocalDate cutoff);

    /** All non-depleted batches for an item — expiry enforcement input. */
    List<InventoryBatch> findByStoreIdAndProductIdAndVariantIdAndStatusNot(
            Long storeId, Long productId, Long variantId, String status);
}
