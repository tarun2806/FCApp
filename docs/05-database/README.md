# 05 — Database & Flyway Migrations

- **Engine**: MySQL 8.0 (`UTC` timezone enforced via `spring.jpa.properties.hibernate.jdbc.time_zone: UTC`).
- **Migration Source of Truth**: `backend/src/main/resources/db/migration/V0001__identity_and_access.sql` through `V0039__product_rich_metadata.sql` (39 sequential forward-only migrations).
- **Precision Standards**:
  - Money / prices / fees / discounts / refunds: `DECIMAL(12,2)`
  - Quantities / weights / inventory / reservations: `DECIMAL(12,3)`
  - Coordinates: `DECIMAL(10,7)`; `store_service_areas.radius_km` & `tax_classes.rate`: `DECIMAL(5,2)`
  - Timestamps: `DATETIME(6)`
- **Outlet Scoping & Generated Columns**: MySQL generated columns (`GENERATED ALWAYS AS (IFNULL(..., 0)) STORED`) enforce unique constraints with nullable `variant_id`/`store_id` on `store_operating_hours`, `store_holidays`, `store_settings`, `store_products`, `store_inventory`, `stock_reservations`, `cart_items`, `wishlist_items`, and `order_items`.
- **Spatial & Covering Indexes (`V0035`)**: `store_service_areas.polygon` (`GEOMETRY NOT NULL SRID 4326`, `SPATIAL INDEX idx_store_service_areas_polygon`), `idx_store_inventory_lookup`, `idx_store_product_prices_active`, `idx_store_products_active`.
- **Event Outbox (`V0038`)**: `event_outbox` (`PENDING | PROCESSING | PROCESSED | FAILED | DEAD`, `uk_event_outbox_event_id`, `idx_outbox_pending`, `idx_outbox_processing`).
