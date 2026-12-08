-- Guest carts: carts may belong to an anonymous guest identified by an
-- unguessable client-generated token until the guest authenticates, at which
-- point the cart is adopted by or merged into the user's cart.
ALTER TABLE carts MODIFY user_id BIGINT NULL;
ALTER TABLE carts ADD COLUMN guest_token VARCHAR(64) NULL AFTER user_id;
ALTER TABLE carts ADD CONSTRAINT uk_carts_guest UNIQUE (guest_token);
