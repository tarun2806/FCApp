package com.farmers2customers.payment.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.payment.entity.SettlementLine;

public interface SettlementLineRepository extends JpaRepository<SettlementLine, Long> {
    List<SettlementLine> findByBatchIdOrderById(Long batchId);
}
