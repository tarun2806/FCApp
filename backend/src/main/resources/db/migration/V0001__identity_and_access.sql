-- Reconstructed migration (schema verified against live database).

CREATE TABLE users (
  id bigint NOT NULL AUTO_INCREMENT,
  user_type varchar(20) NOT NULL,
  full_name varchar(150) DEFAULT NULL,
  phone varchar(20) DEFAULT NULL,
  phone_verified_at datetime(6) DEFAULT NULL,
  email varchar(190) DEFAULT NULL,
  email_verified_at datetime(6) DEFAULT NULL,
  password_hash varchar(255) DEFAULT NULL,
  status varchar(20) NOT NULL DEFAULT 'ACTIVE',
  marketing_consent tinyint(1) NOT NULL DEFAULT '0',
  last_login_at datetime(6) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  notify_order_updates tinyint(1) NOT NULL DEFAULT '1',
  notify_delivery_updates tinyint(1) NOT NULL DEFAULT '1',
  notify_payment_updates tinyint(1) NOT NULL DEFAULT '1',
  notify_refund_updates tinyint(1) NOT NULL DEFAULT '1',
  notify_promotions tinyint(1) NOT NULL DEFAULT '0',
  notify_new_products tinyint(1) NOT NULL DEFAULT '0',
  notify_announcements tinyint(1) NOT NULL DEFAULT '1',
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_phone (phone),
  UNIQUE KEY uk_users_email (email),
  CONSTRAINT chk_users_staff_creds CHECK (((user_type = _utf8mb4'STAFF') or (password_hash is null))),
  CONSTRAINT chk_users_type CHECK ((user_type in (_utf8mb4'CUSTOMER',_utf8mb4'STAFF')))
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE roles (
  id bigint NOT NULL AUTO_INCREMENT,
  code varchar(50) NOT NULL,
  name varchar(100) NOT NULL,
  description varchar(255) DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_roles_code (code)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE user_roles (
  user_id bigint NOT NULL,
  role_id bigint NOT NULL,
  PRIMARY KEY (user_id,role_id),
  KEY fk_user_roles_role (role_id),
  CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id),
  CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE otp_challenges (
  id bigint NOT NULL AUTO_INCREMENT,
  identifier varchar(190) NOT NULL,
  channel varchar(10) NOT NULL DEFAULT 'SMS',
  purpose varchar(30) NOT NULL DEFAULT 'LOGIN',
  code_hash varchar(255) NOT NULL,
  attempts int NOT NULL DEFAULT '0',
  max_attempts int NOT NULL,
  expires_at datetime(6) NOT NULL,
  consumed_at datetime(6) DEFAULT NULL,
  request_ip varchar(64) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_otp_identifier_channel (identifier,channel,purpose,created_at)
) ENGINE=InnoDB AUTO_INCREMENT=16 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE refresh_tokens (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  token_hash char(64) NOT NULL,
  family_id char(36) NOT NULL,
  expires_at datetime(6) NOT NULL,
  revoked_at datetime(6) DEFAULT NULL,
  replaced_by bigint DEFAULT NULL,
  user_agent varchar(255) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_refresh_token_hash (token_hash),
  KEY fk_refresh_tokens_user (user_id),
  KEY idx_refresh_family (family_id),
  CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=131 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE addresses (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  label varchar(50) DEFAULT NULL,
  contact_name varchar(150) NOT NULL,
  contact_phone varchar(20) NOT NULL,
  line1 varchar(255) NOT NULL,
  line2 varchar(255) DEFAULT NULL,
  landmark varchar(255) DEFAULT NULL,
  area varchar(150) DEFAULT NULL,
  city varchar(100) NOT NULL,
  state varchar(100) NOT NULL,
  pincode varchar(10) NOT NULL,
  latitude decimal(10,7) DEFAULT NULL,
  longitude decimal(10,7) DEFAULT NULL,
  is_default tinyint(1) NOT NULL DEFAULT '0',
  deleted_at datetime(6) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_addresses_user (user_id),
  CONSTRAINT fk_addresses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE consent_records (
  id bigint NOT NULL AUTO_INCREMENT,
  user_id bigint NOT NULL,
  consent_type varchar(50) NOT NULL,
  granted tinyint(1) NOT NULL,
  source varchar(50) DEFAULT NULL,
  ip_address varchar(64) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_consent_user (user_id,consent_type,created_at),
  CONSTRAINT fk_consent_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
