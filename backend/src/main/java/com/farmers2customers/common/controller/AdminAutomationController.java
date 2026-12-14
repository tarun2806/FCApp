package com.farmers2customers.common.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.event.OutboxEvent;
import com.farmers2customers.common.event.OutboxEventRepository;

/**
 * Operations visibility + manual recovery for the transactional outbox.
 * Platform-level (not outlet-scoped): restricted to SUPER_ADMIN and
 * BUSINESS_OWNER. Payloads are never returned — they may contain customer
 * PII; operators inspect by eventId/type/aggregate only.
 */
@RestController
@RequestMapping("/api/v1/admin/automation/outbox")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER')")
public class AdminAutomationController {

    private final OutboxEventRepository repository;

    public AdminAutomationController(OutboxEventRepository repository) {
        this.repository = repository;
    }

    public record OutboxEventView(Long id, String eventId, String eventType,
                                  String aggregateType, String aggregateId,
                                  String status, int attempts,
                                  Instant occurredAt, Instant processedAt,
                                  Instant nextAttemptAt, String lastError) {
        static OutboxEventView of(OutboxEvent e) {
            return new OutboxEventView(e.getId(), e.getEventId(), e.getEventType(),
                    e.getAggregateType(), e.getAggregateId(), e.getStatus(),
                    e.getAttempts(), e.getOccurredAt(), e.getProcessedAt(),
                    e.getNextAttemptAt(), e.getLastError());
        }
    }

    @GetMapping
    public Page<OutboxEventView> list(@RequestParam(required = false) String status,
                                      @RequestParam(required = false) String eventType,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "50") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200));
        Page<OutboxEvent> result;
        if (eventType != null && !eventType.isBlank()) {
            result = repository.findByEventTypeOrderByIdDesc(eventType.trim(), pageable);
        } else if (status != null && !status.isBlank()) {
            result = repository.findByStatusOrderByIdDesc(status.trim().toUpperCase(), pageable);
        } else {
            result = repository.findAll(pageable);
        }
        return result.map(OutboxEventView::of);
    }

    /** Status counts for the ops dashboard — cheap aggregate, no payload. */
    @GetMapping("/summary")
    public java.util.Map<String, Long> summary() {
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (String s : List.of(OutboxEvent.PENDING, OutboxEvent.PROCESSING,
                OutboxEvent.FAILED, OutboxEvent.DEAD, OutboxEvent.PROCESSED)) {
            counts.put(s, repository.countByStatus(s));
        }
        return counts;
    }

    /**
     * Manual recovery: requeue a FAILED or DEAD event for redelivery.
     * Resets the attempt counter's effect by clearing nextAttemptAt to now;
     * attempts are preserved for audit (relay still enforces max-attempts on
     * subsequent failures — an operator can retry repeatedly if needed).
     */
    @PostMapping("/{id}/retry")
    @Transactional
    public ResponseEntity<OutboxEventView> retry(@PathVariable Long id) {
        OutboxEvent event = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Outbox event not found"));
        if (!OutboxEvent.FAILED.equals(event.getStatus()) && !OutboxEvent.DEAD.equals(event.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Only FAILED or DEAD events can be retried (current: " + event.getStatus() + ")");
        }
        event.requeue();
        return ResponseEntity.ok(OutboxEventView.of(repository.save(event)));
    }
}
