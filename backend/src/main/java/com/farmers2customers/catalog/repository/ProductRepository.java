package com.farmers2customers.catalog.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.catalog.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySlug(String slug);

    Optional<Product> findBySku(String sku);

    boolean existsBySku(String sku);

    boolean existsBySlug(String slug);

    List<Product> findByCategoryId(Long categoryId);

    List<Product> findByCategoryIdAndActiveTrue(Long categoryId);

    List<Product> findByActiveTrue();

    /** Admin product search: optional category filter, name/sku substring match. */
    @Query("select p from Product p where (:categoryId is null or p.categoryId = :categoryId) "
            + "and (:q is null or lower(p.name) like lower(concat('%', :q, '%')) "
            + "or (p.nameKn is not null and lower(p.nameKn) like lower(concat('%', :q, '%'))) "
            + "or lower(p.sku) like lower(concat('%', :q, '%'))) "
            + "order by p.name asc")
    Page<Product> search(@Param("categoryId") Long categoryId, @Param("q") String q, Pageable pageable);
}
