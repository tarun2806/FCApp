-- Outlet-wise delivery boundaries. Each row is one named polygon zone for a
-- store; boundary_json holds a GeoJSON Polygon (single outer ring, no holes)
-- as [[lng,lat],...] with the ring closed (first == last). Zones are managed
-- by admins; coverage validation happens in application code (point-in-
-- polygon) so the format stays portable to the mobile app via the API.

CREATE TABLE delivery_zones (
  id bigint NOT NULL AUTO_INCREMENT,
  store_id bigint NOT NULL,
  name varchar(150) NOT NULL,
  boundary_type varchar(20) NOT NULL DEFAULT 'POLYGON',
  boundary_json json NOT NULL,
  is_active tinyint(1) NOT NULL DEFAULT 1,
  priority int NOT NULL DEFAULT 0,
  created_by bigint DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_delivery_zones_store (store_id, is_active),
  CONSTRAINT fk_delivery_zones_store FOREIGN KEY (store_id) REFERENCES stores (id),
  CONSTRAINT chk_delivery_zones_type CHECK ((boundary_type = 'POLYGON'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
