# 11 — CI/CD & Release Readiness

**Date:** 2026-12-07 · **HEAD:** `95f898c` + new workflows

## Before

`.github/workflows/` existed but was **empty — zero automation**.

## Created this session

| Workflow | Triggers | Jobs |
|---|---|---|
| `backend.yml` | push/PR touching `backend/**` | JDK 21 (temurin) + Maven cache → `mvn -B test` (Testcontainers works on ubuntu-latest Docker) → package + artifact on main |
| `web.yml` | push/PR touching `apps/*-web/**` | `npm ci` → customer-web vitest+build, admin-web vitest+build; separate `e2e` job: Playwright chromium install, `docker compose up -d mysql redis`, MySQL readiness wait, `bash scripts/e2e.sh` (real backend + disposable `f2c_e2e` schema + both vite servers), compose down |
| `mobile.yml` | push/PR touching `apps/mobile/**` | `npm ci` → node:test → `expo export --platform android` → dist artifact |
| `infra.yml` | push/PR touching `infrastructure/**` | terraform fmt -check, init -backend=false, validate (aws ~> 6.0 via versions.tf) |

## Design decisions

- E2E job reuses `scripts/e2e.sh` unchanged — it already isolates via disposable schema and never touches a dev DB. Compose provides `f2c-mysql-3308` container name the script expects.
- No deploy job: production deploys remain manual/approval-gated (Terraform apply, ECS image push). A protected deploy workflow with OIDC is future work.
- Secrets: none required for CI (all test credentials are dev defaults generated per-run; `F2C_DEV_OTP=on` used by e2e.sh).
- `npm ci` relies on root `package-lock.json` workspaces — verified lockfile exists.

## Not verified

- Workflows have **not run on GitHub** — syntax reviewed only; first push will exercise them. Risk: low (standard actions, commands verified locally this session: `mvn test`, `npm test`, `npm run build`, `expo export`, `terraform fmt/init/validate`, `scripts/e2e.sh` all executed green locally).
- `web.yml` e2e job runtime will be ~15–20 min (backend Maven build + suite + Playwright) — consider `timeout-minutes` if runner limits matter.
- Branch protection requiring these checks: repo setting, not code — recommend enabling after first green run.

**Status: IMPLEMENTED, NOT YET EXERCISED IN CI.**
