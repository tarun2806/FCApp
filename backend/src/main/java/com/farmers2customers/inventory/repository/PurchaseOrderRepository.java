package com.farmers2customers.inventory.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.inventory.entity.PurchaseOrder;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @EntityGraph(attributePaths = "items")
    @Override
    java.util.Optional<PurchaseOrder> findById(Long id);

    @EntityGraph(attributePaths = "items")
    List<PurchaseOrder> findByStoreIdOrderByCreatedAtDesc(Long storeId);

    @EntityGraph(attributePaths = "items")
    List<PurchaseOrder> findByStoreIdAndStatusOrderByCreatedAtDesc(Long storeId, String status);
}
