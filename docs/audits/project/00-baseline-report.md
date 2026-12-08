# 00 — Phase 0 Baseline Report

**Date:** 2026-12-01  
**Repository:** `/Users/pc/Documents/Famers2Customers/F2C App`  
**Branch:** `main`  
**Remote:** `https://github.com/tarun2806/FCApp.git`  
**HEAD:** `a4dc644fa2ab5dfd67f40b0a6d5266f72a4b67ca` — `Restore project after accidental deletion + quick-commerce mobile redesign (Phase 1-3)`  
**Baseline mode:** Read-only inspection and non-destructive builds/tests only. No application code was modified during Phase 0. No migration, Flyway repair, deployment, commit, push, or production database operation was performed.

## Executive summary

The repository contains three client applications and one Spring Boot backend, plus Terraform and local Docker infrastructure. The customer and admin web production builds and unit suites pass, the mobile unit tests and Android JavaScript export pass, and the backend compiles. The full backend suite completed with **112 tests, 33 failures, and 11 errors**, including confirmed P0 concurrency failures and multiple endpoint/authorization/contract failures. Mobile configuration has missing required image assets and dependency-version mismatches even though the JS export succeeds.

The working tree is **not clean**. Verified earlier archive and bundle artifacts exist, but neither includes the current uncommitted changes. New dirty-tree backup artifacts were created outside the repository during this baseline: a binary diff at `~/f2c-backups/f2c-app-2026-12-01-current-uncommitted.patch` and an untracked-document archive at `~/f2c-backups/f2c-app-2026-12-01-untracked.tar.gz`.

The working tree changed while the backend suite was running. In addition to the initially observed files, the tree gained changes to `ProfileAssembler.java`, `AdminSupportController.java`, `PhaseTr1IntegrationTest.java`, and untracked analytics/notification/WebConfig/probe sources. The test result below is therefore a snapshot of a moving working tree, not a stable commit baseline.

## 1. Repository inventory

479 tracked files are present. Primary modules:

| Module | Technology / purpose |
|---|---|
| `backend/` | Java 21 target, Spring Boot 4.1.3 modular monolith; 22 Flyway migrations |
| `apps/customer-web/` | React 19.1, Vite 6, React Router 7, Tailwind 4 storefront |
| `apps/admin-web/` | React 19.1, Vite 6, React Router 7, Tailwind 4 operations dashboard |
| `apps/mobile/` | Expo SDK ~58, React Native 0.88.1, React Navigation, SecureStore, Razorpay dependency |
| `infrastructure/terraform/` | AWS VPC, networking, compute, database, cache, storage, secrets, monitoring definitions |
| `docker-compose.yml` | Local MySQL 8 on `127.0.0.1:3308` and Redis 7 on `127.0.0.1:6379` |
| `docs/` | Requirements, architecture, API, database, security, implementation, UI/UX and existing audit/project documentation |

The backend currently includes 22 ordered migration files, V0001 through V0022. Hibernate is configured with `ddl-auto: validate`, `open-in-view: false`, graceful shutdown, and bounded JPA page size. Runtime configuration is environment-driven through `backend/src/main/resources/application.yml` and `.env.example`.

## 2. Git state and uncommitted work

`main` is one commit ahead of `origin/main`. The branch is ahead by commit `a4dc644`; nothing was pushed.

Modified tracked files observed during the baseline (the set changed during the backend run):

- `apps/customer-web/src/pages/LoginPage.jsx`
- `backend/src/main/java/com/farmers2customers/auth/service/ProfileAssembler.java`
- `backend/src/main/java/com/farmers2customers/delivery/controller/AdminDeliveryController.java`
- `backend/src/main/java/com/farmers2customers/order/controller/AdminOrderController.java`
- `backend/src/main/java/com/farmers2customers/support/controller/AdminSupportController.java`
- `backend/src/main/resources/db/migration/V0010__reference_data.sql`
- `backend/src/main/resources/db/migration/V0012__cart_address_context.sql`
- `backend/src/main/resources/db/migration/V0013__order_checkout_columns.sql`
- `backend/src/main/resources/db/migration/V0014__delivery_provider_priority.sql`
- `backend/src/main/resources/db/migration/V0015__coupon_free_delivery.sql`
- `backend/src/main/resources/db/migration/V0022__notification_preferences.sql`
- `backend/src/test/java/com/farmers2customers/DatabaseSchemaMigrationTest.java`
- `backend/src/test/java/com/farmers2customers/PhaseTr1IntegrationTest.java`

Untracked documentation and source paths observed during the baseline include:

- `docs/audits/00-project-inventory.md`
- `docs/audits/01-feature-completeness.md`
- `docs/audits/02-security-audit.md`
- `docs/audits/10-bug-register.md`
- `docs/audits/11-fix-verification.md`
- `docs/audits/project/master-todo.md`
- `docs/audits/project/00-baseline-report.md`
- `backend/src/main/java/com/farmers2customers/analytics/controller/AnalyticsController.java`
- `backend/src/main/java/com/farmers2customers/common/config/WebConfig.java`
- `backend/src/main/java/com/farmers2customers/notification/controller/NotificationController.java`
- `backend/src/test/java/com/farmers2customers/probe/ProbeController.java`

`git diff --check` passed at the first snapshot. Diff totals changed during the run because concurrent edits were present; the initial tracked diff was 9 files / 109 insertions / 29 deletions, and the final status included 13 modified tracked files plus untracked source and documentation paths.

`V0015__coupon_free_delivery.sql` appeared in the working tree during baseline inspection; it was not present in the first status snapshot. It must be treated as concurrent user work and preserved.

The existing uncommitted Java changes add principal-aware outlet access checks to admin order and delivery endpoints. The migration changes include historical migration reconstruction/repair and a coupon constraint correction. These are existing work products; this baseline did not validate or endorse them as complete.

## 3. Backup state

Existing verified artifacts outside the repository:

- `/Users/pc/f2c-backups/f2c-app-2026-12-01-pre-audit.tar.gz` — 664 archive entries verified with `tar -tzf`
- `/Users/pc/f2c-backups/f2c-app-2026-12-01.bundle` — verified with `git bundle verify`; complete history through HEAD `a4dc644`

Additional current-tree backup artifacts created during this baseline:

- `/Users/pc/f2c-backups/f2c-app-2026-12-01-current-uncommitted.patch` — intermediate binary diff, 19,301 bytes
- `/Users/pc/f2c-backups/f2c-app-2026-12-01-untracked.tar.gz` — intermediate untracked-document archive, 12,731 bytes
- `/Users/pc/f2c-backups/f2c-app-2026-12-01-final-uncommitted.patch` — final tracked-change diff after the moving tree stabilized, 25,016 bytes
- `/Users/pc/f2c-backups/f2c-app-2026-12-01-final-untracked.tar.gz` — final untracked source/documentation archive, 18,963 bytes

The archive contains 664 listed paths. Because the older artifacts were created before the current uncommitted changes and V0015 work, the final patch/archive are the relevant current-tree evidence. They were archive-listed but not restore-tested.

No secrets were displayed during this report. The local `.env` was not read into output; only the checked-in `.env.example` was inspected.

## 4. Runtime and infrastructure baseline

| Item | Observed result |
|---|---|
| Docker | Client/server 29.4.3 |
| Compose configuration | PASS (`docker compose config --quiet`) |
| MySQL container | Not running in compose; host port `3308` accepts TCP and `mysqladmin ping` reports alive |
| Redis container | `f2capp-redis-1`, `redis:7-alpine`, running and mapped to `127.0.0.1:6379` |
| MySQL image/container | `mysql:8.0` image present; compose MySQL service was not listed as running |
| Java runtime | 25.0.2; backend compiles/tests, although Maven target is Java 21 |
| Maven | 3.9.15 |
| Node/npm | Node 25.2.1, npm 11.6.2 |
| Terraform CLI | Not installed; `terraform validate` could not run |
| Mobile export | Android bundle generated successfully |

Docker Compose was configured to start MySQL and Redis locally, but only Redis was running as a Compose container at inspection time. A separate MySQL-compatible service was reachable on port 3308.

## 5. Build and test evidence

### Customer web — PASS

Commands:

```text
npm test
npm run build
```

Results:

- Vitest: 1 test file passed, 1 test passed
- Production build: PASS
- JavaScript: 485.18 kB (143.87 kB gzip)
- CSS: 34.19 kB (7.03 kB gzip)
- Warning: Node emitted `--localstorage-file was provided without a valid path`

### Admin web — PASS

Command:

```text
npm test && npm run build
```

Results:

- Vitest: 3 test files passed, 17 tests passed
- Production build: PASS
- JavaScript: 469.54 kB (134.98 kB gzip)
- CSS: 24.65 kB (5.38 kB gzip)
- Same Node localstorage warning as customer web

### Mobile — PARTIAL PASS

Commands:

```text
npm test
npm run export:android
npx expo-doctor
```

Results:

- Node tests: 5 passed, 0 failed
- Android export: PASS; 973 modules bundled, Android Hermes bytecode approximately 2.6 MB, 36 assets, output in `apps/mobile/dist`
- Expo Doctor: FAIL, 18/20 checks passed
  - Missing configured assets: `assets/icon.png`, `assets/android-icon-foreground.png`, `assets/android-icon-background.png`, `assets/android-icon-monochrome.png`, and `assets/favicon.png`
  - Dependency mismatch: `@react-native-async-storage/async-storage` expected 2.2.0, found 3.1.1
  - React patch mismatch: expected 19.3.0, found 19.3.1

The export succeeding does not prove native Android/iOS readiness, device behavior, or production configuration correctness.

### Backend — FAIL

Commands:

```text
mvn -q -DskipTests package
mvn test
```

Results:

- Compile/package with tests skipped: PASS
- Full Maven suite: **FAIL**, 112 tests, 33 failures, 11 errors, 0 skipped, elapsed 11m50s
- Maven result: `BUILD FAILURE`
- Testcontainers successfully started disposable MySQL 8.0 containers and applied all 22 migrations in observed test contexts
- `DatabaseSchemaMigrationTest`: 7/7 PASS
- `S3ImageStorageServiceTest`: 3/3 PASS
- `Phase6aRateLimitTest`: 1/1 PASS
- 13 of 16 test classes had failures/errors

Per-class totals:

| Test class | Tests | Failures | Errors |
|---|---:|---:|---:|
| `PhaseConcurrencyIntegrationTest` | 3 | 2 | 0 |
| `PhaseSecAIntegrationTest` | 6 | 1 | 0 |
| `Phase5gIntegrationTest` | 5 | 3 | 0 |
| `EmailOtpIntegrationTest` | 7 | 1 | 0 |
| `AuthFlowIntegrationTest` | 23 | 6 | 0 |
| `PhaseTr1IntegrationTest` | 7 | 3 | 0 |
| `S3ImageStorageServiceTest` | 3 | 0 | 0 |
| `Phase6aIntegrationTest` | 6 | 1 | 0 |
| `ConcurrencyIntegrationTest` | 3 | 1 | 0 |
| `DatabaseSchemaMigrationTest` | 7 | 0 | 0 |
| `Phase5cIntegrationTest` | 12 | 6 | 1 |
| `Phase5fIntegrationTest` | 6 | 0 | 6 |
| `Phase5eIntegrationTest` | 8 | 2 | 0 |
| `PhaseTr2IntegrationTest` | 4 | 0 | 4 |
| `Phase5dIntegrationTest` | 11 | 3 | 0 |
| `Phase6aRateLimitTest` | 1 | 0 | 0 |
| **Total** | **112** | **33** | **11** |

Important failure groups:

- Parallel checkout: both concurrency test classes observed stock oversell/incorrect client-error behavior; `[201, 500]` statuses appeared and expected failure count was not met.
- Refresh-token concurrency: five concurrent refreshes returned five HTTP 200 responses; expected exactly one rotation.
- Endpoint contracts: support ticket creation returned 200 where 201 was expected; notification/device registration and analytics endpoints returned 404 during the run.
- Request correlation: `X-Request-Id` was absent for a provided request ID.
- Auth/profile/service-area/catalogue/order/payment tests have multiple status, JSON-shape, authorization, and validation mismatches.
- `Phase5fIntegrationTest` could not autowire `LoggingOtpSender`.
- `PhaseTr2IntegrationTest` failed context startup because `AnalyticsService` could not create `OrderRepository`: Hibernate reported `Not a managed type: class com.farmers2customers.order.entity.Order`.

The working tree changed during the backend run. Untracked `NotificationController.java` and `AnalyticsController.java` appeared after the initial inspection, so the 404 results may not represent the final moving tree. They must be re-run after the tree stabilizes before being classified as final product defects.

## 6. Dependency/security observations

`npm audit --audit-level=moderate` results:

- Customer web: 3 vulnerabilities — 2 critical, 1 moderate, all through Vitest/TinyPool/mocker; suggested fix is a breaking Vitest upgrade
- Admin web: same 3 vulnerabilities
- Mobile: 3 moderate vulnerabilities through Expo/fingerprint/minimatch; suggested fix is a breaking Expo downgrade/upgrade path and must not be applied blindly

These are audit findings, not proof of production exploitability. No dependency changes were made.

## 7. Existing documentation consistency

Existing audit documents describe earlier fixes and state that some work is complete, but the current dirty tree and this baseline show that completion claims are not yet fully supported:

- `docs/audits/00-project-inventory.md` says the tree was clean; it is now dirty.
- `docs/audits/11-fix-verification.md` says the full backend suite was not re-run; this baseline confirms that full-suite validation remains unresolved.
- `docs/audits/project/master-todo.md` marks several phases PASS or IN PROGRESS, but current evidence supports only the narrower build/test results recorded above.
- README still describes migrations as V0001–V0020 in one location while the actual migration directory and test log contain V0001–V0022.

These documents are preserved as historical evidence and must not be treated as current acceptance without re-verification.

## 8. Phase 0 blockers and risks

| ID | Priority | Finding | Status |
|---|---|---|---|
| BLK-P0-01 | P0 | Full backend suite has confirmed concurrency and endpoint-contract failures | FAIL / IN PROGRESS |
| BLK-P0-02 | P0 | Earlier backup predates current uncommitted changes; new patch/archive created but tree changed again during tests and no restore test was run | PASS WITH LIMITATION / RE-VERIFY BEFORE EDITS |
| BLK-P0-03 | P1 | Mobile required image/favicon assets are missing | FAIL |
| BLK-P0-04 | P1 | Expo dependency versions do not match SDK expectations | FAIL |
| BLK-P0-05 | P1 | Terraform CLI unavailable; infrastructure validation not possible locally | BLOCKED |
| BLK-P0-06 | P1 | npm audit reports critical/moderate dependency findings | OPEN |
| BLK-P0-07 | P0 | Historical migration files and Flyway checksums are modified; no repair/migration action authorized or performed | NEEDS APPROVAL |
| BLK-P0-08 | P1 | Existing docs overstate completion relative to current evidence | OPEN |

## 9. Required next actions before broad work

1. Create and verify a new backup that includes the current uncommitted tracked and untracked files, without reading or copying secrets into reports.
2. Wait for and record the complete `mvn test` totals and failure list.
3. Reconcile intended API contracts for notifications/devices, analytics, support ticket creation, coupon creation, and email OTP before editing tests or controllers.
4. Preserve the concurrent V0015 and other uncommitted changes.
5. Do not run Flyway repair, apply Terraform, deploy, commit, push, or modify production data without explicit approval.
6. Update the central task register with exact evidence and only mark tasks PASS when the relevant verification has actually completed.
