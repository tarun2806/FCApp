# 02 — Security Audit (OWASP ASVS / Top 10)

Date: 2026-12-01. Scope: backend, web, mobile, infra.

## Verified strong controls

- **AuthN**: OTP (SMS/EMAIL) + staff password login; no account enumeration (uniform 200); BCrypt(12); JWT RS256 via PEM keys (ephemeral dev fallback logged); refresh tokens opaque, SHA-256 hashed at rest, rotation + family reuse detection + grace window + conditional revoke (`TokenService`); httpOnly `SameSite=Strict` path-scoped refresh cookie.
- **AuthZ**: `/api/v1/admin/**` role-gated at filter level; `@PreAuthorize` per controller; customer endpoints scope by `principal.userId()` (verified OrderController/UserController — IDOR-safe pattern); `OutletScopeService` for store_users membership.
- **Rate limiting**: per-endpoint buckets on `/auth/**` (OTP 10/h, verify/login 5/min, refresh 60/h); XFF honored only from trusted proxies.
- **Payments**: server-side HMAC-SHA256 signature verify (constant-time compare), webhook signature verify + payload cap (256KB) + dedup via `webhook_events` + retry/backoff/dead-letter + reconciliation sweep; checkout idempotency-key unique constraint; stock reservation atomic `SELECT…FOR UPDATE` + ledger.
- **Transport/headers**: stateless sessions, CSRF disabled deliberately (bearer-only; refresh cookie SameSite=Strict), HSTS on HTTPS only, X-Content-Type-Options, frame deny, referrer policy, permissions policy.
- **Infra (Terraform, never applied)**: RDS `publicly_accessible=false`, DB/Redis SGs accept only app SG, ALB only 80/443 public, S3 public-access block + OAC, secrets in Secrets Manager, WAF optional.
- **Mobile**: refresh token in `expo-secure-store`, access token memory-only.

## Findings

| ID | Severity | Finding | Status |
|---|---|---|---|
| SEC-01 | **High** | Outlet-scoped staff could access ANY outlet's orders/delivery endpoints — `AdminOrderController` & `AdminDeliveryController` never consulted `OutletScopeService` (spec ROLE_PERMISSION_MATRIX §3 requires per-request scope). | **FIXED** — `requireOutletAccess()` added to all store-scoped endpoints; 403 on mismatch. |
| SEC-02 | Medium | `AdminPaymentController` (`/admin/payments?storeId=`, refunds, COD reconciliation) and `AdminSupportController` do not enforce outlet scope. FINANCE_STAFF/SUPPORT_STAFF cross-outlet intent is ambiguous in the matrix — **NEEDS APPROVAL** before restricting (risk of locking out legitimate finance/support roles). | OPEN |
| SEC-03 | Low | `ImportController` accepts any `.csv` by extension only; relies on Spring Boot default multipart limits (1MB file / 10MB request). Content is parsed as CSV so injection risk is low. | ACCEPTED |
| SEC-04 | Info | `application.yml` — verify `F2C_JWT_*` PEM keys and Razorpay secrets are set in deployed envs; dev falls back to ephemeral keys (warns). | VERIFY AT DEPLOY |
| SEC-05 | Info | npm audit: 6 vulnerabilities (4 moderate, 2 critical) in workspace deps — not triaged; `audit fix --force` could break. | OPEN |

## Not verified (blocked)

- Live Razorpay sandbox verification (no credentials; `F2C_PAYMENTS_ONLINE_ENABLED=false` locally).
- Terraform apply-time security (never applied per README).
- Device-level mobile testing (Expo Go; Razorpay needs dev build).

## SEC-02 — Endpoint-level permission matrix (prepared, awaiting approval)

| Endpoint group | SUPER_ADMIN | BUSINESS_OWNER | FINANCE_STAFF | SUPPORT_STAFF | ORDER_STAFF | OUTLET_MANAGER |
|---|---|---|---|---|---|---|
| `/admin/stores/{id}/orders*` | all | all | — | — | own outlet ✅ enforced | own outlet ✅ enforced |
| `/admin/stores/{id}/orders/{id}/delivery*` | all | all | — | — | own outlet ✅ enforced | own outlet ✅ enforced |
| `/admin/payments`, `/admin/refunds`, `/admin/reconciliation/cod` | all | all | cross-outlet (current) — matrix ambiguous 🟡 | — | — | — |
| `/admin/support/tickets*` | all | all | — | global ✅ (matrix) | — | own-outlet orders 🟡 (not partitioned today) |
| `/admin/audit-logs` | all | all | — | — | — | own outlet only (implemented, requires storeId) |
| `/admin/analytics/*` | all | all | payments-scope 🟡 | — | — | own outlet (service-enforced) |
| `/admin/coupons`, `/admin/products` (global) | all | all | — | — | — | — |

**Recommendation (smallest secure change):**
1. Add `FINANCE_STAFF` and `SUPPORT_STAFF` to a documented cross-outlet exemption *only for their specific endpoints* (payments/refunds for finance; support tickets for support) — do NOT add them to `OutletScopeService.ALL_OUTLET_ROLES` globally, since that set is also used by analytics/store-listing paths.
2. Split refund execution (`POST /admin/orders/{id}/refunds`) to SUPER_ADMIN/BUSINESS_OWNER only, or add an explicit `refund:execute` permission check + audit entry (already audited via AuditService).
3. Defer support-ticket outlet partitioning — requires schema change (store_id on tickets); document as future work.
