-- V0002: Stores, outlet scoping, serviceability, settings, brand (DATABASE_DESIGN §2)

CREATE TABLE stores (
    id             BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code           VARCHAR(20)  NOT NULL,
    name           VARCHAR(150) NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',       -- DRAFT | ACTIVE | PAUSED | CLOSED
    address_line1  VARCHAR(255) NULL,
    address_line2  VARCHAR(255) NULL,
    area           VARCHAR(150) NULL,
    city           VARCHAR(100) NOT NULL,
    state          VARCHAR(100) NULL,
    pincode        VARCHAR(10)  NULL,
    latitude       DECIMAL(10,7) NULL,
    longitude      DECIMAL(10,7) NULL,
    phone          VARCHAR(20)  NULL,
    accepts_orders BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_stores_code UNIQUE (code),
    CONSTRAINT chk_stores_status CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'CLOSED'))
);

CREATE TABLE store_users (
    store_id BIGINT NOT NULL,
    user_id  BIGINT NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (store_id, user_id),
    CONSTRAINT fk_store_users_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_store_users_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE
);

CREATE TABLE store_service_areas (
    id          BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id    BIGINT        NOT NULL,
    name        VARCHAR(150)  NULL,
    pincode     VARCHAR(10)   NULL,
    latitude    DECIMAL(10,7) NULL,
    longitude   DECIMAL(10,7) NULL,
    radius_km   DECIMAL(5,2)  NULL,
    is_active   BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_service_area_store FOREIGN KEY (store_id) REFERENCES stores (id),
    INDEX idx_service_area_store (store_id)
);

CREATE TABLE store_operating_hours (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id   BIGINT       NOT NULL,
    day_of_week TINYINT     NOT NULL,                          -- 0=Sun..6=Sat
    open_time  TIME         NOT NULL,
    close_time TIME         NOT NULL,
    is_closed  BOOLEAN      NOT NULL DEFAULT FALSE,
    store_scope BIGINT GENERATED ALWAYS AS (store_id) STORED,
    CONSTRAINT uk_store_hours_day UNIQUE (store_scope, day_of_week),
    CONSTRAINT fk_store_hours_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT chk_hours_dow CHECK (day_of_week BETWEEN 0 AND 6),
    CONSTRAINT chk_hours_time CHECK (close_time > open_time)
);

CREATE TABLE store_holidays (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id   BIGINT      NOT NULL,
    holiday_date DATE      NOT NULL,
    reason     VARCHAR(150) NULL,
    store_scope BIGINT GENERATED ALWAYS AS (store_id) STORED,
    CONSTRAINT uk_store_holiday UNIQUE (store_scope, holiday_date),
    CONSTRAINT fk_store_holiday_store FOREIGN KEY (store_id) REFERENCES stores (id)
);

CREATE TABLE delivery_slots (
    id         BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id   BIGINT        NOT NULL,
    slot_name  VARCHAR(50)   NOT NULL,
    start_time TIME          NOT NULL,
    end_time   TIME          NOT NULL,
    is_active  BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at DATETIME(6)   NOT NULL,
    updated_at DATETIME(6)   NOT NULL,
    CONSTRAINT fk_slot_store FOREIGN KEY (store_id) REFERENCES stores (id),
    INDEX idx_slot_store (store_id)
);

CREATE TABLE store_settings (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id        BIGINT       NULL,
    setting_key     VARCHAR(100) NOT NULL,
    setting_value   VARCHAR(500) NOT NULL,
    store_scope     BIGINT GENERATED ALWAYS AS (IFNULL(store_id, 0)) STORED,
    updated_at      DATETIME(6)  NOT NULL,
    CONSTRAINT uk_store_settings UNIQUE (store_scope, setting_key),
    CONSTRAINT fk_store_settings_store FOREIGN KEY (store_id) REFERENCES stores (id)
);

CREATE TABLE brand_settings (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    setting_key   VARCHAR(100) NOT NULL,
    setting_value VARCHAR(500) NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    CONSTRAINT uk_brand_settings_key UNIQUE (setting_key)
);
