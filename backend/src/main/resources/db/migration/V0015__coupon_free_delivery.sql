-- Coupon free-delivery support.
--
-- The reconstructed V0005 CHECK constraint only allowed PERCENT | FLAT, but the
-- live schema and CouponService support FREE_DELIVERY (discount = delivery fee).
-- Fresh installs failed with "Check constraint 'chk_coupon_type' is violated"
-- (HTTP 500 on POST /admin/coupons). Align the constraint with the live schema.

ALTER TABLE coupons
    DROP CHECK chk_coupon_type,
    ADD CONSTRAINT chk_coupon_type
        CHECK (discount_type IN ('PERCENT', 'FLAT', 'FREE_DELIVERY'));
