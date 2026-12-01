-- Reference data: system roles.
INSERT INTO roles (code, name, description) VALUES
('SUPER_ADMIN','Super Admin','Full platform administration'),
('BUSINESS_OWNER','Business Owner','Owns the business; manages outlets and catalogue'),
('OUTLET_MANAGER','Outlet Manager','Manages a single outlet''s operations'),
('ORDER_STAFF','Order Staff','Processes orders'),
('INVENTORY_STAFF','Inventory Staff','Manages stock and availability'),
('SUPPORT_STAFF','Support Staff','Handles customer support'),
('FINANCE_STAFF','Finance Staff','Handles payments, refunds and reconciliation'),
('CUSTOMER','Customer','End customer')
ON DUPLICATE KEY UPDATE name = VALUES(name), description = VALUES(description);

-- Launch outlets (Bengaluru). Mangammanapalya stays DRAFT/non-serviceable
-- until coordinates and hours are configured by operations.
INSERT INTO stores (code, name, status, area, city, state, pincode, latitude, longitude,
                    accepts_orders, created_at, updated_at, version) VALUES
('OUT-001','HSR Layout','ACTIVE','HSR Layout','Bengaluru','Karnataka','560102',12.9116,77.6474,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('OUT-002','Devarachikkanahalli','ACTIVE','Devarachikkanahalli','Bengaluru','Karnataka','560067',12.9352,77.7050,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('OUT-003','Mangammanapalya','DRAFT','Mangammanapalya','Bengaluru','Karnataka',NULL,NULL,NULL,0,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0)
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Launch catalogue categories.
INSERT INTO categories (name, slug, sort_order, is_active, created_at, updated_at, version) VALUES
('Fruits','fruits',1,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('Vegetables','vegetables',2,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('Flowers','flowers',3,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('Masala Items','masala-items',4,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0),
('Sprouts','sprouts',5,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),0)
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Outlet operating settings + pincode service areas. Without a configured
-- delivery_radius_km, coordinate discovery treats the outlet as serviceable
-- everywhere (StoreDiscoveryService coordMatch fallback) — these rows bound
-- the launch outlets to their real delivery radii.
INSERT INTO store_settings (store_id, setting_key, setting_value, updated_at)
SELECT s.id, v.k, v.val, UTC_TIMESTAMP(6)
FROM stores s JOIN (
    SELECT 'OUT-001' AS code, 'delivery_radius_km' AS k, '5' AS val
    UNION ALL SELECT 'OUT-001', 'delivery_fee', '25'
    UNION ALL SELECT 'OUT-001', 'min_order_value', '0'
    UNION ALL SELECT 'OUT-002', 'delivery_radius_km', '5'
) v ON v.code = s.code
ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value);

INSERT INTO store_service_areas (store_id, name, pincode, latitude, longitude, radius_km, is_active, created_at, updated_at)
SELECT s.id, s.area, s.pincode, s.latitude, s.longitude, 5.00, 1, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM stores s WHERE s.code IN ('OUT-001', 'OUT-002') AND s.pincode IS NOT NULL;

-- Delivery provider catalogue (all disabled until contracted/credentialed).
INSERT INTO delivery_providers (code, name, is_active, priority, created_at, updated_at) VALUES
('SHIPROCKET_QUICK','Shiprocket Quick',0,100,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),
('SHADOWFAX','Shadowfax',0,100,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),
('PORTER_ENTERPRISE','Porter Enterprise',0,100,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
ON DUPLICATE KEY UPDATE name = VALUES(name);
