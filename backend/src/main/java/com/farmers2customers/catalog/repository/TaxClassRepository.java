package com.farmers2customers.catalog.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.catalog.entity.TaxClass;

public interface TaxClassRepository extends JpaRepository<TaxClass, Long> {

    List<TaxClass> findByActiveTrueOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
}
