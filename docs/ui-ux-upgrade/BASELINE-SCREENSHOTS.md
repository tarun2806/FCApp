# Baseline Screenshots Inventory — Farmers2Customers (FCApp)

**Phase:** 00 — Visual Baseline  
**Capture Tool:** Playwright Chromium (`docs/ui-ux-upgrade/screenshots/`)  
**Note on Horizontal Overflow:** All 39 captured web views reported `overflow: false` (`document.documentElement.scrollWidth <= window.innerWidth`).

---

## 1. Customer Web (`http://localhost:5173`) — 35 Captures

Viewports: `1440x900` (Desktop), `1024x768` (Laptop), `768x1024` (Tablet), `390x844` (Mobile), `360x800` (Small Mobile).

| Route | 1440px | 1024px | 768px | 390px | 360px |
| --- | --- | --- | --- | --- | --- |
| `/` | `customer-home-1440.png` | `customer-home-1024.png` | `customer-home-768.png` | `customer-home-390.png` | `customer-home-360.png` |
| `/c/fruits` | `customer-category-fruits-1440.png` | `customer-category-fruits-1024.png` | `customer-category-fruits-768.png` | `customer-category-fruits-390.png` | `customer-category-fruits-360.png` |
| `/products` | `customer-products-all-1440.png` | `customer-products-all-1024.png` | `customer-products-all-768.png` | `customer-products-all-390.png` | `customer-products-all-360.png` |
| `/p/mango-totapuri?storeId=2` | `customer-product-detail-1440.png` | `customer-product-detail-1024.png` | `customer-product-detail-768.png` | `customer-product-detail-390.png` | `customer-product-detail-360.png` |
| `/categories` | `customer-categories-1440.png` | `customer-categories-1024.png` | `customer-categories-768.png` | `customer-categories-390.png` | `customer-categories-360.png` |
| `/cart` | `customer-cart-1440.png` | `customer-cart-1024.png` | `customer-cart-768.png` | `customer-cart-390.png` | `customer-cart-360.png` |
| `/login` | `customer-login-1440.png` | `customer-login-1024.png` | `customer-login-768.png` | `customer-login-390.png` | `customer-login-360.png` |

---

## 2. Admin Web (`http://localhost:5174`) — 4 Captures

| Route | 1440px | 1024px | 768px | 390px |
| --- | --- | --- | --- | --- |
| `/login` | `admin-login-1440.png` | `admin-login-1024.png` | `admin-login-768.png` | `admin-login-390.png` |

> [!NOTE]
> Authenticated admin dashboard routes (`/`, `/orders`, `/products`, `/delivery-areas`, etc.) were not captured in the automated Playwright pass because staff credentials were not hardcoded into the script; all 26 admin routes were audited from source code.

---

## 3. Mobile Application (`apps/mobile`)

- **Status:** Android emulator / device screenshots were **not** captured in this session (no running Android emulator/device connected).
- All 20 mobile screens, navigation stacks, and component primitives were audited from source code (`apps/mobile/src/`).
