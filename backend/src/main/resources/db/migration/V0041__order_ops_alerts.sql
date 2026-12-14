-- Order-operations automation alerts (ORD-01/02/03). One row per
-- (order_id, kind) makes every alert exactly-once across scheduler runs and
-- retries; the row doubles as the auditable record of the escalation.
CREATE TABLE order_ops_alerts (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id    BIGINT       NOT NULL,
    store_id    BIGINT       NOT NULL,
    kind        VARCHAR(30)  NOT NULL,
    detail      VARCHAR(500) NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT uk_order_ops_alert UNIQUE (order_id, kind),
    INDEX idx_ops_alerts_store (store_id, kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
