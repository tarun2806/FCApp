# Phase 0 — Technical Baseline (FCApp / Farmers2Customers)

**Audit Branch:** `chore/phase-0-baseline` (branched from `main` at `acdc646`)  
**Recent `main` Commits Inspected:**
- `acdc646` — `ci: skip archived/deprecated terraform dir in Trivy scan`
- `9d397e6` — `ci: fix Trivy Maven cache, non-root web Dockerfiles, and archive ignore`
- `79046bd` — `ci: fix Trivy action tag and resolve Semgrep SAST findings`
- `855de18` — `feat: rich product metadata UI/API, admin MFA UI, mobile parity, and audit logging`
- `32264b5` — `security: harden MCP, support ticket scoping, staff TOTP MFA, Terraform, and CI scanners`

**Uncommitted Working Tree State (Preserved):**
The working tree contains an in-progress user migration from AWS Terraform (`infrastructure/terraform/*` deleted/moved to `infrastructure/archive/aws-terraform/`) to Hostinger VPS Docker Compose (`docker-compose.vps.yml`, `infrastructure/nginx/`, `infrastructure/scripts/`, `.github/workflows/deploy-vps.yml`, `docs/deployment/`, `LocalImageStorageService.java`, `README.md`, `docs/08-infrastructure-and-deployment/README.md`).

---

## 1. Repository & Build Inventory

| Component | Path | Stack & Verified Versions | Build / Test Commands |
|---|---|---|---|
| **Root Workspace** | `package.json`, `.nvmrc` | Node `22`, npm workspaces (`apps/*`), React `19.3.0` override | `npm run infra:up`, `npm run test:e2e` |
| **Backend** | `backend/pom.xml` | Java `21`, Spring Boot `4.1.3`, Spring Security, JPA/Hibernate (`ddl-auto: validate`), Flyway (`V0001`–`V0040`), MySQL `8.0`, Redis `7`, AWS SDK `2.49.6` | `cd backend && mvn test` (Testcontainers MySQL `8.0`; targeted: `mvn test -Dtest='ClassA,ClassB'`) |
| **Customer Web** | `apps/customer-web/package.json` | React `19.3.0`, Vite `6.3.0`, React Router `7.6.0`, Tailwind `4.1.0`, Motion `12.43.0`, MapLibre GL `5.24.1`, Vitest `4.1.12` | `npm test --workspace apps/customer-web -- --maxWorkers=2`, `npm run build --workspace apps/customer-web` |
| **Admin Web** | `apps/admin-web/package.json` | React `19.3.0`, Vite, React Router, Tailwind `4.x`, Leaflet, Vitest | `npm test --workspace apps/admin-web`, `npm run build --workspace apps/admin-web` |
| **Mobile App** | `apps/mobile/package.json` | React Native `0.88.1`, Expo `~58.1.0`, React Navigation `7.x`, `expo-secure-store`, `expo-location`, `react-native-maps`, `react-native-razorpay` | `npm test --workspace apps/mobile`, `npm run export:android --workspace apps/mobile` |
| **E2E Suite** | `scripts/e2e.sh` | Playwright `1.51.0` against disposable `f2c_e2e` MySQL schema (`:3308`), backend `:18082`, customer-web `:5199`, admin-web `:5298` | `bash scripts/e2e.sh` (or `npm run test:e2e`) |

---

## 2. System Architecture & Module Dependencies

```mermaid
flowchart LR
  CW["Customer Web (26 pages)"] -->|"Bearer JWT + HttpOnly Cookie + X-Client-Platform: web"| API["Spring Boot Backend (:8082 dev)"]
  AW["Admin Web (25 pages)"] -->|"Bearer JWT + HttpOnly Cookie + X-Client-Platform: web"| API
  MOB["Mobile App (19 screens)"] -->|"Bearer JWT + JSON Refresh Token"| API
  MCP["MCP Clients"] -->|"POST /api/v1/admin/mcp (JSON-RPC 2.0)"| API
  API --> DB[("MySQL 8.0 (V0001-V0040)")]
  API --> REDIS[("Redis 7 (RateLimit, Replay, Scope)")]
  API --> EXT["Razorpay / MSG91 / SES / OSRM / S3-or-Local Uploads"]
```

- **Security Pipeline:** `RateLimitFilter` → `JwtAuthenticationFilter` → `SecurityConfig` (`STATELESS`, RS256 JWT, `SameSite=Strict` refresh cookie + `Origin` check) → `@PreAuthorize` / `@outletGuard` (`OutletScopeService`).
- **Domain Modules (`backend/src/main/java/com/farmers2customers/`):** `analytics`, `auth`, `cart`, `catalog`, `common` (`audit`, `error`, `event`, `security`), `delivery`, `geo`, `mcp`, `notification`, `order`, `payment`, `serviceability`, `store`, `suggestion`, `support`, `user`.

---

## 3. External Integrations Classification

| Integration | Implementation | Current Status |
|---|---|---|
| **Razorpay** | `PaymentService`, `WebhookController` (HMAC-SHA256 verification) | Implemented & tested locally; `online-enabled` gated on real credentials |
| **SMS / OTP** | `OtpService` + `LoggingOtpSender` (dev) / `Msg91OtpSender` / `UnavailableOtpSender` | Local dev logs OTP; live SMS requires DLT + MSG91 credentials |
| **Email / SES** | `LoggingEmailSender` (dev) / `SesEmailSender` / `UnavailableEmailSender` | Local dev logs email; live SES requires verified domain + IAM |
| **Image Storage** | `LocalImageStorageService` (local `/uploads/products/**`) / S3 adapter | Local storage active; S3 requires bucket + CloudFront/IAM |
| **Geo / Routing** | `GeoController` + Nominatim/OSRM proxy & GeoJSON polygon/radius serviceability | Implemented & tested locally (`DeliveryZoneIntegrationTest`) |
| **Redis** | `RateLimitFilter`, `RedisRefreshRotationReplayStore`, `OutletScopeService` | Optional in dev/test (`application-test` excludes Redis autoconfig) |
| **Event Outbox** | `OutboxEvent`, `OutboxRelay`, `OutboxConsumer` (`V0038`) | Implemented in modular monolith (`@Scheduled`) |

---

## 4. CI/CD State Observed (GitHub Actions)

- **Commit `855de18`:** `backend / test` **PASS**; `web / customer-web` **PASS**; `web / admin-web` **PASS**; `web / e2e` **PASS**; `mobile / test-export` **PASS**; `Gitleaks` **PASS**; `Semgrep` & `Trivy` failed (subsequently resolved in `79046bd`–`acdc646`).
- **Commit `acdc646` (HEAD on `origin/main`):** `Gitleaks Secret Scan` **PASS**; `Semgrep SAST` **PASS**; `Trivy Vulnerability & IaC Scan` **PASS**; `OWASP ZAP Baseline Scan (Staging)` **SKIPPED** (no `ZAP_STAGING_URL` configured).
- **Working tree only (not yet on CI):** `infra.yml` updated for VPS `docker compose config -q` + shell syntax checks.
