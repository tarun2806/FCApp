# 10 — Security Review (OWASP API Top 10 lens)

Verified against `common/security/*`, controllers, and prior audit work.
Nothing weakened; prior hardening (SEC-01…SEC-06, REL-xx) confirmed present.

## Authentication / tokens

- JWT RS256, env-provided keys (ephemeral dev), iss/aud, 15m access / 30d
  refresh. HttpOnly `SameSite=Strict` refresh cookie, `Secure` flag env-driven.
- Refresh rotation single-use + family revocation on reuse + 30s grace replay
  store (local/redis). Cross-tab `navigator.locks` on both web clients.
- OTP: 6-digit, 5m TTL, 5 attempts, 3/phone/10m — rate-limited (429 verified
  live earlier). `F2C_DEV_OTP` logs codes only in dev.
- Staff login lockout: 5 failures/window (`RedisLoginThrottle`/local),
  per-account + per-IP layers (SEC-01).

## Authorization

- `/api/v1/admin/**` → `hasAnyRole(9 staff roles)` at the **filter** level —
  CUSTOMER tokens rejected before controllers. PASS (BOLA/BFLA outer shell).
- Outlet scoping: `OutletScopeService` Redis-cached per-user outlet set,
  `isAllOutlet` for SUPER_ADMIN/BUSINESS_OWNER; **eviction wired** on staff
  assignment change (`StoreManagementService:517`). PASS.
- Customer ownership: `ownedOrder`, `requireOwned` address, payment verify
  userId check, `findByUserId` cart scoping. PASS.
- Web clients additionally guard profile `userType` (CUSTOMER vs STAFF).

## Input / injection / SSRF

- Bean Validation on DTOs; `GlobalExceptionHandler` uniform `ErrorResponse`;
  page-size cap; webhook payload 256KB cap; geo provider base URLs are
  **env-configured constants** (Google/Photon), user input only fills query
  params — no arbitrary-URL fetch (no SSRF vector found).
- S3 uploads: `S3ImageStorageService` — verify content-type/size validation
  during implementation spot-check (PARTIAL).
- SQL: all access via JPA repositories/named queries; the few native queries
  (`currentQuantities`, scheduler `GET_LOCK`, SKIP LOCKED selects) use bound
  parameters. PASS.

## Webhooks

- Razorpay: signature over raw body verified before parse; dedup inbox;
  bounded payload. Delivery provider webhooks: per-adapter verification;
  only `supportsWebhookVerification()` adapters accept. PASS.

## Secrets / config

- No secrets in repo (`.env` gitignored pattern; `.env.example` placeholders).
- JWT keys, Razorpay keys, geo API key, DB/Redis creds all env/Secrets-Manager
  referenced. Provider `config_json` documented as non-secret only.
- CORS env-driven allowlist; trusted-proxies gate XFF; cookies Secure flag.

## Gaps

- **S1:** `GlobalExceptionHandler` lacks `OptimisticLockException` → 500
  (correctness of error contract, also see 04-G1).
- **S2:** Actuator exposes `health,metrics` — in prod these must sit behind
  ALB/auth; `management.endpoints` has no network-level restriction in-app.
  Verify Terraform/ALB rules (PARTIAL — infra-side).
- **S3:** PII in audit log `details` JSON — audit rows store reason/note
  strings; ensure no phone/email/addresses beyond what's needed (spot-check
  during implementation; audit is staff-only anyway).
- **S4:** `feedback/:token` public — unguessable token design confirmed in
  SecurityConfig comment; verify token entropy ≥128 bits (PARTIAL).
