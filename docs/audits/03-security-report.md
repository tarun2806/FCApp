# 03 — Security and Authorization Report

Date: 2026-12-01. Scope: backend authn/authz, OTP, JWT/refresh rotation, RBAC/outlet isolation, payments/webhooks/refunds, CORS/headers, mobile token storage, infrastructure exposure.

## Executive status

Phase 3 is **mostly verified with focused evidence**, but it is **not fully accepted**:

- JWT, OTP, refresh rotation/reuse, rate limiting, outlet-scoped order/delivery/analytics authorization, payment signature verification, webhook dedup, and mobile SecureStore usage are verified by code inspection plus focused integration tests.
- One real defect was found and fixed: `FINANCE_STAFF` could execute refunds. Refund initiation is now restricted to `SUPER_ADMIN`/`BUSINESS_OWNER`; finance retains read/reconciliation access.
- Role-scope decisions for `FINANCE_STAFF` cross-outlet payment visibility and `SUPPORT_STAFF` global ticket access still require explicit approval before being called final.
- Live Razorpay sandbox, Terraform apply-time controls, native device testing, and comprehensive XSS/injection scanning remain unverified.

## Verified controls

| Area | Evidence | Result |
|---|---|---|
| JWT access tokens | `JwtTokenProvider` verifies RS256 signature, issuer, audience, expiry; `JwtAuthenticationFilter` builds `ROLE_*` authorities | PASS |
| Access-token TTL | `SecurityProperties.Jwt.accessTokenTtl = 15m`; refresh TTL 30d | PASS |
| Refresh rotation/reuse | `TokenService` + replay store; focused concurrency tests | PASS |
| OTP | BCrypt-hashed 6-digit codes, 5-min TTL, max 5 attempts, single-use, per-destination request/verify throttles | PASS |
| Staff login | BCrypt(12), uniform unknown-email 401, per-account lockout after 5 failures | PASS |
| Rate limiting | `RateLimitFilter` buckets for OTP request/verify, staff login, refresh/logout; trusted-proxy XFF handling | PASS |
| CORS/headers | Explicit origin allow-list, credentials allowed for refresh cookie, bearer auth, CSRF disabled for stateless API, HSTS/XFO/nosniff/referrer policy | PASS |
| Request correlation | `X-Request-Id` echoed only when safe, generated otherwise | PASS |
| Outlet isolation | `OutletScopeService` enforced on admin orders, delivery quote/book/cancel, analytics, products/service areas/inventory in focused tests | PASS |
| Customer IDOR pattern | Customer order/support/notification endpoints scope by `principal.userId()`; cross-user access returns 404 | PASS |
| Payments | Razorpay checkout signature verify, webhook HMAC verify, 256KB payload cap, `webhook_events` dedup, retry/backoff | PASS code path; live provider NOT TESTED |
| Refunds | Idempotency-key replay, over-refund rejection, audit entry, offline channels marked processed | PASS; execution auth tightened this phase |
| Mobile storage | Refresh token in `expo-secure-store`; access token memory-only in `api.js`/`auth.jsx` | PASS code inspection; device NOT TESTED |
| Web token storage | Customer-web access token memory-only; refresh via httpOnly cookie | PASS code inspection |

## Defect fixed in Phase 3

### SEC-P3-01 — FINANCE_STAFF could execute refunds — FIXED

- Before: `AdminPaymentController` class-level `@PreAuthorize` allowed `FINANCE_STAFF` for all payment admin endpoints, including `POST /api/v1/admin/orders/{orderId}/refunds`.
- Fix: refund endpoint now requires `SUPER_ADMIN` or `BUSINESS_OWNER` via method-level `@PreAuthorize` plus an explicit role check; `FINANCE_STAFF` still can list payments/refunds and run COD reconciliation.
- Evidence: `Phase5fIntegrationTest.refund_offlineChannel_processed_idempotent_andScopeEnforced` updated — finance refund attempt returns 403, owner refund succeeds, idempotent replay and over-refund rejection still pass. `Phase5fIntegrationTest`: 6 tests, 0 failures, 0 errors, 108.5 s.

## Focused test evidence

| Command | Result |
|---|---|
| `mvn -q -Dtest=PhaseConcurrencyIntegrationTest,ConcurrencyIntegrationTest test` | PASS earlier focused run |
| `mvn -q -Dtest=PhaseSecAIntegrationTest,Phase5eIntegrationTest test` | PASS: 6/6 and 8/8 |
| `mvn -q -Dtest=Phase5gIntegrationTest,EmailOtpIntegrationTest test` | PASS: 5/5 and 7/7 |
| `mvn -q -Dtest=Phase5fIntegrationTest test` after refund auth fix | PASS: 6/6, 108.5 s |
| customer-web `npm test -- --run` | PASS 1/1 |
| customer-web `npm run build` | PASS |

## Role permission matrix — current verified state

| Endpoint group | SUPER_ADMIN | BUSINESS_OWNER | FINANCE_STAFF | SUPPORT_STAFF | ORDER_STAFF | OUTLET_MANAGER |
|---|---|---|---|---|---|---|
| `/admin/stores/{id}/orders*` | all | all | — | — | own outlet | own outlet |
| `/admin/stores/{id}/orders/{id}/delivery*` | all | all | — | — | own outlet | own outlet |
| `/admin/payments`, `/admin/refunds`, `/admin/reconciliation/cod` | all | all | cross-outlet read/reconcile | — | — | — |
| `POST /admin/orders/{id}/refunds` | yes | yes | **denied** | — | — | — |
| `/admin/support/tickets*` | all | all | — | global | — | allowed by role; outlet partition not implemented |
| `/admin/analytics/*` | all | all | payments-scope path exists | — | — | own outlet enforced |
| `/admin/coupons`, `/admin/products` global admin | all | all | — | — | — | role-gated |

## Open approval items

1. **FINANCE_STAFF cross-outlet payment visibility** — currently allowed for payment list/refund list/COD reconciliation. Confirm this is intended; do not add finance to `OutletScopeService.ALL_OUTLET_ROLES` globally.
2. **SUPPORT_STAFF global ticket access** — support tickets are not outlet-partitioned today. Partitioning requires schema/design approval.
3. **OUTLET_MANAGER on support tickets** — role can access support endpoints, but tickets are not partitioned by outlet; decide whether to restrict or accept global queue visibility.
4. **Live payment provider verification** — Razorpay sandbox keys/signatures/webhook delivery are not tested.
5. **npm audit** — prior audit recorded 6 vulnerabilities; not triaged in this phase.

## Not verified / blocked

- Live Razorpay sandbox checkout, webhook delivery, refund settlement.
- Terraform apply-time security (Terraform CLI unavailable; resources never applied).
- Native Android/iOS device testing.
- Comprehensive DAST/XSS/SQLi scanning; current evidence is code review plus focused API tests.
- Full backend suite after all Phase 2/3 fixes; baseline full suite remains the only aggregate run.

## Conclusion

Phase 3 found one actionable authorization defect and fixed it with regression coverage. The platform’s authN/authZ/payment-control posture is materially stronger than the Phase 0 baseline, but final acceptance still requires the role-scope approvals above and live provider/device/infra verification.
