-- V0038: transactional outbox for domain events
--
-- Business transactions write an outbox row in the SAME transaction as the
-- state change; a scheduled relay claims pending rows (FOR UPDATE SKIP
-- LOCKED) and delivers them to consumers at-least-once. A committed business
-- transaction can therefore never lose its required event to an in-memory
-- ApplicationEventPublisher crash window.
--
-- status lifecycle: PENDING -> PROCESSING -> PROCESSED | FAILED -> (retry)
-- FAILED -> DEAD (after max attempts); stale PROCESSING rows are recovered
-- back to PENDING by the relay sweep.

CREATE TABLE event_outbox (
  id bigint NOT NULL AUTO_INCREMENT,
  event_id varchar(36) NOT NULL,
  event_type varchar(100) NOT NULL,
  aggregate_type varchar(50) NOT NULL,
  aggregate_id varchar(64) NOT NULL,
  payload json NOT NULL,
  occurred_at datetime(6) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  attempts int NOT NULL DEFAULT '0',
  next_attempt_at datetime(6) NOT NULL,
  processing_started_at datetime(6) DEFAULT NULL,
  processed_at datetime(6) DEFAULT NULL,
  last_error varchar(500) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_event_outbox_event_id (event_id),
  KEY idx_outbox_pending (status,next_attempt_at,id),
  KEY idx_outbox_aggregate (aggregate_type,aggregate_id),
  KEY idx_outbox_processing (status,processing_started_at),
  CONSTRAINT chk_outbox_status CHECK ((status in ('PENDING','PROCESSING','PROCESSED','FAILED','DEAD')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
