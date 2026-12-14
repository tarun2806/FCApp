# Google Play Data Safety Inventory (`com.farmers2customers.customer`)

- **Purpose:** Evidence-based inventory of all personal and device data collected, transmitted, or processed by the F2C Android app and its SDKs (`expo-location`, `expo-secure-store`, `expo-notifications`, `react-native-razorpay`, `react-native-webview`).
- **Current Status:** Audited against actual source code; requires business owner approval before Play Console submission.
- **Owner:** Mobile Security Engineer & Business Owner.

## Data Collection & Sharing Matrix

| Category | Data Type | Collected | Off-Device | Shared w/ 3rd Party | Required / Optional | Purpose | Ephemeral | Encrypted in Transit | Deletable | Legal Retention |
|---|---|---|---|---|---|---|---|---|---|---|
| Personal Info | Name | Yes | Yes (F2C API) | No | Optional | Account & delivery contact | No | Yes (HTTPS) | Yes (`/users/me`) | No |
| Personal Info | Mobile number | Yes | Yes (F2C API, MSG91 OTP) | MSG91 (OTP delivery) | Required for checkout/orders | Auth & order updates | No | Yes (HTTPS) | Yes (`/users/me`) | Order audit/tax if on invoice |
| Personal Info | Email address | Yes | Yes (F2C API, SES) | AWS SES (when enabled) | Optional | Verification & receipts | No | Yes (HTTPS) | Yes (`/users/me`) | No |
| Location | Approximate / Precise GPS | Yes (foreground only) | Yes (`/store-discovery`, `/geo/reverse`) | Photon/Google Geo via backend proxy | Optional (manual address supported) | Nearest outlet discovery & pin placement | Yes (discovery) / Saved if address saved | Yes (HTTPS) | Yes | No |
| Address | Street, landmark, area, city, state, PIN | Yes | Yes (F2C API) | Delivery partner on dispatch | Required for delivery | Order fulfillment | No | Yes (HTTPS) | Yes (soft-deleted on account deletion) | Retained on historical order snapshots |
| Financial Info | Payment order / status | Yes (handled by Razorpay SDK) | Yes (Razorpay + F2C API) | Razorpay | Required for online payment (COD optional) | Payment processing & refunds | Card/UPI handled by Razorpay | Yes (HTTPS) | No | Retained for GST/accounting/disputes |
| Purchase History | Orders, items, amounts | Yes | Yes (F2C API) | No | Required when ordering | Order fulfillment & history | No | Yes (HTTPS) | No (user PII unlinked) | Retained for tax/legal compliance |
| Customer Support | Tickets & messages | Yes | Yes (F2C API) | No | Optional | Customer support | No | Yes (HTTPS) | No | Retained for support/dispute audit |
| Device / Notifications | Expo Push Token | Yes (when opted in) | Yes (`/notifications/devices`) | Expo/FCM (when enabled) | Optional | Order status notifications | No | Yes (HTTPS) | Yes (deleted on logout & `/users/me`) | No |

## Notes for Play Console Declaration
- **Encrypted in transit:** Mark **Yes** (production enforces `https://` via `resolveApiBaseUrl`).
- **Account deletion:** Mark **Yes** — both in-app (`Profile -> Delete Account`) and web (`https://farmers2customers.net/delete-account`) are implemented.
- **Ads SDKs:** None present (`react-native-maps` removed; no AdMob/advertising SDKs). Mark **No, my app does not contain ads**.
