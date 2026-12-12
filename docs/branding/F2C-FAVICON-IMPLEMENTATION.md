# F2C Favicon, Brand Identity & Browser Visibility Implementation

## 1. Final Favicon Design

The previous favicon reused a detailed emblem (arc, house, leaf, wave, and small F2C lettering) that became visually unclear at `16×16` browser tab sizes. It has been replaced with a dedicated, high-contrast vector **F2C** monogram designed for small-scale legibility:

- **Background**: Forest Green `#176B3A` rounded square (`rx="28"` on a `128×128` `viewBox`; square `rx="0"` for `apple-touch-icon.png`).
- **Lettermark**: Bold, thick-stroke **F** (`#FFFFFF`), **2** (`#F59A23`), and **C** (`#FFFFFF`), centered horizontally and vertically with clean inter-character spacing.
- **Accent**: Minimalist leaf above the **F** (`#6EE7B7`).
- **Exclusions**: No full `Farmers2Customers` wordmark, farmer/basket illustrations, taglines, or gradients.

---

## 2. Generated Asset Dimensions

All assets are generated from `favicon.svg` and placed in both `apps/customer-web/public/` and `apps/admin-web/public/`:

| Asset | Dimensions | Format / MIME | Notes |
| --- | --- | --- | --- |
| `favicon.svg` | `128×128` `viewBox` (scalable) | `image/svg+xml` | Primary vector favicon |
| `favicon-16x16.png` | `16×16` | `image/png` | Transparent corners, 16px tab icon |
| `favicon-32x32.png` | `32×32` | `image/png` | Transparent corners, HiDPI tab icon |
| `apple-touch-icon.png` | `180×180` | `image/png` | Solid `#176B3A` background for iOS |
| `android-chrome-192x192.png` | `192×192` | `image/png` | Web manifest icon |
| `android-chrome-512x512.png` | `512×512` | `image/png` | Web manifest splash icon |
| `favicon.ico` | `16×16`, `32×32`, `48×48` | `image/x-icon` | Multi-resolution legacy fallback |
| `site.webmanifest` | — | `application/manifest+json` | PWA manifest referencing `192×192` & `512×512` PNGs |

---

## 3. HTML Metadata & Cache-Busting Changes

Both entry HTML files use `?v=2` query parameters on all favicon and manifest links to bypass aggressive browser favicon caching:

### Customer Web (`apps/customer-web/index.html`)
- `<title>Fresh Groceries Online | F2C</title>`
- `<meta name="application-name" content="Farmers2Customers" />`
- `<meta name="description" content="Fresh groceries from farmers to your doorstep." />`
- `<meta name="theme-color" content="#176B3A" />`
- `<meta property="og:title" content="Farmers2Customers" />`
- `<meta property="og:description" content="Fresh groceries from farmers to your doorstep." />`
- `<meta property="og:image" content="/brand/social-preview.png" />` (relative path; no unverified canonical domain hardcoded)

### Admin Web (`apps/admin-web/index.html`)
- `<title>F2C Admin Dashboard</title>`
- `<meta name="application-name" content="Farmers2Customers Admin" />`
- `<meta name="theme-color" content="#176B3A" />`
- `<meta name="robots" content="noindex" />`

---

## 4. Modified & Added Files

- `apps/customer-web/index.html`
- `apps/customer-web/public/favicon.svg`, `favicon.ico`, `favicon-16x16.png`, `favicon-32x32.png`, `apple-touch-icon.png`, `android-chrome-192x192.png`, `android-chrome-512x512.png`, `site.webmanifest`
- `apps/admin-web/index.html`
- `apps/admin-web/public/favicon.svg`, `favicon.ico`, `favicon-16x16.png`, `favicon-32x32.png`, `apple-touch-icon.png`, `android-chrome-192x192.png`, `android-chrome-512x512.png`, `site.webmanifest`
- `apps/customer-web/src/components/BrandMark.jsx` & `apps/admin-web/src/components/BrandMark.jsx` (cropped `/brand/logo.png` photo mark in app bar)
- `docs/branding/screenshots/favicon-tabs-light.png`, `favicon-tabs-dark.png`, `customer-live.png`, `admin-live.png`

---

## 5. Browser Verification

Verified in a fresh Playwright Chromium context against `vite preview` production builds (`customer-web` on `http://127.0.0.1:4173`, `admin-web` on `http://127.0.0.1:4174`), including direct page reload:

- **Titles**: `Fresh Groceries Online | F2C` (customer) and `F2C Admin Dashboard` (admin).
- **Network / MIME Checks**: All 9 icon/manifest/logo requests per app returned `200 OK` with expected MIME types (`image/svg+xml`, `image/png`, `image/x-icon`, `application/manifest+json`) and zero 404s.
- **Visual Proof**:
  - Light browser theme tabs: `docs/branding/screenshots/favicon-tabs-light.png`
  - Dark browser theme tabs: `docs/branding/screenshots/favicon-tabs-dark.png`
  - Customer live preview: `docs/branding/screenshots/customer-live.png`
  - Admin live preview: `docs/branding/screenshots/admin-live.png`

---

## 6. Production Build & Test Results

- **Customer Web**:
  - `npm --prefix apps/customer-web run build`: **PASS** (`dist/index.html` 1.87 kB, built in 5.42s)
  - `npm --prefix apps/customer-web test -- --run`: **PASS** (20 test files, 135/135 tests passed)
- **Admin Web**:
  - `npm --prefix apps/admin-web run build`: **PASS** (`dist/index.html` 1.41 kB, built in 3.54s)
  - `npm --prefix apps/admin-web test -- --run`: **PASS** (8 test files, 81/81 tests passed)
