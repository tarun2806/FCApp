package com.farmers2customers.cart.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.cart.entity.CartMigration;

public interface CartMigrationRepository extends JpaRepository<CartMigration, Long> {

    Optional<CartMigration> findByCartId(Long cartId);

    Optional<CartMigration> findByPreviewToken(String previewToken);
}
