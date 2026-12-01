# 00 — Project Inventory & Phase 0 Baseline

Date: 2026-12-01. Auditor: Devin (agent). Repo: `F2C App` → github.com/tarun2806/FCApp.

## Inventory

| Area | Path | Size |
|---|---|---|
| Customer web | `apps/customer-web` | React 19 + Vite + RR7 + Tailwind 4, 23 pages, 50 src files |
| Admin web | `apps/admin-web` | React 19 + Vite + RR7 + Tailwind 4, 22 pages, 40 src files |
| Mobile | `apps/mobile` | Expo SDK ~58 / RN 0.88, 18 screens, 35 src files |
| Backend | `backend` | Java 21 / Spring Boot 4.1.3 modular monolith, 248 main + 16 test classes, 26 controllers, 131 endpoints, Flyway V0001–V0022 |
| DB | `backend/.../db/migration` | MySQL 8, 22 migrations |
| Infra | `infrastructure/terraform` | AWS: VPC, ALB+WAF+ACM, ECS Fargate, RDS (private), ElastiCache, S3+CloudFront OAC, Secrets Manager, CloudWatch (never applied) |
| Docker | `docker-compose.yml` | MySQL 8 (:3308) + Redis (:6379) |

## Phase 0 results

- Git: clean tree on `main`, 1 commit ahead of origin (`a4dc644` restore+redesign). Backup taken: `~/f2c-backups/f2c-app-2026-12-01-pre-audit.tar.gz` + `.bundle`.
- Builds (baseline): customer-web ✅, admin-web ✅, `mvn compile` ✅.
- Unit tests (baseline): customer-web 1/1 ✅, admin-web 17/17 ✅, mobile 5/5 ✅.
- Backend integration tests (baseline): **FAILED** — Flyway migrations V0010/V0014/V0022 broken on fresh schemas; see bug register.
- Environment notes: backend dev runs on :8082 (java); :8080 is an unrelated project's container — admin-web needed `.env.local` (created, gitignored).

## Previously-reported defects — recheck status

| # | Defect | Status |
|---|---|---|
| 1 | `useAuth outside AuthProvider` | PASS — all call sites inside providers |
| 2 | Repeated `/auth/refresh` → 429 | PASS — single-flight refresh in `api.js`; server limit 60/h/IP per endpoint bucket |
| 3 | Render-phase `navigate()` in LoginPage | **FIXED** (was still present) |
| 4–6 | Admin mobile sidebar/cards/header | PASS — drawer nav implemented in `Layout.jsx` |
| 7–9 | Customer discovery/footer/nav | PASS — redesigned in commit a4dc644 (rails, bottom nav, sheets) |
| 10 | Checkout/outlet validation errors | PASS — server-side quote+place revalidation verified in `CheckoutService` |
| 11 | Offline behavior | PASS — read cache + offline cart queue implemented |
| 12 | Razorpay recovery | PASS — idempotency key + reconciliation sweep + webhook retry |
