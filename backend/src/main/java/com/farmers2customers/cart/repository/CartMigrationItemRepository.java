package com.farmers2customers.cart.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.cart.entity.CartMigrationItem;

public interface CartMigrationItemRepository extends JpaRepository<CartMigrationItem, Long> {

    List<CartMigrationItem> findByMigrationId(Long migrationId);

    void deleteByMigrationId(Long migrationId);
}
