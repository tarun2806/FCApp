# Google Play Privacy, Legal & Policy Requirements

- **Purpose:** Verify all public web pages and privacy disclosures required for Google Play Store review.
- **Current Status:** Routes implemented in `apps/customer-web/src/app/router.jsx` and `DeleteAccountPage.jsx`; legal copy must be reviewed and approved by the business owner before publishing on `farmers2customers.net`.
- **Owner:** Business Owner & Frontend Engineer.

## Public Routes (`apps/customer-web`)

| Requirement | Customer Web Route | Production URL | Auth Required | Status |
|---|---|---|---|---|
| Privacy Policy | `/privacy-policy` (and `/privacy` redirect) | `https://farmers2customers.net/privacy-policy` | No (Public) | Implemented (`LegalPage`) |
| Terms & Conditions | `/terms` | `https://farmers2customers.net/terms` | No (Public) | Implemented (`LegalPage`) |
| Account Deletion | `/delete-account` (and `/profile/delete-account`) | `https://farmers2customers.net/delete-account` | No (Public OTP verify or signed-in) | Implemented (`DeleteAccountPage`) |
| Refund & Cancellation | `/refund-policy`, `/cancellation-policy` | `https://farmers2customers.net/refund-policy` | No (Public) | Implemented (`LegalPage`) |
| Delivery Policy | `/delivery-policy` | `https://farmers2customers.net/delivery-policy` | No (Public) | Implemented (`LegalPage`) |
| Contact Information | `/contact` | `https://farmers2customers.net/contact` | No (Public) | Implemented (`LegalPage`) |
| Customer Support | `/support` | `https://farmers2customers.net/support` | Yes (Customer sign-in; public contact at `/contact`) | Implemented (`SupportPage`) |

## Acceptance Criteria
1. All public URLs return HTTP 200 without requiring app installation or login.
2. Business owner reviews bracketed contact/legal details in `apps/customer-web/src/content/legal.js` before going live.
3. Play Console Privacy Policy URL and Data Safety Account Deletion URL match `https://farmers2customers.net/privacy-policy` and `https://farmers2customers.net/delete-account`.
