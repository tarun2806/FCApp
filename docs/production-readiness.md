# Farmers2Customers — Production Readiness & Implemented Capabilities

## 1. Platform Summary
- **Backend (`backend/`):** Java 21, Spring Boot 4.1.3, MySQL 8.0 (38 Flyway migrations `V0001`–`V0038`), Redis 7.1, RS256 JWT + rotating httpOnly refresh cookie, transactional `event_outbox` (`OutboxRelay`), connection-pinned `SchedulerJobs` named locks, Razorpay HMAC-SHA256 webhook verification, multi-provider delivery waterfall, and staff-authenticated MCP server (`POST /api/v1/admin/mcp`).
- **Customer Web (`apps/customer-web/`):** React + Vite + Tailwind + MapLibre GL (CARTO Voyager + Esri Satellite Hybrid), centered Cart modal, post-OTP profile onboarding, 26-item searchable `/faq`, two-way support chat, product suggestions, `manualChunks` bundle splitting.
- **Admin Web (`apps/admin-web/`):** Pinned desktop sidebar, outlet & all-outlet scoping, `GET /api/v1/admin/analytics/daily-revenue` dashboard/reports chart aggregation, outlet pricing & stock management, delivery zones & providers, two-way support inbox, audit logs, and staff RBAC.
- **Mobile (`apps/mobile/`):** Expo SDK 58 React Native app with persistent checkout idempotency keys, offline cart queue, CARTO/Esri map picker, and two-way support chat.
- **Infrastructure & CI/CD (`infrastructure/terraform/`, `.github/workflows/`):** Multi-stage `backend/Dockerfile`, AWS ECS Fargate + ALB + WAFv2 + RDS MySQL + ElastiCache Redis + S3/CloudFront + parameterized `var.ses_domain` (`farmers2customers.co.in`).

## 2. Verified Engineering Gates
- `cd backend && mvn -B test`: **260/260** unit + Testcontainers MySQL integration tests passed.
- `bash scripts/e2e.sh`: **31/31** `customer-web` + **8/8** `admin-web` Playwright E2E tests passed.
- `apps/customer-web`: **19 files / 130 unit tests** + Vite production build passed.
- `apps/admin-web`: **8 files / 77 unit tests** + Vite production build passed.
- `apps/mobile`: **11/11 unit tests** passed (`npm --prefix apps/mobile test`).
- `docker build -t f2c-backend:audit-verify backend`: Passed.
- `terraform -chdir=infrastructure/terraform fmt -check`: Passed.

## 3. Remaining Pre-Launch Operations (Stage H)
1. Replace draft business copy in `apps/customer-web/src/content/legal.js` (`/about`, `/contact`, `/privacy`, `/terms`, `/delivery-policy`, `/cancellation-policy`, `/refund-policy`).
2. Run `npx expo install --check` and on-device EAS/native build verification for `apps/mobile` (required for native Razorpay).
3. Configure production AWS secrets (`jwt_private_key_pem`, `jwt_public_key_pem`, Razorpay live keys & webhook secret, SES verification for `farmers2customers.co.in`, `F2C_RATE_LIMIT_BACKEND=redis`) and run `terraform plan` / `apply`.
4. Perform a clean production DB seed/reset (without `@f2c.local` dev/test staff accounts).
