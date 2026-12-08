# 00 — Current State Inventory (Remediation Baseline)

**Date:** 2026-12-07
**Repository:** `/Users/pc/Documents/Famers2Customers/F2C App` (remote `github.com/tarun2806/FCApp`)
**Branch:** `main`, HEAD `95f898c` — clean except untracked `backend/uploads/` (local image uploads, runtime data, should stay untracked/gitignored).

## 1. Actual architecture

Modular monolith: one Spring Boot backend serving three clients.

| Module | Stack | Entry |
|---|---|---|
| `backend/` | Java 21, Spring Boot 4.1.3, Maven, Spring Security (JWT RS256), Spring Data JPA + Hibernate `ddl-auto: validate`, Flyway, MySQL 8, Redis (optional rate-limit/replay backend), Razorpay gateway abstraction | `Farmers2CustomersApplication` |
| `apps/customer-web/` | React 19.3, Vite 6, React Router 7, Tailwind 4 | `npm run dev` :5173 |
| `apps/admin-web/` | React 19.3, Vite 6, React Router 7, Tailwind 4 | `npm run dev` :5174 |
| `apps/mobile/` | Expo SDK ~58, RN 0.88.1, React Navigation, expo-secure-store, react-native-razorpay | `npm start` |
| `infrastructure/terraform/` | `main.tf` (786 lines) + `variables.tf` (175 lines): VPC, ALB+ACM, ECS Fargate, RDS MySQL 8, ElastiCache Redis, S3+CloudFront, Secrets Manager, CloudWatch | never applied |
| `database/` | docs + ER diagram only; real schema is Flyway `backend/src/main/resources/db/migration` | — |
| `scripts/e2e.sh` | Disposable-schema E2E harness: `f2c_e2e` schema on dev MySQL :3308, backend :18082, customer vite :5199, admin vite :5298 | `npm run test:e2e` |

## 2. Module inventory (backend packages)

`analytics`, `auth` (OTP, JWT, refresh rotation, staff login, SES/logging email + OTP senders), `cart` (cart, wishlist, stock reservations/movements, cart migration), `catalog` (products, categories, variants, images, per-outlet store products/prices/inventory, CSV import, S3/local image storage), `common` (audit log, errors, security filters/config, schedulers, events), `delivery` (bookings, provider adapter incl. OWN_FLEET, webhooks), `inventory`, `notification` (in-app + device tokens + push sender abstraction), `order` (checkout, orders, coupons, status history), `payment` (Razorpay gateway, payment transactions, refunds, webhook dedup/retry), `serviceability` (store discovery/service-area), `store` (stores, staff, service areas, banners, hours), `support` (tickets).

## 3. API inventory

Documented in `docs/api/openapi.yaml` + `docs/api/api-contract.md` + `docs/audit/complete-api-inventory.md`. Controllers: public catalog/discovery/store, auth (OTP request/verify, refresh, logout, staff login, profile), cart/wishlist, checkout/orders (customer), coupons (customer+admin), admin catalog/outlet catalog/import/orders/payments/delivery/support/staff/stores/analytics/notifications/audit. Exact count: see `docs/audit/complete-api-inventory.md` (historical; controllers since renamed/consolidated — treat as approximate).

## 4. Database / migration inventory

24 Flyway migrations V0001–V0024 under `backend/src/main/resources/db/migration/`. Hibernate `validate` enforces parity. **Checksum drift confirmed:** V0010, V0012, V0013, V0014, V0015, V0022 were modified in commit `3733f1d` after being applied in `6fe8ea3` (see `docs/audit/10-bug-register.md` BUG-09 — `flyway repair` needed on any DB that applied the originals; approval-gated). V0019 and V0023 share the description `store_status_inactive` (V0023 supersedes/fixes V0019's check constraint). V0024 adds `product_name_kn`.

## 5. Test coverage (current tree)

Backend: 17 test classes under `backend/src/test` — auth flow (23 tests), email OTP (7), auth security/request-id (6), cart migration/inventory/wishlist (11), concurrency (3), coupons/notifications/support/analytics (5), customer discovery/catalog (12), DB schema migration (8), inventory/scheduler/audit (6), order lifecycle (8), OTP rate limit (1), outlet status discovery (4), payment/delivery (6), refresh+checkout concurrency (4), service-area discovery (7), S3 image storage (3), probe controller. Prior full-suite surefire reports (2026-12-02 23:xx) show all green; a fresh `mvn test` rerun is in progress this session (Testcontainers MySQL).

Web: customer-web 3 unit test files (vitest) + 7 Playwright specs; admin-web 3 unit test files + 1 Playwright spec (smoke only). Mobile: 2 node:test files (checkoutKey, config).

CI/CD: **`.github/workflows/` is empty — no CI exists.**

## 6. Infrastructure status

Terraform is static-only; `terraform` CLI not installed locally (per MASTER_TODO P8-005); never applied; no AWS credentials in repo. Compose defines local MySQL 8 (:3308) + Redis 7 (:6379). Docker Desktop was down at session start; started 2026-12-07.

## 7. Existing defects / open items (source-verified)

| ID | Severity | Item | Evidence |
|---|---|---|---|
| R-01 | P0 | Flyway checksum drift on V0010/V0012–V0015/V0022 — any pre-existing DB needs approved `flyway repair` or equivalent | git log on migration files; BUG-09 |
| R-02 | P0 | Catalogue source data (`Farmers2Customers_Original_Catalogue/data/products.{csv,json}`): 500 products, **all `selling_price`/`stock_quantity` null**, `image_download_status=PENDING` for ~all; only 21 image files exist | direct CSV/JSON inspection |
| R-03 | P0 | SMS OTP provider = `unavailable` in app config and Terraform task def; no real SMS adapter exists (only `LoggingOtpSender`/`UnavailableOtpSender`) | application.yml:115-121, main.tf:536 |
| R-04 | P0 | Razorpay online payments disabled by default (`F2C_PAYMENTS_ONLINE_ENABLED=false`); sandbox keys not configured | application.yml:128-132 |
| R-05 | P1 | No CI/CD pipelines at all | `.github/workflows/` empty |
| R-06 | P1 | Admin Playwright coverage is smoke-only (7 tests); no operational workflow E2E | `apps/admin-web/e2e/admin.spec.js` |
| R-07 | P1 | Mobile never built/run on device or emulator; Razorpay requires dev build | MASTER_TODO P6-004 BLOCKED |
| R-08 | P1 | Outstanding business decisions: FINANCE_STAFF cross-outlet payment visibility, SUPPORT_STAFF global tickets, OUTLET_MANAGER support scope (APR-005) | docs/audit/03-security-report.md |
| R-09 | P2 | npm audit: historical 6 vulnerabilities (4 moderate, 2 critical) — needs fresh `npm audit` | MASTER_TODO P6-005 |
| R-10 | P2 | Performance/Lighthouse/load testing never run | MASTER_TODO P7-001/P7-002 |

## 8. Previously fixed defects (verified in prior sessions, re-verified where possible)

- Fresh-install migration chain V0001–V0024 (BUG-01..05 fixed; V0010 generated-column insert, V0014 redundant ALTERs, V0012/V0013 restored columns, seed data restored).
- Refresh-token rotation race → single successor; reuse detection with grace window.
- Checkout overselling → pessimistic inventory locks (focused concurrency tests pass).
- FINANCE_STAFF refund execution → restricted to SUPER_ADMIN/BUSINESS_OWNER.
- Outlet-scope enforcement on admin order/delivery endpoints.
- LoginPage render-phase navigate; admin/web contract fixes (ADM-P5-*, WEB-P4-*).

## 9. Unverified claims

- "Backend suite passes 183 tests" (commit c4fbabb message) — test files were renamed/consolidated; current suite size ~114–126; fresh run in progress.
- Customer E2E "31/31 PASS" — historical; needs rerun this session.
- Admin E2E "7/7" — historical smoke only.
- "Schema parity 0 missing columns" — was verified Dec 1 against then-current migrations; V0023/V0024 added since.

## 10. External dependencies

MySQL 8 (compose :3308 / RDS), Redis 7, Razorpay (keys + webhook secret), SMS provider + DLT registration (India), AWS account + Terraform, SES for email, domain/ACM cert, Expo/EAS for mobile builds, product prices/stock from the business (catalogue intentionally has none).
