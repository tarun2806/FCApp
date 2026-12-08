-- Marks outlet prices that are provisional (seeded/dev estimates pending
-- business verification). Defaults to 0 so all existing prices are treated
-- as verified/non-provisional.
ALTER TABLE store_product_prices
    ADD COLUMN is_provisional TINYINT(1) NOT NULL DEFAULT 0 AFTER competitor_price;
