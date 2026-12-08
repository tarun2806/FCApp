# 03 — Security & Authorization Remediation Report

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Verified controls (code inspection + 114-test backend suite, this session)

| Area | Evidence | Status |
|---|---|---|
| JWT | RS256 signature, issuer `f2c-api`, audience `f2c-clients`, 15 m access TTL, 30 d refresh TTL; ephemeral dev keypair with warning; PEM via env in deployed envs | VERIFIED |
| Refresh rotation | Commit-gated replay store; concurrent refresh → one 200 + 401s; grace-window replay returns same successor; reuse revokes family; `F2C_REFRESH_ROTATION_GRACE` configurable | VERIFIED (`RefreshCheckoutConcurrencyIntegrationTest`) |
| OTP | BCrypt-hashed 6-digit, 5-min TTL, 5 attempts, single-use, request+verify throttles, SMS/EMAIL channels, audit events | VERIFIED (`OtpRateLimitTest`, `EmailOtpIntegrationTest`, `AuthFlowIntegrationTest`) |
| Staff auth | BCrypt(12), uniform 401 for unknown email, per-account lockout 5/15 m + per-IP rate limit | VERIFIED (`AuthSecurityIntegrationTest`) |
| RBAC filter | `/api/v1/admin/**` restricted to staff roles at SecurityFilterChain; method-level `@PreAuthorize` per controller | VERIFIED |
| Outlet isolation | `OutletScopeService` enforced on admin orders/delivery/analytics/catalog/service-areas/inventory; cross-outlet → 403 | VERIFIED (focused tests in suite) |
| Customer IDOR | Customer order/support/notification endpoints scope by principal; cross-user → 404 | VERIFIED |
| Payments | Razorpay checkout signature HMAC-SHA256 constant-time compare; webhook signature verify BEFORE dedup; 256 KB payload cap; `webhook_events` insert-first dedup; retry/backoff; payment state only advanced on verified capture | VERIFIED (`PaymentDeliveryIntegrationTest`) |
| Refunds | Idempotency-key replay, over-refund rejection, audit entries; execution restricted to SUPER_ADMIN/BUSINESS_OWNER (FINANCE_STAFF read/reconcile only) | VERIFIED |
| CORS/headers | Explicit origin allow-list, credentials for refresh cookie, HSTS/XFO/nosniff/referrer-policy, stateless sessions, CSRF disabled (bearer-only API — correct for this architecture) | VERIFIED |
| Rate limiting | `RateLimitFilter` on OTP/staff-login/refresh/logout; local or Redis backend; trusted-proxy XFF gated by `F2C_TRUSTED_PROXIES` | VERIFIED |
| Request correlation | `X-Request-Id` sanitized echo/generation | VERIFIED |
| Mobile token storage | Refresh token in expo-secure-store; access token memory-only | VERIFIED (code inspection; device test pending) |
| Web token storage | customer-web access token memory-only; refresh via httpOnly cookie | VERIFIED (code inspection) |

## Defects fixed this session

| ID | Severity | Fix | Files |
|---|---|---|---|
| SEC-01 | Medium | Terraform: Razorpay credentials/webhook secret and SMS provider config were not wired into Secrets Manager or the ECS task — online payments and SMS OTP could never work in deployed envs. Added sensitive variables (`razorpay_*`, `sms_*`), secret JSON keys, and ECS `secrets` injection; moved `F2C_REDIS_PASSWORD` from plaintext `environment` to `secrets`; `F2C_PAYMENTS_ONLINE_ENABLED` now derives from key presence | `infrastructure/terraform/{main.tf,variables.tf,versions.tf}` |

`terraform fmt` + `terraform validate`: **PASS** (aws provider ~> 6.0, lock file generated).

## Dependency vulnerability audit (fresh, this session)

| Workspace | Result | Detail |
|---|---|---|
| `apps/customer-web` | 3 vulnerabilities (2 critical, 1 moderate) | `tinypool` prototype-pollution→RCE via **vitest** (devDependency only, not shipped). Fix requires vitest 4.x — breaking; APR-006 approval required |
| `apps/admin-web` | 3 vulnerabilities (2 critical, 1 moderate) | Same vitest/tinypool chain — dev-only |
| `apps/mobile` | 3 moderate | `minimatch` via `@expo/fingerprint`→`expo`; `npm audit fix --force` would DOWNGRADE expo to 52.x — do NOT apply; needs Expo SDK upgrade plan |
| `backend` | not audited by Maven plugin | No OWASP dependency-check plugin configured; recommend adding to CI (Phase 11 workflow includes `mvn` test; consider `org.owasp:dependency-check-maven` as a non-blocking CI step) |

All web vulnerabilities are in **build/test tooling**, not runtime bundles. Risk: low for production users; medium for dev machines/CI. No safe non-breaking fix exists → documented, approval-gated.

## Open business-policy decisions (NOT changed — require approval, APR-005)

1. `FINANCE_STAFF` can list payments/refunds across **all outlets** (class-level `@PreAuthorize` on `AdminPaymentController` includes FINANCE_STAFF; no outlet scoping on payment reads). Decision needed: restrict to assigned outlets?
2. `SUPPORT_STAFF`/`OUTLET_MANAGER`/`ORDER_STAFF` can access the **global** support-ticket queue (`AdminSupportController` has no outlet filter; tickets are not outlet-linked). Decision needed.
3. Refund execution already restricted to SUPER_ADMIN/BUSINESS_OWNER — confirm this matches business intent.

## Not verified (honest gaps)

- No DAST/XSS sweep tool run; XSS review was manual (React escaping + no `dangerouslySetInnerHTML` spotted in spot check — not exhaustive).
- Live Razorpay sandbox signature/webhook round-trip: BLOCKED (no credentials).
- Terraform apply-time controls (actual security groups, WAF rule behavior): statically reviewed only.
- SMS OTP: no provider configured (see docs 07).

**Status: VERIFIED for code-level controls; CONDITIONALLY READY pending APR-005 decisions and credentialed live tests.**
