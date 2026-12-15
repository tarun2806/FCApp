package com.farmers2customers.notification.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.CrmTouch;

public interface CrmTouchRepository extends JpaRepository<CrmTouch, Long> {
    Optional<CrmTouch> findByDedupeKey(String dedupeKey);
    Page<CrmTouch> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
