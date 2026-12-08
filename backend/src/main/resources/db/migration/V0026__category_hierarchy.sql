-- Customer-facing category hierarchy for the manually managed grocery catalogue.
-- Top-level: Fruits, Vegetables, Leafy Vegetables, Flowers, Sprouts,
--             Dairy Products, Masala and Spices.
-- Subcategories are attached via parent_id; products reference the leaf
-- category chosen by the operator in the admin dashboard.
-- Idempotent: safe to run on databases that already have the launch categories.

-- Rename "Masala Items" -> "Masala and Spices" (slug kept for FK stability).
UPDATE categories SET name = 'Masala and Spices', updated_at = UTC_TIMESTAMP(6)
WHERE slug = 'masala-items';

-- Add missing top-level categories (Dairy Products, Leafy Vegetables).
INSERT INTO categories (name, slug, parent_id, sort_order, is_active, created_at, updated_at, version)
SELECT v.name, v.slug, NULL, v.sort_order, 1, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 0
FROM (
    SELECT 'Leafy Vegetables' AS name, 'leafy-vegetables' AS slug, 3 AS sort_order
    UNION ALL SELECT 'Dairy Products', 'dairy-products', 6
) v
WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.slug = v.slug);

-- Normalise top-level ordering and ensure Sprouts is customer-visible.
UPDATE categories SET sort_order = 1, is_active = 1 WHERE slug = 'fruits';
UPDATE categories SET sort_order = 2, is_active = 1 WHERE slug = 'vegetables';
UPDATE categories SET sort_order = 4, is_active = 1 WHERE slug = 'flowers';
UPDATE categories SET sort_order = 5, is_active = 1 WHERE slug = 'sprouts';
UPDATE categories SET sort_order = 7, is_active = 1 WHERE slug = 'masala-items';

-- Fruits subcategories.
INSERT INTO categories (name, slug, parent_id, sort_order, is_active, created_at, updated_at, version)
SELECT v.name, v.slug,
       (SELECT c.id FROM categories c WHERE c.slug = 'fruits'),
       v.sort_order, 1, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 0
FROM (
    SELECT 'Citrus Fruits' AS name, 'citrus-fruits' AS slug, 1 AS sort_order
    UNION ALL SELECT 'Seasonal Fruits', 'seasonal-fruits', 2
    UNION ALL SELECT 'Regular Fruits', 'regular-fruits', 3
    UNION ALL SELECT 'Exotic Fruits', 'exotic-fruits', 4
) v
WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.slug = v.slug);

-- Vegetables subcategories.
INSERT INTO categories (name, slug, parent_id, sort_order, is_active, created_at, updated_at, version)
SELECT v.name, v.slug,
       (SELECT c.id FROM categories c WHERE c.slug = 'vegetables'),
       v.sort_order, 1, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 0
FROM (
    SELECT 'Root Vegetables' AS name, 'root-vegetables' AS slug, 1 AS sort_order
    UNION ALL SELECT 'Gourds', 'gourds', 2
    UNION ALL SELECT 'Green Vegetables', 'green-vegetables', 3
    UNION ALL SELECT 'Beans and Legumes', 'beans-and-legumes', 4
    UNION ALL SELECT 'Corn and Maize', 'corn-and-maize', 5
    UNION ALL SELECT 'Mushrooms', 'mushrooms', 6
    UNION ALL SELECT 'Ready-to-use Vegetables', 'ready-to-use-vegetables', 7
) v
WHERE NOT EXISTS (SELECT 1 FROM categories c WHERE c.slug = v.slug);
