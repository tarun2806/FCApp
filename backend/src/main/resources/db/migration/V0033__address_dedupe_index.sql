-- Speeds up per-customer address lookups used by duplicate detection.
CREATE INDEX idx_addresses_user_pincode ON addresses (user_id, pincode);
