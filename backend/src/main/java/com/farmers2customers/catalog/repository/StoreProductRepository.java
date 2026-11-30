package com.farmers2customers.catalog.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.catalog.entity.StoreProduct;

public interface StoreProductRepository extends JpaRepository<StoreProduct, Long> {
    List<StoreProduct> findByStoreId(Long storeId);
    List<StoreProduct> findByStoreIdAndProductId(Long storeId, Long productId);
    Optional<StoreProduct> findByStoreIdAndProductIdAndVariantId(Long storeId, Long productId, Long variantId);
    List<StoreProduct> findByProductId(Long productId);

    @Query("select sp from StoreProduct sp where sp.storeId = :storeId "
            + "and (:productIds is null or sp.productId in :productIds)")
    Page<StoreProduct> findByStore(@Param("storeId") Long storeId,
                                   @Param("productIds") List<Long> productIds, Pageable pageable);

    /** Offered-SKU counts per outlet for the inventory report. */
    @Query("select sp.storeId, count(sp) from StoreProduct sp "
            + "where sp.offered = true and (:storeIds is null or sp.storeId in :storeIds) "
            + "group by sp.storeId")
    List<Object[]> offeredCounts(@Param("storeIds") java.util.Collection<Long> storeIds);
}
