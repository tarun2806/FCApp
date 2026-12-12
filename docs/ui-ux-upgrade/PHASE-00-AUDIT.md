# PHASE 00 — Complete Frontend Audit & Visual Baseline Report

**Project:** Farmers2Customers (FCApp)  
**Phase:** 00 (Read-Only Source Code & Visual Baseline Audit)  
**Status:** Complete — Awaiting User Approval for Phase 01

---

## 1. Executive Summary

All three frontend applications in `FCApp` (`apps/customer-web`, `apps/admin-web`, `apps/mobile`) were inspected at the source-code level without modifying any application code.

### Key Findings
1. **Verified Tech Stack:**
   - `apps/customer-web`: React `19.3.0`, React Router `^7.6.0`, Vite `^6.3.0`, Tailwind CSS `^4.1.0`, `lucide-react`, `maplibre-gl`, `motion`, Vitest `^4.1.12`.
   - `apps/admin-web`: React `19.3.0`, React Router `^7.6.0`, Vite `^6.3.0`, Tailwind CSS `^4.1.0`, `leaflet`, `lucide-react`, `motion`, Vitest `^4.1.12`.
   - `apps/mobile`: Expo `~58.1.0`, React `19.3.0`, React Native `0.88.1`, `@react-navigation/native ^7.5.2`, `expo-image`, `expo-location`, `expo-secure-store`, `react-native-maps 1.29.11`, `react-native-razorpay ^3.0.0`.
2. **Critical Runtime Defects Found (Must Fix in Phase 01):**
   - `apps/customer-web/src/lib/cart.jsx:3,118`: Missing `ApiError` import from `./api` causes `ReferenceError` when cart requests fail with `ApiError`.
   - `apps/mobile/src/screens/CartScreen.js:2,126`: Missing `TextInput` import from `react-native`.
   - `apps/mobile/src/screens/CheckoutScreen.js` & `OrderConfirmedScreen.js`: Broken `checkoutKey` imports.
   - `apps/mobile/src/screens/MigrationScreen.js:18,49`: Calls nonexistent `useCart().removeItem()`.
   - `apps/mobile/src/screens/WishlistScreen.js:59`: Navigates to nonexistent `Product` route in `ProfileStack`.
3. **High-Priority UI/UX & Integration Gaps:**
   - **Customer Web:** Dense mobile product cards at `360px–390px`, header outlet pill truncation at `768px`, sticky PDP bar behavior, and inconsistent cart/checkout visual polish.
   - **Admin Web:** `StoreDetailPage.jsx` missing holidays/slots UI and hardcoding `form.email = ''`; `DeliveryPage.jsx` missing `config` UI; dashboard/table responsiveness at `390px–768px`.
   - **Mobile App:** Safe-area/keyboard handling inconsistencies, sub-44dp touch targets, missing list skeletons, and dated card/detail hierarchy.

---

## 2. Baseline Test Execution Summary

| App | Command | Files | Passed | Failed | Skipped | Duration |
| --- | --- | --- | --- | --- | --- | --- |
| `customer-web` | `npm --prefix apps/customer-web test -- --run` | 20 | 135 | 0 | 0 | 32.20s |
| `admin-web` | `npm --prefix apps/admin-web test -- --run` | 8 | 81 | 0 | 0 | 10.63s |
| `mobile` | `npm --prefix apps/mobile test` | — | 11 | 0 | 0 | 202.46ms |

---

## 3. Deliverables Produced

1. [PHASE-00-AUDIT.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/PHASE-00-AUDIT.md) — Executive audit & baseline summary
2. [ROUTE-INVENTORY.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/ROUTE-INVENTORY.md) — All 39 customer-web, 26 admin-web, and 20 mobile routes/screens
3. [COMPONENT-INVENTORY.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/COMPONENT-INVENTORY.md) — Components, state providers, and API client modules
4. [EXISTING-FEATURES.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/EXISTING-FEATURES.md) — Working vs partial integration matrix and baseline test counts
5. [UI-ISSUES.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/UI-ISSUES.md) — Prioritized Critical / High / Medium / Low issues register
6. [BASELINE-SCREENSHOTS.md](file:///Users/pc/Documents/Famers2Customers/F2C%20App/docs/ui-ux-upgrade/BASELINE-SCREENSHOTS.md) — Multi-viewport Playwright visual baseline log & mobile baseline status
