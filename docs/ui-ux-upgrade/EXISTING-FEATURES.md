# Existing Features & Integration Matrix — Farmers2Customers (FCApp)

**Phase:** 00 — Baseline Audit (Read-Only)  
**Verified Tech Stack (from `package.json`):**
- Root workspace: `react 19.3.0`, `react-dom 19.3.0`, npm workspaces `["apps/*"]`
- `apps/customer-web`: React `19.3.0`, `react-router-dom ^7.6.0`, Vite `^6.3.0`, Tailwind CSS `^4.1.0`, `lucide-react ^1.89.0`, `maplibre-gl ^5.24.1`, `motion ^12.43.0`, Vitest `^4.1.12`, `@playwright/test ^1.51.0`
- `apps/admin-web`: React `19.3.0`, `react-router-dom ^7.6.0`, Vite `^6.3.0`, Tailwind CSS `^4.1.0`, `leaflet ^1.9.4`, `lucide-react ^1.89.0`, `motion ^12.43.0`, Vitest `^4.1.12`, `@playwright/test ^1.51.0`
- `apps/mobile`: Expo `~58.1.0`, React `19.3.0`, React Native `0.88.1`, `@react-navigation/native ^7.5.2`, `expo-image`, `expo-location`, `expo-secure-store`, `react-native-maps 1.29.11`, `react-native-razorpay ^3.0.0`

---

## 1. Customer Web (`apps/customer-web`) — Working vs Partial

| Feature | Implementation Status | Backend Integration | Notes |
| --- | --- | --- | --- |
| Outlet Discovery & Location Picker | Implemented | `/api/v1/stores/discover`, `/api/v1/stores` | Supports GPS, MapLibre pin, saved addresses; respects polygon delivery zones |
| Category Browsing & Filtering | Implemented | `/api/v1/categories`, `/api/v1/products` | Supports 7 core categories + Kannada names + mobile left rail |
| Product Detail Page (`/p/:slug`) | Implemented | `/api/v1/products/:slug` | Gallery, variants, highlights, key details, expandable info, FAQ, related products |
| Outlet-Specific Pricing & Stock | Implemented | Store-scoped catalog responses | Selling price, MRP, discount & stock reflect active `storeId` |
| Cart & Quantity Stepper | Implemented (1 Critical bug in `cart.jsx`) | `/api/v1/cart` | Syncs with backend; `cart.jsx` references unimported `ApiError` |
| Wishlist | Implemented | `/api/v1/wishlist` | Auth-synced wishlist + heart toggle on cards & detail page |
| OTP Auth & Profile Completion | Implemented | `/api/v1/auth/otp/*`, `/api/v1/auth/refresh` | Phone OTP + optional email binding; refresh serialized via `navigator.locks` |
| Checkout & Payments | Implemented | `/api/v1/checkout`, `/api/v1/payments/*` | Supports COD & Razorpay |
| Orders, Tracking & Support | Implemented | `/api/v1/orders/*`, `/api/v1/support/*` | History, status timeline, support tickets, product suggestions |

---

## 2. Admin Web (`apps/admin-web`) — Working vs Partial

| Feature | Implementation Status | Backend Integration | Notes |
| --- | --- | --- | --- |
| Staff Auth & RBAC | Implemented | `/api/v1/auth/staff/*` | Role-filtered sidebar (`roles.js`) & refresh rotation |
| Dashboard KPIs | Implemented | `/api/v1/admin/dashboard` | Revenue, orders, active alerts |
| Orders & Fulfillment | Implemented | `/api/v1/admin/orders/*` | Status transitions, order detail, refunds |
| Products & Categories | Implemented | `/api/v1/admin/products/*`, `/api/v1/admin/categories/*` | CRUD, multi-image manager, Kannada name, metadata |
| Outlet Pricing & Inventory | Implemented | `/api/v1/admin/stores/:id/inventory`, `/outlet-pricing` | Store-level stock and price overrides |
| Delivery Areas (Map & Isochrone) | Implemented | `/api/v1/admin/delivery-areas/*`, road isochrone API | Leaflet polygon edit, road/straight-line distinction, multi-outlet overlap view |
| Store Detail (`StoreDetailPage`) | Partial | `/api/v1/admin/stores/:id` | Missing UI for store holidays/slots; `form.email` hardcoded `''` |
| Delivery Dispatch (`DeliveryPage`) | Partial | `/api/v1/admin/delivery/*` | Missing UI for delivery `config` settings |
| Support, Feedback, Suggestions, Audit | Implemented | `/api/v1/admin/support/*`, `/audit-logs` | Ticket replies, suggestion review, audit log viewer |

---

## 3. Mobile Application (`apps/mobile`) — Working vs Partial

| Feature | Implementation Status | Backend Integration | Notes |
| --- | --- | --- | --- |
| Auth & OTP Onboarding | Implemented | `/api/v1/auth/otp/*` | `expo-secure-store` token persistence |
| Home, Categories, Search | Implemented | `/api/v1/stores/discover`, `/api/v1/products` | Outlet-scoped catalog |
| Product Detail | Implemented | `/api/v1/products/:slug` | Gallery, variants, highlights |
| Cart (`CartScreen.js`) | **Broken at runtime** | `/api/v1/cart` | Missing `TextInput` import in `CartScreen.js:2,126` |
| Checkout & Order Confirmation | **Broken at runtime** | `/api/v1/checkout` | Broken `checkoutKey` imports in `CheckoutScreen.js` & `OrderConfirmedScreen.js` |
| Wishlist (`WishlistScreen.js`) | **Partial / Broken navigation** | `/api/v1/wishlist` | Navigates to nonexistent `Product` route in `ProfileStack` (`WishlistScreen.js:59`) |
| Migration (`MigrationScreen.js`) | **Broken at runtime** | `/api/v1/cart` | Calls nonexistent `useCart().removeItem()` (`MigrationScreen.js:18,49`) |
| Razorpay Native Payment | Configured | `react-native-razorpay` | Native SDK dependency present |

---

## 4. Baseline Automated Test Results (Executed Before Any Edits)

| Application | Command | Total | Passed | Failed | Skipped | Duration | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `apps/customer-web` | `npm --prefix apps/customer-web test -- --run` | 135 (20 files) | 135 | 0 | 0 | 32.20s | PASS |
| `apps/admin-web` | `npm --prefix apps/admin-web test -- --run` | 81 (8 files) | 81 | 0 | 0 | 10.63s | PASS |
| `apps/mobile` | `npm --prefix apps/mobile test` | 11 | 11 | 0 | 0 | 202.46ms | PASS |
