package com.farmers2customers.catalog.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.catalog.entity.ProductImport;

public interface ProductImportRepository extends JpaRepository<ProductImport, Long> {

    Page<ProductImport> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
