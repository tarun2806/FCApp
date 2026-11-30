-- V0005: Carts, cart migration state machine, wishlist, coupons (DATABASE_DESIGN §5–§7)

CREATE TABLE carts (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    store_id    BIGINT       NULL,                                -- resolved outlet; NULL until discovery
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',            -- ACTIVE | CHECKED_OUT | ABANDONED
    expires_at  DATETIME(6)  NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_carts_user UNIQUE (user_id),
    CONSTRAINT fk_carts_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE,
    CONSTRAINT fk_carts_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT chk_carts_status CHECK (status IN ('ACTIVE', 'CHECKED_OUT', 'ABANDONED'))
);

CREATE TABLE cart_items (
    id          BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    cart_id     BIGINT        NOT NULL,
    product_id  BIGINT        NOT NULL,
    variant_id  BIGINT        NULL,
    quantity    DECIMAL(12,3) NOT NULL,
    item_scope  BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    CONSTRAINT uk_cart_items UNIQUE (cart_id, product_id, item_scope),
    CONSTRAINT fk_cart_items_cart     FOREIGN KEY (cart_id)     REFERENCES carts (id),
    CONSTRAINT fk_cart_items_product  FOREIGN KEY (product_id)  REFERENCES products (id),
    CONSTRAINT fk_cart_items_variant  FOREIGN KEY (variant_id)  REFERENCES product_variants (id),
    CONSTRAINT chk_cart_items_qty CHECK (quantity > 0)
);

-- Cart migration: explicit preview -> confirm state machine (ADR-023/024).
CREATE TABLE cart_migrations (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    cart_id         BIGINT       NOT NULL,
    from_store_id   BIGINT       NULL,
    to_store_id     BIGINT       NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PREVIEWED',   -- PREVIEWED | CONFIRMED | CANCELLED | EXPIRED
    preview_token   CHAR(36)     NOT NULL,
    expires_at      DATETIME(6)  NOT NULL,
    confirmed_at    DATETIME(6)  NULL,
    cancelled_at    DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_migration_cart UNIQUE (cart_id),               -- one open migration per cart
    CONSTRAINT uk_migration_token UNIQUE (preview_token),
    CONSTRAINT fk_migration_cart  FOREIGN KEY (cart_id)        REFERENCES carts (id),
    CONSTRAINT fk_migration_from  FOREIGN KEY (from_store_id)  REFERENCES stores (id),
    CONSTRAINT fk_migration_to    FOREIGN KEY (to_store_id)    REFERENCES stores (id),
    CONSTRAINT chk_migration_status CHECK (status IN ('PREVIEWED', 'CONFIRMED', 'CANCELLED', 'EXPIRED'))
);

CREATE TABLE cart_migration_items (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    migration_id    BIGINT        NOT NULL,
    product_id      BIGINT        NOT NULL,
    variant_id      BIGINT        NULL,
    old_quantity    DECIMAL(12,3) NOT NULL,
    new_quantity    DECIMAL(12,3) NOT NULL,
    old_unit_price  DECIMAL(12,2) NOT NULL,
    new_unit_price  DECIMAL(12,2) NULL,                          -- NULL = unavailable at target outlet
    action          VARCHAR(20)   NOT NULL,                      -- KEEP | REDUCE | REMOVE | UNAVAILABLE
    created_at      DATETIME(6)   NOT NULL,
    CONSTRAINT fk_mig_items_migration FOREIGN KEY (migration_id) REFERENCES cart_migrations (id) ON DELETE CASCADE,
    CONSTRAINT fk_mig_items_product  FOREIGN KEY (product_id)   REFERENCES products (id),
    CONSTRAINT fk_mig_items_variant  FOREIGN KEY (variant_id)   REFERENCES product_variants (id) ON DELETE SET NULL,
    CONSTRAINT chk_mig_action CHECK (action IN ('KEEP', 'REDUCE', 'REMOVE', 'UNAVAILABLE'))
);

CREATE TABLE wishlists (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    name       VARCHAR(100) NOT NULL DEFAULT 'My Wishlist',
    is_default BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_wishlists_user UNIQUE (user_id),
    CONSTRAINT fk_wishlists_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE wishlist_items (
    id          BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    wishlist_id BIGINT   NOT NULL,
    product_id  BIGINT   NOT NULL,
    variant_id  BIGINT   NULL,
    item_scope  BIGINT GENERATED ALWAYS AS (IFNULL(variant_id, 0)) STORED,
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_wishlist_items UNIQUE (wishlist_id, product_id, item_scope),
    CONSTRAINT fk_wi_wishlist FOREIGN KEY (wishlist_id) REFERENCES wishlists (id),
    CONSTRAINT fk_wi_product  FOREIGN KEY (product_id)  REFERENCES products (id),
    CONSTRAINT fk_wi_variant  FOREIGN KEY (variant_id)  REFERENCES product_variants (id)
);

CREATE TABLE coupons (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(50)   NOT NULL,
    description     VARCHAR(255)  NULL,
    discount_type   VARCHAR(20)   NOT NULL,                      -- PERCENT | FLAT
    discount_value  DECIMAL(12,2) NOT NULL,
    max_discount    DECIMAL(12,2) NULL,
    min_order_value DECIMAL(12,2) NULL,
    usage_limit     INT           NULL,
    per_user_limit  INT           NULL,
    store_id        BIGINT        NULL,                          -- NULL = all outlets
    starts_at       DATETIME(6)   NULL,
    ends_at         DATETIME(6)   NULL,
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      DATETIME(6)   NOT NULL,
    updated_at      DATETIME(6)   NOT NULL,
    CONSTRAINT uk_coupons_code UNIQUE (code),
    CONSTRAINT fk_coupons_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT chk_coupon_type CHECK (discount_type IN ('PERCENT', 'FLAT')),
    CONSTRAINT chk_coupon_value CHECK (discount_value >= 0)
);
-- coupon_redemptions is created in V0006 after orders exists (FK dependency).
