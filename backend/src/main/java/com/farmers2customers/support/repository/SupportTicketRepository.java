package com.farmers2customers.support.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.support.entity.SupportTicket;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    Page<SupportTicket> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<SupportTicket> findByIdAndUserId(Long id, Long userId);

    /** Staff queue: optional status and assignee filters (null = unfiltered). */
    @Query("select t from SupportTicket t where (:status is null or t.status = :status) "
            + "and (:assignedTo is null or t.assignedTo = :assignedTo) "
            + "order by t.createdAt desc")
    Page<SupportTicket> staffQueue(@Param("status") String status,
                                   @Param("assignedTo") Long assignedTo,
                                   Pageable pageable);
}
