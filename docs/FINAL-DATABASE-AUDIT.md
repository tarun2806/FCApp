# Final Database Audit Report

## 1. Schema Source of Truth
- **Flyway Migrations**: `backend/src/main/resources/db/migration/V0001__identity_and_access.sql` through `V0039__product_rich_metadata.sql` (39 sequential forward-only migrations).
- **JPA Validation**: `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.open-in-view=false`, `hibernate.jdbc.time_zone=UTC`.

## 2. Verified Schema Properties
- **Decimal Precision**: Money/prices/fees/discounts/refunds use `DECIMAL(12,2)`; quantities/inventory/reservations use `DECIMAL(12,3)`; coordinates use `DECIMAL(10,7)`; radius/tax rates use `DECIMAL(5,2)`.
- **Timestamps**: `DATETIME(6)` in UTC across all tables.
- **Outlet Scoping**: MySQL `GENERATED ALWAYS AS (IFNULL(..., 0)) STORED` scope columns enforce unique keys across nullable `store_id`/`variant_id` on `store_operating_hours`, `store_holidays`, `store_settings`, `store_products`, `store_inventory`, `stock_reservations`, `cart_items`, `wishlist_items`, and `order_items`.
- **Integrity & Concurrency**:
  - `store_inventory` enforces `CHECK (quantity_on_hand >= 0 AND quantity_reserved >= 0)` and `CHECK (quantity_reserved <= quantity_on_hand)`.
  - `stock_reservations` tracks `ACTIVE | CONSUMED | RELEASED | EXPIRED` (`uk_reservation_ref`, `idx_res_expiry`).
  - `V0035__schema_hardening_and_spatial_indexes.sql` enforces `SPATIAL INDEX idx_store_service_areas_polygon` (`SRID 4326`) and covering lookup indexes (`idx_store_inventory_lookup`, `idx_store_product_prices_active`, `idx_store_products_active`).
  - `V0038__event_outbox.sql` provides `event_outbox` (`uk_event_outbox_event_id`, `idx_outbox_pending`, `idx_outbox_processing`).

## 3. Observations & Non-Breaking Gaps
- **No-op placeholder migrations**: `V0011`, `V0016`, `V0018`, `V0019` (superseded by `V0023`), `V0020`, `V0022` remain in history for checksum continuity and must not be edited.
- **Missing optional FKs to `users(id)`**: `stores.operating_changed_by` (`V0029`), `stores.location_confirmed_by` (`V0034`), `delivery_zones.created_by` (`V0028`), and `support_ticket_status_history.actor_id` (`V0031`).
- **`cart_items.cart_id`**: Lacks `ON DELETE CASCADE` (unlike `cart_migration_items`).
- **Schema Changes Made in This Remediation**: None (no new Flyway migration required).
- **Testcontainers Verification**: All 39 Flyway migrations executed cleanly against ephemeral MySQL 8.0 during `mvn test` (`271` tests, `0` failures).
