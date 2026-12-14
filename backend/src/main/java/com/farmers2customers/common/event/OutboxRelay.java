package com.farmers2customers.common.event;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final Map<String, List<OutboxConsumer>> consumers;
    private final TransactionTemplate txTemplate;
    private final DataSource dataSource;
    private final int batchSize;
    private final int maxAttempts;
    private final int staleProcessingMinutes;
    private final int purgeRetentionDays;
    private final boolean enabled;

    public OutboxRelay(OutboxEventRepository repository,
                       List<OutboxConsumer> consumerList,
                       PlatformTransactionManager transactionManager,
                       DataSource dataSource,
                       @Value("${f2c.events.outbox.enabled:true}") boolean enabled,
                       @Value("${f2c.events.outbox.batch-size:50}") int batchSize,
                       @Value("${f2c.events.outbox.max-attempts:8}") int maxAttempts,
                       @Value("${f2c.events.outbox.stale-processing-minutes:5}") int staleProcessingMinutes,
                       @Value("${f2c.events.outbox.retention-days:30}") int purgeRetentionDays) {
        this.repository = repository;
        Map<String, List<OutboxConsumer>> byType = new HashMap<>();
        for (OutboxConsumer c : consumerList) {
            for (String t : c.eventTypes()) {
                byType.computeIfAbsent(t, k -> new java.util.ArrayList<>()).add(c);
            }
        }
        this.consumers = byType;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.dataSource = dataSource;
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
        withNamedLock("f2c:job:event-outbox-relay", () -> {
            recoverStaleProcessing();
            int processed = processBatch();
            purgeProcessed();
            if (processed > 0) {
                log.info("Outbox relay processed {} event(s)", processed);
            }
        });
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
        List<OutboxConsumer> typeConsumers = consumers.get(event.getEventType());
        if (typeConsumers == null || typeConsumers.isEmpty()) {
            // Permanent misconfiguration — dead-letter loudly, never spin.
            finalize(event.getId(), e -> e.markDead("no consumer registered for " + event.getEventType()));
            log.error("Outbox event {} ({}) dead-lettered: no consumer", event.getId(), event.getEventType());
            return;
        }
        // Multiple consumers may share an event type (e.g. dispatch + n8n
        // fan-out). Attempt all; the row retries if ANY consumer fails —
        // every consumer must be idempotent under at-least-once delivery.
        Exception firstFailure = null;
        for (OutboxConsumer consumer : typeConsumers) {
            try {
                consumer.consume(event);
            } catch (Exception e) {
                if (firstFailure == null) {
                    firstFailure = e;
                }
                log.warn("Outbox event {} ({}) consumer {} failed (attempt {}): {}",
                        event.getId(), event.getEventType(),
                        consumer.getClass().getSimpleName(), event.getAttempts(),
                        formatSafeError(e));
            }
        }
        if (firstFailure == null) {
            finalize(event.getId(), OutboxEvent::markProcessed);
            return;
        }
        String safeErr = formatSafeError(firstFailure);
        log.warn("Outbox event {} ({}) failed (attempt {}): {}",
                event.getId(), event.getEventType(), event.getAttempts(), safeErr);
        finalize(event.getId(), fresh -> {
            if (fresh.getAttempts() >= maxAttempts) {
                fresh.markDead(safeErr);
            } else {
                fresh.markFailed(safeErr, nextAttemptAt(fresh.getAttempts()));
            }
        });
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

    public static String formatSafeError(Throwable t) {
        if (t == null) {
            return "Unknown error";
        }
        String type = t.getClass().getSimpleName();
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            return type;
        }
        // Strip JSON/XML/HTML bodies and cap length so raw provider responses never persist.
        String stripped = msg.replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("\\{.*\\}", "[BODY_REDACTED]")
                .replaceAll("<[^>]+>", " ")
                .replaceAll("(?i)Bearer\\s+[A-Za-z0-9._-]+", "Bearer [REDACTED]")
                .replaceAll("(?i)(authorization|api[_-]?key|token|secret|password)\\s*[:=]\\s*\\S+", "$1=[REDACTED]")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[REDACTED_EMAIL]")
                .replaceAll("\\+?\\d[\\d\\s-]{8,}\\d", "[REDACTED_PHONE]")
                .replaceAll("\\s{2,}", " ")
                .trim();
        String combined = type + ": " + stripped;
        return combined.length() <= 250 ? combined : combined.substring(0, 250);
    }

    /**
     * Pins a single physical JDBC connection (auto-commit, no open transaction)
     * for {@code GET_LOCK} -> work -> {@code RELEASE_LOCK} so MySQL session locks
     * are always acquired and released on the exact same connection.
     */
    public boolean withNamedLock(String lockName, Runnable work) {
        try (Connection conn = dataSource.getConnection()) {
            boolean acquired = false;
            try (PreparedStatement ps = conn.prepareStatement("SELECT GET_LOCK(?, 0)")) {
                ps.setString(1, lockName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Object val = rs.getObject(1);
                        acquired = val != null && ((Number) val).intValue() == 1;
                    }
                }
            }
            if (!acquired) {
                return false;
            }
            try {
                work.run();
                return true;
            } finally {
                releaseLock(conn, lockName);
            }
        } catch (SQLException e) {
            log.warn("Outbox lock acquisition failed for {}: {}", lockName, formatSafeError(e));
            return false;
        }
    }

    private void releaseLock(Connection conn, String lockName) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            ps.setString(1, lockName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Object val = rs.getObject(1);
                    if (val == null || ((Number) val).intValue() != 1) {
                        log.warn("Outbox lock {} was not held at release (result={})", lockName, val);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to release outbox lock {}: {}", lockName, formatSafeError(e));
        }
    }
}
