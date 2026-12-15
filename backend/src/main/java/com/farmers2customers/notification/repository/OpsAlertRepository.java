package com.farmers2customers.notification.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.OpsAlert;

public interface OpsAlertRepository extends JpaRepository<OpsAlert, Long> {
    Optional<OpsAlert> findByDedupeKey(String dedupeKey);
    java.util.List<OpsAlert> findByDedupeKeyContaining(String dedupeKey);
    Page<OpsAlert> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<OpsAlert> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
