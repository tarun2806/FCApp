package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.common.event.DomainEvents;
import com.farmers2customers.common.event.OrderStatusChangedEvent;
import com.farmers2customers.common.event.OutboxConsumer;
import com.farmers2customers.common.event.OutboxEvent;
import com.farmers2customers.common.event.OutboxEventRepository;
import com.farmers2customers.common.event.OutboxRelay;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryProviderRepository;
import com.farmers2customers.delivery.service.DeliveryDispatchService;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.entity.UserType;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Transactional-outbox relay: durability, atomic commit/rollback, SKIP LOCKED
 * claiming, retry/backoff, DEAD letter, stale-PROCESSING recovery, at-least-once
 * consumer semantics, per-order ordering, dispatch idempotency, and reconciliation
 * with the dispatch-recovery sweep.
 *
 * <p>The scheduled relay is disabled ({@code f2c.events.outbox.enabled=false});
 * every test drives {@link OutboxRelay#processBatch()} /
 * {@link OutboxRelay#recoverStaleProcessing()} explicitly.</p>
 */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.events.outbox.enabled=false",
        "f2c.events.outbox.types=TestPingEvent,OrderStatusChangedEvent"})
@Testcontainers
class OutboxRelayIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    /** Test-only event routed through the outbox; payload is opaque JSON. */
    record TestPingEvent(String label) {}

    /**
     * Records every invocation and simulates an idempotent consumer: the
     * "side effect" is applied once per eventId even across redeliveries.
     * Failure injection via {@link #failuresRemaining} / {@link #alwaysFail}.
     */
    @TestConfiguration
    static class TestConsumerConfig {
        @Bean
        RecordingOutboxConsumer recordingOutboxConsumer() {
            return new RecordingOutboxConsumer();
        }
    }

    static class RecordingOutboxConsumer implements OutboxConsumer {
        final List<String> invocations = new CopyOnWriteArrayList<>();
        final Set<String> sideEffects = ConcurrentHashMap.newKeySet();
        final AtomicInteger effectsApplied = new AtomicInteger();
        final AtomicInteger failuresRemaining = new AtomicInteger();
        volatile boolean alwaysFail;

        @Override
        public Set<String> eventTypes() {
            return Set.of("TestPingEvent");
        }

        @Override
        public void consume(OutboxEvent event) {
            invocations.add(event.getEventId());
            if (alwaysFail || failuresRemaining.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0) {
                throw new RuntimeException("simulated consumer failure");
            }
            // Idempotent side effect keyed on the stable event id.
            if (sideEffects.add(event.getEventId())) {
                effectsApplied.incrementAndGet();
            }
        }

        void reset() {
            invocations.clear();
            sideEffects.clear();
            effectsApplied.set(0);
            failuresRemaining.set(0);
            alwaysFail = false;
        }
    }

    @Autowired private OutboxEventRepository outboxRepository;
    @Autowired private OutboxRelay relay;
    @Autowired private DomainEvents domainEvents;
    @Autowired private RecordingOutboxConsumer consumer;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private OrderRepository orderRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DeliveryProviderRepository providerRepository;
    @Autowired private DeliveryBookingRepository bookingRepository;
    @Autowired private DeliveryDispatchService dispatchService;

    private TransactionTemplate tx() {
        return new TransactionTemplate(txManager);
    }

    @BeforeEach
    void cleanOutbox() {
        consumer.reset();
        jdbc.update("DELETE FROM event_outbox");
    }

    private OutboxEvent emitPing(String label) {
        return tx().execute(s -> {
            domainEvents.emit(new TestPingEvent(label), "PING", label);
            return outboxRepository.findAll().get(outboxRepository.findAll().size() - 1);
        });
    }

    // ---------- 1+2: atomicity of business TX and outbox row ----------

    @Test
    void rollback_leavesNoOutboxEvent() {
        assertThatThrownBy(() -> tx().executeWithoutResult(s -> {
            domainEvents.emit(new TestPingEvent("rolled-back"), "PING", "rolled-back");
            throw new IllegalStateException("business failure");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(outboxRepository.count()).isZero();
    }

    @Test
    void commit_persistsPendingOutboxEvent() {
        tx().executeWithoutResult(s ->
                domainEvents.emit(new TestPingEvent("committed"), "PING", "committed"));
        List<OutboxEvent> rows = outboxRepository.findAll();
        assertThat(rows).hasSize(1);
        OutboxEvent e = rows.get(0);
        assertThat(e.getStatus()).isEqualTo(OutboxEvent.PENDING);
        assertThat(e.getEventType()).isEqualTo("TestPingEvent");
        assertThat(e.getAggregateId()).isEqualTo("committed");
        assertThat(e.getPayload()).contains("committed");
        assertThat(e.getNextAttemptAt()).isBeforeOrEqualTo(Instant.now().plusSeconds(5));
    }

    // ---------- 3: durability across "crash" (no in-memory handoff) ----------

    @Test
    void committedEvent_survivesWithoutApplicationEventPublisher() {
        // The outbox path never touches ApplicationEventPublisher — the row is
        // the only copy. A fresh relay invocation is the recovery mechanism.
        tx().executeWithoutResult(s ->
                domainEvents.emit(new TestPingEvent("durable"), "PING", "durable"));
        assertThat(outboxRepository.countByStatus(OutboxEvent.PENDING)).isEqualTo(1);
        assertThat(consumer.invocations).isEmpty(); // nothing delivered yet

        relay.processBatch();
        assertThat(outboxRepository.countByStatus(OutboxEvent.PROCESSED)).isEqualTo(1);
        assertThat(consumer.effectsApplied).hasValue(1);
    }

    // ---------- 4: SKIP LOCKED — concurrent claims are disjoint ----------

    @Test
    void concurrentClaims_neverOverlap() throws Exception {
        for (int i = 0; i < 4; i++) {
            outboxRepository.save(OutboxEvent.pending(
                    java.util.UUID.randomUUID().toString(), "TestPingEvent",
                    "PING", "c" + i, "{}", Instant.now().minusSeconds(1)));
        }

        TransactionTemplate tt = tx();
        CountDownLatch aSelected = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        AtomicReference<List<OutboxEvent>> aRows = new AtomicReference<>();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            pool.submit(() -> tt.execute(s -> {
                // Claim only 2 rows and HOLD the transaction (and row locks).
                List<OutboxEvent> rows = outboxRepository.findDueForUpdate(Instant.now(), 2);
                aRows.set(rows);
                aSelected.countDown();
                try {
                    releaseA.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return rows;
            }));
            assertThat(aSelected.await(10, TimeUnit.SECONDS)).isTrue();

            // Second "instance" claims with a bigger batch while A holds locks:
            // SKIP LOCKED must exclude A's two rows.
            List<OutboxEvent> bRows = tt.execute(s ->
                    outboxRepository.findDueForUpdate(Instant.now(), 10));
            assertThat(bRows).hasSize(2);
            Set<Long> aIds = aRows.get().stream().map(OutboxEvent::getId).collect(java.util.stream.Collectors.toSet());
            Set<Long> bIds = bRows.stream().map(OutboxEvent::getId).collect(java.util.stream.Collectors.toSet());
            assertThat(java.util.Collections.disjoint(aIds, bIds)).isTrue();
        } finally {
            releaseA.countDown();
            pool.shutdownNow();
        }
    }

    // ---------- 5: retry + exponential backoff ----------

    @Test
    void failingConsumer_retriesWithBackoff_thenSucceeds() {
        consumer.failuresRemaining.set(1);
        OutboxEvent e = emitPing("flaky");

        relay.processBatch();
        OutboxEvent afterFail = outboxRepository.findById(e.getId()).orElseThrow();
        assertThat(afterFail.getStatus()).isEqualTo(OutboxEvent.FAILED);
        assertThat(afterFail.getAttempts()).isEqualTo(1);
        assertThat(afterFail.getLastError()).contains("simulated consumer failure");
        // First retry backoff is ~30s — must not be immediately reclaimable.
        assertThat(afterFail.getNextAttemptAt())
                .isAfter(Instant.now().plusSeconds(20))
                .isBefore(Instant.now().plusSeconds(40));

        // Backoff elapsed → second attempt succeeds.
        jdbc.update("UPDATE event_outbox SET next_attempt_at = UTC_TIMESTAMP(6) "
                + "WHERE id = ?", e.getId());
        relay.processBatch();
        OutboxEvent done = outboxRepository.findById(e.getId()).orElseThrow();
        assertThat(done.getStatus()).isEqualTo(OutboxEvent.PROCESSED);
        assertThat(done.getAttempts()).isEqualTo(2);
        assertThat(consumer.effectsApplied).hasValue(1);
    }

    // ---------- 6: permanent failure → DEAD ----------

    @Test
    void exhaustedAttempts_eventBecomesDead() {
        consumer.alwaysFail = true;
        OutboxEvent e = emitPing("doomed");
        int maxAttempts = 8; // f2c.events.outbox.max-attempts default

        for (int i = 0; i < maxAttempts; i++) {
            jdbc.update("UPDATE event_outbox SET next_attempt_at = UTC_TIMESTAMP(6) "
                    + "WHERE id = ? AND status = 'FAILED'", e.getId());
            relay.processBatch();
        }
        OutboxEvent dead = outboxRepository.findById(e.getId()).orElseThrow();
        assertThat(dead.getStatus()).isEqualTo(OutboxEvent.DEAD);
        assertThat(dead.getAttempts()).isEqualTo(maxAttempts);
        assertThat(dead.getLastError()).isNotBlank();
        // DEAD rows are never reclaimed.
        relay.processBatch();
        assertThat(outboxRepository.findById(e.getId()).orElseThrow().getStatus())
                .isEqualTo(OutboxEvent.DEAD);
    }

    // ---------- 7: stale PROCESSING recovery (worker crash) ----------

    @Test
    void staleProcessing_rowIsRequeued() {
        OutboxEvent e = emitPing("stuck");
        // Simulate a worker that claimed the row then died mid-delivery.
        jdbc.update("UPDATE event_outbox SET status='PROCESSING', attempts=1, "
                + "processing_started_at=UTC_TIMESTAMP(6) - INTERVAL 10 MINUTE WHERE id=?",
                e.getId());

        relay.recoverStaleProcessing();
        OutboxEvent recovered = outboxRepository.findById(e.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(OutboxEvent.PENDING);
        assertThat(recovered.getProcessingStartedAt()).isNull();

        // And the requeued event is delivered normally afterwards.
        relay.processBatch();
        assertThat(outboxRepository.findById(e.getId()).orElseThrow().getStatus())
                .isEqualTo(OutboxEvent.PROCESSED);
        assertThat(consumer.effectsApplied).hasValue(1);
    }

    // ---------- 8: at-least-once redelivery → idempotent consumer ----------

    @Test
    void duplicateDelivery_doesNotDuplicateSideEffects() {
        OutboxEvent e = emitPing("dup");
        relay.processBatch();
        assertThat(consumer.effectsApplied).hasValue(1);
        assertThat(consumer.invocations).hasSize(1);

        // Simulate redelivery (e.g. crash between consumer success and the
        // PROCESSED commit): force the row back to PENDING and reprocess.
        jdbc.update("UPDATE event_outbox SET status='PENDING', processed_at=NULL, "
                + "next_attempt_at=UTC_TIMESTAMP(6) WHERE id=?", e.getId());
        relay.processBatch();

        assertThat(consumer.invocations).hasSize(2);          // delivered twice
        assertThat(consumer.effectsApplied).hasValue(1);      // effect applied once
    }

    // ---------- 9: per-order ordering (claim order = insertion order) ----------

    @Test
    void eventsAreDeliveredInInsertionOrder() {
        tx().executeWithoutResult(s -> {
            for (int i = 0; i < 5; i++) {
                domainEvents.emit(new TestPingEvent("seq-" + i), "PING", "seq-" + i);
            }
        });
        relay.processBatch();

        List<String> expected = outboxRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(OutboxEvent::getId))
                .map(OutboxEvent::getEventId).toList();
        assertThat(consumer.invocations).containsExactlyElementsOf(expected);
    }

    // ---------- 10: dispatch via outbox — no duplicate provider bookings ----------

    @Test
    void orderStatusChangedEvent_dispatchesOnceAcrossRedelivery() {
        User user = userRepository.save(new User(UserType.CUSTOMER));
        Store store = Store.create("OB-" + System.nanoTime() % 100000, "Outbox Store", "Bengaluru");
        store.setLatitude(BigDecimal.valueOf(12.9));
        store.setLongitude(BigDecimal.valueOf(77.6));
        store.setLocationConfirmed(true);
        store.setStatus(Store.Status.ACTIVE);
        store.setAcceptsOrders(true);
        Store savedStore = storeRepository.save(store);

        var provider = providerRepository.findByCode("OWN_FLEET").orElseThrow();
        provider.setActive(true);
        provider.setPriority(1);
        providerRepository.save(provider);

        Order order = Order.placed(user.getId(), savedStore.getId(), "ob-idem-" + System.nanoTime());
        order.setOrderNumber("F2C-OB-" + (System.nanoTime() % 1000000));
        order.setStatus("PACKED");
        order.setAddressSnapshot("{}");
        order.setContactName("Test");
        order.setContactPhone("9999999999");
        order.setSubtotal(BigDecimal.TEN);
        order.setTotalAmount(BigDecimal.TEN);
        Order savedOrder = orderRepository.save(order);

        // Committed status transition → durable outbox row.
        tx().executeWithoutResult(s -> domainEvents.emit(
                new OrderStatusChangedEvent(savedOrder.getId(), savedStore.getId(),
                        "PICKING", "PACKED"),
                "ORDER", String.valueOf(savedOrder.getId())));

        relay.processBatch();
        List<com.farmers2customers.delivery.entity.DeliveryBooking> bookings =
                bookingRepository.findByOrderIdOrderByIdDesc(savedOrder.getId());
        assertThat(bookings).hasSize(1);
        assertThat(bookings.get(0).getStatus()).isEqualTo("BOOKED");

        // At-least-once redelivery of the same event must not book again.
        OutboxEvent row = outboxRepository.findAll().stream()
                .filter(e -> "OrderStatusChangedEvent".equals(e.getEventType()))
                .findFirst().orElseThrow();
        jdbc.update("UPDATE event_outbox SET status='PENDING', processed_at=NULL, "
                + "next_attempt_at=UTC_TIMESTAMP(6) WHERE id=?", row.getId());
        relay.processBatch();
        assertThat(bookingRepository.findByOrderIdOrderByIdDesc(savedOrder.getId())).hasSize(1);

        // The dispatch-recovery sweep agrees: a live booking means no re-dispatch.
        jdbc.update("UPDATE orders SET updated_at=UTC_TIMESTAMP(6) - INTERVAL 30 MINUTE "
                + "WHERE id=?", savedOrder.getId());
        int redispatched = dispatchService.redispatchStuckOrders();
        assertThat(redispatched).isZero();
        assertThat(bookingRepository.findByOrderIdOrderByIdDesc(savedOrder.getId())).hasSize(1);
    }

    // ---------- 11 (integration half): unlisted type stays on legacy path ----------

    @Test
    void unlistedEventType_isNotWrittenToOutbox() {
        // OrderPlacedEvent is intentionally absent from f2c.events.outbox.types
        // in this test context — it must keep using the in-memory publisher.
        tx().executeWithoutResult(s -> domainEvents.emit(
                new com.farmers2customers.common.event.OrderPlacedEvent(
                        1L, "F2C-X", BigDecimal.ONE, "INR"),
                "ORDER", "F2C-X"));
        assertThat(outboxRepository.count()).isZero();
    }

    // ---------- 12: two-instance MySQL named lock exclusion ----------

    @Test
    void twoInstances_onlyOneRelayOwnsNamedLock() throws Exception {
        String lockName = "f2c:test:lock-" + System.nanoTime();
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger runs = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        var first = pool.submit(() -> relay.withNamedLock(lockName, () -> {
            runs.incrementAndGet();
            lockHeld.countDown();
            try {
                releaseFirst.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();
        boolean secondAcquired = relay.withNamedLock(lockName, runs::incrementAndGet);
        assertThat(secondAcquired).isFalse();

        releaseFirst.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();
        assertThat(runs.get()).isEqualTo(1);
    }

    // ---------- 13: lock released even when consumer/work fails ----------

    @Test
    void namedLock_releasedAfterFailure_soNextRelayCanAcquire() {
        String lockName = "f2c:test:fail-lock-" + System.nanoTime();
        assertThatThrownBy(() -> relay.withNamedLock(lockName, () -> {
            throw new IllegalStateException("simulated consumer failure");
        })).isInstanceOf(IllegalStateException.class);

        AtomicInteger nextRuns = new AtomicInteger();
        boolean reacquired = relay.withNamedLock(lockName, nextRuns::incrementAndGet);
        assertThat(reacquired).isTrue();
        assertThat(nextRuns.get()).isEqualTo(1);
    }

    // ---------- 14: serialization failure rolls back business + outbox ----------

    @Test
    void serializationFailure_rollsBackBusinessTransaction() {
        tools.jackson.databind.ObjectMapper broken = org.mockito.Mockito.mock(
                tools.jackson.databind.ObjectMapper.class);
        org.mockito.Mockito.when(broken.writeValueAsString(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new RuntimeException("json boom"));
        DomainEvents failingEvents = new DomainEvents(
                outboxRepository,
                org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class),
                broken,
                "TestPingEvent");

        long storesBefore = storeRepository.count();
        assertThatThrownBy(() -> tx().executeWithoutResult(s -> {
            Store st = Store.create("RB-" + System.nanoTime() % 100000, "Rollback Store", "Bengaluru");
            st.setLatitude(BigDecimal.valueOf(12.91));
            st.setLongitude(BigDecimal.valueOf(77.64));
            st.setStatus(Store.Status.ACTIVE);
            storeRepository.save(st);
            failingEvents.emit(new TestPingEvent("fail"), "STORE", "rb");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(storeRepository.count()).isEqualTo(storesBefore);
        assertThat(outboxRepository.count()).isZero();
    }

    // ---------- 15: failure diagnostics sanitize PII, tokens & raw bodies ----------

    @Test
    void consumerFailure_sanitizesLastError() {
        OutboxEvent event = OutboxEvent.pending(
                java.util.UUID.randomUUID().toString(),
                "TestPingEvent",
                "PING",
                "1",
                "{\"label\":\"x\"}",
                Instant.now());
        event.markProcessing();
        event.markFailed(
                "HttpException: Bearer eyJhbGciOiJIUzI1NiJ9.secret {\"email\":\"user@example.com\",\"phone\":\"+919876543210\"}",
                Instant.now().plusSeconds(30));

        assertThat(event.getLastError()).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(event.getLastError()).doesNotContain("user@example.com");
        assertThat(event.getLastError()).doesNotContain("9876543210");
        assertThat(event.getLastError().length()).isLessThanOrEqualTo(500);

        String relayFormatted = OutboxRelay.formatSafeError(
                new RuntimeException("Provider 502: Bearer tok_123 {\"secret\":\"abc\"} user@test.com +919876543210"));
        assertThat(relayFormatted).doesNotContain("tok_123");
        assertThat(relayFormatted).doesNotContain("user@test.com");
        assertThat(relayFormatted).doesNotContain("9876543210");
        assertThat(relayFormatted).contains("RuntimeException");
    }
}
