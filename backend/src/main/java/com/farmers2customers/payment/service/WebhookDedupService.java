package com.farmers2customers.payment.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.payment.entity.WebhookEvent;
import com.farmers2customers.payment.repository.WebhookEventRepository;

/**
 * Insert-first webhook deduplication (ADR-029). Runs in its own transaction
 * so a duplicate-key rejection cannot poison the caller's transaction —
 * the unique (provider, provider_event_id) constraint is the arbiter.
 */
@Service
public class WebhookDedupService {

    private final WebhookEventRepository repository;

    public WebhookDedupService(WebhookEventRepository repository) {
        this.repository = repository;
    }

    /**
     * Records a received webhook. Returns the persisted event, or null when
     * this (provider, eventId) was already recorded — i.e. a duplicate.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public WebhookEvent record(String provider, String eventType, String eventId,
                               String signature, String payload) {
        if (repository.existsByProviderAndProviderEventId(provider, eventId)) {
            return null;
        }
        try {
            return repository.saveAndFlush(WebhookEvent.received(provider, eventType, eventId,
                    signature, payload));
        } catch (DataIntegrityViolationException e) {
            return null; // lost a concurrent insert race — treat as duplicate
        }
    }

    /**
     * REL-04: persists a processing failure in its own transaction. Called
     * before the webhook handler rethrows — without this the caller's TX
     * rollback would silently discard the FAILED status and the event would
     * never enter the retry sweep.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessingFailed(Long webhookEventId, String reason) {
        repository.findById(webhookEventId).ifPresent(we -> {
            we.markFailed(reason);
            repository.save(we);
        });
    }
}
