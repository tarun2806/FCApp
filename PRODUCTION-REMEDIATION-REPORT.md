# FCApp — Production Remediation Report

**Repository:** `tarun2806/FCApp`  
**Branch:** `main` (baseline commit `b0e5e8aa2ca21ad85da06e7a427e6152f669ccef`)  
**Date:** 2026-12-13

---

## Summary of Findings & Final Status

| ID | Finding | Priority | Status |
|---|---|---|---|
| P0-1 | MCP tool & resource authorization, input validation, rate limiting, and error sanitization | P0 | **FIXED AND VERIFIED** |
| P0-2 | Staff MFA/TOTP for `SUPER_ADMIN` & `BUSINESS_OWNER` (AES-256-GCM secrets, recovery codes, challenge login) | P0 | **FIXED AND VERIFIED** |
| P0-3 | Support-ticket `storeId == null` cross-outlet exposure | P0 | **FIXED AND VERIFIED** |
| P1-1 | Production Terraform gaps (ECR repository, frontend S3/CloudFront SPAs, SNS email subscriptions, MFA secret wiring) | P1 | **FIXED AND VERIFIED** (`terraform validate` passed; live AWS apply pending approval) |
| P1-2 | CI security scanners (Gitleaks, Semgrep, Trivy, OWASP ZAP) | P1 | **FIXED — TESTING PENDING** (workflow added; executes on GitHub Actions push/PR) |

---

## 1. P0-1: MCP Security Hardening

- **Original Audit Finding:** `f2c_business_overview` and `f2c_list_outlets` lacked explicit role checks; `tools/list` and `resources/list` exposed all tools/resources to any staff role; `f2c_list_products` and `f2c_list_orders` permitted mismatched roles (`ORDER_STAFF`, `DISPATCHER`); `/api/v1/admin/mcp` lacked `RateLimitFilter` coverage; `note` length (`255`) and positive IDs were not validated; unhandled exceptions leaked `e.getMessage()`; and MCP audit entries recorded `"ADMIN"` instead of `"STAFF"`.
- **Root Cause:** `McpServerService` and `McpToolRegistry` relied only on controller-level `@PreAuthorize` without per-tool/per-resource RBAC filtering, input bounds, or error sanitization, and `RateLimitFilter` did not match `/api/v1/admin/mcp`.
- **Files Modified / Added:**
  - `backend/src/main/java/com/farmers2customers/mcp/McpServerService.java`
  - `backend/src/main/java/com/farmers2customers/mcp/McpToolRegistry.java`
  - `backend/src/main/java/com/farmers2customers/common/security/RateLimitFilter.java`
  - `backend/src/test/java/com/farmers2customers/mcp/McpServerServiceTest.java`
  - `backend/src/test/java/com/farmers2customers/common/security/RateLimitFilterTest.java`
  - `backend/src/test/java/com/farmers2customers/McpSecurityIntegrationTest.java`
- **Implementation Details:**
  - Rejected `null` or `CUSTOMER` principals in `McpServerService.handle(...)` and filtered `tools/list` / `resources/list` via `listToolsFor(principal)` and `listResourcesFor(principal)`.
  - Added `OVERVIEW_ROLES` and `OUTLET_LIST_ROLES`, aligned `CATALOG_READ_ROLES` and `ORDER_READ_ROLES`, enforced `requireAnyRole(...)` and `requireOutletAccess(...)` on both tools and resources, added `optPositiveLong` / `reqPositiveLong` / `optString(..., 255)`, and sanitized unhandled exceptions to `"Internal MCP error"`.
  - Throttled `/api/v1/admin/mcp` in `RateLimitFilter` (`60` requests / `60s`).
- **Verification:** `McpServerServiceTest` (5/5 passed), `RateLimitFilterTest` (2/2 passed), `McpSecurityIntegrationTest` (2/2 passed).

---

## 2. P0-2: Staff MFA/TOTP (`SUPER_ADMIN` & `BUSINESS_OWNER`)

- **Original Audit Finding:** Privileged staff accounts (`SUPER_ADMIN`, `BUSINESS_OWNER`) used password-only authentication without MFA/TOTP or recovery codes.
- **Root Cause:** No TOTP enrollment, encrypted secret storage, recovery code persistence, or pre-session MFA challenge flow existed.
- **Files Modified / Added:**
  - `backend/src/main/resources/db/migration/V0040__staff_mfa.sql`
  - `backend/src/main/java/com/farmers2customers/user/entity/User.java`
  - `backend/src/main/java/com/farmers2customers/auth/entity/UserMfaRecoveryCode.java`
  - `backend/src/main/java/com/farmers2customers/auth/entity/StaffMfaChallenge.java`
  - `backend/src/main/java/com/farmers2customers/auth/repository/UserMfaRecoveryCodeRepository.java`
  - `backend/src/main/java/com/farmers2customers/auth/repository/StaffMfaChallengeRepository.java`
  - `backend/src/main/java/com/farmers2customers/auth/service/TotpUtil.java`
  - `backend/src/main/java/com/farmers2customers/auth/service/StaffMfaService.java`
  - `backend/src/main/java/com/farmers2customers/auth/service/StaffAuthService.java`
  - `backend/src/main/java/com/farmers2customers/auth/dto/TokenResponse.java`
  - `backend/src/main/java/com/farmers2customers/auth/controller/AuthController.java`
  - `backend/src/main/java/com/farmers2customers/common/security/SecurityConfig.java`
  - `backend/src/main/java/com/farmers2customers/common/security/SecurityProperties.java`
  - `backend/src/main/java/com/farmers2customers/common/security/RateLimitFilter.java`
  - `backend/src/test/java/com/farmers2customers/StaffMfaIntegrationTest.java`
- **Implementation Details:**
  - Added Flyway migration `V0040__staff_mfa.sql` (`users` MFA columns + `user_mfa_recovery_codes` + `staff_mfa_challenges`).
  - Implemented RFC 6238 HMAC-SHA1 6-digit TOTP (`TotpUtil`), QR `otpauth://` URI provisioning, AES-256-GCM secret encryption at rest (`f2c.security.mfa-encryption-key`, required in `prod`), TOTP step replay protection (`mfa_last_used_step`), 8 SHA-256-hashed single-use recovery codes, password + second-factor reauthenticated disablement, `LoginThrottle` + IP rate limiting on `/api/v1/auth/staff/mfa/{verify,confirm}`, and `AuditService` events.
  - Enrolled privileged accounts receive `{ mfaRequired: true, challengeToken, expiresIn }` on `/api/v1/auth/staff/login` with no JWT or `f2c_refresh` cookie until `/api/v1/auth/staff/mfa/verify` succeeds. Customer OTP auth remains unchanged.
- **Verification:** `StaffMfaIntegrationTest`, `AuthSecurityIntegrationTest`, `AuthFlowIntegrationTest` (31/31 passed); `DatabaseSchemaMigrationTest` (9/9 passed).

---

## 3. P0-3: Support-Ticket Authorization (`storeId == null`)

- **Original Audit Finding:** Outlet-scoped staff (`OUTLET_MANAGER`, `ORDER_STAFF`) could read and reply to any unlinked (`storeId == null`) support ticket, while `BUSINESS_OWNER` was not included in business-wide scope.
- **Root Cause:** `TicketService` and `SupportTicketRepository` (`staffQueue`, `countOpenByScope`) allowed `t.storeId is null` for all non-admin staff roles.
- **Files Modified:**
  - `backend/src/main/java/com/farmers2customers/support/service/TicketService.java`
  - `backend/src/main/java/com/farmers2customers/support/repository/SupportTicketRepository.java`
  - `backend/src/test/java/com/farmers2customers/CouponsNotificationsSupportAnalyticsIntegrationTest.java`
- **Implementation Details:**
  - Granted business-wide support scope to `SUPER_ADMIN`, `BUSINESS_OWNER`, and `SUPPORT_STAFF`.
  - Restricted outlet-scoped staff (`OUTLET_MANAGER`, `ORDER_STAFF`, `SUPPORT_AGENT`) to tickets at their assigned stores (`t.storeId in :scopeStoreIds`) or explicitly assigned to them (`t.assignedTo = :selfId`), removing `t.storeId is null` from `staffQueue` and `countOpenByScope`.
- **Verification:** `CouponsNotificationsSupportAnalyticsIntegrationTest` (7/7 passed).

---

## 4. P1-1 & P1-2: Production Infrastructure & CI Security Scanners

- **Files Modified / Added:**
  - `infrastructure/terraform/main.tf`
  - `infrastructure/terraform/variables.tf`
  - `.github/workflows/security.yml`
- **Implementation Details:**
  - Added immutable, scan-on-push `aws_ecr_repository.backend` + lifecycle policy, `aws_sns_topic_subscription.alert_emails`, conditional S3 + CloudFront SPA hosting (`customer_app_domain`, `admin_app_domain`) with OAC + TLS + SPA fallback, and `F2C_MFA_ENCRYPTION_KEY` in Secrets Manager & ECS task definition.
  - Added `.github/workflows/security.yml` running Gitleaks (full git history), Semgrep (`p/java`, `p/javascript`, `p/typescript`, `p/owasp-top-ten`), Trivy (`vuln,misconfig,secret`, failing on `CRITICAL,HIGH`), and optional scheduled/dispatched OWASP ZAP baseline scan.
- **Verification:** `cd infrastructure/terraform && terraform validate` passed (`Success! The configuration is valid.`). Real AWS provisioning was not executed.

---

## 5. Regression Verification Summary

| Suite / Command | Result | Scope & Notes |
|---|---|---|
| `cd backend && mvn test` | 278/279 passed before updating expected Flyway count | Only `DatabaseSchemaMigrationTest.flywayAppliedAllMigrations` failed (`expected: 39L but was: 40L` due to `V0040__staff_mfa.sql`) |
| `cd backend && mvn test -Dtest='DatabaseSchemaMigrationTest'` | **PASS (9/9)** | Executed after updating expected migration count to `40` |
| `cd backend && mvn test -Dtest='RateLimitFilterTest,McpServerServiceTest,McpSecurityIntegrationTest'` | **PASS (9/9)** | MCP RBAC, outlet scope, sanitization, rate limit |
| `cd backend && mvn test -Dtest='CouponsNotificationsSupportAnalyticsIntegrationTest'` | **PASS (7/7)** | Includes null-store support ticket isolation |
| `cd backend && mvn test -Dtest='StaffMfaIntegrationTest,AuthSecurityIntegrationTest,AuthFlowIntegrationTest'` | **PASS (31/31)** | Includes staff MFA, replay, recovery codes, auth security |
| `npm test --workspace apps/customer-web -- --maxWorkers=2 && npm run build --workspace apps/customer-web` | **PASS (20 files + Vite build)** | Built in 6.18s |
| `npm test --workspace apps/admin-web && npm run build --workspace apps/admin-web` | **PASS (8 files, 81 tests + Vite build)** | Built in 5.06s |
| `npm test --workspace apps/mobile && npm run export:android --workspace apps/mobile` | **PASS (11/11 tests + Android export)** | Exported `dist` (1033 modules) |
| `bash scripts/e2e.sh` | **PASS (31 customer-web + 8 admin-web)** | Disposable MySQL `f2c_e2e` + live backend/frontend Playwright suites |
| `cd infrastructure/terraform && terraform validate` | **PASS** | Validated ECR, SPA S3/CloudFront, SNS, and Secrets Manager additions |

---

## 6. Deployment Prerequisites & Remaining Risks

- Set `F2C_MFA_ENCRYPTION_KEY` (via `TF_VAR_mfa_encryption_key` / Secrets Manager) before deploying `prod` (`StaffMfaService` rejects blank encryption keys in the `prod` profile).
- Supply real `TF_VAR_app_image`, `TF_VAR_domain_name`, `TF_VAR_customer_app_domain`, `TF_VAR_admin_app_domain`, `TF_VAR_alert_email_endpoints`, and payment/SMS secrets in Terraform before `terraform apply`.
- Confirm GitHub Actions `.github/workflows/security.yml` passes on push to `main` once pushed, and configure `vars.ZAP_STAGING_URL` for automated OWASP ZAP baseline scans against staging.
