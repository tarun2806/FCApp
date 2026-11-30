-- Reconstructed migration (schema verified against live database).

CREATE TABLE payments (
  id bigint NOT NULL AUTO_INCREMENT,
  order_id bigint NOT NULL,
  provider varchar(30) NOT NULL,
  method varchar(30) NOT NULL,
  status varchar(30) NOT NULL DEFAULT 'INITIATED',
  amount decimal(12,2) NOT NULL,
  currency char(3) NOT NULL DEFAULT 'INR',
  provider_order_id varchar(100) DEFAULT NULL,
  provider_payment_id varchar(100) DEFAULT NULL,
  idempotency_key varchar(100) DEFAULT NULL,
  failure_reason varchar(255) DEFAULT NULL,
  paid_at datetime(6) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_payments_idempotency (idempotency_key),
  KEY idx_payments_order (order_id),
  KEY idx_payments_provider_ref (provider,provider_payment_id),
  CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT chk_payments_amount CHECK ((amount >= 0)),
  CONSTRAINT chk_payments_method CHECK ((method in (_utf8mb4'ONLINE',_utf8mb4'COD')))
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE payment_transactions (
  id bigint NOT NULL AUTO_INCREMENT,
  payment_id bigint NOT NULL,
  transaction_type varchar(20) NOT NULL,
  amount decimal(12,2) NOT NULL,
  status varchar(20) NOT NULL,
  provider_ref varchar(100) DEFAULT NULL,
  raw_payload json DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_pt_payment (payment_id,created_at),
  CONSTRAINT fk_pt_payment FOREIGN KEY (payment_id) REFERENCES payments (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE refunds (
  id bigint NOT NULL AUTO_INCREMENT,
  payment_id bigint NOT NULL,
  order_id bigint NOT NULL,
  amount decimal(12,2) NOT NULL,
  reason varchar(255) DEFAULT NULL,
  status varchar(20) NOT NULL DEFAULT 'REQUESTED',
  channel varchar(20) DEFAULT NULL,
  provider_refund_id varchar(100) DEFAULT NULL,
  processed_at datetime(6) DEFAULT NULL,
  created_by bigint DEFAULT NULL,
  idempotency_key varchar(100) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_refunds_idempotency (idempotency_key),
  KEY fk_refunds_payment (payment_id),
  KEY fk_refunds_user (created_by),
  KEY idx_refunds_order (order_id),
  CONSTRAINT fk_refunds_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments (id),
  CONSTRAINT fk_refunds_user FOREIGN KEY (created_by) REFERENCES users (id),
  CONSTRAINT chk_refunds_amount CHECK ((amount > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE webhook_events (
  id bigint NOT NULL AUTO_INCREMENT,
  provider varchar(30) NOT NULL,
  event_type varchar(100) NOT NULL,
  provider_event_id varchar(150) NOT NULL,
  signature varchar(500) DEFAULT NULL,
  payload json NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'RECEIVED',
  processed_at datetime(6) DEFAULT NULL,
  error varchar(500) DEFAULT NULL,
  received_at datetime(6) NOT NULL,
  attempts int NOT NULL DEFAULT '0',
  next_retry_at datetime(6) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_webhook_dedup (provider,provider_event_id),
  KEY idx_webhook_status (status,received_at),
  KEY idx_webhook_retry (status,next_retry_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
