# MASTER TODO — Farmers2Customers

**Last updated:** 2026-12-01  
**Baseline evidence:** `docs/audits/project/00-baseline-report.md`  
**Execution rule:** One phase at a time. Do not begin redesign or unrelated feature work while P0 defects remain unresolved. Do not commit, push, deploy, run production migrations, or perform Flyway repair without explicit approval.

## Central status summary

| Metric | Current value |
|---|---:|
| Overall completion | NOT ACCEPTED |
| Phase 0 baseline | PASS WITH FINDINGS |
| Phase 1 feature audit | IN PROGRESS |
| Phase 2 backend/database | FAIL / IN PROGRESS |
| Phase 3 security | PASS WITH APPROVAL ITEMS |
| Phase 4 customer web | IN PROGRESS — code-level + Playwright E2E verified; Lighthouse/a11y/responsive not run |
| Phase 5 admin web | IN PROGRESS — code-level + Playwright smoke E2E verified; operations E2E/full responsive matrix not run |
| Phase 6 mobile | IN PROGRESS — config/export fixed, native/device not tested |
| Phase 7 performance/accessibility | IN PROGRESS — responsive screenshots done; Lighthouse/a11y/backend perf not run |
| Phase 8 regression/launch | IN PROGRESS — backend suite clean; web/mobile/infra partial |
| P0 open/blocked/failed | 5 |
| P1 open/blocked/failed | 8 |
| P2 open | 0 counted yet |
| P3 open | 0 counted yet |

Statuses used below: `NOT STARTED`, `IN PROGRESS`, `PASS`, `FAIL`, `BLOCKED`, `NEEDS APPROVAL`, `NOT TESTED`.

## Phase 0 — Safety and baseline

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P0-001 | Inspect complete repository and directory structure | P1 | Repository | None | Devin | PASS | 479 tracked files; apps/backend/infrastructure/docs inventory | Inspection complete |
| P0-002 | Identify applications/modules and build entry points | P1 | All | P0-001 | Devin | PASS | Backend Maven, two Vite apps, Expo app, Terraform, Compose | Inspection complete |
| P0-003 | Inspect Git status, uncommitted changes, untracked files | P0 | Git | P0-001 | Devin | PASS | `main` ahead 1; 10 modified tracked files; untracked audit/project docs | `git status`, `git diff --check` passed |
| P0-004 | Create and verify external backup | P0 | Repository | P0-003 | Devin | PASS WITH LIMITATION | Earlier tar.gz (664 entries) and bundle verified; final dirty-tree patch/archive created in `~/f2c-backups/` | Archive listing passed; no destructive restore test; tree changed during test run |
| P0-005 | Inspect environment configuration without exposing secrets | P0 | Config | P0-001 | Devin | PASS | `.env.example`, `application.yml`; `.env` not printed | No secret values exposed |
| P0-006 | Inspect Docker services and database connectivity | P1 | Local infra | P0-005 | Devin | PASS | Redis container running; MySQL TCP/ping on 3308 | `docker compose config`, `nc`, `mysqladmin ping` passed |
| P0-007 | Inspect migrations and schema strategy | P0 | Database | P0-002 | Devin | PASS | V0001–V0022; Hibernate validate; Flyway enabled | File/config inspection complete |
| P0-008 | Inspect available tests and run baseline builds | P1 | All | P0-002 | Devin | PASS | Web builds and backend package passed | Exact results in baseline report |
| P0-009 | Run baseline unit/mobile tests | P1 | Apps | P0-008 | Devin | PASS | Customer 1/1, admin 17/17, mobile 5/5 | All passed |
| P0-010 | Run full backend baseline suite | P0 | Backend | P0-008 | Maven/Testcontainers | FAIL | Suite completed: 112 tests, 33 failures, 11 errors, 0 skipped; 11m50s | FAIL |
| P0-011 | Record failures, missing files, versions | P1 | Repository | P0-008–P0-010 | Devin | PASS | Baseline report sections 2, 4–8 | Documented |
| P0-012 | Produce baseline report and central register | P1 | Documentation | P0-011 | Devin | PASS | This file and `00-baseline-report.md` | Written |

## Phase 1 — Feature and codebase audit

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P1-001 | Inventory customer website workflows | P1 | customer-web/backend | P0-010 | Product/engineering | IN PROGRESS | Existing feature matrix exists but requires current-code verification | NOT TESTED end-to-end |
| P1-002 | Inventory admin dashboard workflows | P1 | admin-web/backend | P0-010 | Product/engineering | IN PROGRESS | Existing docs list dashboard areas | NOT TESTED end-to-end |
| P1-003 | Inventory mobile workflows | P1 | mobile/backend | P0-010 | Mobile engineering | IN PROGRESS | Expo export passes; configuration fails doctor | NOT DEVICE TESTED |
| P1-004 | Trace backend API → service → repository → database | P0 | backend | P1-001–P1-003 | Backend engineering | IN PROGRESS | 22 migrations and controllers inspected; endpoint gaps found | Backend suite failing |
| P1-005 | Produce feature completeness evidence | P1 | Documentation | P1-001–P1-004 | QA/product | NOT STARTED | `01-feature-completeness.md` is historical | NOT TESTED |

## Phase 2 — Critical backend/database fixes

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P2-001 | Verify V0001–V0023 fresh migration chain | P0 | Flyway/MySQL | P0-010 | Database engineering | PASS | V0010 generated-column insert fixed; V0023 adds INACTIVE to `chk_stores_status`; Flyway applied V0001–V0023 in Testcontainers | PASS in focused run; full suite not rerun |
| P2-002 | Verify Hibernate schema validation and parity | P0 | JPA/Flyway | P2-001 | Database engineering | NEEDS APPROVAL | Existing historical parity claim; current dirty migrations changed | NOT independently revalidated |
| P2-003 | Investigate modified historical migration checksums | P0 | Flyway | P2-001 | Database engineering | NEEDS APPROVAL | V0010, V0012–V0015, V0022 modified | No repair run; approval required |
| P2-004 | Verify existing dev database migration state | P0 | MySQL | P2-003 | DBA/operator | NEEDS APPROVAL | MySQL reachable on 3308; no production action | NOT TESTED against target DB |
| P2-005 | Prepare staging/production migration remediation plan | P0 | Operations | P2-003–P2-004 | DevOps | NEEDS APPROVAL | No destructive command executed | PLAN ONLY |
| P2-006 | Test parallel checkout and stock overselling | P0 | Orders/inventory | P0-010 | Backend engineering | PASS | `parallelCheckout_singleUnit_stock_neverOversells` passed in focused rerun; pessimistic inventory lock verified | PASS |
| P2-007 | Test refresh-token rotation and reuse detection | P0 | Auth/security | P0-010 | Security/backend | PASS | Concurrent refresh now returns one 200 and four 401; grace replay returns same successor; family revocation preserved outside grace | PASS in focused run |
| P2-008 | Investigate coupon HTTP 500 contract | P0 | Coupons/admin | P1-004 | Backend engineering | PASS | `CouponsNotificationsSupportAnalyticsIntegrationTest` coupon CRUD/validate/free-delivery tests passed; concurrent coupon usage-limit test passed | PASS focused |
| P2-009 | Reconcile support ticket endpoint contract | P1 | Support | P1-004 | Backend/API | PASS | `support_ticketLifecycle_customerAndStaff` passed: create/messages 201, transitions, ownership 404 | PASS focused |
| P2-010 | Reconcile device registration endpoint contract | P1 | Notifications/mobile | P1-004 | Backend/mobile | PASS | `notifications_deviceRegister_orderTransition_andReadOwnership` passed: register 201, invalid platform 400, unregister 204/404 | PASS focused |
| P2-011 | Reconcile analytics endpoint contract | P1 | Analytics/admin | P1-004 | Backend/admin | PASS | `analytics_reports_andOutletScoping` passed: sales/orders/inventory 200, customer 403, scoped manager 403 | PASS focused |
| P2-012 | Verify email OTP complete flow | P1 | Auth/email | P0-010 | Backend/security | PASS | `EmailOtpIntegrationTest`: 7 tests, 0 failures, 0 errors | PASS |
| P2-013 | Verify request ID, login navigation, outlet authorization fixes | P1 | Cross-module | P0-010 | QA/backend | PASS | `AuthSecurityIntegrationTest` 6/6 request-ID/login-lockout; customer-web unit 1/1 + build; `OrderLifecycleIntegrationTest` scoped order reject 403; `PaymentDeliveryIntegrationTest` delivery quote scoped 403 added and passed | PASS focused; full suite not rerun |
| P2-014 | Produce backend stability report | P1 | Documentation | P2-006–P2-013 | QA/backend | PASS | `docs/audits/02-backend-stability.md` produced with exact focused-test evidence and remaining risks | Focused concurrency PASS; full suite baseline FAIL |

## Phase 3 — Security and authorization

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P3-001 | Audit JWT, OTP, refresh rotation, reuse, expiry | P0 | Auth | P2-007 | Security engineering | PASS | `03-security-report.md`; JWT/OTP/refresh verified by code + focused tests | PASS focused |
| P3-002 | Audit RBAC, outlet isolation, IDOR, API authorization | P0 | Backend | P1-004 | Security engineering | PASS | Outlet scope enforced on orders/delivery/analytics/products/service areas/inventory; customer IDOR pattern verified | PASS focused; finance/support scope approval pending |
| P3-003 | Audit CORS, CSRF, injection, XSS, headers, secrets | P0 | Backend/infra | P1-004 | Security engineering | PASS | CORS/header/CSRF/token-storage controls verified; comprehensive XSS/injection scan not run | PASS code review; DAST NOT RUN |
| P3-004 | Audit payment signatures, webhook authenticity, duplicate processing | P0 | Payments | P1-004 | Security/payments | PASS | Razorpay signature verify, webhook HMAC, payload cap, dedup/retry verified; live provider untested | PASS code/focused; LIVE NOT TESTED |
| P3-005 | Prepare role-specific permission decisions | P0 | Authorization | P3-002 | Product/security | NEEDS APPROVAL | Refund execution restricted to SUPER_ADMIN/BUSINESS_OWNER; finance/support cross-outlet scope still needs decision | APPROVAL REQUIRED |
| P3-006 | Produce security report | P0 | Documentation | P3-001–P3-005 | Security engineering | PASS | `docs/audits/03-security-report.md` produced | PASS |

## Phase 4 — Customer website design/functionality

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P4-001 | Verify all customer journeys and API contracts | P1 | customer-web/backend | P2-014 | Product/QA | IN PROGRESS | `docs/audits/04-customer-experience.md`; routes/cart/checkout/order/account contracts inspected; WEB-P4-01 payment recovery and WEB-P4-02 refresh-body fix; Playwright E2E 31/31 PASS on isolated `f2c_e2e` backend | Code-level + Playwright E2E PASS for covered journeys; migration/wishlist/support/notifications NOT E2E |
| P4-002 | Implement/verify responsive and accessible UX improvements | P2 | customer-web | P4-001 | UI/UX/frontend | NOT STARTED | Existing redesign commit exists | NOT TESTED |
| P4-003 | Run Lighthouse, bundle, image, rendering and request optimization | P2 | customer-web | P4-001 | Performance/frontend | NOT STARTED | Bundle sizes recorded only | NOT TESTED |
| P4-004 | Produce customer experience report | P2 | Documentation | P4-001–P4-003 | QA/product | PASS | `docs/audits/04-customer-experience.md` produced with evidence and remaining gaps | Report written; acceptance NOT claimed |

## Phase 5 — Admin dashboard

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P5-001 | Verify admin operations and authorization workflows | P1 | admin-web/backend | P2-014 | Product/QA | IN PROGRESS | `docs/audits/05-admin-experience.md`; routes/API contracts inspected; ADM-P5-01/02 contract fixes, ADM-P5-03 refresh-body and ADM-P5-04 responsive fixes; Playwright smoke 7/7 PASS on isolated `f2c_e2e` backend | Code-level + Playwright smoke PASS; operations mutations/role E2E NOT RUN |
| P5-002 | Verify responsive admin layout and touch workflows | P2 | admin-web | P5-001 | UI/UX/frontend | PASS | Admin Playwright viewport/drawer/table/form smoke passes at 320–1440px after ADM-P5-04 fixes | PASS smoke; full screenshot matrix NOT RUN |
| P5-003 | Produce admin experience report | P2 | Documentation | P5-001–P5-002 | QA/product | PASS | `docs/audits/05-admin-experience.md` produced with evidence and remaining gaps | Report written; acceptance NOT claimed |

## Phase 6 — Android/iOS application

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P6-001 | Fix missing mobile image/favicon assets | P1 | mobile config | P0-010 | Mobile engineering | PASS | `apps/mobile/assets/` created; Expo Doctor asset checks pass | PASS |
| P6-002 | Reconcile Expo dependency versions | P1 | mobile dependencies | P6-001 | Mobile engineering | PASS | AsyncStorage 2.2.0, React/ReactDOM 19.3.0 workspace-pinned; Expo Doctor 20/20 | PASS |
| P6-003 | Verify navigation/auth/cart/checkout/payment/order/profile flows | P1 | mobile/backend | P2-014 | Mobile engineering | IN PROGRESS | `06-mobile-readiness.md`; checkout-key unit tests pass; MOB-P6-03 payment resume fixed | Code-level/unit/export PASS; device NOT TESTED |
| P6-004 | Build and test Android/iOS artifacts | P0 | mobile/native | P6-001–P6-003 | Mobile/DevOps | BLOCKED | Android JS export passes; no APK/AAB/iOS/native build or device run | NOT TESTED |
| P6-005 | Triage mobile npm audit findings | P2 | mobile dependencies | P6-002 | Security/mobile | OPEN | npm install reports 6 vulnerabilities (4 moderate, 2 critical) | AUDIT ONLY |
| P6-006 | Produce mobile readiness report | P1 | Documentation | P6-003–P6-004 | QA/mobile | PASS | `docs/audits/06-mobile-readiness.md` produced with evidence and remaining gaps | Report written; acceptance NOT claimed |

## Phase 7 — Performance, accessibility, quality

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P7-001 | Run web Lighthouse/Core Web Vitals/bundle analysis | P2 | Web | P4-001, P5-001 | Performance/frontend | NOT STARTED | Bundle sizes only | NOT TESTED |
| P7-002 | Analyze backend slow queries, indexes, pools, Redis, latency | P1 | Backend/DB | P2-014 | Performance/database | NOT STARTED | No load/latency baseline | NOT TESTED |
| P7-003 | Audit accessibility and responsive breakpoints | P2 | Web/mobile | P4-002, P5-002 | UI/UX/QA | IN PROGRESS | `docs/audits/07-quality-performance.md`; responsive screenshot/overflow matrix 21 captures, 0 defects; accessibility audit not run | PARTIAL — responsive PASS; a11y NOT TESTED |
| P7-004 | Capture and inspect responsive screenshots, fix defects, retest | P2 | Web | P7-003 | QA/frontend | PASS | 21 screenshots + `responsive-matrix.json` under `docs/audits/screenshots/`; overflow defects fixed in WEB-P4-02/ADM-P5-03/ADM-P5-04 and matrix rerun clean | PASS for captured pages/breakpoints |
| P7-005 | Produce quality/performance report | P2 | Documentation | P7-001–P7-004 | QA/performance | NOT STARTED | `07-quality-performance.md` not produced | NOT TESTED |

## Phase 8 — Regression and launch preparation

| Task ID | Description | Priority | Module | Dependencies | Owner/component | Status | Evidence | Test result |
|---|---|---|---|---|---|---|---|---|
| P8-001 | Complete backend Maven unit/integration/Testcontainers/security/concurrency/migration suites | P0 | Backend | P2-014 | QA/backend | PASS | Clean `mvn -q test`: Surefire reports 113 tests, 0 failures, 0 errors, 0 skipped | PASS |
| P8-002 | Run customer production build, unit tests, Playwright E2E | P0 | customer-web | P4-001 | QA/frontend | PASS | `npm run build` PASS; `npm test -- --run` 1/1 PASS; Playwright `npx playwright test` 31/31 PASS against isolated `f2c_e2e` backend (`:18082`) + preview (`:5199`) | PASS |
| P8-003 | Run admin production build, unit tests, authorization/E2E coverage | P0 | admin-web | P5-001 | QA/frontend | IN PROGRESS | Admin build PASS; unit 17/17 PASS; Playwright smoke 7/7 PASS on isolated `f2c_e2e` backend (`:18082`) + preview (`:4174`) after ADM-P5-03/04 fixes | PARTIAL — build/unit/E2E smoke PASS; operations/role E2E NOT RUN |
| P8-004 | Run mobile Android/iOS builds and device verification | P0 | mobile | P6-004 | QA/mobile | BLOCKED | Expo Doctor 20/20, unit 5/5, Android JS export pass; no native build/device run | NOT TESTED |
| P8-005 | Validate Docker, Compose, Terraform, security groups, secrets, monitoring, backups, CI/CD | P0 | Infrastructure | P0-006 | DevOps/security | BLOCKED | Compose config passes; Terraform CLI absent; Terraform never applied | PARTIAL/BLOCKED |
| P8-006 | Document external launch dependencies without fabricating business data | P0 | Product/operations | P1-005 | Product/owner | NEEDS APPROVAL | Catalogue, outlet data, Razorpay, providers, domains, store accounts remain external | OWNER INPUT REQUIRED |
| P8-007 | Produce launch readiness report | P0 | Documentation | P8-001–P8-006 | Release engineering | NOT STARTED | `08-launch-readiness.md` not produced | NOT TESTED |

## Approval requirements

| Approval ID | Required action | Why approval is required | Current status |
|---|---|---|---|
| APR-001 | Flyway repair or any migration command against existing dev/staging/prod DB | Historical migration checksums changed; risk of schema/history damage | NEEDS APPROVAL |
| APR-002 | Production database inspection or mutation | Production data must not be modified without authorization | NEEDS APPROVAL |
| APR-003 | Terraform plan/apply or cloud deployment | Infrastructure has real-world side effects and credentials | NEEDS APPROVAL |
| APR-004 | Commit, push, release, or deployment | Explicit user approval required | NEEDS APPROVAL |
| APR-005 | FINANCE_STAFF/SUPPORT_STAFF permission scope and refund authorization | Security/business policy decision | NEEDS APPROVAL |
| APR-006 | Dependency major-version upgrades and npm audit fixes | Breaking changes and supply-chain risk | NEEDS APPROVAL |
| APR-007 | Native Android/iOS builds and store/device testing | Requires credentials/devices and may incur side effects | NEEDS APPROVAL |

## Immediate execution order

1. Finish recording the full backend test result and classify every failure as stale contract, missing implementation, or confirmed regression.
2. Resolve P0 concurrency failures before any redesign or feature expansion.
3. Reconcile missing/incorrect endpoint contracts with product/API documentation before editing tests.
4. Obtain approval before any migration repair, Terraform operation, dependency major upgrade, commit, push, or deployment.
5. Preserve all current uncommitted changes, including concurrent work such as V0015.
