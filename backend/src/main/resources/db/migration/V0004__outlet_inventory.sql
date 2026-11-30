-- V0004: Outlet-scoped availability, pricing, inventory, stock movements, reservations
-- (DATABASE_DESIGN §4). Outlet-specific data is always keyed by store_id and
-- never confused with the central catalogue.

CREATE TABLE store_products (
    id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id            BIGINT       NOT NULL,
    product_id          BIGINT       NOT NULL,
    variant_id          BIGINT       NULL,
    is_offered          BOOLEAN      NOT NULL DEFAULT FALSE,
    is_featured         BOOLEAN      NOT NULL DEFAULT FALSE,
    availability_status VARCHAR(20)  NOT NULL DEFAULT 'INACTIVE', -- IN_STOCK | LOW_STOCK | OUT_OF_STOCK | NOT_OFFERED | INACTIVE
    variant_scope       BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    created_at          DATETIME(6)  NOT NULL,
    updated_at          DATETIME(6)  NOT NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_store_products UNIQUE (store_id, product_id, variant_scope),
    CONSTRAINT fk_store_products_store   FOREIGN KEY (store_id)   REFERENCES stores (id),
    CONSTRAINT fk_store_products_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_store_products_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    INDEX idx_store_products_store (store_id, is_offered)
);

CREATE TABLE store_product_prices (
    id          BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id    BIGINT        NOT NULL,
    product_id  BIGINT        NOT NULL,
    variant_id  BIGINT        NULL,
    price       DECIMAL(12,2) NOT NULL,
    compare_at  DECIMAL(12,2) NULL,
    currency    CHAR(3)       NOT NULL DEFAULT 'INR',
    effective_from DATE      NOT NULL,
    effective_to   DATE      NULL,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_spp_store   FOREIGN KEY (store_id)   REFERENCES stores (id),
    CONSTRAINT fk_spp_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_spp_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id) ON DELETE CASCADE,
    CONSTRAINT chk_spp_price  CHECK (price >= 0),
    CONSTRAINT chk_spp_dates  CHECK (effective_to IS NULL OR effective_to >= effective_from),
    INDEX idx_spp_lookup (store_id, product_id, variant_id, effective_from)
);

CREATE TABLE store_inventory (
    id                 BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id           BIGINT       NOT NULL,
    product_id         BIGINT       NOT NULL,
    variant_id         BIGINT       NULL,
    quantity_on_hand   DECIMAL(12,3) NOT NULL DEFAULT 0,          -- weight items may be fractional
    quantity_reserved  DECIMAL(12,3) NOT NULL DEFAULT 0,
    low_stock_threshold DECIMAL(12,3) NOT NULL DEFAULT 0,
    updated_at         DATETIME(6)  NOT NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    stock_scope        BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    CONSTRAINT uk_store_inventory UNIQUE (store_id, product_id, stock_scope),
    CONSTRAINT fk_inv_store   FOREIGN KEY (store_id)   REFERENCES stores (id),
    CONSTRAINT fk_inv_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_inv_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT chk_inv_qty    CHECK (quantity_on_hand >= 0 AND quantity_reserved >= 0),
    CONSTRAINT chk_inv_reserved CHECK (quantity_reserved <= quantity_on_hand)
);

CREATE TABLE stock_movements (
    id           BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id     BIGINT        NOT NULL,
    product_id   BIGINT        NOT NULL,
    variant_id   BIGINT        NULL,
    movement_type VARCHAR(30)  NOT NULL,           -- RECEIPT | SALE | RESERVE | RELEASE | ADJUSTMENT | WASTE | RETURN
    quantity     DECIMAL(12,3) NOT NULL,           -- signed delta of quantity_on_hand / reserved context
    quantity_on_hand_after   DECIMAL(12,3) NOT NULL,
    quantity_reserved_after  DECIMAL(12,3) NOT NULL,
    reference_type VARCHAR(30) NULL,               -- ORDER | RESERVATION | MANUAL | IMPORT
    reference_id   BIGINT      NULL,
    reason         VARCHAR(255) NULL,
    created_by     BIGINT      NULL,
    created_at     DATETIME(6) NOT NULL,
    CONSTRAINT fk_sm_store   FOREIGN KEY (store_id)   REFERENCES stores (id),
    CONSTRAINT fk_sm_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_sm_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id) ON DELETE SET NULL,
    CONSTRAINT fk_sm_user    FOREIGN KEY (created_by) REFERENCES users (id),
    INDEX idx_sm_store_product (store_id, product_id, created_at)
);

CREATE TABLE stock_reservations (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_id        BIGINT        NOT NULL,
    product_id      BIGINT        NOT NULL,
    variant_id      BIGINT        NULL,
    quantity        DECIMAL(12,3) NOT NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE | CONSUMED | RELEASED | EXPIRED
    reference_type  VARCHAR(30)   NOT NULL,                   -- CART | ORDER
    reference_id    BIGINT        NOT NULL,
    expires_at      DATETIME(6)   NOT NULL,
    consumed_at     DATETIME(6)   NULL,
    released_at     DATETIME(6)   NULL,
    created_at      DATETIME(6)   NOT NULL,
    updated_at      DATETIME(6)   NOT NULL,
    version         BIGINT        NOT NULL DEFAULT 0,
    res_scope       BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    CONSTRAINT uk_reservation_ref UNIQUE (store_id, product_id, res_scope, reference_type, reference_id),
    CONSTRAINT fk_res_store   FOREIGN KEY (store_id)   REFERENCES stores (id),
    CONSTRAINT fk_res_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_res_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id),
    CONSTRAINT chk_res_status CHECK (status IN ('ACTIVE', 'CONSUMED', 'RELEASED', 'EXPIRED')),
    INDEX idx_res_expiry (status, expires_at)
);
