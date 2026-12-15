-- Phase 6 customer engagement: exactly-once CRM touch log (CRM-41/42),
-- OTP send-attempt monitoring (CRM-40), generic ops alert queue (CRM-40/44,
-- reused by Phase 7), and push-token failure hygiene (CRM-44).

-- Exactly-once record that an engagement automation fired for a user/cart.
-- dedupe_key is the idempotency key across scheduler retries.
CREATE TABLE crm_touches (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    dedupe_key  VARCHAR(160) NOT NULL,
    kind        VARCHAR(40)  NOT NULL,
    user_id     BIGINT       NOT NULL,
    cart_id     BIGINT       NULL,
    store_id    BIGINT       NULL,
    detail      VARCHAR(500) NULL,
    created_at  DATETIME(6)  NOT NULL,
    UNIQUE KEY uk_crm_touches_dedupe (dedupe_key),
    INDEX idx_crm_touches_user (user_id, kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- OTP provider send attempts — CRM-40 health monitoring. One row per send
-- attempt; the health sweep counts failures in a trailing window.
CREATE TABLE otp_send_attempts (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    channel     VARCHAR(10)  NOT NULL,
    success     TINYINT(1)   NOT NULL,
    error       VARCHAR(255) NULL,
    created_at  DATETIME(6)  NOT NULL,
    INDEX idx_otp_attempts_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Generic ops alert work queue (platform health, not finance-scoped).
-- Same OPEN -> ACKED -> RESOLVED lifecycle as finance_alerts.
CREATE TABLE ops_alerts (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    kind            VARCHAR(40)  NOT NULL,
    dedupe_key      VARCHAR(160) NOT NULL,
    detail          VARCHAR(1000) NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    acknowledged_by BIGINT       NULL,
    acknowledged_at DATETIME(6)  NULL,
    resolved_by     BIGINT       NULL,
    resolved_at     DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    UNIQUE KEY uk_ops_alerts_dedupe (dedupe_key),
    INDEX idx_ops_alerts_status (status, kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Push-token failure hygiene (CRM-44): consecutive send failures are
-- counted per device token; tokens past the threshold are deactivated.
ALTER TABLE device_tokens
    ADD COLUMN failure_count    INT          NOT NULL DEFAULT 0,
    ADD COLUMN last_failure_at  DATETIME(6)  NULL;
