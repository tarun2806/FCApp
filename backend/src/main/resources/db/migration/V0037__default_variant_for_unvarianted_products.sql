-- V0037: give every product a sellable variant.
--
-- 86 catalogue products were stored only at product scope (variant_id NULL on
-- offers and prices) and had no product_variants row. The storefront and cart
-- can only add a line when a variant id exists, so those products could not
-- be purchased. Shared stock stays on variant_id NULL: non-tracked products
-- draw from that pool. Prices, offers, open carts and the one open order line
-- move onto the new default pack.

INSERT INTO product_variants (
    product_id, name, unit, unit_quantity, base_unit_quantity,
    sort_order, sku, is_active, created_at, updated_at, version
)
SELECT p.id,
       p.base_unit,
       p.base_unit,
       1.000,
       1.000,
       0,
       CONCAT(p.sku, '-1'),
       1,
       UTC_TIMESTAMP(6),
       UTC_TIMESTAMP(6),
       0
FROM products p
WHERE NOT EXISTS (
    SELECT 1 FROM product_variants v WHERE v.product_id = p.id
);

-- Products that now have exactly one variant are the ones this migration
-- just created (Apple and Milk already have several and are left alone).
UPDATE store_product_prices pr
JOIN (
    SELECT product_id, MIN(id) AS variant_id
    FROM product_variants
    GROUP BY product_id
    HAVING COUNT(*) = 1
) only_one ON only_one.product_id = pr.product_id
SET pr.variant_id = only_one.variant_id
WHERE pr.variant_id IS NULL;

UPDATE store_products sp
JOIN (
    SELECT product_id, MIN(id) AS variant_id
    FROM product_variants
    GROUP BY product_id
    HAVING COUNT(*) = 1
) only_one ON only_one.product_id = sp.product_id
SET sp.variant_id = only_one.variant_id
WHERE sp.variant_id IS NULL;

UPDATE cart_items ci
JOIN (
    SELECT product_id, MIN(id) AS variant_id
    FROM product_variants
    GROUP BY product_id
    HAVING COUNT(*) = 1
) only_one ON only_one.product_id = ci.product_id
SET ci.variant_id = only_one.variant_id
WHERE ci.variant_id IS NULL;

UPDATE order_items oi
JOIN (
    SELECT product_id, MIN(id) AS variant_id
    FROM product_variants
    GROUP BY product_id
    HAVING COUNT(*) = 1
) only_one ON only_one.product_id = oi.product_id
SET oi.variant_id = only_one.variant_id
WHERE oi.variant_id IS NULL;
