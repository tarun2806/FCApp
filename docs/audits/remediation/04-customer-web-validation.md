# 04 — Customer Website Validation

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Executed this session

| Check | Result |
|---|---|
| `npm test` (vitest) | **6/6 PASS** (apiCache 5, App 1) |
| `npm run build` (vite) | **PASS** — `dist/assets/index-*.js` 486 kB (144 kB gzip), CSS 34 kB |
| Playwright E2E via `scripts/e2e.sh` | **31/31 PASS** (1.1 min) against real backend + disposable `f2c_e2e` MySQL schema; infra torn down cleanly afterwards |

## E2E coverage verified (all passing)

- **Auth**: E.164 validation, wrong/reused OTP rejection, per-phone request limit, session me/refresh-rotation/logout, unauthenticated + bad-token rejection, guest browsing, login persistence across reload.
- **Checkout**: quote totals/payment methods/eligibility, COD order → history/detail, repeat purchase, **idempotency (same key → same order, no duplicate)**, negatives (empty cart, bad/unserviceable address), coupon validation + discount on quote, checkout page render.
- **Discovery**: pincode discovery, unserviceable/invalid pincodes, coordinate in/out of radius, exactly-one-source rule, inactive/draft outlet never recommended, location-less browsing, location page.
- **Journey**: browse → product → add to cart → cart → checkout quote (UI).
- **Offline**: catalogue browsable from cache; offline cart queued + synced on reconnect.
- **Security**: customer token rejected on admin endpoints; staff token rejected on other customers' resources; cross-customer access matrix; tampered/expired tokens; protected-route redirects; no tokens/OTPs in web storage.

## Journey checklist status

Steps 1–16 and 18–23 of the master journey (browse→OTP→cart→address→quote→coupon→COD→confirmation→history→cancel→support→notifications) are covered by API-level or UI E2E where automated; **online payment (Razorpay checkout) is NOT E2E-tested** — blocked on credentials (docs 07). Order cancellation and support-request UI paths exist in the app; support ticket lifecycle verified at API level in backend suite.

## Defects found this session

None. No code changes required in `apps/customer-web`.

## Known gaps

- Unit coverage thin (6 tests) relative to app size — E2E compensates for critical paths.
- No Lighthouse/Core Web Vitals run (see docs 09).
- Online-payment resume flow tested only at unit/contract level (`pendingPayment.js`), not live Razorpay.

**Status: VERIFIED** for all automatable journeys on current HEAD.
