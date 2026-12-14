# Google Play Store Asset Requirements (`apps/mobile/store-assets`)

- **Purpose:** Track Play Store graphic assets, listing text, and validation rules.
- **Current Status:** Icon (512×512 PNG), feature graphic (1024×500 RGB PNG), and listing copy generated; phone screenshots pending real Android device capture.
- **Owner:** Mobile Release Engineer & Business Owner.

## Asset Inventory & Validation

| Asset | Requirement | File Path | Status |
|---|---|---|---|
| High-res App Icon | 512 × 512 PNG (32-bit, max 1024 KB) | `apps/mobile/store-assets/icons/play-store-icon-512x512.png` | **Generated & Validated** (`512x512` PNG) |
| Feature Graphic | 1024 × 500 JPEG or PNG (no alpha) | `apps/mobile/store-assets/feature-graphics/feature-graphic-1024x500.png` | **Generated & Validated** (`1024x500` RGB PNG) |
| Phone Screenshots | 2–8 screenshots (min 320 px, max 3840 px) | `apps/mobile/store-assets/phone-screenshots/` | **Pending Capture** on running Android build |
| Short Description | <= 80 characters | `apps/mobile/store-assets/listing-text/play-store-listing.md` | **Ready** (68 chars) |
| Full Description | <= 4,000 characters | `apps/mobile/store-assets/listing-text/play-store-listing.md` | **Ready** (1,118 chars) |

## Acceptance Criteria
- All images verified with `file` / Play Console upload without alpha/dimension errors.
- Screenshots captured exclusively from real running F2C Android builds.
