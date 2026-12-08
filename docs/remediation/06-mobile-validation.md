# 06 — Mobile Application Validation

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Executed this session

| Check | Result |
|---|---|
| `npm test` (node:test) | **11/11 PASS** — checkoutKey persistence/idempotency, config URL validation (dev default, prod https enforcement, invalid URL rejection) |
| `npm run export:android` (expo export) | **PASS** — Android Hermes bundle `index-*.hbc` 2.6 MB, 976 modules, 36 assets, `dist/metadata.json` produced |
| `npx expo-doctor` | Not re-run this session; prior run 20/20 (MASTER_TODO P6-002) |
| Device/emulator run | **NOT POSSIBLE** — no Android SDK emulator or iOS simulator provisioning verified in this environment; no physical devices |

## Code-level verification (inspection)

- `src/lib/auth.jsx` — refresh token in `expo-secure-store`; access token memory-only; single-flight refresh.
- `src/lib/api.js` — Bearer auth, 401→refresh→retry, 24 h AsyncStorage read-cache for public catalogue GETs only.
- `src/lib/razorpay.js` — native Razorpay wrapper, `UNAVAILABLE` in Expo Go (requires dev build).
- `src/lib/checkoutKey.js` — persisted checkout-attempt idempotency key (unit-tested).
- `src/lib/offlineCart.js` + `cart.jsx` — offline overlay, variant-keyed set-quantity ops replayed on reconnect.
- `src/lib/connectivity.js` — API-probe connectivity, AppState-aware.
- Screens cover: login/OTP, location/outlet, home, categories, category products, product detail, cart, checkout, addresses, orders, order detail, notifications (+prefs), wishlist, support, profile, suggestions, migration.
- Env contract: `EXPO_PUBLIC_API_BASE_URL` required in production builds; local/dev hosts rejected (unit-tested).

## Not verified (requires devices/credentials)

- Install, login/OTP, Razorpay payment sheet, push notifications, deep links, app restart/session recovery, network interruption — **all require a dev build on emulator/device**.
- iOS build — not attempted (macOS host could run `expo run:ios` but no simulator verification performed).
- razorpay npm audit: 3 moderate (`minimatch` via `@expo/fingerprint`); `audit fix --force` would downgrade Expo — rejected; needs SDK upgrade plan (approval-gated).

**Status: PARTIALLY VERIFIED** — unit tests + Android JS export pass; runtime/device validation BLOCKED on emulator/device provisioning (APR-007).
