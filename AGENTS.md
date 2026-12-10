# FCApp — agent rules

## Test execution policy (mandatory)

Do NOT run the full suite after every change. Workflow:
INSPECT CHANGES → IDENTIFY IMPACT → RUN QUICK CHECKS → RUN TARGETED TESTS → REPORT.

- Docs-only: no tests.
- customer-web only: that app's vitest (+ build when appropriate). Not admin/backend/E2E.
- admin-web only: that app's vitest (+ build when appropriate).
- Backend-only: relevant Java unit/integration tests (`mvn test -Dtest=...`). Not frontend suites, not full E2E.
- Migrations/schema: migration validation + affected repository/API integration tests.
- API contract changes: backend tests + affected FE API tests; E2E only for critical journeys.
- Location/address/outlet/delivery-zone: address, discovery, zone, checkout regression tests only.
- Auth/authz/payments/order placement: security + business-logic + API tests + related FE tests + targeted E2E — do not skip security/payment regression for speed.

Full regression ONLY when: explicit request, broad multi-module refactor, shared schema/architecture change, release candidate, a targeted failure needs wider verification, or impact boundary is unclear.

Never reuse results from an earlier source state as proof for modified code. Don't restart Docker/DB/browser unnecessarily; use healthy existing infra. Report per-change: files changed, tests selected/executed/passed/failed/skipped, duration, selection reason, whether broader regression remains (statuses: PASS / FAIL / NOT RUN / BLOCKED).

Full regression is still required before production release.

## Repo notes

- Backend: `cd backend && mvn test -Dtest='ClassA,ClassB'` — each integration class boots a fresh Testcontainers MySQL (~40-90 s/class). No `mvnw`; use `mvn`.
- `backend/src/test/resources/application.properties` excludes Redis autoconfig in tests — do not remove; tests otherwise leak outlet-scope cache entries into the shared dev Redis (localhost:6379) and flake.
- Frontend: `npm test` / `npm run build` per app; E2E only via `scripts/e2e.sh` (disposable stack).
- Backend WIP (RBAC/audit/dispatch/geo) may be uncommitted — preserve it; check `git status` before assuming file state.
