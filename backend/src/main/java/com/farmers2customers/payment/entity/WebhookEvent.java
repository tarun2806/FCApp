package com.farmers2customers.payment.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Insert-first webhook dedup ledger (ADR-029). Unique (provider, provider_event_id). */
@Entity
@Table(name = "webhook_events")
public class WebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "provider_event_id", nullable = false, length = 150)
    private String providerEventId;

    @Column(length = 500)
    private String signature;

    @Column(nullable = false, columnDefinition = "JSON")
    private String payload;

    @Column(nullable = false, length = 20)
    private String status = "RECEIVED";

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(length = 500)
    private String error;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    protected WebhookEvent() {}

    public static WebhookEvent received(String provider, String eventType, String eventId,
                                        String signature, String payload) {
        WebhookEvent e = new WebhookEvent();
        e.provider = provider;
        e.eventType = eventType;
        e.providerEventId = eventId;
        e.signature = signature;
        e.payload = payload;
        return e;
    }

    public void markProcessed() {
        status = "PROCESSED";
        processedAt = Instant.now();
    }

    public void markIgnored(String reason) {
        status = "IGNORED";
        error = reason;
        processedAt = Instant.now();
    }

    /**
     * REL-04: records a failed processing attempt. After {@code maxAttempts}
     * the event moves to the terminal DEAD state; otherwise it is retried at
     * {@code now + baseDelay * 2^(attempts-1) + jitter}. Jitter is supplied by
     * the caller so tests stay deterministic.
     */
    public void markFailed(String reason) {
        markFailed(reason, 0);
    }

    public void markFailed(String reason, long jitterMillis) {
        attempts++;
        error = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        processedAt = Instant.now();
        if (attempts >= MAX_ATTEMPTS) {
            status = "DEAD";
            nextRetryAt = null;
        } else {
            status = "FAILED";
            long backoff = BASE_RETRY_DELAY.toMillis() * (1L << Math.min(attempts - 1, 6));
            nextRetryAt = Instant.now().plusMillis(backoff + Math.max(0, jitterMillis));
        }
    }

    private static final int MAX_ATTEMPTS = 8;
    private static final java.time.Duration BASE_RETRY_DELAY = java.time.Duration.ofMinutes(1);

    public Long getId() { return id; }
    public String getProvider() { return provider; }
    public String getProviderEventId() { return providerEventId; }
    public String getPayload() { return payload; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getProcessedAt() { return processedAt; }
}
