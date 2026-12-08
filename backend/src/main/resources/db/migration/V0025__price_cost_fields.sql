-- V0025: outlet price-cost fields for margin-aware price management.
-- cost_price = outlet purchase cost; competitor_price = reference price.
-- Both nullable — never required, never invented. Price history remains the
-- effective-dated store_product_prices rows themselves.

ALTER TABLE store_product_prices
    ADD COLUMN cost_price DECIMAL(12,2) NULL AFTER compare_at,
    ADD COLUMN competitor_price DECIMAL(12,2) NULL AFTER cost_price;
