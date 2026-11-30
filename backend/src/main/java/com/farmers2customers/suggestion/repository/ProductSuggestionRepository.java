package com.farmers2customers.suggestion.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.suggestion.entity.ProductSuggestion;

public interface ProductSuggestionRepository extends JpaRepository<ProductSuggestion, Long> {
    Page<ProductSuggestion> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    Page<ProductSuggestion> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<ProductSuggestion> findByStatusOrderByCreatedAtAsc(String status);
}
