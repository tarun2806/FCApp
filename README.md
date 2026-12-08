# Farmers2Customers

Multi-outlet hyperlocal grocery commerce platform for Bengaluru — initially serving **HSR Layout**, **Devarachikkanahalli** and **Mangammanapalya**. One central product catalogue with outlet-specific pricing, inventory, availability and serviceability.

## Status

Fully implemented modular monolith with customer web, admin/outlet dashboard and Expo mobile app. Backend is integration-tested (Testcontainers MySQL, concurrency suites) and covered by a Playwright E2E suite. **AWS infrastructure is defined in Terraform but has never been applied.** Razorpay is integrated behind a provider interface and verified with mocks/unit tests only — live payment verification requires sandbox credentials. Mobile builds via Expo export but has not been device-tested.

## Architecture

```
Customer Web (React/Vite) ─┐
Admin/Outlet Web (React)  ─┼─> ALB + WAF ─> ECS Fargate ─> Spring Boot API ─> MySQL 8 (Flyway)
Mobile (Expo/React Native)┘                              └─> Redis (rate limits) / S3+CloudFront (images) / SES (email)
```

| Path | Content |
|---|---|
| `backend/` | Java 21, Spring Boot 4.1 modular monolith — auth/OTP, catalogue, inventory, cart, orders, payments, refunds, delivery, coupons, notifications, support, analytics |
| `apps/customer-web/` | Customer storefront (React 19, Vite, Tailwind) — catalogue, discovery, cart, checkout, orders, account |
| `apps/admin-web/` | Admin + outlet operations dashboard — catalogue, inventory, orders, refunds, coupons, staff, audit, imports |
| `apps/mobile/` | Expo/React Native app — same API and business rules as web |
| `infrastructure/terraform/` | AWS: VPC, ALB+WAF+ACM, ECS Fargate, RDS MySQL, ElastiCache Redis, S3+CloudFront, Secrets Manager, CloudWatch |
| `backend/src/main/resources/db/migration/` | Flyway migrations V0001–V0031 (source of truth for schema) |
| `database/` | Schema design assets, import templates, original product catalogue dataset |
| `docs/` | Architecture, API, database, security, deployment, development and audit documentation |
| `scripts/` | E2E runner, catalogue tooling and manual audit utilities — see `scripts/README.md` |

## Feature highlights

- **Auth:** OTP login (SMS/email channels), BCrypt staff passwords, JWT access + rotating opaque refresh tokens with reuse detection, per-account lockout (Redis-backed, local fallback), per-IP and per-identifier rate limits, request-ID propagation.
- **Catalogue & inventory:** central products/variants, outlet-scoped pricing/availability/stock, `on_hand − reserved` model, transactional reservations with TTL expiry, inventory movement history.
- **Cart & checkout:** per-outlet carts, explicit outlet-migration preview/confirm, server-side price revalidation, idempotency keys, coupon redemption with usage limits.
- **Payments:** Razorpay order init (post-commit, idempotent, reconciliation-retried), webhook signature verification + dedup + exponential-backoff retry with dead-letter, COD capture on delivery, two-phase refunds with stuck-refund alerting.
- **Delivery/orders:** single-outlet orders, delivery zones with geo serviceability, status history, customer cancellation, order feedback, delivery provider adapter.
- **Support:** ticketing with customer/admin chat, internal notes, status history and reopen flow.
- **Rate limiting/security:** Redis-backed distributed limits (fail-closed for auth), trusted-proxy XFF handling, security headers, HSTS, request size caps, structured JSON logs in prod.

## Prerequisites

Java 21, Maven 3.9+, Node.js 22 (see `.nvmrc`), Docker.

## Local development

```bash
cp .env.example .env          # set F2C_DB_PASSWORD and F2C_DB_ROOT_PASSWORD
docker compose up -d          # MySQL 8 (:3308) and Redis (:6379)
npm install                   # installs all npm workspaces at the repo root

cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev   # API on :8080 (actuator/health)

npm run dev:customer           # customer-web  → http://localhost:5173
npm run dev:admin              # admin-web     → http://localhost:5174
npm run dev --workspace apps/mobile   # Expo dev server
```

First boot creates the schema via Flyway and seeds reference data (V0010) plus a bootstrap admin when `F2C_BOOTSTRAP_ADMIN_EMAIL`/`F2C_BOOTSTRAP_ADMIN_PASSWORD` are set.

## Testing

```bash
cd backend && mvn test                                     # unit + Testcontainers integration suites
npm test --workspace apps/customer-web && npm run build --workspace apps/customer-web
npm test --workspace apps/admin-web   && npm run build --workspace apps/admin-web
npm test --workspace apps/mobile
npm run export:android --workspace apps/mobile             # bundle validation
```

Playwright E2E (disposable per-run MySQL schema + backend :18082 + vite :5199/:5298; never touches the dev database):

```bash
npm run test:e2e
```

See `docs/development/e2e-testing-guide.md` for details and env overrides.

## Configuration

`.env.example` documents local variables (`F2C_DB_*`, `F2C_JWT_*`, `F2C_BOOTSTRAP_ADMIN_*`, `VITE_API_BASE_URL`). Deployed environments receive config via AWS Secrets Manager + ECS env — see `docs/deployment/` and `infrastructure/terraform/`. Sensitive values are never committed.

## Documentation

- `docs/architecture/` — system, backend, frontend and mobile architecture, ADRs, repository structure
- `docs/api/` — API contract, requirements inventory, OpenAPI spec
- `docs/database/` — database design and migration strategy
- `docs/security/` — security architecture and legal review
- `docs/deployment/` — environment configuration, Docker and production deployment
- `docs/development/` — setup guide, coding and naming conventions, testing guide
- `docs/operations/` — catalogue onboarding and operational guides
- `docs/audits/` — historical audits, remediation reports and verification evidence

## Not yet done / blocked

- `terraform apply` — infrastructure defined, never deployed; needs AWS credentials and validation
- Live Razorpay — code paths verified with mocks; sandbox keys required for real verification
- Mobile device testing — Expo export verified, no physical/simulator run recorded
- SES domain verification — email sender implemented (`F2C_EMAIL_PROVIDER`), domain must be verified in AWS
