# mobile — agent notes

Expo SDK ~58 / React Native 0.88 customer app (iOS + Android).

## Commands

- Dev: `npm start` (Expo Go — ONLINE payments unavailable, see below)
- Dev build: `npx expo run:android` / `expo run:ios` (required for Razorpay)
- Export: `npm run export:android`
- Diagnostics: `npx expo-doctor`

## Conventions

- `src/lib/api.js` — fetch client, Bearer tokens, single-flight refresh,
  24h AsyncStorage read-cache for public catalogue GETs.
- `src/lib/auth.jsx` — SecureStore session (refresh token only; access token
  memory-only).
- `src/lib/cart.jsx` + `offlineCart.js` — cart context + offline overlay
  (variant-keyed set-quantity ops replayed on reconnect).
- `src/lib/razorpay.js` — native Razorpay wrapper; `UNAVAILABLE` in Expo Go.
- `src/lib/checkoutKey.js` — persisted checkout-attempt idempotency.
- `src/lib/connectivity.js` + `components/ConnectivityBanner.js` — API-probe
  connectivity, AppState-aware.
- `src/screens/` — route components only; `src/lib/products.js` holds data
  hooks (`useOutletProducts`, `useAddToCart`).
- Env: `EXPO_PUBLIC_API_BASE_URL`, `EXPO_PUBLIC_APP_NAME`.
- Error contract: `ApiError{status, code, message, details}`; network
  failures → `ApiError(0,'OFFLINE')`. Use `isNetworkError()` from
  `lib/offlineCart.js` — never `instanceof TypeError` alone.
