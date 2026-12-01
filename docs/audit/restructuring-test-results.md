# Restructuring Test Results

**Status:** Phase 0 baseline recorded; restructuring tests not run because no structural changes have been made.

| Check | Result | Evidence |
|---|---|---|
| Backend full suite | PASS | `mvn -q test` → Surefire 113 tests, 0 failures, 0 errors, 0 skipped |
| Backend test-compile after renames | PASS | `mvn -q -DskipTests test-compile` |
| Renamed rate-limit test | PASS | `mvn -q -Dtest=OtpRateLimitTest test` → 1/1 |
| customer-web after status fix | PASS | `npm run build`; `npm test` 1/1 |
| admin-web after status fix | PASS | `npm run build`; `npm test` 17/17 |
| mobile after status fix | PASS | `npm test` 5/5; `npm run export:android` PASS |
| Phase 1 filename/reference scan | PASS | non-docs phase filenames 0; source `Phase` content 0; old class refs only generated surefire/docs |
| customer-web pendingPayment consolidation | PASS | `npm run build`; `npm test` 1/1 |
| admin-web role consolidation | PASS | `npm run build`; `npm test` 17/17 |
| backend compile after Phase 4 cleanup | PASS | `mvn -q -DskipTests compile` |
| PaymentDeliveryIntegrationTest after Phase 4 cleanup | PASS | 6/6 |
| mobile payments consolidation | PASS | `npm test` 5/5; `npm run export:android` PASS |
| Phase 6 architecture docs | PASS | docs-only; `git diff --check` |
| full backend suite after restructuring | PASS | `mvn -q test`; 183 tests, 0 failures/errors/skipped |
| customer-web build/unit/E2E | PASS | build PASS; Vitest 1/1; Playwright 31/31 |
| admin-web build/unit/E2E | PASS | build PASS; Vitest 17/17; Playwright 7/7 |
| mobile checks | PARTIAL | Expo Doctor 20/20; unit 5/5; Android JS export PASS; native/device not run |
| Responsive screenshots | PASS for captured pages | 21 captures, 0 overflow defects |

Post-restructure regression must rerun the relevant rows above plus import/reference checks.
