-- V0014: delivery provider priority + own-fleet provider (Phase 5F)
-- priority orders quote results; OWN_FLEET is the built-in self-delivery adapter.

ALTER TABLE delivery_providers
    ADD COLUMN priority INT NOT NULL DEFAULT 100 AFTER is_active;

INSERT INTO delivery_providers (code, name, is_active, priority, config_json, created_at, updated_at) VALUES
    ('OWN_FLEET', 'Own Fleet (self delivery)', FALSE, 10,
     JSON_OBJECT('deliveryFee', 0, 'etaMinutes', 45), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));

-- Refund idempotency + settlement channel (GATEWAY | UPI | BANK | STORE_CREDIT).
ALTER TABLE refunds
    ADD COLUMN channel VARCHAR(20) NULL AFTER status,
    ADD COLUMN idempotency_key VARCHAR(100) NULL AFTER created_by,
    ADD CONSTRAINT uk_refunds_idempotency UNIQUE (idempotency_key);
