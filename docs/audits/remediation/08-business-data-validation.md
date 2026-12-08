# 08 — Business Data Validation (3 Outlets + Catalogue)

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Outlet configuration (verified in dev DB `f2c`@3308 + migration V0010)

| Outlet | Code | Status | Coordinates | Service area |
|---|---|---|---|---|
| HSR Layout | OUT-001 | ACTIVE | 12.9116, 77.6474 | pincode 560102, 5 km radius, delivery fee ₹25 |
| Devarachikkanahalli | OUT-002 | ACTIVE | 12.9352, 77.7050 | pincode 560067, 5 km radius |
| Mangammanapalya | OUT-003 | **DRAFT** | NULL | none — intentionally non-serviceable until ops configures coords/hours |

- Serviceability is coordinate/pincode-radius based via `store_service_areas` + `StoreDiscoveryService`; overlapping radii are handled by nearest/eligible-outlet discovery (covered by `ServiceAreaDiscoveryIntegrationTest`, `OutletStatusDiscoveryIntegrationTest`, `CustomerDiscoveryCatalogIntegrationTest` — all passing).
- Outlet data is DB-driven, not hardcoded in app code — correct.
- Categories seeded: fruits, vegetables, flowers, masala-items, sprouts (5).

## Catalogue audit (`Farmers2Customers_Original_Catalogue/`)

Source files: `data/products.csv` + `data/products.json` (500 records, identical content), `assets/images/` (21 files), `image_prompts/image_generation_manifest.csv`.

| Check | Result |
|---|---|
| Records | 500 products, 0 duplicate SKU, 0 duplicate product_id |
| Names | 500/500 have `name_en` AND `name_kn` (Kannada) |
| Units | kg 339, bunch 107, packet 28, piece 25, box 1 — plausible grocery units |
| Categories | ONLY 4: VEGETABLES 250, FRUITS 170, FLOWERS 60, SPROUTS 20 — **no MASALA items despite seeded category** |
| `selling_price` | **0/500 populated (all null)** — intentional per catalogue README: "price and inventory per outlet in separate tables; selling_price and stock_quantity are null intentionally" |
| `stock_quantity` | 0/500 populated |
| Images | `image_download_status=PENDING` for all 500; `image_verified=False` for all; only **18 of 500 referenced image paths exist** on disk (21 files total incl. one extra PNG) |
| Image licensing | All `ORIGINAL_AI_GENERATED`/`GENERATED_DRAFT_REVIEW_REQUIRED`; prompts recorded; no third-party attribution flagged — **commercial-use review still pending per row** |

## Critical finding

**The catalogue cannot be imported as-is.** Two independent blockers:

1. **No prices or stock anywhere.** The business must supply per-outlet prices and stock. The app correctly refuses to invent them — but this means the storefront cannot sell these 500 products until pricing is loaded (via admin UI, `POST /admin/import` CSV with `price`/`stock`+`storeId`, or per-outlet price tables).
2. **CSV format mismatch.** `ImportService` expects header `sku,name,categorySlug,baseUnit,description,price,stock[,storeId]`; the catalogue CSV has 30 columns with different names (`name_en`, `category`=uppercase code, `unit`, etc.). A transform step is required. Category values (e.g. `VEGETABLES`) must map to slugs (`vegetables`).

## Required business inputs (cannot be fabricated)

- Per-outlet selling prices for all 500 SKUs (or a subset for launch).
- Opening stock quantities per outlet.
- Product image completion: 482 images still PENDING generation/download + license/commercial-use review.
- Confirm Mangammanapalya coordinates/hours/service radius before activating OUT-003.
- Confirm whether MASALA category products are planned (seeded but absent from catalogue).

## What was verified working

- Backend import pipeline exists (`ImportService`, `ImportController`, preview DB table V0017) with validation (price numeric, storeId scoping, sku required).
- Kannada `name_kn` column live (V0024); catalogue JSON already carries `name_kn` for all rows — import transform can populate it.
- Product suggestions/search columns (V0021) exist for `search_keywords`.

**Status: BLOCKED on business data** — structure is sound; prices/stock/images are external inputs. No code defect found.
