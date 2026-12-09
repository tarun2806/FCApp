-- Manual outlet location confirmation. Coordinates entered via address
-- search or typed into forms are provisional until an authorized admin
-- confirms the exact physical location through the map picker.
ALTER TABLE stores
    ADD COLUMN location_confirmed TINYINT(1) NOT NULL DEFAULT 0 AFTER longitude,
    ADD COLUMN location_confirmed_at DATETIME(6) NULL AFTER location_confirmed,
    ADD COLUMN location_confirmed_by BIGINT NULL AFTER location_confirmed_at;
