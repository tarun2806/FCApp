# Google Play Mobile Test Plan (`apps/mobile`)

- **Purpose:** Automated and manual QA verification plan across unit tests, release config validation, Expo export, and Android 13–16 device journeys.
- **Current Status:** Unit tests, `expo-doctor`, `validate:release`, and `export:android` automated; physical Android device/emulator E2E (Maestro/manual) pending device availability.
- **Owner:** QA Automation Engineer & Mobile Release Engineer.

## 1. Automated CI Checks (`.github/workflows/mobile.yml`)
- `npx expo-doctor` — 20/20 checks
- `npm run validate:release` — validates `app.json`, `eas.json`, permissions, assets, HTTPS prod URL
- `npm test` — `node --test src/lib/__tests__/*.test.js` (15/15 passing)
- `npm run export:android` — validates Metro/Expo production bundle export with `EXPO_PUBLIC_API_BASE_URL=https://api.farmers2customers.net/api/v1`

## 2. Full Android Device Journey (Android 13, 14, 15, 16)
1. Cold launch -> `AnimatedSplashScreen` -> Onboarding -> Guest browsing.
2. Location picker: Leaflet/OSM map tap, satellite toggle, GPS permission prompt (allow & deny fallback), manual address entry, nearest-outlet discovery (HSR Layout / Devarachikkanahalli / Mangammanapalya).
3. Category & product browsing, pack variant switch, outlet-specific pricing, add/update cart.
4. OTP sign-in, guest-to-account cart migration, checkout validation, COD order & Razorpay sandbox order.
5. Order confirmation, order history, order detail, support ticket, notification preferences.
6. Logout & `Profile -> Delete Account` (`DELETE` confirmation, token revocation, login blocked afterward).

## 3. Negative Scenarios
- Invalid/expired OTP, unserviceable area, offline outlet, out-of-stock item, duplicate checkout tap, Razorpay cancel/failure, offline banner recovery, permission denial.
