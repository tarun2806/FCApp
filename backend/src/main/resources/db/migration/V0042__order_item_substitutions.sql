-- ORD-04 substitution approval: staff-proposed replacements/unavailability
-- require an explicit customer decision (or timeout → auto-refund path).
ALTER TABLE order_items
    ADD COLUMN substitute_variant_id BIGINT       NULL,
    ADD COLUMN substitute_label     VARCHAR(200)  NULL,
    ADD COLUMN substitute_unit_price DECIMAL(12,2) NULL,
    ADD COLUMN customer_decision    VARCHAR(20)   NULL,
    ADD COLUMN exception_at         DATETIME(6)   NULL,
    ADD COLUMN decided_at           DATETIME(6)   NULL,
    ADD INDEX idx_order_items_decision (customer_decision, exception_at);
