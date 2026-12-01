# Mobile Architecture

`apps/mobile` — Expo React Native customer app (iOS/Android).

Structure:
- `index.js` → `src/app/App.js` → `src/navigation/RootNavigator.js` → `src/screens/*`
- `src/lib/` — `api.js`, `auth.jsx`, `cart.jsx`, `offlineCart.js`, `checkoutKey.js`, `razorpay.js`, `payments.js`, `connectivity.js`, `products.js`, `storeStatus.js`, `format.js`
- `src/components/` — `ui.jsx`, `ConnectivityBanner.js`
- `src/constants/config.js`, `src/lib/__tests__`

Conventions:
- Auth uses SecureStore for refresh token; access token memory-only.
- Cart uses AsyncStorage offline overlay replayed on reconnect.
- `checkoutKey.js` persists checkout-attempt idempotency; `payments.js` centralizes Razorpay backend verification; `razorpay.js` is the native SDK wrapper.
- Online Razorpay requires a development/production build; Expo Go reports `UNAVAILABLE`.
- Env: `EXPO_PUBLIC_API_BASE_URL`, `EXPO_PUBLIC_APP_NAME`.
