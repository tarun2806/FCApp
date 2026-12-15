-- Phase 9 (ORD-08/09): serviceability exception triage queue.

CREATE TABLE serviceability_exceptions (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    address_id      BIGINT NOT NULL,
    store_id        BIGINT NULL,
    pincode         VARCHAR(10) NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    resolution_note VARCHAR(500) NULL,
    resolved_by     BIGINT NULL,
    resolved_at     TIMESTAMP NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version         BIGINT NOT NULL DEFAULT 0,
    KEY idx_svc_exc_status (status, created_at),
    KEY idx_svc_exc_user (user_id),
    CONSTRAINT chk_svc_exc_status CHECK (status IN ('OPEN','RESOLVED','DECLINED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
