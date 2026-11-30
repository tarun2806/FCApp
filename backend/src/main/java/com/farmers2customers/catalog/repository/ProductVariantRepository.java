package com.farmers2customers.catalog.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.catalog.entity.ProductVariant;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    List<ProductVariant> findByProductIdOrderBySortOrderAscIdAsc(Long productId);

    List<ProductVariant> findByProductIdIn(java.util.Collection<Long> productIds);

    List<ProductVariant> findByProductIdAndActiveTrueOrderBySortOrderAscIdAsc(Long productId);

    boolean existsBySku(String sku);
}
