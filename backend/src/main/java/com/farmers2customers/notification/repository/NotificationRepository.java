package com.farmers2customers.notification.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.notification.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<Notification> findByUserIdAndStatusNotOrderByCreatedAtDesc(Long userId, String status,
                                                                   Pageable pageable);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    List<Notification> findByStatusAndScheduledAtBefore(String status, Instant before);

    /** CRM-44: delivery health counts inside a trailing window. */
    @org.springframework.data.jpa.repository.Query(
            "select n.status, count(n) from Notification n where n.createdAt >= :from group by n.status")
    List<Object[]> statusCountsSince(@org.springframework.data.repository.query.Param("from") Instant from);
}
