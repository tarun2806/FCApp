# Final Test Report

All unit, integration, build, and export suites below were executed on branch `chore/remediation-splash-docs` after the final code edits.

| Suite | Command | Result | Details |
|---|---|---|---|
| **Backend (Unit + Testcontainers MySQL 8.0)** | `cd backend && mvn test` | **PASS** | `271` tests run, `0` failures, `0` errors, `0` skipped (`22:05 min`) |
| **Customer Web (Vitest + Vite Build)** | `npm --prefix apps/customer-web test -- --run && npm --prefix apps/customer-web run build` | **PASS** | `20` test files, `135/135` tests passed (`~36s` test run); Vite build succeeded (`8.87s`) |
| **Admin Web (Vitest + Vite Build)** | `npm --prefix apps/admin-web test -- --run && npm --prefix apps/admin-web run build` | **PASS** | `8` test files, `81/81` tests passed; Vite build succeeded (`5.91s`) |
| **Mobile (Node Test + Android Export)** | `npm --prefix apps/mobile test && npm --prefix apps/mobile run export:android` | **PASS** | `11/11` tests passed (`380ms`); Android Hermes bundle exported (`1033` modules, `2.8MB`) |
| **Full Playwright E2E** | `npm run test:e2e` (`bash scripts/e2e.sh`) | **BLOCKED** | Docker daemon was not running after host restart (`Cannot connect to the Docker daemon at unix:///Users/pc/.docker/run/docker.sock`); `f2c-mysql-3308` unavailable |
| **Android Physical Device Cold-Launch / Resume** | — | **NOT RUN** | No physical Android device/emulator attached in this environment |
