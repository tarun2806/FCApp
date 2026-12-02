# Farmers2Customers Original Product Catalogue

This package contains a bilingual English/Kannada master for 500 produce entries:
- 250 vegetables
- 170 fruits
- 60 flowers
- 20 sprouts and microgreens

## Files
- `data/products.csv`: Excel-friendly UTF-8 CSV
- `data/products.json`: UTF-8 JSON master
- `image_prompts/image_generation_manifest.csv`: one unique image-generation prompt per product
- `assets/images/`: target local image folder structure

## Original image workflow
The catalogue contains per-product original image prompts and intended local paths. The 500 image files themselves are not all generated yet. They must be generated in manageable batches, reviewed for product accuracy, then saved to the corresponding paths. Do not mark an image complete until its file exists and has been visually checked.

## Database guidance
Keep product identity and bilingual names in the product master. Keep price and inventory per outlet in separate tables. `selling_price` and `stock_quantity` are null intentionally.

## Validation
Kannada names, uncommon regional varieties, units and duplicate-like varieties need human review before customer-facing launch. The current catalogue is a curated starting master, not a verified wholesale inventory list.

## Generated image batch
20 draft image crops have been added from an AI-generated 4×5 contact sheet. These are preliminary catalog assets, not individually generated/verified product photos. Check the crop edges and remove category labels/badges before production. Remaining 480 products still have prompts but no image files.

## Online image links

The product CSV and JSON now include `online_image_search_url` for all 500 products. Each link opens a product-specific image search on Wikimedia Commons. These are **search-result page URLs, not direct image-file URLs**. Select a suitable image, open its individual file page, and verify the license, attribution requirements, and commercial-use permissions before downloading or using it in the app. Do not assume every result is commercially reusable.

The existing `image_local_path` values and AI-generated draft assets are unchanged. The online links are provided as optional sourcing references; they do not mean that third-party images have been downloaded or license-cleared.
