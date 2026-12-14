-- Phase 3: inventory automation (INV-13..20)
-- Alert dedupe, restock subscriptions, batch/expiry, physical counts.

CREATE TABLE inventory_alerts (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id      BIGINT       NOT NULL,
    product_id    BIGINT       NULL,
    variant_id    BIGINT       NULL,
    kind          VARCHAR(40)  NOT NULL,   -- LOW_STOCK | NEAR_EXPIRY | EXPIRED_BATCH | DEPLETION_ANOMALY | BACK_IN_STOCK
    dedupe_key    VARCHAR(160) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'OPEN',  -- OPEN | ACKED | RESOLVED
    detail        JSON         NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at   TIMESTAMP    NULL,
    resolved_by   BIGINT       NULL,
    UNIQUE KEY uq_inventory_alert_dedupe (dedupe_key),
    KEY idx_inventory_alerts_store_status (store_id, status, kind)
) ENGINE=InnoDB;

CREATE TABLE stock_subscriptions (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id             BIGINT       NOT NULL,
    store_id            BIGINT       NOT NULL,
    product_id          BIGINT       NOT NULL,
    variant_id          BIGINT       NULL,
    last_notified_at    TIMESTAMP    NULL,   -- last restock notification sent
    unsubscribed_at     TIMESTAMP    NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_stock_sub (user_id, store_id, product_id, variant_id)
) ENGINE=InnoDB;

-- Batch/expiry tracking (INV-17/18). Optional per item: items without batch
-- rows keep legacy behaviour; expiry enforcement applies only when batches
-- exist for the (store, product, variant) pool.
CREATE TABLE inventory_batches (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id      BIGINT       NOT NULL,
    product_id    BIGINT       NOT NULL,
    variant_id    BIGINT       NULL,
    batch_code    VARCHAR(80)  NOT NULL,
    expiry_date   DATE         NULL,
    quantity      DECIMAL(12,3) NOT NULL DEFAULT 0,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | QUARANTINED | EXPIRED | DEPLETED
    received_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT       NULL,
    KEY idx_batches_expiry (store_id, status, expiry_date),
    KEY idx_batches_item (store_id, product_id, variant_id)
) ENGINE=InnoDB;

-- Physical-count reconciliation (INV-19)
CREATE TABLE inventory_counts (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id     BIGINT       NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'OPEN', -- OPEN | REVIEWED | APPLIED | CANCELLED
    notes        VARCHAR(500) NULL,
    created_by   BIGINT       NOT NULL,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    applied_at   TIMESTAMP    NULL,
    applied_by   BIGINT       NULL
) ENGINE=InnoDB;

CREATE TABLE inventory_count_lines (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    count_id       BIGINT        NOT NULL,
    inventory_id   BIGINT        NOT NULL,
    product_id     BIGINT        NOT NULL,
    variant_id     BIGINT        NULL,
    system_qty     DECIMAL(12,3) NOT NULL,
    physical_qty   DECIMAL(12,3) NULL,
    variance       DECIMAL(12,3) NULL,
    applied        TINYINT(1)    NOT NULL DEFAULT 0,
    KEY idx_count_lines_count (count_id)
) ENGINE=InnoDB;

-- Tracks when an inventory pool last hit zero sellable stock (back-in-stock
-- restock-event discriminator for subscription notifications).
ALTER TABLE store_inventory
    ADD COLUMN stockout_at TIMESTAMP NULL;
