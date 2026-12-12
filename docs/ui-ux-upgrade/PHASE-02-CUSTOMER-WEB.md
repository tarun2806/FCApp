# PHASE 02 — Customer Website UI/UX Upgrade Report

**Project:** Farmers2Customers (FCApp)  
**Application:** `apps/customer-web`  
**Phase:** 02 — Customer Website UI/UX Redesign  
**Status:** Complete

---

## 1. Key Changes Implemented

1. **Critical Bug Fix (`apps/customer-web/src/lib/cart.jsx`):**
   - Imported `ApiError` from `./api.js` so 404 stale-address fallback handling in `refreshContext()` no longer throws a `ReferenceError` when cart context errors occur.

2. **Global Header & Live Catalogue Search (`apps/customer-web/src/components/Layout.jsx`):**
   - Unified header and footer surfaces to Phase 01 semantic tokens (`bg-surface`, `border-line`, `bg-canvas`, `text-ink`, `bg-brand`, `bg-brand-soft`).
   - Added debounced (220ms) live catalogue search suggestions dropdown powered by `/stores/:storeId/products` (or `/products`) with product thumbnails, category labels, outlet-specific prices, Escape/outside-click dismissal, and direct navigation to `/p/:slug`.
   - Kept footer links and brand contact details strictly grounded in `/brand` API data.

3. **Homepage & Truthful Outlet Messaging (`apps/customer-web/src/pages/HomePage.jsx`):**
   - Replaced hardcoded `"30–45 min"` and `"Same day"` / `"Picked this morning"` claims in `HomeHero` and the trust row with truthful outlet-scoped copy (`Outlet direct`, `Outlet local`, active `storeName`).
   - Unified `FRESH PICKS` card and category tabs to semantic design tokens.

4. **Product Cards & Category Navigation (`ProductCard.jsx`, `CategoryStrip.jsx`, `CategorySidebar.jsx`, `CategoryPage.jsx`, `ProductsPage.jsx`):**
   - Standardized card borders, surfaces, and image wells (`border-line`, `bg-surface`, `bg-brand-soft/35`) across product cards and category strips.
   - Tuned mobile sticky vertical category rail width (`w-[72px] sm:w-[84px]`) and rounded framing so 2-column mobile product grids have clean breathing room down to `360px`.
   - Aligned filter/sort controls on `CategoryPage.jsx` and `ProductsPage.jsx` to `border-line bg-canvas`.

---

## 2. Verification Results (Post-Edit)

- **Unit Tests** (`npm --prefix apps/customer-web test -- --run`): **135 passed**, 0 failed, 0 skipped (20 test files, 28.86s) — **PASS**
- **Production Build** (`npm --prefix apps/customer-web run build`): built in 5.68s — **PASS**

---

## 3. Before & After Visual Verification

- **Baseline (Before):** `docs/ui-ux-upgrade/screenshots/customer-*.png` (35 captures)
- **After Phase 02:** `docs/ui-ux-upgrade/screenshots/phase02/after-*.png` (25 captures across `1440x900`, `1024x768`, `768x1024`, `390x844`, `360x800` for `/`, `/c/fruits`, `/products`, `/p/mango-totapuri?storeId=2`, and `/cart`)
- **Horizontal Overflow Check:** `overflow: false` (`scrollWidth <= innerWidth`) on all 25 post-Phase 02 captures.
