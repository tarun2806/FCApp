# Phase 6 — Mobile Readiness Audit

**Date:** 2026-12-01  
**Scope:** Expo/React Native customer app configuration, dependency compatibility, Android JS export, unit tests, secure token/cart conventions, and payment recovery parity with customer-web.  
**Method:** source inspection + Expo Doctor + Node unit tests + Android JS export. Native Android/iOS builds, Expo Go runtime, device testing, and live Razorpay were **not** run.

## Result

- Expo Doctor: **PASS** — 20/20 checks
- Mobile unit tests: **PASS** — 5/5 (`src/lib/__tests__/checkoutKey.test.js`)
- Android JS export: **PASS** — `expo export --platform android`, 975 modules, `dist/` produced
- Customer-web after workspace React pin: unit **1/1 PASS**, build **PASS**
- Admin-web after workspace React pin: unit **17/17 PASS**, build **PASS**
- Backend focused migration test after V0023 count fix: **7/7 PASS**

## Fixes applied

### MOB-P6-01 — Missing Expo assets

`app.json` referenced `assets/icon.png`, Android adaptive foreground/background/monochrome images, and `assets/favicon.png`, but `apps/mobile/assets/` did not exist. Generated simple branded PNG assets for all five referenced files.

### MOB-P6-02 — Expo SDK dependency mismatches / duplicate React

- `@react-native-async-storage/async-storage` corrected to SDK-expected `2.2.0`.
- `react` corrected to SDK-expected `19.3.0`.
- Web apps were also pinned to `react`/`react-dom` `19.3.0`, and root `package.json` now has `overrides` + explicit React dependencies so npm hoists a single React copy.
- Result: Expo Doctor duplicate-dependency check now passes; web tests/builds remain green.

### MOB-P6-03 — Mobile pending-payment recovery gap

**Before:** mobile order detail showed payment status but had no way to resume a pending Razorpay payment after leaving checkout/confirmation. Checkout only recovered an in-progress attempt while the same cart fingerprint still existed.

**Fix:** `OrderDetailScreen` now mirrors customer-web:
- For `paymentMethod === 'ONLINE'`, fetches owner-scoped `GET /orders/{orderNumber}/payment`.
- Shows **Complete payment** when a resumable Razorpay payload exists.
- Opens native Razorpay, verifies via `/payments/razorpay/verify`, reloads order state.
- Handles Razorpay unavailable in Expo Go honestly and keeps the order pending.

## Workflow audit summary

| Workflow | Evidence | Status |
|---|---|---|
| Auth/session | `lib/auth.jsx`, SecureStore refresh token, memory-only access token inspected | PASS code-level; device NOT TESTED |
| Navigation | `RootNavigator`, bottom tabs, stack screens inventoried | PASS code-level; device NOT TESTED |
| Catalogue/discovery | Home/Categories/Product/Location screens and `lib/products.js` inspected | PASS code-level; device NOT TESTED |
| Cart/offline | `lib/cart.jsx`, `offlineCart.js`, Migration screen inspected | PASS code-level; device NOT TESTED |
| Checkout idempotency | `checkoutKey.js` tests cover persisted attempt reuse/fingerprint/terminal retirement | PASS unit |
| Online payment | Razorpay native wrapper + verify path inspected; recovery gap fixed | PASS code-level/export; LIVE/device NOT TESTED |
| Orders/account/support/notifications | Screens and API calls inventoried; no additional defect confirmed in this pass | PASS code-level; device NOT TESTED |
| Android artifact | JS export bundle produced | PASS export; native build NOT RUN |
| iOS artifact | Not attempted | NOT TESTED |

## Remaining Phase 6 gaps

- No Android APK/AAB or iOS build was produced; only Expo JS export.
- No physical device, emulator, Expo Go, or development-build runtime test.
- Live Razorpay payment, webhook delivery, and refund flows were not exercised on device.
- `npm install` reports **6 vulnerabilities (4 moderate, 2 critical)** in the workspace; not triaged in this phase.
- Node engine warnings appear for Expo/RN packages under Node `v25.2.1`; use a supported Node LTS for native builds.
