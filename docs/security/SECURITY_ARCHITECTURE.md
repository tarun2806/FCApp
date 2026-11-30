# Farmers2Customers — Security Architecture

**Version:** 1.0 (Phase 2) · Status: implemented — Spring Security is the enforcement point; Phase-1/2 hardening (lockout, token rotation, webhook retry, trusted proxies) is in code. Retain for the security model rationale.
Implements NFR-SEC-001..008 and ROLE_PERMISSION_MATRIX.md. Backend (Spring Security) is the only enforcement point.

## 1. Authentication

### 1.1 Customers — phone + OTP
- `POST /auth/otp/request`: E.164 Indian mobile validated; OTP = cryptographically random 6 digits; **stored as hash** in `otp_challenges` (never plaintext); TTL ≤10 min; `max_attempts` (5); single-use (`consumed_at`); rate-limited per phone and per IP.
- `POST /auth/otp/verify`: constant-time code comparison; on success issues token pair; first verify creates `users` row + `CUSTOMER` role + consent records.
- OTP sender behind `OtpSender` interface; dev mode logs OTP; production uses DLT-registered SMS provider (pending PBD-INT-002).

### 1.2 Staff — email + password
- Passwords hashed with **BCrypt** (cost ≥12); never logged, never returned by any API.
- Staff 2FA (TOTP) recommended before launch (FR-AUTH-007, P2).
- Bootstrap: first SUPER_ADMIN created once from env vars (`F2C_BOOTSTRAP_ADMIN_*`); no default credentials in code or migrations.

### 1.3 Tokens
- **Access token:** JWT, ~15 min, signed RS256/ES256 (asymmetric — enables future introspection/revocation checks); claims: `sub` (user id), `userType`, `roles`, `iat`, `exp`, `jti`.
- **Refresh token:** opaque random 256-bit, stored **SHA-256 hashed** in `refresh_tokens`; ~30-day expiry; rotation on every `/auth/refresh`; `family_id` chains rotations — **reuse of a rotated/revoked token revokes the entire family** (theft detection).
- `/auth/logout` revokes the presented refresh token; admin can disable user → all their tokens rejected (user status checked per request or via short-TTL cache).
- Tokens transmitted only over TLS; web refresh token in `httpOnly; Secure; SameSite=Strict` cookie scoped to auth endpoints; mobile in platform secure storage (Keychain/Keystore). Access token in memory.

## 2. Authorization

### 2.1 Model
- Authentication ≠ authorization. After JWT validation, a `StaffContext` is built: user id, roles, `storeIds` from `store_users`.
- **Role checks:** `@PreAuthorize("hasRole('OUTLET_MANAGER')")` etc. mapped from JWT roles.
- **Outlet checks:** custom `OutletAccessEvaluator` — for any `/admin/stores/{storeId}/**` or body-supplied `storeId`, verifies membership unless caller has SUPER_ADMIN/BUSINESS_OWNER. Membership cached ≤60 s (Redis) so revocations propagate quickly.
- **Customer scoping:** every customer query filters by `user_id` from the JWT principal — request parameters can never select another user's data.
- Denials: 401 unauthenticated, 403 authenticated-but-unauthorised; no existence leakage for other outlets' resources (uniform 404 where appropriate).

### 2.2 Permission source of truth
`ROLE_PERMISSION_MATRIX.md`. Endpoint→role mapping lives beside controllers (annotations) and is reviewed against the matrix in CI checklist.

## 3. Transport & headers

- TLS everywhere (ALB → app; CloudFront → clients). HSTS enabled.
- Security headers: `Content-Security-Policy` (report-only initially for web), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`.
- CORS: explicit allow-list of web/admin origins per environment; no wildcard with credentials; mobile uses no CORS.

## 4. CSRF
- Stateless JWT in `Authorization` header (not cookies for API calls) → classic CSRF largely N/A.
- The httpOnly refresh cookie is `SameSite=Strict` + path-scoped to `/api/v1/auth/refresh|logout` only; mutating endpoints require Bearer token, so CSRF tokens are not required. Documented decision (ADR).

## 5. Rate limiting & abuse

Redis-backed token bucket per key (IP + principal + endpoint class):

| Endpoint class | Limit (proposed) |
|---|---|
| `/auth/otp/request` | 3/phone/10min, 10/IP/hour |
| `/auth/*/login`, `/auth/otp/verify` | 5/min/IP, 20/hour/account |
| `/checkout/place`, `/cart/migration/confirm` | 10/min/user |
| Webhooks | per-provider generous limit + signature gate |
| Public catalogue reads | high limit + Redis cache |

Exceed → `429 RATE_LIMITED` with `Retry-After`.

## 6. Injection & input safety

- **SQLi:** Spring Data JPA parameterised queries only; native queries must use bound parameters; `ddl-auto=validate`; no string-concatenated SQL.
- **XSS:** JSON APIs only; web/admin escape by default (React); `Content-Type` strict; CSP on static hosts.
- **Validation:** Bean Validation on all DTOs; server-side re-validation of prices/stock/permissions — client values never trusted for money or access.
- **Mass assignment:** DTO records whitelist fields; entities never bound directly.

## 7. File upload security

- Product images & import files: MIME sniffing + extension allow-list (jpg/png/webp/pdf-csv-xlsx), max size (images 5 MB, imports 10 MB), image re-encode/strip metadata option, storage outside web root in S3, served via signed/CDN URLs.
- Import files parsed with streaming + row caps; formula-injection guarded on export.

## 8. Payment & delivery webhooks

- Razorpay: `X-Razorpay-Signature` HMAC-SHA256 over raw body with webhook secret; reject before parsing on mismatch; dedup via `webhook_events(source,event_id)`; timestamp tolerance window; raw payload retained.
- Delivery providers: adapter-specific signature/token verification (defined per provider on selection).
- Webhook endpoints bypass JWT but are rate-limited and logged; processing async after dedup insert; replay-safe handlers.

## 9. Secrets & configuration

- AWS Secrets Manager → injected as env vars at task start; `.env` git-ignored; only `.env.example` committed; CI secret scanning.
- DB stores **no secrets**: `delivery_providers.config_json` and `store_settings` hold non-secret config only; gateway keys, webhook secrets, API keys live in Secrets Manager.
- Spring profiles per environment; no credentials defaulted in `application-*.yml` (already the pattern).

## 10. Data protection & privacy (DPDP Act 2023 awareness)

- PII minimisation: collect phone/name/address/contact only as needed.
- Consent capture: `consent_records` + `marketing_consent` flag; consent required before marketing notifications.
- Account deletion endpoint (`DELETE /users/me`) → anonymisation workflow; order/payment records retained per legal accounting needs but delinked from PII.
- Data export: support ticket channel initially; formal export API P3.
- Audit logs record actor/action/entity — support breach investigation.

## 11. Audit logging

`audit_logs` written (async) for: auth events (login success/fail, OTP requests), staff/role/outlet changes, price changes, stock adjustments, refunds, settings changes, import apply, account deletion. Fields: actor, action, entity, store scope, IP, timestamp. Read access: SUPER_ADMIN/BUSINESS_OWNER.

## 12. Threat scenarios & mitigations

| Threat | Mitigation |
|---|---|
| Credential stuffing / OTP brute force | Rate limits, attempt caps, hashed OTP, lockout signals |
| Stolen refresh token | Rotation + family revocation on reuse; short access TTL |
| Cross-outlet data access by staff | Server-side `store_users` check on every scoped endpoint; tests T-SEC-01..03 |
| Price/stock tampering by client | Server revalidation at quote/place; client values informational only |
| Overselling race | DB row locks/atomic updates + CHECK constraints (see DATABASE_DESIGN §inventory) |
| Forged payment success | Signature/HMAC verification + webhook dedup; order confirms only server-side |
| Webhook replay | `webhook_events` unique (source,event_id) + timestamp tolerance |
| Malicious upload | MIME/size validation, re-encode, S3 isolation |
| SQLi/XSS | JPA parameterisation, React escaping, CSP, nosniff |
| Insider abuse | Audit logs, least-privilege roles, outlet scoping |
| Secret leakage | Secrets Manager, no secrets in repo/DB, CI scanning |
| DoS on discovery/checkout | Rate limits, Redis cache, pagination caps, ALB-level controls |

## 13. Security testing obligations

Per `INITIAL_TESTING_REQUIREMENTS.md` §7 (T-SEC-01..10): cross-outlet access, role escalation, token reuse, OTP abuse, injection, upload abuse, webhook forgery, bootstrap hygiene. Plus annual/pen-test style review before production launch (SRS P0-13/P0-16).
