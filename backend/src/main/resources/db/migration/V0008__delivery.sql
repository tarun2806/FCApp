-- Reconstructed migration (schema verified against live database).

CREATE TABLE delivery_providers (
  id bigint NOT NULL AUTO_INCREMENT,
  code varchar(30) NOT NULL,
  name varchar(100) NOT NULL,
  is_active tinyint(1) NOT NULL DEFAULT '0',
  priority int NOT NULL DEFAULT '100',
  config_json json DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_delivery_providers_code (code)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE delivery_bookings (
  id bigint NOT NULL AUTO_INCREMENT,
  order_id bigint NOT NULL,
  provider_id bigint NOT NULL,
  provider_booking_id varchar(100) DEFAULT NULL,
  status varchar(30) NOT NULL DEFAULT 'PENDING',
  pickup_store_id bigint DEFAULT NULL,
  delivery_address_snapshot json NOT NULL,
  delivery_fee decimal(12,2) NOT NULL DEFAULT '0.00',
  eta_at datetime(6) DEFAULT NULL,
  failure_reason varchar(255) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  KEY fk_db_store (pickup_store_id),
  KEY idx_db_order (order_id),
  KEY idx_db_provider_booking (provider_id,provider_booking_id),
  CONSTRAINT fk_db_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT fk_db_provider FOREIGN KEY (provider_id) REFERENCES delivery_providers (id),
  CONSTRAINT fk_db_store FOREIGN KEY (pickup_store_id) REFERENCES stores (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE delivery_events (
  id bigint NOT NULL AUTO_INCREMENT,
  booking_id bigint NOT NULL,
  event_type varchar(50) NOT NULL,
  status varchar(30) DEFAULT NULL,
  location_lat decimal(10,7) DEFAULT NULL,
  location_lng decimal(10,7) DEFAULT NULL,
  note varchar(255) DEFAULT NULL,
  occurred_at datetime(6) NOT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_de_booking (booking_id,occurred_at),
  CONSTRAINT fk_de_booking FOREIGN KEY (booking_id) REFERENCES delivery_bookings (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
