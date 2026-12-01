-- Order checkout columns.
-- Reconstructed during audit: customer note + per-item fulfilment tracking
-- columns (verified against live schema).

ALTER TABLE orders
    ADD COLUMN customer_note VARCHAR(500) NULL;

ALTER TABLE order_items
    ADD COLUMN fulfilment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN packed_quantity DECIMAL(12,3) NULL;
