# Farmers2Customers — Database Design

**Version:** 2.0 (Phase 2) · **Engine:** MySQL 8, InnoDB, `utf8mb4`/`utf8mb4_0900_ai_ci`
**Status:** Implemented — the schema is realized as Flyway migrations V0001–V0020 under `backend/src/main/resources/db/migration/` (the runtime source of truth). This document remains the design rationale; where it diverges from migrations, the migrations win. See `MIGRATION_STRATEGY.md`.

## 0. Global conventions

| Concern | Rule |
|---|---|
| Engine/collation | InnoDB, utf8mb4, `utf8mb4_0900_ai_ci` |
| Time | All `DATETIME(6)` stored **UTC**; business rules (hours, slots) evaluated in `Asia/Kolkata` |
| Money | `DECIMAL(12,2)`, INR only (`currency CHAR(3) DEFAULT 'INR'` where applicable); Java `BigDecimal` |
| Quantities | `DECIMAL(12,3)` (kg/g/piece fractions) |
| Geo | `DECIMAL(10,7)` lat/lng; radius `DECIMAL(5,2)` km |
| IDs | `BIGINT AUTO_INCREMENT` surrogate PKs; natural keys unique where shown |
| Audit columns | `created_at`/`updated_at DATETIME(6) NOT NULL`; `version BIGINT` optimistic lock on mutable aggregates |
| Soft delete | `deleted_at DATETIME(6) NULL` on user-owned mutable data (addresses, coupons); outlets/products use `active`/`status` flags instead (never hard-delete business history) |
| Reserved words | `orders` is a reserved-ish name in MySQL 8 — quoted `` `orders` `` or rename to `customer_orders`; **decision: keep `orders`, always backtick-quote in migrations** |
| JSON columns | `JSON` type for flexible payloads (errors, configs, webhook payloads) |

## 1. Identity & access

### `roles`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| code | VARCHAR(50) NOT NULL | UNIQUE — SUPER_ADMIN, BUSINESS_OWNER, OUTLET_MANAGER, INVENTORY_STAFF, ORDER_STAFF, SUPPORT_STAFF, FINANCE_STAFF, CUSTOMER |
| name | VARCHAR(100) NOT NULL | |
| description | VARCHAR(255) NULL | |

### `users`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| user_type | VARCHAR(20) NOT NULL | CUSTOMER \| STAFF (CHECK) |
| full_name | VARCHAR(150) NULL | required for staff at creation |
| phone | VARCHAR(20) NULL | E.164; UNIQUE; customer login identity |
| phone_verified_at | DATETIME(6) NULL | |
| email | VARCHAR(190) NULL | UNIQUE; staff login identity |
| email_verified_at | DATETIME(6) NULL | |
| password_hash | VARCHAR(255) NULL | BCrypt; staff only |
| status | VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' | ACTIVE \| DISABLED \| DELETED |
| marketing_consent | BOOLEAN NOT NULL DEFAULT FALSE | DPDP consent flag |
| last_login_at | DATETIME(6) NULL | |
| created_at / updated_at / version | | |

Indexes: UNIQUE(phone), UNIQUE(email). CHECK: staff ⇒ email+password_hash NOT NULL (enforced in service; DB CHECK on `user_type='STAFF' OR password_hash IS NULL`).

### `user_roles` — PK(user_id, role_id); FKs → users, roles (CASCADE on user).

### `otp_challenges`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| phone | VARCHAR(20) NOT NULL | INDEX(phone, created_at) |
| purpose | VARCHAR(30) NOT NULL | LOGIN (extensible) |
| code_hash | VARCHAR(255) NOT NULL | never plaintext |
| attempts / max_attempts | INT NOT NULL | |
| expires_at | DATETIME(6) NOT NULL | ≤ now+10min |
| consumed_at | DATETIME(6) NULL | single-use |
| request_ip | VARCHAR(64) NULL | rate-limit/audit |
| created_at | DATETIME(6) NOT NULL | |

### `refresh_tokens`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| user_id | BIGINT NOT NULL FK→users CASCADE | |
| token_hash | CHAR(64) NOT NULL UNIQUE | SHA-256 hex |
| family_id | CHAR(36) NOT NULL | INDEX — rotation chain; reuse ⇒ revoke family |
| expires_at | DATETIME(6) NOT NULL | ~30d |
| revoked_at | DATETIME(6) NULL | |
| replaced_by | BIGINT NULL | rotation link |
| user_agent | VARCHAR(255) NULL | |
| created_at | DATETIME(6) NOT NULL | |

### `consent_records` *(new — DPDP)*
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| user_id | BIGINT NOT NULL FK→users | |
| consent_type | VARCHAR(50) NOT NULL | MARKETING \| TERMS \| PRIVACY |
| granted | BOOLEAN NOT NULL | |
| source | VARCHAR(50) NULL | WEB \| ANDROID \| IOS |
| ip_address | VARCHAR(64) NULL | |
| created_at | DATETIME(6) NOT NULL | append-only |

INDEX(user_id, consent_type, created_at).

### `addresses`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| user_id | BIGINT NOT NULL FK→users CASCADE | INDEX(user_id) |
| label | VARCHAR(50) NULL | Home/Work |
| contact_name / contact_phone | VARCHAR(150)/(20) NOT NULL | delivery contact snapshot source |
| line1 / line2 / landmark / area | VARCHAR | line1 NOT NULL |
| city / state / pincode | NOT NULL | pincode VARCHAR(10) |
| latitude / longitude | DECIMAL(10,7) NULL | geocoded or pin-drop |
| is_default | BOOLEAN NOT NULL DEFAULT FALSE | one default per user (service-enforced) |
| deleted_at | DATETIME(6) NULL | soft delete |
| created_at / updated_at | | |

## 2. Outlets (stores)

### `stores`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | surrogate; `code` is business key |
| code | VARCHAR(20) NOT NULL UNIQUE | OUT-001… |
| name | VARCHAR(150) NOT NULL | |
| address_line / area / city / state / pincode / phone / email | | NULL until confirmed (pending PBD) |
| latitude / longitude | DECIMAL(10,7) NULL | **NULL ⇒ not serviceable** |
| delivery_radius_km | DECIMAL(5,2) NOT NULL | default 5.00, per-outlet |
| status | VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' | ACTIVE \| INACTIVE |
| accepting_orders | BOOLEAN NOT NULL DEFAULT TRUE | temporary closure switch |
| created_at / updated_at / version | | |

### `store_users` — PK(store_id, user_id); FKs CASCADE. Many-to-many staff↔outlet.

### `store_service_areas`
| id PK | store_id FK CASCADE | area_type VARCHAR(20) (PINCODE\|POLYGON) | pincode VARCHAR(10) NULL | polygon_json JSON NULL | is_excluded BOOLEAN DEFAULT FALSE | active BOOLEAN DEFAULT TRUE | created_at |
INDEX(store_id, area_type, active).

### `store_operating_hours` — id PK | store_id NULL FK (NULL=shared default) | day_of_week TINYINT 1–7 | opens_at/closes_at TIME NULL | closed BOOLEAN. UNIQUE(store_scope generated, day_of_week) where store_scope=IFNULL(store_id,0) — same generated-column pattern as store_settings.

### `store_holidays` — id PK | store_id NULL (NULL=all) | date DATE | reason VARCHAR(255). UNIQUE(store_scope, date).

### `delivery_slots` — id PK | store_id NULL (NULL=all) | day_of_week TINYINT NULL (NULL=daily) | starts_at/ends_at TIME | capacity INT NULL (NULL=unlimited) | active BOOLEAN. INDEX(store_id, day_of_week, active).

### `store_settings` — key/value config, global + per-outlet override
| id PK | store_id NULL FK | setting_key VARCHAR(100) | setting_value JSON NULL (**NULL = disabled/unset, never guessed**) | updated_by FK→users NULL | updated_at | store_scope BIGINT GENERATED=IFNULL(store_id,0) STORED | UNIQUE(store_scope, setting_key)
Known keys: MIN_ORDER_VALUE, DELIVERY_CHARGE_RULES, FREE_DELIVERY_THRESHOLD, COD_ENABLED, COD_MAX_ORDER_VALUE, RESERVATION_TTL_MINUTES, SUPPORT_CONTACT.

## 3. Brand

### `brand_settings` — single-row table (id PK, enforce one row via CHECK or app): brand_name, tagline, logo_url, app_icon_url, primary_color, secondary_color, support_phone/email, website_url, meta_title/description, legal_name, gstin, fssai_number, registered_address, invoice_prefix — all pending values NULL; updated_by, updated_at, version.

## 4. Catalogue

### `categories` — id PK | parent_id NULL FK self | name | slug UNIQUE | image_url | sort_order | active | timestamps. Self-referencing tree; depth enforced in service (≤3 levels proposed).

### `tax_classes` — id PK | code UNIQUE | name | rate_percent DECIMAL(5,2) NULL (**NULL = unverified**) | hsn_code | active.

### `products`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | central catalogue — outlet-agnostic |
| category_id | BIGINT NOT NULL FK | |
| tax_class_id | BIGINT NULL FK | |
| sku | VARCHAR(64) NOT NULL UNIQUE | product-level SKU |
| name / slug | VARCHAR(200)/(220) | slug UNIQUE |
| description | TEXT NULL | |
| base_unit | VARCHAR(20) NOT NULL | KG\|G\|PIECE\|BUNCH\|PACKET\|CUSTOM |
| custom_unit_label | VARCHAR(30) NULL | when base_unit=CUSTOM |
| stock_tracking | VARCHAR(20) NOT NULL DEFAULT 'PER_VARIANT' | SHARED\|PER_VARIANT |
| active | BOOLEAN NOT NULL DEFAULT TRUE | |
| created_at/updated_at/version | | |
INDEX: FULLTEXT(name, description); INDEX(category_id, active).

### `product_variants`
| id PK | product_id FK CASCADE | sku VARCHAR(64) UNIQUE | name VARCHAR(100) ("500 g") | unit VARCHAR(20) | unit_quantity DECIMAL(12,3) | base_unit_quantity DECIMAL(12,3) (**units of product base_unit consumed per sale — for SHARED stock**) | sort_order | active | timestamps | INDEX(product_id, active)

### `product_images` — id PK | product_id FK CASCADE | url | storage_key | alt_text | sort_order | created_at. INDEX(product_id, sort_order).

### `product_imports` — id PK | file_name | storage_key | store_id NULL | mode CREATE_ONLY\|UPDATE_EXISTING | status UPLOADED\|VALIDATED\|APPLIED\|FAILED\|CANCELLED | total/valid/error_rows INT | errors_json JSON | uploaded_by/applied_by FK | created_at/applied_at.
Row-level errors kept in `errors_json` (bounded, e.g. first 500 rows) — avoids a per-row table for a low-frequency operation; documented trade-off.

## 5. Outlet catalogue, pricing, inventory

### `store_products` — which products an outlet sells
| id PK | store_id FK | product_id FK | available BOOLEAN DEFAULT TRUE | timestamps | UNIQUE(store_id, product_id)
**This is the ONLY link between central catalogue and outlets for availability; it contains no price/stock** — prevents confusing central vs outlet data.

### `store_product_prices` — effective-dated outlet pricing
| id PK | store_id FK | variant_id FK | mrp DECIMAL(12,2) NULL | selling_price DECIMAL(12,2) NOT NULL | effective_from DATETIME(6) | effective_to DATETIME(6) NULL (**NULL = current**) | created_by FK | created_at | INDEX(store_id, variant_id, effective_to)
Price change = close current row (set effective_to) + insert new — history preserved; orders snapshot anyway.

### `store_inventory`
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| store_id / product_id | FK | |
| variant_id | BIGINT NULL FK | NULL ⇒ SHARED pool (qty in product base_unit); NOT NULL ⇒ PER_VARIANT (qty in variant units) |
| quantity_on_hand | DECIMAL(12,3) NOT NULL DEFAULT 0 | |
| quantity_reserved | DECIMAL(12,3) NOT NULL DEFAULT 0 | |
| low_stock_threshold | DECIMAL(12,3) NULL | |
| updated_at / version | | optimistic lock |
| variant_scope | BIGINT GENERATED = IFNULL(variant_id,0) STORED | enables UNIQUE(store_id, product_id, variant_scope) |
CHECK(quantity_on_hand >= 0 AND quantity_reserved >= 0). **Available = on_hand − reserved (computed, never stored).**

### `stock_movements` — append-only ledger
| id PK | inventory_id FK | store_id FK | movement_type VARCHAR(30) (RECEIPT\|SALE\|ADJUSTMENT\|WASTAGE\|RETURN\|IMPORT\|RESERVATION\|RESERVATION_RELEASE\|RESERVATION_EXPIRE) | quantity_delta DECIMAL(12,3) (signed) | quantity_after DECIMAL(12,3) | reason VARCHAR(255) (**required for ADJUSTMENT/WASTAGE — service-enforced**) | reference_type VARCHAR(30) (ORDER\|IMPORT\|MANUAL) | reference_id BIGINT | performed_by FK→users NULL (NULL=system) | created_at | INDEX(store_id, created_at), INDEX(inventory_id, created_at)

### `stock_reservations`
| id PK | inventory_id FK | order_id FK→orders | quantity DECIMAL(12,3) | status VARCHAR(20) (ACTIVE\|CONSUMED\|RELEASED\|EXPIRED) | expires_at DATETIME(6) | created_at/updated_at | INDEX(status, expires_at) for sweeper; INDEX(order_id)

## 6. Cart & wishlist

### `carts` — one per user
| id PK | user_id NOT NULL UNIQUE FK→users CASCADE | store_id NULL FK (**browsing outlet**) | address_id NULL FK→addresses ON DELETE SET NULL | timestamps
Guest carts deferred (P2): `user_id` NOT NULL until guest-cart phase.

### `cart_items` — id PK | cart_id FK CASCADE | variant_id FK | quantity DECIMAL(12,3) | timestamps | UNIQUE(cart_id, variant_id). Prices are NOT stored — always resolved live from `store_product_prices` for `carts.store_id`.

### `cart_migrations` *(new)*
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| cart_id | BIGINT NOT NULL FK→carts | |
| from_store_id / to_store_id | BIGINT NULL FK→stores | to_store NULL until discovery picks |
| status | VARCHAR(20) NOT NULL | PREVIEWED → CONFIRMED \| CANCELLED \| EXPIRED \| SUPERSEDED |
| preview_json | JSON NULL | full diff snapshot shown to customer |
| expires_at | DATETIME(6) NOT NULL | preview validity (~10 min) |
| confirmed_at | DATETIME(6) NULL | |
| idempotency_key | VARCHAR(64) NULL | UNIQUE(cart_id, idempotency_key) — prevents double-confirm |
| created_at | DATETIME(6) NOT NULL | |
INDEX(cart_id, status).

### `cart_migration_items` *(new)* — per-item diff rows
| id PK | migration_id FK CASCADE | variant_id FK | action VARCHAR(20) (RETAINED\|UNAVAILABLE\|QTY_REDUCED\|REPRICED\|REMOVED) | old_quantity/new_quantity DECIMAL(12,3) | old_unit_price/new_unit_price DECIMAL(12,2) | reason VARCHAR(255) NULL

### `wishlists` — id PK | user_id UNIQUE FK CASCADE | created_at.
### `wishlist_items` — id PK | wishlist_id FK CASCADE | product_id FK | UNIQUE(wishlist_id, product_id).

## 7. Orders

### `orders` (quote as `` `orders` ``)
| Col | Type | Notes |
|---|---|---|
| id | BIGINT PK AI | |
| order_number | VARCHAR(30) NOT NULL UNIQUE | human-friendly, e.g. F2C-2026-000123 |
| user_id | BIGINT NOT NULL FK | customer |
| store_id | BIGINT NOT NULL FK | **fulfilment outlet — exactly one** |
| status | VARCHAR(30) NOT NULL | state machine (see er-diagram) |
| payment_method | VARCHAR(20) NOT NULL | ONLINE\|COD |
| payment_status | VARCHAR(20) NOT NULL | PENDING\|PAID\|FAILED\|REFUNDED\|PARTIALLY_REFUNDED\|COD_PENDING\|COD_COLLECTED |
| delivery_mode | VARCHAR(20) NOT NULL | ON_DEMAND\|SCHEDULED |
| delivery_slot_start/end | DATETIME(6) NULL | scheduled mode |
| delivery contact/address/pincode/lat/lng | NOT NULL snapshot fields | survives address edits/deletion |
| distance_km | DECIMAL(6,2) NULL | |
| items_subtotal / discount_total / delivery_charge / tax_total / grand_total | DECIMAL(12,2) | NOT NULL, defaults 0 where apt |
| coupon_id | BIGINT NULL FK | |
| customer_note / cancelled_reason | VARCHAR | |
| idempotency_key | VARCHAR(64) NULL | UNIQUE(user_id, idempotency_key) |
| placed_at | DATETIME(6) NOT NULL | business time UTC |
| created_at/updated_at/version | | |
INDEX(store_id, status, placed_at); INDEX(user_id, placed_at); INDEX(status, placed_at) for ops.

### `order_items` — immutable commercial snapshot
| id PK | order_id FK CASCADE | product_id FK (reference only) | variant_id FK | **snapshot:** product_name, variant_name, sku, unit, unit_price, mrp, quantity, packed_quantity NULL, tax_rate_percent NULL, tax_amount, **discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0** *(new — preserves per-line discounts)*, line_total | fulfilment_status VARCHAR(20) DEFAULT 'PENDING' (PENDING\|PACKED\|UNAVAILABLE\|SUBSTITUTED)
No price/name columns are ever updated after insert — catalogue edits cannot rewrite history.

### `order_status_history` — id PK | order_id FK CASCADE | from_status NULL | to_status NOT NULL | note | changed_by FK NULL (NULL=system/webhook) | source VARCHAR(30) (CUSTOMER\|STAFF\|SYSTEM\|PAYMENT_WEBHOOK\|DELIVERY_WEBHOOK) | created_at | INDEX(order_id, created_at). Append-only.

### `coupon_redemptions` — id PK | coupon_id FK | user_id FK | order_id FK UNIQUE(order_id) | discount_amount | created_at.

## 8. Payments & refunds

### `payments` — id PK | order_id FK | method ONLINE\|COD | gateway VARCHAR(30) NULL (RAZORPAY) | gateway_order_id VARCHAR(100) NULL | amount DECIMAL(12,2) | currency CHAR(3) 'INR' | status VARCHAR(20) (CREATED\|AUTHORIZED\|CAPTURED\|FAILED\|COD_PENDING\|COD_COLLECTED\|COD_REMITTED) | timestamps/version | UNIQUE(gateway, gateway_order_id) — NULLs allowed for COD (MySQL UNIQUE permits multiple NULLs) | INDEX(order_id).

### `payment_transactions` — id PK | payment_id FK | transaction_type (AUTHORIZE\|CAPTURE\|FAIL\|REFUND\|COD_COLLECT\|COD_REMIT) | gateway_payment_id | amount | status | raw_response JSON | created_at | INDEX(gateway_payment_id), INDEX(payment_id).

### `refunds` — id PK | order_id FK | payment_id NULL FK | amount | reason NOT NULL | status (REQUESTED\|APPROVED\|PROCESSING\|COMPLETED\|REJECTED\|FAILED) | refund_channel (GATEWAY\|UPI\|BANK\|STORE_CREDIT) | gateway_refund_id | requested_by/approved_by FK | timestamps | INDEX(order_id), INDEX(status).

### `webhook_events` — dedup + audit for ALL provider webhooks
| id PK | source VARCHAR(30) (RAZORPAY\|<provider code>) | event_id VARCHAR(150) | event_type VARCHAR(100) | payload JSON | status (RECEIVED\|PROCESSED\|FAILED\|IGNORED) | error VARCHAR(1000) | received_at | processed_at | UNIQUE(source, event_id)
Insert-first-then-process gives idempotency; failed rows retryable.

## 9. Delivery

### `delivery_providers` — id PK | code UNIQUE (SHIPROCKET_QUICK\|SHADOWFAX\|PORTER_ENTERPRISE) | name | enabled BOOLEAN DEFAULT FALSE | priority INT | config_json JSON (**non-secret only**) | timestamps.

### `delivery_bookings` — id PK | order_id FK | provider_id FK | store_id FK (pickup outlet) | provider_booking_id | status (QUOTED\|REQUESTED\|RIDER_ASSIGNED\|PICKED_UP\|DELIVERED\|CANCELLED\|FAILED) | quoted_amount/final_amount/cod_amount | rider_name/phone | tracking_url | eta_at | attempt INT | failure_reason | timestamps/version | INDEX(provider_id, provider_booking_id), INDEX(order_id), INDEX(store_id, status).

### `delivery_events` — id PK | booking_id FK | event_type | payload JSON | occurred_at | created_at | INDEX(booking_id, occurred_at). Append-only.

## 10. Promotions

### `coupons` — id PK | code UNIQUE | description | discount_type (PERCENT\|FLAT\|FREE_DELIVERY) | discount_value | max_discount NULL | min_order_value NULL | store_id NULL FK (**NULL = all outlets**) | category_id NULL FK | starts_at/ends_at | total_usage_limit/per_user_limit INT NULL | active | timestamps | INDEX(store_id, active, starts_at).

## 11. Engagement & support

### `notifications` — id PK | user_id FK CASCADE | channel (PUSH\|SMS\|EMAIL\|IN_APP) | title/body | data_json | status (PENDING\|SENT\|FAILED\|READ) | sent_at/read_at | created_at | INDEX(user_id, created_at), INDEX(status, created_at) for retry job.

### `device_tokens` — id PK | user_id FK CASCADE | platform (ANDROID\|IOS\|WEB) | token VARCHAR(500) | timestamps | UNIQUE(user_id, platform, token).

### `support_tickets` — id PK | user_id FK | order_id NULL FK | store_id NULL FK | category | subject | description | status (OPEN\|IN_PROGRESS\|RESOLVED\|CLOSED) | assigned_to FK NULL | timestamps | INDEX(user_id), INDEX(store_id, status), INDEX(assigned_to, status).

### `support_ticket_messages` *(new)* — id PK | ticket_id FK CASCADE | sender_id FK→users | sender_type (CUSTOMER\|STAFF) | body TEXT | created_at | INDEX(ticket_id, created_at). Threaded conversation.

### `reviews` — id PK | user_id FK | product_id FK | order_id NULL FK | rating TINYINT CHECK 1–5 | comment | status (PENDING\|PUBLISHED\|REJECTED) | created_at | UNIQUE(user_id, product_id, order_id) — note: MySQL UNIQUE treats NULL order_id as distinct; service enforces one review per (user,product) when order_id NULL. Deferred feature (P3).

## 12. Audit

### `audit_logs` — id PK | actor_id NULL | actor_type (CUSTOMER\|STAFF\|SYSTEM) | action VARCHAR(100) | entity_type/entity_id | store_id NULL | details JSON | ip_address | created_at | INDEXes on entity, actor, store. Append-only; written by `common` audit aspect for sensitive mutations (auth events, price changes, adjustments, refunds, role changes, settings).

## 13. Multi-outlet integrity rules (enforced in DB + service)

1. `orders.store_id NOT NULL` → every order has exactly one outlet; no split.
2. Outlet-scoped writes always carry `store_id`; service layer validates against `store_users`.
3. `store_product_prices`/`store_inventory` keyed by `(store_id, variant/product)` — central catalogue rows never carry price/stock.
4. Order items snapshot all commercial fields; FK references are informational only.
5. Price changes close+insert rows; inventory changes only via `stock_movements`-logged operations.
6. Future outlets = new `stores` row + assignments — zero schema change.

## 14. Data retention & integrity

- Orders/payments/refunds/movements/status history/audit: **retain indefinitely** (legal/accounting).
- `otp_challenges`, expired `stock_reservations`, processed `webhook_events` payloads, `refresh_tokens` expired: purge >90 days (job).
- `notifications` READ/SENT >180 days purge; FAILED retained for debugging.
- `cart_migrations` EXPIRED/CANCELLED >30 days purge.
- `product_imports` files purged per cleanup job; rows retained as history.
- FK strategy: business history uses RESTRICT/NO ACTION (never cascade-delete orders/payments); user-owned disposable data CASCADE.
- Backups: RDS automated snapshots + PITR; restore tested per MIGRATION_STRATEGY.
