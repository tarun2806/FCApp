# Product image restoration plan (2026-12-01)

## Inventory (verified against `f2c` DB)

- `product_images`: **399 rows across 336 products** (63 products have >1 image,
  all rows have `alt_text`, one `is_primary` each).
- Products with **no** image row: **172** (of 508).
- Per category (products / with image): vegetables 253/185, fruits 173/104,
  flowers 61/40, sprouts 20/7, masala-items 1/0.
- **All 399 referenced files are missing** — `backend/uploads/` did not exist;
  additionally no `/uploads/**` handler existed (fixed in WebConfig).

## Mapping integrity

`image_url` = `/uploads/products/{productId}/{uuid}.{ext}` written by
`LocalImageStorageService`; URL embeds the product id, so each row is bound to
its product by construction. Spot-checked names vs filenames — no evidence of
cross-product mismatches. The "same leafy image" symptom on E2E products was
the frontend `🥬` placeholder for `imageUrl=null`, not a mapping bug.

## Licensing / provenance

Images were fetched from **Wikimedia Commons** by
`scripts/fetch-product-images.py` (thumb URLs, `filetype:bitmap` search).
**License metadata was NOT persisted** — `product_images` has no license/
attribution columns, and the script did not record them. Per the source
README, every Commons image requires per-file license verification before
commercial use. Treat all 399 as **unverified** until re-fetched with metadata.

## Safe restoration process

1. Backend `/uploads` handler is fixed — verify with a test upload first.
2. Re-run `scripts/fetch-product-images.py` (resumable via
   `/tmp/f2c-image-state.json`) **after extending it to record**
   `license`, `artist`, `source_url` per image — schema has no columns, so
   write a sidecar manifest CSV (`sku,product_id,image_url,license,artist,
   source_page`) rather than altering tables without approval.
3. Do NOT bulk-download the 20 `GENERATED_DRAFT_REVIEW_REQUIRED` images in
   `Farmers2Customers_Original_Catalogue/assets/images/` — they are
   AI-generated drafts needing visual QA.
4. Missing images keep the neutral `🥬` placeholder (already implemented via
   `onError` fallback in ProductCard/ProductDetailPage). No random
   substitution.
5. For the 172 products with no image row, the fetch script's Commons search
   is the only sanctioned source; failures stay placeholder.

## Status: BLOCKED on re-fetch run (network + admin token) — process defined.
