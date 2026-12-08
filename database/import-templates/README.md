# Outlet pricing & stock import templates

Generated 2026-12-01 against dev DB `f2c`. One pricing sheet per outlet; every
active product SKU is prefilled with identity columns only — **no prices or
stock were invented**. Fill `selling_price`, `mrp`, `stock_quantity` per outlet
from the business, then convert to the import API format below.

## Files

- `pricing-out-001.csv` — HSR Layout (OUT-001, store_id=1)
- `pricing-out-002.csv` — Devarachikkanahalli (OUT-002, store_id=2)
- `pricing-out-003.csv` — Mangammanapalya (OUT-003, store_id=3, DRAFT — do not
  activate without business approval)
- `import-api-out-001.csv` / `import-api-out-002.csv` — skeletons matching the
  backend import contract (`GET /admin/imports/template` columns:
  `sku,name,categorySlug,baseUnit,description,price,stock`).

## Business sheet columns

`product_id`/`sku` preserve existing SKUs (import matches on `sku`,
`UPDATE_EXISTING` mode updates rather than duplicates). `name_kn` is collected
for future bilingual support — the current import API ignores it.
`variant`/`outlet` are informational; the API scopes price+stock per upload via
`storeId` and prices the product-level (base-unit) offer only — variant-level
pricing must go through `PUT /admin/stores/{id}/variants/{vid}/price`.

## Validation rules (mirrored from `ImportService.validate`)

- `sku`, `name` required; `categorySlug` must exist; `baseUnit` ∈
  KG,G,PIECE,BUNCH,PACKET,CUSTOM; `price` numeric; `stock` numeric ≥ 0.
- `price`/`stock` columns require a `storeId` scope (per-outlet upload).
- Upload → `POST /admin/imports` (multipart `file`, `mode`, `storeId`) produces
  a **preview**; nothing is written until `POST /admin/imports/{id}/apply` with
  `confirm=true` for `UPDATE_EXISTING`.

## Current catalogue state (do not import blanks)

508 products; only 8 have price+stock (the seeded demo items). ~500 imported
rows are unpriced/unstocked by design — they will show OUT_OF_STOCK until real
numbers are supplied.
