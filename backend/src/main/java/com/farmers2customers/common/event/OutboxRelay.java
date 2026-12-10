package com.farmers2customers.common.event;

import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Transactional-outbox relay. Claims due PENDING rows with
 * {@code SELECT ... FOR UPDATE SKIP LOCKED} inside a short transaction,
 * commits the claim, then invokes the registered {@link OutboxConsumer}
 * synchronously OUTSIDE any DB transaction (external calls never hold locks),
 * and finalizes each row in its own transaction.
 *
 * <p>Multi-instance safe: the scheduled entry point holds a MySQL
 * {@code GET_LOCK} named lock (same convention as {@code SchedulerJobs}) and
 * the claim query itself skips rows locked by siblings. Rows left in
 * PROCESSING by a crashed worker are requeued once they exceed
 * {@code stale-processing-minutes}.</p>
 *
 * <p>Delivery is at-least-once: a crash between consumer success and the
 * PROCESSED commit re-delivers the event — consumers must be idempotent.</p>
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final Map<String, OutboxConsumer> consumers;
    private final TransactionTemplate txTemplate;
    private final int batchSize;
    private final int maxAttempts;
    private final int staleProcessingMinutes;
    private final int purgeRetentionDays;
    private final boolean enabled;

    @PersistenceContext
    private EntityManager entityManager;

    public OutboxRelay(OutboxEventRepository repository,
                       List<OutboxConsumer> consumerList,
                       PlatformTransactionManager transactionManager,
                       @Value("${f2c.events.outbox.enabled:true}") boolean enabled,
                       @Value("${f2c.events.outbox.batch-size:50}") int batchSize,
                       @Value("${f2c.events.outbox.max-attempts:8}") int maxAttempts,
                       @Value("${f2c.events.outbox.stale-processing-minutes:5}") int staleProcessingMinutes,
                       @Value("${f2c.events.outbox.retention-days:30}") int purgeRetentionDays) {
        this.repository = repository;
        this.consumers = new HashMap<>();
        for (OutboxConsumer c : consumerList) {
            for (String t : c.eventTypes()) {
                OutboxConsumer prev = this.consumers.put(t, c);
                if (prev != null && prev != c) {
                    throw new IllegalStateException(
                            "Duplicate outbox consumer for event type " + t);
                }
            }
        }
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.enabled = enabled;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.staleProcessingMinutes = staleProcessingMinutes;
        this.purgeRetentionDays = purgeRetentionDays;
    }

    @Scheduled(fixedDelayString = "${f2c.events.outbox.poll-delay-ms:5000}",
            initialDelayString = "${f2c.events.outbox.initial-delay-ms:15000}")
    public void scheduledRelay() {
        if (!enabled) {
            return;
        }
        if (!tryLock("f2c:job:event-outbox-relay")) {
            return;
        }
        try {
            recoverStaleProcessing();
            int processed = processBatch();
            purgeProcessed();
            if (processed > 0) {
                log.info("Outbox relay processed {} event(s)", processed);
            }
        } finally {
            releaseLock("f2c:job:event-outbox-relay");
        }
    }

    /** One relay cycle: claim a batch, deliver each, finalize. Returns delivered count. */
    public int processBatch() {
        List<OutboxEvent> claimed = txTemplate.execute(status -> {
            List<OutboxEvent> rows = repository.findDueForUpdate(
                    Instant.now(), batchSize);
            for (OutboxEvent e : rows) {
                e.markProcessing();
            }
            return repository.saveAll(rows);
        });
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }
        int delivered = 0;
        for (OutboxEvent e : claimed) {
            deliver(e);
            delivered++;
        }
        return delivered;
    }

    /** Requeue PROCESSING rows whose claim went stale (worker crash). */
    public int recoverStaleProcessing() {
        Instant staleBefore = Instant.now().minus(staleProcessingMinutes, ChronoUnit.MINUTES);
        return txTemplate.execute(status -> {
            List<OutboxEvent> stale = repository.findStaleProcessingForUpdate(staleBefore, batchSize);
            for (OutboxEvent e : stale) {
                if (e.getAttempts() >= maxAttempts) {
                    e.markDead("processing claim expired after " + e.getAttempts() + " attempts");
                } else {
                    e.requeue();
                }
            }
            repository.saveAll(stale);
            return stale.size();
        });
    }

    private void deliver(OutboxEvent event) {
        OutboxConsumer consumer = consumers.get(event.getEventType());
        if (consumer == null) {
            // Permanent misconfiguration — dead-letter loudly, never spin.
            finalize(event.getId(), e -> e.markDead("no consumer registered for " + event.getEventType()));
            log.error("Outbox event {} ({}) dead-lettered: no consumer", event.getId(), event.getEventType());
            return;
        }
        try {
            consumer.consume(event);
            finalize(event.getId(), OutboxEvent::markProcessed);
        } catch (Exception e) {
            // Log type + id only — never the payload (may contain PII).
            log.warn("Outbox event {} ({}) failed (attempt {}): {}",
                    event.getId(), event.getEventType(), event.getAttempts(),
                    e.getClass().getSimpleName() + ": " + e.getMessage());
            finalize(event.getId(), fresh -> {
                if (fresh.getAttempts() >= maxAttempts) {
                    fresh.markDead(e.getClass().getSimpleName() + ": " + e.getMessage());
                } else {
                    fresh.markFailed(e.getClass().getSimpleName() + ": " + e.getMessage(),
                            nextAttemptAt(fresh.getAttempts()));
                }
            });
        }
    }

    /**
     * Finalizes a claimed row in its own transaction. Guards on the row still
     * being PROCESSING: if the stale-recovery sweep requeued and a sibling
     * reclaimed it, this worker must not close the sibling's delivery.
     */
    private void finalize(Long id, java.util.function.Consumer<OutboxEvent> mutation) {
        txTemplate.execute(status -> {
            repository.findById(id).ifPresent(fresh -> {
                if (OutboxEvent.PROCESSING.equals(fresh.getStatus())) {
                    mutation.accept(fresh);
                    repository.save(fresh);
                }
            });
            return null;
        });
    }

    /** Exponential backoff: 30s * 2^(attempt-1), capped at 30 minutes. */
    private Instant nextAttemptAt(int attempts) {
        long seconds = Math.min(30L * (1L << Math.min(attempts - 1, 6)), 1800L);
        return Instant.now().plus(seconds, ChronoUnit.SECONDS);
    }

    /** Bounded purge of long-processed rows; keeps DEAD/FAILED for inspection. */
    private void purgeProcessed() {
        if (purgeRetentionDays <= 0) {
            return;
        }
        Instant cutoff = Instant.now().minus(purgeRetentionDays, ChronoUnit.DAYS);
        txTemplate.executeWithoutResult(status ->
                repository.deleteProcessedBefore(cutoff, 500));
    }

    private boolean tryLock(String name) {
        Object result = entityManager
                .createNativeQuery("SELECT GET_LOCK(:name, 0)")
                .setParameter("name", name)
                .getSingleResult();
        return result != null && BigInteger.ONE.equals(new BigInteger(result.toString()));
    }

    private void releaseLock(String name) {
        try {
            entityManager.createNativeQuery("SELECT RELEASE_LOCK(:name)")
                    .setParameter("name", name)
                    .getSingleResult();
        } catch (Exception e) {
            log.warn("Failed to release outbox lock {}: {}", name, e.getMessage());
        }
    }
}
