package com.farmers2customers.common.event;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * Due events locked FOR UPDATE SKIP LOCKED, oldest first, capped at
     * {@code batchSize}. PENDING rows and FAILED rows whose backoff has
     * elapsed are claimable; rows locked by a sibling instance are skipped,
     * so concurrent relays never claim the same event.
     */
    @Query(value = "SELECT * FROM event_outbox "
            + "WHERE (status = 'PENDING' OR status = 'FAILED') "
            + "AND next_attempt_at <= :now "
            + "ORDER BY id LIMIT :batchSize FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<OutboxEvent> findDueForUpdate(@Param("now") Instant now,
                                       @Param("batchSize") int batchSize);

    /**
     * Stale PROCESSING rows (claimed but never finalized — worker crash).
     * Bounded batch, oldest first.
     */
    @Query(value = "SELECT * FROM event_outbox "
            + "WHERE status = 'PROCESSING' AND processing_started_at < :staleBefore "
            + "ORDER BY id LIMIT :batchSize FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<OutboxEvent> findStaleProcessingForUpdate(@Param("staleBefore") Instant staleBefore,
                                                   @Param("batchSize") int batchSize);

    /** Test/ops helper: count rows by status. */
    long countByStatus(String status);

    long countByStatusIn(java.util.Collection<String> statuses);

    /** Oldest claimable event creation time — outbox backlog age signal. */
    @Query("SELECT MIN(e.createdAt) FROM OutboxEvent e WHERE e.status IN ('PENDING','FAILED')")
    java.util.Optional<Instant> oldestOpenCreatedAt();

    /** Ops visibility: recent events filtered by status/type, newest first. */
    org.springframework.data.domain.Page<OutboxEvent> findByStatusOrderByIdDesc(
            String status, org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<OutboxEvent> findByEventTypeOrderByIdDesc(
            String eventType, org.springframework.data.domain.Pageable pageable);

    /** Bounded purge of PROCESSED rows older than {@code cutoff}. */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM event_outbox WHERE status = 'PROCESSED' "
            + "AND processed_at < :cutoff ORDER BY id LIMIT :limit", nativeQuery = true)
    int deleteProcessedBefore(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
