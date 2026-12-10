package com.farmers2customers.catalog.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.catalog.entity.StoreInventory;

public interface StoreInventoryRepository extends JpaRepository<StoreInventory, Long> {
    List<StoreInventory> findByStoreId(Long storeId);
    List<StoreInventory> findByStoreIdAndProductId(Long storeId, Long productId);

    @Query("select i from StoreInventory i where i.storeId = :storeId "
            + "and (i.quantityOnHand - i.quantityReserved) <= i.lowStockThreshold")
    Page<StoreInventory> findLowStock(@Param("storeId") Long storeId, Pageable pageable);

    @Query("select i from StoreInventory i where i.storeId = :storeId")
    Page<StoreInventory> findByStore(@Param("storeId") Long storeId, Pageable pageable);

    Optional<StoreInventory> findByStoreIdAndProductIdAndVariantId(Long storeId, Long productId, Long variantId);

    /**
     * Single-statement SELECT ... FOR UPDATE on the natural key. Must be the
     * FIRST read in the transaction: an earlier non-locking read would fix the
     * REPEATABLE READ snapshot and hide concurrent commits from the check.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<StoreInventory> findWithLockByStoreIdAndProductIdAndVariantId(Long storeId, Long productId, Long variantId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select i from StoreInventory i where i.id = :id")
    Optional<StoreInventory> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    /**
     * Atomic reservation increment — single-statement conditional UPDATE:
     * {@code UPDATE store_inventory SET quantity_reserved = quantity_reserved + :qty
     *  WHERE id = :id AND (quantity_on_hand - quantity_reserved) >= :qty}.
     * The availability predicate is evaluated by InnoDB under the row's
     * exclusive lock, so concurrent checkouts on horizontally scaled
     * instances cannot both pass the check. Returns 1 when the reservation
     * was applied, 0 when available stock is insufficient.
     */
    @Modifying
    @Query(value = "UPDATE store_inventory "
            + "SET quantity_reserved = quantity_reserved + :qty, updated_at = CURRENT_TIMESTAMP(6) "
            + "WHERE id = :id AND (quantity_on_hand - quantity_reserved) >= :qty",
            nativeQuery = true)
    int incrementReservedIfAvailable(@Param("id") Long id, @Param("qty") BigDecimal qty);

    /** Per-outlet stock aggregates: sku rows, units, out-of-stock and low-stock counts. */
    @Query("select i.storeId, count(i), coalesce(sum(i.quantityOnHand),0), "
            + "coalesce(sum(i.quantityReserved),0), "
            + "sum(case when (i.quantityOnHand - i.quantityReserved) <= 0 then 1 else 0 end), "
            + "sum(case when (i.quantityOnHand - i.quantityReserved) > 0 "
            + "and (i.quantityOnHand - i.quantityReserved) <= i.lowStockThreshold then 1 else 0 end) "
            + "from StoreInventory i where (:storeIds is null or i.storeId in :storeIds) group by i.storeId")
    List<Object[]> stockAggregate(@Param("storeIds") java.util.Collection<Long> storeIds);
}
