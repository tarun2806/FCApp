package com.farmers2customers.common.event;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Transactional-outbox row (V0038). Written in the same DB transaction as the
 * business change that produced the event; the relay claims PENDING rows with
 * {@code SELECT ... FOR UPDATE SKIP LOCKED} and delivers them at-least-once.
 */
@Entity
@Table(name = "event_outbox")
public class OutboxEvent {

    public static final String PENDING = "PENDING";
    public static final String PROCESSING = "PROCESSING";
    public static final String PROCESSED = "PROCESSED";
    public static final String FAILED = "FAILED";
    public static final String DEAD = "DEAD";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stable event identity — consumers may dedupe on it. */
    @Column(name = "event_id", nullable = false, length = 36, unique = true)
    private String eventId;

    /** Simple class name of the domain event record, e.g. OrderPlacedEvent. */
    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 64)
    private String aggregateId;

    /** Serialized domain event record (JSON). */
    @Column(nullable = false, columnDefinition = "JSON")
    private String payload;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(nullable = false, length = 20)
    private String status = PENDING;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "processing_started_at")
    private Instant processingStartedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OutboxEvent() {}

    public static OutboxEvent pending(String eventId, String eventType, String aggregateType,
                                      String aggregateId, String payload, Instant nextAttemptAt) {
        OutboxEvent e = new OutboxEvent();
        e.eventId = eventId;
        e.eventType = eventType;
        e.aggregateType = aggregateType;
        e.aggregateId = aggregateId;
        e.payload = payload;
        e.occurredAt = Instant.now();
        e.nextAttemptAt = nextAttemptAt;
        return e;
    }

    /** Claim for processing; attempts is incremented per delivery try. */
    public void markProcessing() {
        this.status = PROCESSING;
        this.processingStartedAt = Instant.now();
        this.attempts++;
        this.lastError = null;
    }

    public void markProcessed() {
        this.status = PROCESSED;
        this.processedAt = Instant.now();
        this.processingStartedAt = null;
        this.lastError = null;
    }

    /** Retryable failure — reschedule with the supplied backoff instant. */
    public void markFailed(String error, Instant nextAttemptAt) {
        this.status = FAILED;
        this.processingStartedAt = null;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = truncate(error);
    }

    public void markDead(String error) {
        this.status = DEAD;
        this.processingStartedAt = null;
        this.lastError = truncate(error);
    }

    /** Crash recovery: a stale PROCESSING row goes back to PENDING. */
    public void requeue() {
        this.status = PENDING;
        this.processingStartedAt = null;
        this.nextAttemptAt = Instant.now();
    }

    private static String truncate(String s) {
        if (s == null) return null;
        String clean = s.replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("(?i)Bearer\\s+[A-Za-z0-9._-]+", "Bearer [REDACTED]")
                .replaceAll("(?i)(authorization|api[_-]?key|token|secret|password)\\s*[:=]\\s*\\S+", "$1=[REDACTED]")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[REDACTED_EMAIL]")
                .replaceAll("\\+?\\d[\\d\\s-]{8,}\\d", "[REDACTED_PHONE]")
                .trim();
        return clean.length() <= 500 ? clean : clean.substring(0, 500);
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getAggregateType() { return aggregateType; }
    public String getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getProcessingStartedAt() { return processingStartedAt; }
    public Instant getProcessedAt() { return processedAt; }
    public String getLastError() { return lastError; }
}
