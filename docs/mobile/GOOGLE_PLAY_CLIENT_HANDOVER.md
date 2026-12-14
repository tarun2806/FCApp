# Google Play Client Handover Checklist

- **Purpose:** Clear split of client-owned business, legal, and account actions required before Google Play submission.
- **Current Status:** Pending client action.
- **Owner:** Business Owner (Client).

## Client-Owned Actions Required
1. **Google Play Developer Account:** Create/verify under the F2C business entity (never a personal developer's private account); complete identity verification and D-U-N-S (if organization account). Note: New personal accounts created after Nov 13, 2023 require 12 opted-in closed testers for 14 continuous days before production access.
2. **Expo / EAS Account:** Authenticate `npx eas-cli login` and run `npx eas-cli init` in `apps/mobile`, then add `EXPO_TOKEN` to GitHub Actions secrets if using `.github/workflows/mobile-release.yml`.
3. **Confirm Permanent Package ID:** Approve `com.farmers2customers.customer`.
4. **Live Production Domain & Backend:** Deploy backend + customer-web to `farmers2customers.net` / `api.farmers2customers.net` with valid TLS, MSG91 DLT OTP, and Razorpay live keys.
5. **Legal & Store Approvals:** Review and approve `apps/customer-web/src/content/legal.js`, `play-store-listing.md`, and `GOOGLE_PLAY_DATA_SAFETY_INVENTORY.md`.
6. **Reviewer Access:** Create a dedicated reviewer test account and enter its instructions in Play Console **App access** (never commit credentials to Git).
7. **Play Console Invitations:** Invite developers via Play Console Users & Permissions (never share Google account passwords).
