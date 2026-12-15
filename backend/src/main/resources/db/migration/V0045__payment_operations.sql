-- Phase 5 payment operations: durable finance alert queue (PAY-35/38),
-- COD collection settlement records (PAY-36), and gateway settlement
-- import/reconciliation (PAY-37).

-- Finance alert work queue. dedupe_key makes every raise exactly-once;
-- rows move OPEN -> ACKED -> RESOLVED under finance staff action.
CREATE TABLE finance_alerts (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    kind            VARCHAR(40)  NOT NULL,
    dedupe_key      VARCHAR(160) NOT NULL,
    ref_type        VARCHAR(30)  NULL,
    ref_id          VARCHAR(60)  NULL,
    store_id        BIGINT       NULL,
    detail          VARCHAR(1000) NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    acknowledged_by BIGINT       NULL,
    acknowledged_at DATETIME(6)  NULL,
    resolved_by     BIGINT       NULL,
    resolved_at     DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    UNIQUE KEY uk_finance_alerts_dedupe (dedupe_key),
    INDEX idx_finance_alerts_status (status, kind),
    INDEX idx_finance_alerts_store (store_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- COD settlement: one row per (store, settlement day). expected_amount is
-- the gross COD cash captured on deliveries that day; collected_amount is
-- what finance records as remitted by the rider/partner at settle time.
CREATE TABLE cod_settlements (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id         BIGINT        NOT NULL,
    period_date      DATE          NOT NULL,
    expected_amount  DECIMAL(12,2) NOT NULL DEFAULT 0,
    refunded_amount  DECIMAL(12,2) NOT NULL DEFAULT 0,
    collected_amount DECIMAL(12,2) NULL,
    variance_amount  DECIMAL(12,2) NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    note             VARCHAR(500)  NULL,
    settled_by       BIGINT        NULL,
    settled_at       DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    UNIQUE KEY uk_cod_settlements_store_day (store_id, period_date),
    INDEX idx_cod_settlements_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Gateway settlement import: one batch per provider settlement file/report.
CREATE TABLE settlement_batches (
    id                      BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    provider                VARCHAR(30)   NOT NULL,
    provider_settlement_id  VARCHAR(100)  NOT NULL,
    period_start            DATE          NULL,
    period_end              DATE          NULL,
    gross_amount            DECIMAL(14,2) NOT NULL DEFAULT 0,
    fee_amount              DECIMAL(14,2) NOT NULL DEFAULT 0,
    net_amount              DECIMAL(14,2) NOT NULL DEFAULT 0,
    currency                CHAR(3)       NOT NULL DEFAULT 'INR',
    status                  VARCHAR(20)   NOT NULL DEFAULT 'IMPORTED',
    note                    VARCHAR(500)  NULL,
    imported_by             BIGINT        NULL,
    created_at              DATETIME(6)   NOT NULL,
    updated_at              DATETIME(6)   NOT NULL,
    version                 BIGINT        NOT NULL DEFAULT 0,
    UNIQUE KEY uk_settlement_batches_provider_ref (provider, provider_settlement_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- One row per settled payment inside an imported batch. payment_id is the
-- local match (nullable until/if the payment exists locally).
CREATE TABLE settlement_lines (
    id                  BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    batch_id            BIGINT        NOT NULL,
    provider_payment_id VARCHAR(100)  NOT NULL,
    payment_id          BIGINT        NULL,
    gross_amount        DECIMAL(12,2) NOT NULL,
    fee_amount          DECIMAL(12,2) NOT NULL DEFAULT 0,
    net_amount          DECIMAL(12,2) NOT NULL,
    settled_at          DATETIME(6)   NULL,
    match_status        VARCHAR(20)   NOT NULL DEFAULT 'UNMATCHED',
    created_at          DATETIME(6)   NOT NULL,
    KEY idx_settlement_lines_batch (batch_id),
    KEY idx_settlement_lines_payment (payment_id),
    CONSTRAINT fk_settlement_lines_batch FOREIGN KEY (batch_id)
        REFERENCES settlement_batches (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
