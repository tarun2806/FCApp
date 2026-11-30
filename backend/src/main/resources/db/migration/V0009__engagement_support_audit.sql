-- Reconstructed migration (schema verified against live database).

CREATE TABLE notifications (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint DEFAULT NULL,
  type varchar(50) NOT NULL,
  channel varchar(20) NOT NULL,
  title varchar(200) DEFAULT NULL,
  body text,
  data_json json DEFAULT NULL,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  scheduled_at datetime(6) DEFAULT NULL,
  sent_at datetime(6) DEFAULT NULL,
  read_at datetime(6) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_notif_user (user_id,created_at),
  KEY idx_notif_pending (status,scheduled_at),
  CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE device_tokens (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  platform varchar(10) NOT NULL,
  token varchar(500) NOT NULL,
  is_active tinyint(1) NOT NULL DEFAULT '1',
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_token (user_id,platform,token),
  CONSTRAINT fk_device_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE support_tickets (
  id bigint NOT NULL AUTO_INCREMENT,
  ticket_number varchar(30) NOT NULL,
  user_id bigint NOT NULL,
  order_id bigint DEFAULT NULL,
  subject varchar(200) NOT NULL,
  category varchar(20) NOT NULL DEFAULT 'OTHER',
  status varchar(20) NOT NULL DEFAULT 'OPEN',
  priority varchar(10) NOT NULL DEFAULT 'NORMAL',
  assigned_to bigint DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  resolved_at datetime(6) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tickets_number (ticket_number),
  KEY fk_tickets_order (order_id),
  KEY fk_tickets_assignee (assigned_to),
  KEY idx_tickets_user (user_id,created_at),
  KEY idx_tickets_status (status,created_at),
  CONSTRAINT fk_tickets_assignee FOREIGN KEY (assigned_to) REFERENCES users (id),
  CONSTRAINT fk_tickets_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_tickets_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE support_ticket_messages (
  id bigint NOT NULL AUTO_INCREMENT,
  ticket_id bigint NOT NULL,
  sender_id bigint DEFAULT NULL,
  is_staff tinyint(1) NOT NULL DEFAULT '0',
  body text NOT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY fk_stm_sender (sender_id),
  KEY idx_stm_ticket (ticket_id,created_at),
  CONSTRAINT fk_stm_sender FOREIGN KEY (sender_id) REFERENCES users (id),
  CONSTRAINT fk_stm_ticket FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE audit_logs (
  id bigint NOT NULL AUTO_INCREMENT,
  actor_id bigint DEFAULT NULL,
  actor_type varchar(20) NOT NULL DEFAULT 'USER',
  action varchar(100) NOT NULL,
  entity_type varchar(50) DEFAULT NULL,
  entity_id varchar(50) DEFAULT NULL,
  store_id bigint DEFAULT NULL,
  ip_address varchar(64) DEFAULT NULL,
  user_agent varchar(255) DEFAULT NULL,
  details_json json DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_entity (entity_type,entity_id,created_at),
  KEY idx_audit_actor (actor_id,created_at),
  KEY idx_audit_store (store_id,created_at),
  CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES users (id),
  CONSTRAINT fk_audit_store FOREIGN KEY (store_id) REFERENCES stores (id)
) ENGINE=InnoDB AUTO_INCREMENT=180 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE reviews (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  order_id bigint DEFAULT NULL,
  product_id bigint NOT NULL,
  rating tinyint NOT NULL,
  comment text,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_reviews_user_product_order (user_id,product_id,order_id),
  KEY fk_reviews_order (order_id),
  KEY fk_reviews_product (product_id),
  CONSTRAINT fk_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_reviews_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT fk_reviews_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT chk_reviews_rating CHECK ((rating between 1 and 5))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
