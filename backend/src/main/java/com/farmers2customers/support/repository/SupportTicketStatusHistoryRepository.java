package com.farmers2customers.support.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.support.entity.SupportTicketStatusHistory;

public interface SupportTicketStatusHistoryRepository extends JpaRepository<SupportTicketStatusHistory, Long> {

    List<SupportTicketStatusHistory> findByTicketIdOrderByIdAsc(Long ticketId);
}
