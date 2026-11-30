ALTER TABLE users
    ADD COLUMN notify_order_updates TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN notify_delivery_updates TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN notify_payment_updates TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN notify_refund_updates TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN notify_promotions TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN notify_new_products TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN notify_announcements TINYINT(1) NOT NULL DEFAULT 1;
