-- Phase 4 delivery operations (DEL-21/22/26-30).
-- stores.operating_source records who last flipped accepts_orders
-- (MANUAL staff override vs SCHEDULE automated transition) so the schedule
-- sweep can respect manual overrides only for the current operating period.
-- delivery_slots.capacity caps scheduled-slot order volume per day.
-- delivery_bookings gains proof-of-delivery and failed-delivery resolution
-- fields for DEL-28/DEL-29.

ALTER TABLE stores
    ADD COLUMN operating_source VARCHAR(20) NULL;

ALTER TABLE delivery_slots
    ADD COLUMN capacity INT NULL;

ALTER TABLE delivery_bookings
    ADD COLUMN pod_method        VARCHAR(20)  NULL,
    ADD COLUMN pod_reference     VARCHAR(255) NULL,
    ADD COLUMN pod_captured_at   DATETIME(6)  NULL,
    ADD COLUMN pod_note          VARCHAR(500) NULL,
    ADD COLUMN failure_resolution VARCHAR(30) NULL,
    ADD COLUMN resolved_at       DATETIME(6)  NULL,
    ADD COLUMN resolved_by       BIGINT       NULL;
