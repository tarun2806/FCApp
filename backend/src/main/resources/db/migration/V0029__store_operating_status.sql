-- Outlet operating-status metadata. `accepts_orders` remains the ONLINE/OFFLINE
-- switch; these columns carry the admin-supplied context for an OFFLINE period
-- and who/when the operating status last changed. Existing outlets default to
-- no offline metadata (accepts_orders unchanged).

ALTER TABLE stores
  ADD COLUMN offline_reason varchar(255) DEFAULT NULL,
  ADD COLUMN offline_until datetime(6) DEFAULT NULL,
  ADD COLUMN operating_changed_by bigint DEFAULT NULL,
  ADD COLUMN operating_changed_at datetime(6) DEFAULT NULL,
  ADD KEY idx_stores_operating_changed (operating_changed_at);
