package com.farmers2customers.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.payment.entity.FinanceAlert;

public interface FinanceAlertRepository extends JpaRepository<FinanceAlert, Long> {
    Optional<FinanceAlert> findByDedupeKey(String dedupeKey);
    Page<FinanceAlert> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<FinanceAlert> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<FinanceAlert> findByStatus(String status);
}
