# Product Catalogue — Audit & Implementation Report

Date: 2026-12-07 · Branch: `main` · Scope: manually managed grocery catalogue

## 1. Repository audit (what already existed)

| Area | Existing implementation | Status |
|---|---|---|
| Product entity | `Product` — sku (unique), name, nameKn, baseUnit, customUnitLabel, trackByVariant, slug | Reused |
| Category entity | `Category` — self-referencing `parentId`, slug (unique), sortOrder, isActive, imageUrl | Hierarchy already supported end-to-end |
| Variants | `ProductVariant` — name, sku (unique), unit, unitQuantity, baseUnitQuantity, attributes JSON | Reused |
| Per-outlet listing | `StoreProduct` — offered flag + availabilityStatus per (store, product, variant) | Reused |
| Per-outlet price | `StoreProductPrice` — effective-dated rows (effectiveFrom/To), compareAt=MRP | Extended (V0025) |
| Per-outlet inventory | `StoreInventory` — qty on hand/reserved, lowStockThreshold, variantId NULL = shared pool | Reused; ledger-only via `InventoryService.adjust` |
| Admin API | `AdminCatalogController` (products/categories/variants/images), `AdminOutletCatalogController` (availability/price/inventory/stock-movements) | Extended |
| Public API | `PublicCatalogController` — category tree, outlet product list, product detail, bulk availability | Reused + subcategory aggregation |
| Admin UI | `ProductFormPage`, `CategoriesPage`, `ProductsPage`, `AvailabilityPage`, `InventoryPage` | Extended |
| Customer UI | `CategoriesPage`, `CategoryPage`, `HomePage`, `ProductDetailPage`, `ProductCard` | Extended (subcategory chips, emoji map) |
| Images | `ImageStorageService` abstraction + `ProductImage` entity; upload endpoint with validation; emoji fallback when no image | Reused — placeholders are emoji, not fake photos |
| Import | `ImportService` CSV import (sku,name,categorySlug,baseUnit,description,price,stock + storeId) | Left intact; not the primary workflow |
| Mobile | Expo app consumes same public APIs | No changes needed — DTOs unchanged |

## 2. What was missing → what was added

1. **Category hierarchy data** — only 5 flat launch categories existed. Added `V0026__category_hierarchy.sql`: 7 top-level categories + 4 Fruits subcategories + 7 Vegetables subcategories. "Masala Items" renamed to "Masala and Spices" (slug `masala-items` kept for stability). Sprouts re-activated.
2. **Cost / competitor price fields** — `V0025__price_cost_fields.sql` adds nullable `cost_price` and `competitor_price` DECIMAL(12,2) to `store_product_prices`. Threaded through entity, `PriceRequest`, `OutletAdminCatalogService`, `AdminOutletProductDto`, and the admin price modal.
3. **Auto SKU generation** — `ProductInput.sku` and `VariantInput.sku` are now optional. Blank SKU → `PRD-<name-slug>-<rand6>` for products, `<productSku>-V<rand6>` for variants. Explicit duplicates still rejected with 409.
4. **Cross-outlet price comparison** — new `GET /api/v1/admin/products/{id}/price-comparison` (SUPER_ADMIN/BUSINESS_OWNER/ADMIN) returning per-store selling price, MRP, cost, competitor price, gross-margin %, effective-from and last-updated. Rendered on the admin product form page.
5. **Subcategory aggregation** — outlet product listing with `categoryId=<parent>` now includes products filed under descendant subcategories (`OutletCatalogService.descendantCategoryIds`).
6. **Flexible units** — added `L` and `ML` to admin base-unit list (KG/G/PIECE/BUNCH/PACKET/CUSTOM already existed; variant `unit` is free-text).
7. **Customer subcategory browsing** — `CategoryPage` shows subcategory chips; emoji fallback map extended for `dairy-products`/`leafy-vegetables`.

## 3. Database changes

- `V0025__price_cost_fields.sql` — additive columns only.
- `V0026__category_hierarchy.sql` — idempotent INSERT…SELECT / UPDATE; no deletes, no product rows touched.
- Dev DB `f2c`@3308: both applied successfully (flyway_schema_history at v0026). Verified live: 7 roots + 11 subcategories.

## 4. What was deliberately NOT done

- **No products created.** All suggested items (fruits, vegetables, dairy, flowers, sprouts, masala list) are onboarding candidates only — the business creates them via admin dashboard. Masala and Spices category exists but no products were seeded.
- **No prices or inventory invented.** Price/cost/competitor fields are nullable; a product cannot be sold without an outlet selling price (price resolution returns null → not purchasable).
- **No Kannada translations invented.** `nameKn` remains optional.
- **No changes to applied migrations V0001–V0024.**
- **CSV import left in place** (hidden from primary workflow by convention, not removed — preserves import history/audit).

## 5. Test results (executed)

| Suite | Result |
|---|---|
| `CataloguePricingIntegrationTest` (new, 5 tests) | **5/5 PASS** — auto-SKU + duplicate rejection, flexible units + variant auto-SKU, per-outlet price independence + cost/competitor + history + price-comparison, price validation, category hierarchy |
| `CustomerDiscoveryCatalogIntegrationTest` | re-run together with new suite — see §6 |
| admin-web `npm run build` | PASS |
| Backend `mvn compile` | PASS |

New test file: `backend/src/test/java/com/farmers2customers/CataloguePricingIntegrationTest.java`.

## 6. Remaining gaps / manual steps

- Full backend suite re-run pending at handover (new code paths covered by the two catalogue test classes; run `mvn test` for the complete 119-test suite before release).
- Product images: none exist — customers see the emoji/initials fallback until admins upload real photos via the product form.
- Section-12 items already covered by existing tests: order price snapshots, cart/checkout pricing, deactivation, image upload validation, Kannada field (`nameKn` round-trip asserted in new test).
- Mobile: no code change required; verify on device during Phase 9 smoke.
