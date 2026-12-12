-- V0039: Optional consumer-facing product metadata for highlights, key details, and info sections.
ALTER TABLE products
    ADD COLUMN brand VARCHAR(120) NULL,
    ADD COLUMN product_type VARCHAR(120) NULL,
    ADD COLUMN origin_country VARCHAR(100) NULL,
    ADD COLUMN dietary_preference VARCHAR(80) NULL,
    ADD COLUMN shelf_life VARCHAR(120) NULL,
    ADD COLUMN storage_type VARCHAR(120) NULL,
    ADD COLUMN storage_instructions TEXT NULL,
    ADD COLUMN usage_instructions TEXT NULL,
    ADD COLUMN ingredients TEXT NULL,
    ADD COLUMN nutritional_info TEXT NULL,
    ADD COLUMN health_benefits TEXT NULL,
    ADD COLUMN highlights_json JSON NULL,
    ADD COLUMN badge_text VARCHAR(60) NULL;
