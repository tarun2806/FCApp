# Google Play Release Runbook (`com.farmers2customers.customer`)

- **Purpose:** Repeatable step-by-step runbook for Internal Testing, Closed Testing (if required), and Production release.
- **Current Status:** Ready for Internal Testing build once EAS account and production API are linked.
- **Owner:** Mobile Release Engineer & Business Owner.

## 1. Pre-Build Gate
```bash
cd apps/mobile
npm ci
npx expo-doctor
npm run validate:release
npm test
npm run export:android
```

## 2. Build & Inspect Production AAB
1. Run `npx eas-cli build --platform android --profile production` (or trigger `.github/workflows/mobile-release.yml` manually).
2. Download the `.aab` and inspect its manifest (`targetSdkVersion` >= 36 for Aug 31, 2026+ policy, `package="com.farmers2customers.customer"`, no `READ_SMS` / `ACCESS_BACKGROUND_LOCATION`, `allowBackup="false"`).

## 3. Internal Testing Track
1. Upload AAB as **Draft** to **Internal testing** (`eas submit --platform android --profile production`).
2. Add internal testers and verify: fresh install, update install, OTP login, Leaflet/OSM map, outlet discovery, cart, COD + Razorpay, notifications, and `Profile -> Delete Account`.
3. Never promote to Production while any P0 defect remains open.

## 4. Rollback / Hotfix
- Increment version via EAS `autoIncrement: true` and issue a hotfix AAB; halt staged rollout in Play Console if crash rate spikes.
