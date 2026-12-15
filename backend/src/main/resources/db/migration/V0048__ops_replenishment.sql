-- Phase 8 (OPS-49/50): supplier replenishment purchase orders + ops heartbeats.

CREATE TABLE purchase_orders (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id        BIGINT NOT NULL,
    supplier_name   VARCHAR(160) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    notes           VARCHAR(500) NULL,
    created_by      BIGINT NULL,
    approved_by     BIGINT NULL,
    approved_at     TIMESTAMP NULL,
    rejected_by     BIGINT NULL,
    rejected_at     TIMESTAMP NULL,
    rejection_note  VARCHAR(300) NULL,
    received_at     TIMESTAMP NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version         BIGINT NOT NULL DEFAULT 0,
    KEY idx_po_store (store_id, status),
    CONSTRAINT chk_po_status CHECK (status IN
        ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','PARTIALLY_RECEIVED','RECEIVED','CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_order_items (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    purchase_order_id   BIGINT NOT NULL,
    product_id          BIGINT NOT NULL,
    variant_id          BIGINT NULL,
    quantity_ordered    DECIMAL(12,3) NOT NULL,
    quantity_received   DECIMAL(12,3) NOT NULL DEFAULT 0,
    unit_cost           DECIMAL(12,2) NULL,
    KEY idx_poi_po (purchase_order_id),
    CONSTRAINT fk_poi_po FOREIGN KEY (purchase_order_id)
        REFERENCES purchase_orders (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- OPS-50: external jobs (backups, cert renewals, ...) report success here;
-- the ops-monitoring sweep alerts when an expected heartbeat goes stale.
CREATE TABLE ops_heartbeats (
    name              VARCHAR(60) PRIMARY KEY,
    last_success_at   TIMESTAMP NULL,
    detail            VARCHAR(300) NULL,
    updated_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
