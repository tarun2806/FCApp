package com.farmers2customers.user.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.user.entity.ConsentRecord;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, Long> {

    List<ConsentRecord> findByUserIdOrderByCreatedAtDesc(Long userId);
}
