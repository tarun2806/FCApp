package com.farmers2customers.common.event;

import java.util.Set;

/**
 * Outbox consumer SPI. Implementations live in the owning domain module and
 * are invoked synchronously by {@link OutboxRelay} — outside any DB
 * transaction — so external calls (email, provider APIs) never hold locks.
 * Consumers must tolerate at-least-once delivery: dedupe on
 * {@link OutboxEvent#getEventId()} or an existing business idempotency key.
 */
public interface OutboxConsumer {

    /** {@code event_type} values (simple record class names) this consumer handles. */
    Set<String> eventTypes();

    /**
     * Handles one claimed event. Throwing marks the row FAILED with backoff;
     * exhausting attempts moves it to DEAD.
     */
    void consume(OutboxEvent event) throws Exception;
}
