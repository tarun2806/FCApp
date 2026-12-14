package com.farmers2customers.inventory.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.inventory.entity.InventoryCountLine;

public interface InventoryCountLineRepository extends JpaRepository<InventoryCountLine, Long> {

    List<InventoryCountLine> findByCountId(Long countId);

    List<InventoryCountLine> findByCountIdAndAppliedFalse(Long countId);
}
