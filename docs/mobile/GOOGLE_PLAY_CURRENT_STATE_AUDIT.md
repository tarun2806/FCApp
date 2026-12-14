# Google Play Current State Audit (`apps/mobile`)

- **Purpose:** Evidence-based audit of the F2C Android mobile app, backend contracts, and Customer Web compliance pages against Google Play Store production requirements.
- **Current Status:** Remediation implemented on branch `feature/google-play-android-release`; EAS cloud AAB build and Play Console submission remain pending owner account/credentials.
- **Owner:** Mobile Release Engineer & Business Owner.

## Initial Repository Findings & Remediation Status

| Area | Priority | Initial Finding | Current Status | File Path(s) |
|---|---|---|---|---|
| Android package & versionCode | P0 | Missing `android.package` and `android.versionCode` in `app.json` | **FIXED** (`com.farmers2customers.customer`, `versionCode: 1`, `allowBackup: false`) | `apps/mobile/app.json` |
| Expo SDK 58 schema & deps | P0 | `expo-doctor` failed (`18/20`): deprecated top-level `splash` + 6 outdated SDK 58 packages | **FIXED** (`expo-splash-screen` plugin, SDK 58 aligned, `expo-doctor` 20/20) | `apps/mobile/app.json`, `apps/mobile/package.json` |
| EAS build & submit config | P0 | `apps/mobile/eas.json` missing | **FIXED** (`development`, `preview` APK, `production` AAB + `internal`/`draft` submit; EAS `projectId` pending owner auth) | `apps/mobile/eas.json` |
| Android Map without Google Maps billing | P0 | `MapPicker.js` used `react-native-maps` (defaults to Google Maps SDK requiring API key) | **FIXED** (replaced with `react-native-webview` + Leaflet + OSM/Esri tiles; removed `react-native-maps`) | `apps/mobile/src/components/MapPicker.js` |
| In-app Account Deletion | P0 | `ProfileScreen.js` had no Delete Account flow; backend `requestAccountDeletion` didn't revoke tokens/push devices | **FIXED** (added `DeleteAccountScreen.js`, `ProfileScreen.js` link, full backend PII/token/cart/wishlist/address cleanup + audit log) | `apps/mobile/src/screens/DeleteAccountScreen.js`, `backend/.../UserAccountServiceImpl.java` |
| Public Web Account Deletion URL | P0 | `/profile/delete-account` required prior login | **FIXED** (added public `/delete-account` route with inline OTP verification when signed out) | `apps/customer-web/src/pages/DeleteAccountPage.jsx`, `apps/customer-web/src/app/router.jsx` |
| Production API HTTPS enforcement | P0 | `resolveApiBaseUrl` allowed plain `http://` remote URLs in prod | **FIXED** (rejects non-HTTPS and local/LAN URLs when `dev === false`) | `apps/mobile/src/constants/config.js` |
| Push Notifications | P1 | `expo-notifications` missing; no token registration/cleanup | **PARTIAL** (installed `expo-notifications`, added `src/lib/notifications.js` + logout cleanup; live FCM push awaits Firebase credentials) | `apps/mobile/src/lib/notifications.js` |
| Crash Error Boundary | P1 | No root `ErrorBoundary` in `App.js` | **FIXED** (privacy-safe `ErrorBoundary` wrapping root app) | `apps/mobile/src/components/ErrorBoundary.js`, `apps/mobile/src/app/App.js` |
| Store Listing Assets | P1 | `apps/mobile/store-assets/` missing | **PARTIAL** (512×512 icon, 1024×500 feature graphic, listing copy ready; real Android device screenshots pending) | `apps/mobile/store-assets/` |
| Native Android E2E & AAB | P1 | Only unit tests + Expo export in CI | **PARTIAL** (expanded `mobile.yml` + added manual `mobile-release.yml`; physical device/emulator E2E & AAB pending) | `.github/workflows/mobile.yml`, `.github/workflows/mobile-release.yml` |

## Acceptance Criteria
- `npx expo-doctor` passes 20/20.
- `npm run validate:release` and `npm test` pass.
- All P0 client-owned items (Play Console account, EAS login/project init, live domain, reviewer account, screenshots) are completed before production submission.
