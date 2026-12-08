# Catalogue data quality — 2026-12-02 (dev DB `f2c`)

## Counts (verified)

- products: **508** (8 seeded demo + 500 imported master rows; 1 inactive)
- product_variants: 15 active across 8 products (imported SHARED products need none)
- categories: 5 (fruits, vegetables, flowers, masala-items, sprouts)
- store_products: HSR 528 rows / ~508 products; Deva 0; Manga 0
- store_product_prices: 21 rows (8 products); store_inventory: ~511 rows
- product_images: 399 rows / 336 products; **172 products have no image**;
  **all 399 files missing on disk** (see image-restoration-plan.md)

## Quality findings

- Orphans: none found (FKs enforced).
- Duplicates: imported SKUs unique; seeded items (tomato/onion/potato) coexist
  with same-named imported rows (VEG-0001 "Potato" etc.) — **name duplicates,
  distinct SKUs**; not merged (may be legitimate variants pending business review).
- Missing category refs: 0. Missing status: 0 (`is_active` NOT NULL).
- Negative stock: 0. Invalid prices: 0 (only 21 price rows, all >0).
- Missing images: 172 products no row; 399 rows → missing files.
- Unpriced/unstocked: ~500 imported products — intentional per source dataset
  (`selling_price`/`stock_quantity` null by design); BLOCKED on business data.
- Kannada names: not stored in DB (products table has no kn column) — dataset
  CSV has `name_kn`; pricing templates collect it for future use.

## Outlet assortment

- HSR: full 508-product master offered; only 8 sellable (priced+stocked).
- Deva: empty. Manga: DRAFT, unconfigured. See outlet-configuration-report.md.

## API verification

- `GET /stores/1/products` → 508 total; `availability=IN_STOCK` → 7
  (Mango is LOW_STOCK: pool 8 ≤ threshold 10 — correct derivation).
- `GET /stores/2/products` → 0. `/stores/3` → 0.
- No E2E products anywhere in dev catalogue (verified `sku LIKE 'E2E-%'` → 0).
