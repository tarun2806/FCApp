-- Cart address/store context columns.
-- Reconstructed during audit: carts.address_id links the cart to the
-- customer's selected delivery address (verified against live schema).

ALTER TABLE carts
    ADD COLUMN address_id BIGINT NULL AFTER store_id,
    ADD CONSTRAINT fk_carts_address FOREIGN KEY (address_id) REFERENCES addresses (id);
