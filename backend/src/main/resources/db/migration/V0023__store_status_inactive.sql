-- Allow stores.status = INACTIVE. V0019 was a placeholder; the V0002 check
-- constraint still rejected the value on fresh and existing databases.
ALTER TABLE stores
    DROP CHECK chk_stores_status,
    ADD CONSTRAINT chk_stores_status
        CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'CLOSED', 'INACTIVE'));
