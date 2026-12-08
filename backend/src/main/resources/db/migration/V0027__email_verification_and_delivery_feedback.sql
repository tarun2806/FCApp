-- Email verification tokens (profile email ownership proof) and per-order
-- delivery feedback tokens (secure expiring post-delivery feedback links).
-- Only SHA-256 hashes of the raw tokens are stored; raw tokens exist only in
-- the emailed URLs.

CREATE TABLE email_verification_tokens (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  email varchar(255) NOT NULL,
  token_hash char(64) NOT NULL,
  expires_at datetime(6) NOT NULL,
  used_at datetime(6) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_email_verification_token_hash (token_hash),
  KEY idx_email_verification_user (user_id),
  CONSTRAINT fk_email_verification_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE order_delivery_feedback (
  id bigint NOT NULL AUTO_INCREMENT,
  order_id bigint NOT NULL,
  user_id bigint NOT NULL,
  token_hash char(64) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  expires_at datetime(6) NOT NULL,
  sent_at datetime(6) DEFAULT NULL,
  used_at datetime(6) DEFAULT NULL,
  rating int DEFAULT NULL,
  comment text,
  last_error varchar(500) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_feedback_order (order_id),
  UNIQUE KEY uk_feedback_token_hash (token_hash),
  KEY idx_feedback_user (user_id),
  CONSTRAINT fk_feedback_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_feedback_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT chk_feedback_status CHECK ((status in ('PENDING','SENT','FAILED','SKIPPED'))),
  CONSTRAINT chk_feedback_rating CHECK ((rating is null or (rating between 1 and 5)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
