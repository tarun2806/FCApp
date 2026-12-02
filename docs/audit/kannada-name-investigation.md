# Kannada product-name support — investigation (no schema change made)

## Current state (verified)

- `products` table / `Product` entity: **no `name_kn` (or any Kannada) column**.
  Fields: sku, name, description, category_id, unit, product_type, is_active…
- Source dataset `Farmers2Customers_Original_Catalogue/data/products.csv` +
  `products.json` **do contain `name_kn`** for the 500 imported rows — the
  value was dropped at import time.
- Admin product form (`admin-web` products pages) edits name/desc/category/
  unit/variants/images — no Kannada field exposed; nothing silently drops
  data today because no UI writes it.
- Customer catalogue response (`OutletCatalogService` DTO) and mobile product
  response have no Kannada field; UI displays English `name` only.
- Search (`q` param) searches English name/description/SKU — Kannada terms
  would not match.
- Flyway: adding a column requires a **new** migration (history untouched).

## Impact if implemented

- Display: customer product cards/detail + mobile can show Kannada name
  (secondary line) — pure additive, no contract break if optional.
- Search: extend `q` predicate to `name_kn` (LIKE) — small service change.
- Import: `import-products.csv`/`products.csv` already carry `name_kn`;
  re-import or one-off UPDATE script can backfill 500 rows.
- Admin: add optional field to product create/edit form.

## Proposed plan (awaiting approval — DO NOT implement yet)

1. Flyway migration `V<n>__add_product_name_kn.sql`:
   `ALTER TABLE products ADD COLUMN name_kn VARCHAR(255) NULL AFTER name;`
   (nullable — existing rows unaffected; no data rewrite).
2. `Product` entity + product DTOs (admin in/out, public catalogue response)
   add optional `nameKn`/`name_kn`.
3. Backfill script (one-off, reviewed): UPDATE products SET name_kn=…
   joining the original CSV by SKU — business-approved data only.
4. Admin product form: optional Kannada-name input.
5. Customer/mobile UI: render Kannada name as secondary text when present.
6. Search: include `name_kn` in the `q` LIKE predicate.
7. Tests: entity mapping, DTO serialization, search match, import round-trip.

## Effort/risk

Low risk, additive-only. Main cost is the 500-row backfill data review.
Blocked on: approval to add migration + business confirmation that
`name_kn` values in the source CSV are authoritative.
