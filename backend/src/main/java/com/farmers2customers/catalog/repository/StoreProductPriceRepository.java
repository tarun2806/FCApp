package com.farmers2customers.catalog.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.catalog.entity.StoreProductPrice;

public interface StoreProductPriceRepository extends JpaRepository<StoreProductPrice, Long> {

    @Query("select p from StoreProductPrice p where p.storeId = :storeId and p.productId = :productId "
            + "and ((p.variantId = :variantId) or (p.variantId is null and :variantId is null)) "
            + "and p.effectiveFrom <= :today and (p.effectiveTo is null or p.effectiveTo >= :today) "
            + "order by p.effectiveFrom desc")
    List<StoreProductPrice> findEffective(@Param("storeId") Long storeId, @Param("productId") Long productId,
                                          @Param("variantId") Long variantId, @Param("today") LocalDate today);

    List<StoreProductPrice> findByStoreIdAndProductId(Long storeId, Long productId);

    List<StoreProductPrice> findByProductId(Long productId);

    /** All currently-effective price rows for an outlet, newest effective_from first. */
    @Query("select p from StoreProductPrice p where p.storeId = :storeId "
            + "and p.effectiveFrom <= :today and (p.effectiveTo is null or p.effectiveTo >= :today) "
            + "order by p.effectiveFrom desc")
    List<StoreProductPrice> findAllEffectiveForStore(@Param("storeId") Long storeId, @Param("today") LocalDate today);
}
