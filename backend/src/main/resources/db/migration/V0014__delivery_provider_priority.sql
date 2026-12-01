-- V0014: delivery provider priority + own-fleet provider (Phase 5F)
-- priority orders quote results; OWN_FLEET is the built-in self-delivery adapter.
--
-- NOTE (audit fix): delivery_providers.priority already exists in V0008 and
-- refunds.channel / refunds.idempotency_key already exist in V0007 — the
-- original ALTERs failed on fresh installs with "Duplicate column name".
-- Only the OWN_FLEET seed insert is required here.

INSERT INTO delivery_providers (code, name, is_active, priority, config_json, created_at, updated_at) VALUES
    ('OWN_FLEET', 'Own Fleet (self delivery)', FALSE, 10,
     JSON_OBJECT('deliveryFee', 0, 'etaMinutes', 45), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));
