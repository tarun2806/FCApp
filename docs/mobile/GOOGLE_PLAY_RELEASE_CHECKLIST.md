# Google Play Release Checklist (`com.farmers2customers.customer`)

- **Purpose:** End-to-end gate checklist before moving from Internal Testing to Production on Google Play.
- **Current Status:** Engineering configuration complete; owner account, live backend, and device QA gates pending.
- **Owner:** Mobile Release Engineer (Dev) & Business Owner (Client).

## Checklist

| Item | Owner | Status | Notes / Acceptance Criteria |
|---|---|---|---|
| Android `package` configured (`com.farmers2customers.customer`) | Dev / Client | **Completed (Pending Client Confirm)** | Owner must confirm permanent package ID before first Play Console upload. |
| Expo SDK 58 `expo-doctor` (20/20) | Dev | **Completed** | Verified `20/20` locally. |
| Open-source map without Google Maps billing | Dev | **Completed** | `MapPicker.js` uses `react-native-webview` + Leaflet + OSM/Esri tiles. |
| `eas.json` (`development`, `preview` APK, `production` AAB) | Dev | **Completed** | Verified in `apps/mobile/eas.json`. |
| In-app Account Deletion (`Profile -> Delete Account`) | Dev | **Completed** | `DeleteAccountScreen.js` + hardened `DELETE /api/v1/users/me`. |
| Public Web Account Deletion (`/delete-account`) | Dev | **Completed** | Works signed-in or signed-out via OTP in `apps/customer-web`. |
| Android Target API Policy (API 36+ from Aug 31, 2026) | Dev | **Pending AAB Inspection** | Verify `targetSdkVersion` in built `.aab` manifest via EAS / `bundletool`. |
| EAS Login & `eas init` | Client | **Pending Client** | Requires owner's Expo account. |
| Production Backend Live (`https://api.farmers2customers.net/api/v1`) | Dev / Ops | **Pending Infra** | Hostinger VPS stack must be live with valid TLS, MSG91, Razorpay. |
| Store Assets: 512×512 icon & 1024×500 feature graphic | Dev | **Completed** | Generated in `apps/mobile/store-assets/`. |
| Store Assets: 6–8 authentic phone screenshots | Dev / Client | **Pending** | Capture on Android emulator/device once connected to staging/prod API. |
| Play Console Account, Identity & D-U-N-S (if org) | Client | **Pending Client** | Client-owned Google Play Developer account. |
| Data Safety, Content Rating, Ads, App Access forms | Client + Dev | **Pending Client** | Use `GOOGLE_PLAY_DATA_SAFETY_INVENTORY.md` worksheet. |
| Physical Android / Emulator E2E (Android 13–16) | Dev | **Pending** | Run `GOOGLE_PLAY_TEST_PLAN.md` on real devices/emulators. |
| Internal Testing track validation | Dev + Client | **Pending** | Upload `.aab` as draft to Internal Testing track first. |
