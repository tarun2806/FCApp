-- V0035: Schema hardening — spatial-ready service areas, covering indexes for
-- hyperlocal storefront lookups, forensic audit-log expansion, and a seed-safe
-- brand_settings default row.
--
-- NOTE on numbering: requested as V0032 but V0032__guest_carts already exists;
-- this is the next sequential migration.

-- 1) Spatial polygon on store_service_areas.
--    MySQL requires SPATIAL index columns to be NOT NULL and does not allow
--    expression defaults in ADD COLUMN, so the column is added nullable,
--    backfilled, then tightened. The default is GEOMETRYCOLLECTION EMPTY
--    (SRID 4326): rows without a real polygon hold an empty geometry that can
--    never satisfy ST_Contains, so no coverage is fabricated and existing
--    pincode/radius writes keep working. delivery_zones (GeoJSON
--    boundary_json, zones-win precedence in StoreDiscoveryService) remains
--    the authoritative polygon mechanism until an admin write path populates
--    this column.
ALTER TABLE store_service_areas
    ADD COLUMN polygon GEOMETRY NULL SRID 4326 AFTER longitude;
UPDATE store_service_areas
    SET polygon = ST_GeomFromText('GEOMETRYCOLLECTION EMPTY', 4326)
    WHERE polygon IS NULL;
ALTER TABLE store_service_areas
    MODIFY COLUMN polygon GEOMETRY NOT NULL SRID 4326
        DEFAULT (ST_GeomFromText('GEOMETRYCOLLECTION EMPTY', 4326));
ALTER TABLE store_service_areas
    ADD SPATIAL INDEX idx_store_service_areas_polygon (polygon);

-- 2) Covering/composite indexes for outlet catalog, live pricing and stock.
--    store_products has is_offered/availability_status (no `available` column);
--    the index targets the actual storefront predicate columns.
CREATE INDEX idx_store_inventory_lookup
    ON store_inventory (store_id, product_id, variant_id, quantity_on_hand, quantity_reserved);

CREATE INDEX idx_store_product_prices_active
    ON store_product_prices (store_id, variant_id, effective_to);

CREATE INDEX idx_store_products_active
    ON store_products (store_id, is_offered, product_id);

-- 3) Forensic audit expansion.
--    entity_type/entity_id widened to VARCHAR(64); before_json/after_json hold
--    optional snapshots of the mutated row. Index coverage already exists:
--    idx_audit_store (store_id, created_at) serves (store_id, created_at DESC)
--    lookups (backward scan), and idx_audit_entity (entity_type, entity_id,
--    created_at) covers the (entity_type, entity_id) prefix — no redundant
--    indexes added.
ALTER TABLE audit_logs
    MODIFY COLUMN entity_type VARCHAR(64) NULL,
    MODIFY COLUMN entity_id  VARCHAR(64) NULL,
    ADD COLUMN before_json JSON NULL AFTER details_json,
    ADD COLUMN after_json  JSON NULL AFTER before_json;

-- 4) Seed safety: guarantee at least one brand_settings row so brand config
--    endpoints never read an empty table on fresh environments. Idempotent via
--    uk_brand_settings_key — safe to run on every migration target.
INSERT IGNORE INTO brand_settings (setting_key, setting_value, updated_at)
VALUES ('brand_name', 'Farmers2Customers', UTC_TIMESTAMP(6));
