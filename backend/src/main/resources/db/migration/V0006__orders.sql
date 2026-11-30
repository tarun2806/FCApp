-- V0006: Orders, order items (historical snapshots), status history,
-- coupon redemptions (DATABASE_DESIGN §8). Every order belongs to exactly
-- one outlet (store_id NOT NULL) and snapshots catalogue data so historical
-- orders survive catalogue changes.

CREATE TABLE orders (
    id                 BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_number       VARCHAR(30)   NOT NULL,
    user_id            BIGINT        NOT NULL,
    store_id           BIGINT        NOT NULL,
    status             VARCHAR(30)   NOT NULL DEFAULT 'PLACED',
    -- status: PLACED | CONFIRMED | PICKING | PACKED | READY_FOR_DISPATCH |
    --         OUT_FOR_DELIVERY | DELIVERED | CANCELLED | FAILED
    address_snapshot   JSON          NOT NULL,
    contact_name       VARCHAR(150)  NOT NULL,
    contact_phone      VARCHAR(20)   NOT NULL,
    subtotal           DECIMAL(12,2) NOT NULL,
    discount_amount    DECIMAL(12,2) NOT NULL DEFAULT 0,
    delivery_fee       DECIMAL(12,2) NOT NULL DEFAULT 0,
    tax_amount         DECIMAL(12,2) NOT NULL DEFAULT 0,
    total_amount       DECIMAL(12,2) NOT NULL,
    currency           CHAR(3)       NOT NULL DEFAULT 'INR',
    coupon_id          BIGINT        NULL,
    delivery_slot_id   BIGINT        NULL,
    scheduled_for      DATETIME(6)   NULL,
    idempotency_key    VARCHAR(100)  NULL,
    placed_at          DATETIME(6)   NOT NULL,
    confirmed_at       DATETIME(6)   NULL,
    delivered_at       DATETIME(6)   NULL,
    cancelled_at       DATETIME(6)   NULL,
    cancel_reason      VARCHAR(255)  NULL,
    created_at         DATETIME(6)   NOT NULL,
    updated_at         DATETIME(6)   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_orders_number UNIQUE (order_number),
    CONSTRAINT uk_orders_idempotency UNIQUE (idempotency_key),
    CONSTRAINT fk_orders_user   FOREIGN KEY (user_id)   REFERENCES users (id),
    CONSTRAINT fk_orders_store  FOREIGN KEY (store_id)  REFERENCES stores (id),
    CONSTRAINT fk_orders_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_orders_slot   FOREIGN KEY (delivery_slot_id) REFERENCES delivery_slots (id),
    CONSTRAINT chk_orders_amounts CHECK (subtotal >= 0 AND total_amount >= 0 AND discount_amount >= 0),
    INDEX idx_orders_user (user_id, placed_at),
    INDEX idx_orders_store_status (store_id, status),
    INDEX idx_orders_status_placed (status, placed_at)
);

CREATE TABLE order_items (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id         BIGINT        NOT NULL,
    product_id       BIGINT        NOT NULL,
    variant_id       BIGINT        NULL,
    product_name     VARCHAR(200)  NOT NULL,          -- snapshot
    variant_name     VARCHAR(150)  NULL,              -- snapshot
    sku              VARCHAR(100)  NOT NULL,          -- snapshot
    unit_price       DECIMAL(12,2) NOT NULL,          -- snapshot
    quantity         DECIMAL(12,3) NOT NULL,
    line_total       DECIMAL(12,2) NOT NULL,          -- snapshot
    discount_amount  DECIMAL(12,2) NOT NULL DEFAULT 0,
    tax_rate         DECIMAL(5,2)  NULL,              -- snapshot
    tax_amount       DECIMAL(12,2) NOT NULL DEFAULT 0,
    item_scope       BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    created_at       DATETIME(6)   NOT NULL,
    CONSTRAINT uk_order_items UNIQUE (order_id, product_id, item_scope),
    CONSTRAINT fk_oi_order    FOREIGN KEY (order_id)    REFERENCES orders (id),
    CONSTRAINT fk_oi_product  FOREIGN KEY (product_id)  REFERENCES products (id),
    CONSTRAINT fk_oi_variant  FOREIGN KEY (variant_id)  REFERENCES product_variants (id),
    CONSTRAINT chk_oi_qty CHECK (quantity > 0)
);

CREATE TABLE order_status_history (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id    BIGINT       NOT NULL,
    from_status VARCHAR(30)  NULL,
    to_status   VARCHAR(30)  NOT NULL,
    changed_by  BIGINT       NULL,                     -- staff user; NULL = system/customer
    note        VARCHAR(255) NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_osh_order FOREIGN KEY (order_id)  REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_osh_user  FOREIGN KEY (changed_by) REFERENCES users (id),
    INDEX idx_osh_order (order_id, created_at)
);

CREATE TABLE coupon_redemptions (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    coupon_id        BIGINT        NOT NULL,
    user_id          BIGINT        NOT NULL,
    order_id         BIGINT        NOT NULL,
    discount_amount  DECIMAL(12,2) NOT NULL,
    created_at       DATETIME(6)   NOT NULL,
    CONSTRAINT fk_cr_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id),
    CONSTRAINT fk_cr_user   FOREIGN KEY (user_id)   REFERENCES users (id),
    CONSTRAINT fk_cr_order  FOREIGN KEY (order_id)  REFERENCES orders (id),
    INDEX idx_cr_coupon (coupon_id),
    INDEX idx_cr_user (user_id)
);
