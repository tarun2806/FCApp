# Phase 4 — Customer Website Experience Audit

**Date:** 2026-12-01  
**Scope:** customer-web routes, auth/cart/checkout/order/account/support flows, API contract alignment, and payment recovery.  
**Method:** source inspection + focused backend/frontend verification + Playwright E2E against an isolated local backend. Live device testing and Lighthouse were **not** run.

## Result

- Customer-web production build: **PASS**
- Customer-web unit test: **PASS** (`tests/unit/App.test.jsx`, 1/1)
- Customer-web Playwright E2E: **PASS** — **31/31** chromium tests, 1.3m, against isolated `f2c_e2e` backend on `:18082` + preview on `:5199`
- Backend compile: **PASS**
- Focused backend payment/order coverage: **PASS** (`Phase5fIntegrationTest` 6/6)
- Full backend suite after fixes: **NOT RERUN end-to-end**; pre-fix run was 113 tests / 4 failures, and the affected classes were rerun green

## Journey audit summary

| Journey | Evidence | Status |
|---|---|---|
| Discovery/location | Public catalogue reads, outlet-scoped queries, `browseOutlet`/`LocationSheet` inspected; seeded-outlet test assumptions corrected; Playwright discovery specs pass | PASS code-level + Playwright E2E |
| Catalogue/search/category | Public `/categories`, `/products`, `/p/:slug` routes and `products.js` hooks inspected against public catalogue APIs; home/category browsing covered by E2E | PASS code-level + Playwright E2E |
| Product detail | Outlet resolution via query/store/discovery inspected; public product API is outlet-scoped; golden journey covers product → cart | PASS code-level + Playwright E2E |
| Cart / migration | Authenticated cart APIs, offline cart queue, migration page inspected; offline cart sync covered by E2E | PASS code-level + Playwright E2E for cart/offline; migration flow NOT E2E |
| Checkout/quote | `CheckoutRequestDto`/`CheckoutQuoteDto` contract inspected; quote/place/COD/coupon/idempotency covered by E2E | PASS code-level + Playwright E2E |
| Payment recovery | **Defect found and fixed** — see WEB-P4-01 | PASS focused |
| Order confirmation/detail/list | Order detail exposes owner-scoped payment resume; COD order history/detail covered by E2E | PASS code-level + focused API test + Playwright E2E |
| Account/profile/addresses/wishlist/support/notifications | Routes and authenticated API calls inventoried; addresses/checkout covered by E2E; wishlist/support/notifications remain code-level | PASS code-level; partial Playwright E2E |
| Mobile-responsive chrome | `MobileChrome`, bottom nav, location sheet inspected; no horizontal-overflow defect confirmed by code inspection | NOT DEVICE/SCREENSHOT TESTED |

## Defect fixed

### WEB-P4-01 — Pending online payment could not be resumed after leaving confirmation

**Before:** `RazorpayCheckout` only read `sessionStorage['f2c.pendingPayment']`, which is written by checkout and consumed on the confirmation page. If the customer left `/order/:orderNumber/confirmed`, cleared the tab session, or reopened the order later, there was no customer-owned way to fetch the Razorpay order id/amount/key again. Order detail showed payment status but had no “Pay now” path.

**Fix:**
- Added owner-scoped `GET /api/v1/orders/{orderNumber}/payment` returning `OrderPlacedDto.PaymentInfo` only when the latest payment is a resumable Razorpay online payment (`ONLINE`/`RAZORPAY`, `INITIATED`/`AUTHORIZED`/`FAILED`).
- If the provider order id is missing for an `INITIATED`/`AUTHORIZED` payment, the endpoint reuses `PaymentService.initializeGatewayOrder` recovery path; if initialization is still unavailable it returns 503 rather than exposing a broken checkout.
- Captured/refunded/COD/non-Razorpay payments return 404; another customer’s order returns 404 via existing ownership check.
- `OrderDetailPage` fetches the resume payload only for `paymentMethod === 'ONLINE'` and renders `RazorpayCheckout` with `autoOpen={false}` so the customer gets an explicit “Pay now” action instead of an unsolicited modal.
- `RazorpayCheckout` now accepts an explicit `payment` prop, still supports the confirmation-page `sessionStorage` payload, and ignores a stored payload whose `orderNumber` does not match the current order.

**Evidence:**
- `Phase5fIntegrationTest.razorpayVerify_badSignature_rejected_goodSignature_captures` now asserts:
  - owner `GET /orders/{orderNumber}/payment` → 200 with `razorpayOrderId` and `keyId`
  - other customer → 404
  - after capture → 404
- `Phase5fIntegrationTest`: **6/6 PASS**, 65.36s
- customer-web `npm test -- --run`: **1/1 PASS**
- customer-web `npm run build`: **PASS**

### WEB-P4-02 — Silent refresh left the response body unread on non-OK

**Found by:** Playwright offline spec (`catalogue remains browsable from cache while offline`) timing out on `page.reload({ waitUntil: 'networkidle' })`.

**Root cause:** `tryRefresh()` in `src/lib/api.js` returned `null` for `!res.ok` without consuming the response body. The browser could keep the `/auth/refresh` fetch open, preventing `networkidle` and leaving an idle socket on every guest page load.

**Fix:** `tryRefresh()` now always drains the response text before checking `res.ok`, then parses JSON only for successful responses.

**Evidence:**
- Focused offline spec after fix: **2/2 PASS**
- Full customer-web Playwright suite: **31/31 PASS**
- customer-web `npm test -- --run`: **1/1 PASS**
- customer-web `npm run build`: **PASS**

## Backend suite repairs discovered during verification

The post-Phase-3 full backend run completed with **113 tests, 4 failures, 0 errors**. Affected classes were fixed/rerun:

| Failure | Cause | Fix | Focused result |
|---|---|---|---|
| `PhaseTr2.outletStatus_inactiveAccepted...` expected 200 got 500 | `V0019` was an empty placeholder; `chk_stores_status` still rejected `INACTIVE` | Added forward migration `V0023__store_status_inactive.sql` | `PhaseTr2` 4/4 PASS |
| `Phase5c.adminStoreLifecycle...` serviceable expected false got true | Test coordinates overlapped seeded launch outlet coverage | Moved test outlet/discovery coordinates outside seeded coverage | `Phase5c` 12/12 PASS |
| `Phase5c.productLifecycle...` store create expected 201 got 400 | Test omitted required `state` | Added `"state":"Karnataka"` | `Phase5c` 12/12 PASS |
| `PhaseTr1.pincodeDiscovery_viaSavedAddress...` expected false got true | Test used seeded launch pincode `560102` | Uses non-seeded pincode `560777` for empty-state assertion | `PhaseTr1` 7/7 PASS |

## Remaining Phase 4 gaps

- Playwright E2E for customer-web has now been run: **31/31 PASS** against an isolated local backend (`f2c_e2e`, rate-limit disabled to avoid localhost per-IP OTP throttling; per-phone OTP limit still enforced). Admin-web E2E remains not run.
- Lighthouse/Core Web Vitals, bundle analysis, image optimization, and request optimization were **not run**.
- Responsive screenshot matrix and accessibility audit were **not run**.
- Live Razorpay sandbox checkout was **not run**; verification is signature/contract-level plus mocked provider data in tests.
- Full backend Maven suite should be rerun end-to-end after the V0023/test fixes for a clean aggregate result.
