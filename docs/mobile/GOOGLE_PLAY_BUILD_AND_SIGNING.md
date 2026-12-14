# Google Play Build, Signing & Security Guide

- **Purpose:** Configure EAS remote upload signing, Google Play App Signing, and release AAB verification.
- **Current Status:** `apps/mobile/eas.json` configured; EAS remote keystore generation awaits `eas build` with owner credentials.
- **Owner:** Mobile Release Engineer & Account Owner.

## 1. Signing & Credential Management
- **Google Play App Signing:** Opt into Play App Signing when creating the app in Play Console. Google holds the app signing key; EAS holds the upload keystore remotely.
- **Zero Secrets in Git:** Never commit `.jks`, `.keystore`, `google-services.json`, or Play service-account JSON files.
- **Recovery & Rotation:** Authorized owners can inspect upload key fingerprints via `npx eas-cli credentials -p android` and request an upload key reset in Play Console if compromised.

## 2. Security Controls Verified
- `android.allowBackup: false` in `apps/mobile/app.json`.
- Tokens stored in `expo-secure-store`; cleared on logout and account deletion.
- Production `EXPO_PUBLIC_API_BASE_URL` must be `https://` and non-local (`apps/mobile/src/constants/config.js`).
- `READ_SMS`, `RECEIVE_SMS`, and `ACCESS_BACKGROUND_LOCATION` explicitly blocked in `app.json`.

## 3. Build Commands
```bash
cd apps/mobile
npx eas-cli build --platform android --profile development
npx eas-cli build --platform android --profile preview
npx eas-cli build --platform android --profile production
```
