# Deployment guide

## Current state

- **Local development:** `docker-compose.yml` at the repo root provides MySQL 8
  (:3308) and Redis 7 (:6379). The backend runs via `mvn spring-boot:run`;
  frontends via Vite; mobile via Expo.
- **Cloud infrastructure:** defined in `infrastructure/terraform/` (VPC, ALB +
  WAF + ACM, ECS Fargate, RDS MySQL, ElastiCache Redis, S3 + CloudFront for
  images, Secrets Manager, CloudWatch). **It has never been applied** — there
  is no live deployment yet.
- **CI:** `.github/workflows/` runs backend tests + package, web unit tests +
  builds, mobile export validation, and `terraform fmt/validate` on PRs.
  Deploy pipelines are intentionally not implemented yet
  (`docs/audits/ci-cd-requirements.md`).

## Environment configuration

Configuration is environment-variable driven; nothing environment-specific is
hard-coded.

| Variable group | Purpose | Local source |
|---|---|---|
| `F2C_DB_*` | MySQL JDBC URL, username, password | `.env` (from `.env.example`) |
| `F2C_REDIS_*` | Redis host/port | `.env` |
| `F2C_JWT_*` | JWT key pair | `.env` |
| `F2C_BOOTSTRAP_ADMIN_*` | First-run admin creation | `.env` |
| `F2C_COOKIE_SECURE`, `F2C_ENV_LABEL`, `F2C_DEV_OTP`, `F2C_PAYMENTS_ONLINE_ENABLED`, `F2C_EMAIL_PROVIDER` | Runtime toggles | `.env` / launch env |
| `VITE_API_BASE_URL` | customer-web / admin-web API base | `.env` / build env |
| `EXPO_PUBLIC_API_BASE_URL`, `EXPO_PUBLIC_APP_NAME` | mobile API base | `apps/mobile/.env` |

Deployed environments are intended to receive secrets via **AWS Secrets
Manager** and non-secret config via ECS task environment — see
`infrastructure/terraform/variables.tf`. Never commit real values;
`.env*` is gitignored except `.env.example`.

## Backend deployment

- Build: `cd backend && mvn -DskipTests package` → executable jar.
- Run: `java -jar backend/target/*.jar` with the env vars above.
- **Database migrations run automatically at boot** via Flyway
  (`ddl-auto=validate` — Hibernate validates entities against the migrated
  schema; it never alters it). A new `V<n>__*.sql` file under
  `backend/src/main/resources/db/migration/` is the *only* way to change
  schema. Applied migrations are immutable.
- Terraform target: ECS Fargate service behind ALB + WAF; RDS MySQL;
  ElastiCache Redis; S3 + CloudFront for product images; SES for email.

## Frontend deployment

- `npm run build --workspace apps/customer-web` and
  `npm run build --workspace apps/admin-web` produce static `dist/` output —
  host on any static host / CDN / S3+CloudFront. Runtime config is baked via
  `VITE_API_BASE_URL` at build time.
- Mobile: `npm run export:android --workspace apps/mobile` produces the
  Android bundle; EAS Build / `expo run:*` for device builds (Razorpay
  requires a dev/production build, not Expo Go).

## Database migrations & backup

- Migrations: Flyway, forward-only, checksummed. Never edit an applied
  migration; fix forward with a new version. `DatabaseSchemaMigrationTest`
  guards the chain in CI.
- Backup/recovery: RDS automated backups + snapshots once Terraform is
  applied; locally, `docker compose` volume `f2c-mysql-data` holds dev data
  (`docker compose down -v` destroys it — dev data loss only).
- The disposable E2E schema `f2c_e2e` is created/dropped per
  `npm run test:e2e` run and never contains real data.

## Health checks

- Backend: `GET /actuator/health` (Spring Actuator). The E2E/dev label is
  exposed via `GET /api/v1/environment` → `{env:"dev"|"e2e"}`.
- Frontends: static hosting health check on `/`; the apps surface an
  `ApiError(0,'OFFLINE')` / connectivity banner when the API is unreachable.
- Production alerting should key off the Actuator health endpoint and
  structured JSON logs (enabled in prod profile) — see
  `docs/security/security-architecture.md`.

## Pre-deployment checklist

1. `terraform plan` reviewed; AWS credentials via OIDC/IAM, never in repo.
2. Secrets populated in Secrets Manager (`F2C_JWT_*`, `F2C_DB_*`,
   `F2C_BOOTSTRAP_ADMIN_*`, Razorpay keys, SES).
3. `npm test` + builds green for both web apps; `mvn test` green;
   `npm run test:e2e` green.
4. Flyway migration reviewed — new version number, no edits to applied files.
5. `F2C_COOKIE_SECURE=true` and HTTPS-only cookie domain in production.
