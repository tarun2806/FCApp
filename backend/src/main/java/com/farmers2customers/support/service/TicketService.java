package com.farmers2customers.support.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.entity.SupportTicketMessage;
import com.farmers2customers.support.repository.SupportTicketMessageRepository;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.user.repository.UserRepository;

/** Support tickets: customer-facing lifecycle plus staff queue/reply. */
@Service
@Transactional
public class TicketService {

    private static final Set<String> CATEGORIES =
            Set.of("ORDER", "PAYMENT", "DELIVERY", "REFUND", "ACCOUNT", "OTHER");
    private static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public TicketService(SupportTicketRepository ticketRepository,
                         SupportTicketMessageRepository messageRepository,
                         OrderRepository orderRepository,
                         UserRepository userRepository) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    // ---------- customer ----------

    @Transactional(readOnly = true)
    public Page<SupportTicket> myTickets(Long userId, Pageable pageable) {
        return ticketRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    public TicketView create(Long userId, String category, String subject,
                             String description, Long orderId) {
        String cat = category == null ? "" : category.toUpperCase();
        if (!CATEGORIES.contains(cat)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "category must be one of " + CATEGORIES);
        }
        if (subject == null || subject.isBlank() || subject.length() > 200) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "subject is required (max 200 chars)");
        }
        if (description == null || description.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "description is required");
        }
        if (orderId != null) {
            orderRepository.findByIdAndUserId(orderId, userId)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
        }
        SupportTicket t = SupportTicket.of(userId, orderId, subject.trim(), cat, "NORMAL");
        t.setTicketNumber("PENDING-" + java.util.UUID.randomUUID().toString().substring(0, 8));
        t = ticketRepository.save(t);
        t.setTicketNumber(ticketNumber(t.getId()));
        t = ticketRepository.save(t);
        SupportTicketMessage m = SupportTicketMessage.of(t.getId(), userId, false, description.trim());
        messageRepository.save(m);
        return view(t);
    }

    @Transactional(readOnly = true)
    public TicketView myTicket(Long userId, Long ticketId) {
        return view(ownedTicket(userId, ticketId));
    }

    public SupportTicketMessage reply(Long userId, Long ticketId, String body) {
        SupportTicket t = ownedTicket(userId, ticketId);
        if ("CLOSED".equals(t.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Ticket is closed");
        }
        if (body == null || body.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "body is required");
        }
        if ("RESOLVED".equals(t.getStatus())) {
            t.setStatus("OPEN");
            t.setResolvedAt(null);
        }
        ticketRepository.save(t);
        return messageRepository.save(SupportTicketMessage.of(t.getId(), userId, false, body.trim()));
    }

    private SupportTicket ownedTicket(Long userId, Long ticketId) {
        return ticketRepository.findByIdAndUserId(ticketId, userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
    }

    // ---------- staff ----------

    @Transactional(readOnly = true)
    public Page<SupportTicket> staffQueue(String status, Long assignedTo, Pageable pageable) {
        String st = status == null || status.isBlank() ? null : status.toUpperCase();
        if (st != null && !STATUSES.contains(st)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + status);
        }
        return ticketRepository.staffQueue(st, assignedTo, pageable);
    }

    @Transactional(readOnly = true)
    public TicketView staffDetail(Long ticketId) {
        SupportTicket t = ticketRepository.findById(ticketId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
        return view(t);
    }

    public SupportTicket staffUpdate(Long ticketId, String status, Long assignedTo) {
        SupportTicket t = ticketRepository.findById(ticketId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
        if (status != null) {
            String st = status.toUpperCase();
            if (!STATUSES.contains(st)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + status);
            }
            t.setStatus(st);
            if ("RESOLVED".equals(st) || "CLOSED".equals(st)) {
                t.setResolvedAt(Instant.now());
            } else {
                t.setResolvedAt(null);
            }
        }
        if (assignedTo != null) {
            userRepository.findById(assignedTo)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Assignee not found"));
            t.setAssignedTo(assignedTo);
        }
        return ticketRepository.save(t);
    }

    public SupportTicketMessage staffReply(Long staffUserId, Long ticketId, String body) {
        SupportTicket t = ticketRepository.findById(ticketId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Ticket not found"));
        if ("CLOSED".equals(t.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Ticket is closed");
        }
        if (body == null || body.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "body is required");
        }
        if ("OPEN".equals(t.getStatus())) t.setStatus("IN_PROGRESS");
        ticketRepository.save(t);
        return messageRepository.save(SupportTicketMessage.of(t.getId(), staffUserId, true, body.trim()));
    }

    // ---------- shared ----------

    private TicketView view(SupportTicket t) {
        return new TicketView(t, messageRepository.findByTicketIdOrderByCreatedAtAsc(t.getId()));
    }

    private String ticketNumber(Long id) {
        int year = java.time.Year.now().getValue();
        return String.format("TKT-%d-%06d", year, id);
    }

    public record TicketView(SupportTicket ticket, List<SupportTicketMessage> messages) {}
}
