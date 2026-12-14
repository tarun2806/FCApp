# Google Play Setup Guide (`apps/mobile`)

- **Purpose:** Step-by-step technical setup for Expo SDK 58, EAS Build, Android configuration, and open-source Leaflet/OSM mapping.
- **Current Status:** Local configuration complete (`com.farmers2customers.customer`, SDK 58, `eas.json`, `validate:release`). EAS project linking awaits owner authentication.
- **Owner:** Mobile Release Engineer & Account Owner.

## 1. Prerequisites
- Node.js matching `.nvmrc` (or >= 22.13)
- Expo account (owned by F2C / client organization)
- Google Play Developer account (owned by F2C / client organization)

## 2. Relevant Files
- `apps/mobile/app.json` — Android package ID (`com.farmers2customers.customer`), permissions, blocked permissions, `allowBackup: false`, `expo-splash-screen`, `expo-notifications`, deep-link `intentFilters`.
- `apps/mobile/eas.json` — `development`, `preview` (APK), and `production` (AAB) profiles.
- `apps/mobile/.env.example` — Environment template (`EXPO_PUBLIC_API_BASE_URL`).
- `apps/mobile/src/components/MapPicker.js` — Leaflet + OpenStreetMap / Esri tile picker via `react-native-webview` (zero Google Maps API key or billing).

## 3. Commands & Expected Results
```bash
cd apps/mobile
npx expo-doctor          # Expected: 20/20 checks passed
npm run validate:release # Expected: [validate-release-config] PASS
npm test                 # Expected: 15/15 tests passed
npm run export:android   # Expected: dist/ exported cleanly
```

## 4. Linking EAS Project (Owner Action Required)
```bash
cd apps/mobile
npx eas-cli login
npx eas-cli init
```
This links `extra.eas.projectId` in `app.json` to the owner's Expo account. Do not invent a `projectId`.

## 5. Failure Handling
- If `validate:release` fails on `EXPO_PUBLIC_API_BASE_URL`, ensure `eas.json` production env uses `https://api.farmers2customers.net/api/v1` (HTTPS, non-local).
- If `expo-doctor` flags SDK mismatches, run `npx expo install --check`.

## 6. Map Tile Provider & App Links Notes
- **OSM / Esri Tile Usage:** `MapPicker.js` uses `tile.openstreetmap.org` (street) and Esri World Imagery (satellite) via Leaflet inside `react-native-webview`. Community `tile.openstreetmap.org` servers have no SLA and enforce the OSMF Tile Usage Policy (attribution, caching, no bulk scraping). Before high-volume production traffic, configure a commercial or self-hosted OSM tile endpoint and review Esri satellite terms.
- **Android App Links:** `app.json` configures `autoVerify: true` for `https://farmers2customers.net`. Publish `https://farmers2customers.net/.well-known/assetlinks.json` containing the Play App Signing SHA-256 certificate fingerprint so HTTPS links open directly in the app.
