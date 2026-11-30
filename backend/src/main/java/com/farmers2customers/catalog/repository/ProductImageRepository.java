package com.farmers2customers.catalog.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.catalog.entity.ProductImage;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(Long productId);

    List<ProductImage> findByProductIdIn(java.util.Collection<Long> productIds);

    List<ProductImage> findByVariantId(Long variantId);
}
