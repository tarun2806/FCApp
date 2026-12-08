# MASTER REMEDIATION TRACKER

**Date:** 2026-12-07 · **HEAD:** `95f898c` · Status vocabulary: OPEN / IN_PROGRESS / FIXED / VERIFIED / BLOCKED / ACCEPTED_RISK

| Issue | Severity | Module | Root cause | Fix | Tests | Result | Remaining risk | Status |
|---|---|---|---|---|---|---|---|---|
| R-01 Flyway checksum drift (V0010/V0012–V0015/V0022 modified post-apply) | P0 | DB/Flyway | Migrations reconstructed during audit; originals were stubs | None needed for current files; dev DB verified consistent | `mvn test` 114/114 incl. `DatabaseSchemaMigrationTest` 8/8; live `DbValidate` 24/24 on dev DB | Fresh install + dev DB verified | Any OTHER env that applied pre-`3733f1d` content needs repair+forward-migration plan (docs 02) | VERIFIED (dev/fresh); BLOCKED for unknown stale envs |
| R-02 Catalogue has no prices/stock/images | P0 | Business data | Intentional — business inputs pending | None (cannot invent prices) | CSV/JSON audit: 500 rows, 0 prices, 18/500 images | Documented | Launch blocked until pricing+stock+images supplied | BLOCKED (client data) |
| R-03 SMS OTP provider = unavailable; no adapter | P0 | Auth/SMS | No provider chosen; DLT registration pending | Terraform wiring added (vars→Secrets Manager→ECS) | n/a (no adapter exists) | Config path ready | Needs provider selection + DLT + credentials, then ~100-line `OtpSender` adapter | BLOCKED (client onboarding) |
| R-04 Razorpay not wired in Terraform; online payments disabled | P0 | Payments/Infra | Secrets never added to task definition | Added `razorpay_*` sensitive vars → Secrets Manager → ECS secrets; `F2C_PAYMENTS_ONLINE_ENABLED` derives from key presence | `terraform validate` PASS | Config path ready | Needs Razorpay keys + webhook secret | BLOCKED (credentials); code FIXED |
| R-05 No CI/CD | P1 | DevOps | `.github/workflows/` empty | Created backend/web/mobile/infra workflows | Commands verified locally; not yet run on GitHub | Implemented | First push exercises them; branch protection manual | FIXED (unverified in CI) |
| R-06 Admin E2E smoke-only | P1 | admin-web | Suite covers shell/responsive, not operations | None added this session (documented gap) | 7/7 smoke PASS | Documented | Operational Playwright specs still needed | OPEN |
| R-07 Mobile never run on device | P0→P1 | mobile | No emulator/device provisioning | None possible | unit 11/11, expo export PASS | Documented | Needs dev build + device (APR-007) | BLOCKED |
| R-08 FINANCE/SUPPORT/OUTLET_MANAGER scope decisions | P0 | Security | Business policy undefined | None — documented current behavior | backend tests cover current behavior | Documented | Needs product decision (APR-005) | BLOCKED (approval) |
| R-09 npm vulnerabilities | P2 | Deps | vitest→tinypool (web, dev-only); minimatch via expo (mobile) | None — fixes are breaking/downgrading | `npm audit` fresh counts | Documented | vitest 4 upgrade / Expo SDK plan need approval (APR-006) | ACCEPTED_RISK pending approval |
| R-10 No performance/load baseline | P1 | Perf | Never measured | None | Bundle sizes measured | Documented | Lighthouse + k6 load test pending | OPEN |
| SEC-01 Terraform missing payment/SMS secret wiring | Medium | Infra | Env vars absent from task def | Fixed in `main.tf`/`variables.tf`/`versions.tf` | `terraform fmt`+`validate` PASS | FIXED | Apply still requires AWS creds + approval | VERIFIED (static) |
| INFRA-01 No SPA hosting in Terraform | P1 | Infra | Only backend defined | None (documented) | static review | Documented | Need S3+CloudFront or Amplify for customer/admin apps | OPEN |
| Backend full suite | P0 | Backend | Historical 33F/11E → remediated previously | Re-verified | `mvn test`: **114 tests, 0F/0E/0S** | Full green | — | VERIFIED |
| Customer E2E | P0 | customer-web | Historical claim | Re-verified | Playwright **31/31** on disposable schema | Full green | Online-payment path untested (R-04) | VERIFIED |
| Admin E2E | P1 | admin-web | Historical claim | Re-verified | Playwright **7/7** smoke | Smoke green | Operational E2E gap (R-06) | VERIFIED (smoke) |
| Fresh migrations | P0 | DB | Historical failures | Re-verified | V0001–V0024 applied clean (Testcontainers + dev DB validate) | Full green | — | VERIFIED |

## Defect register summary

- **New defects found & fixed this session:** 1 (SEC-01 — Terraform secret wiring).
- **New defects found, not fixable without external input:** 4 (R-02 prices/images, R-03 SMS provider, R-04 Razorpay creds, R-07 devices).
- **Business decisions pending:** 1 cluster (R-08 permission scope).
- **Everything else:** verified green or documented gaps.
