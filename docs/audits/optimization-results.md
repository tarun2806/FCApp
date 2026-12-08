# Optimization results — 2026-12-02

## Completed this cycle

- E2E seed guard strengthened: port check → backend-verified `env=="e2e"`
  via new `GET /api/v1/environment` (fail-closed; explicit override only).
- Dev/E2E backends relaunched with `F2C_ENV_LABEL=dev|e2e`; verified
  `/environment` returns correct labels.
- Docs created: environment-inventory, environment-separation,
  test-data-isolation, catalogue-data-quality, admin-metric-definitions,
  duplicate-code-report, local-development-guide, e2e-testing-guide.
- Prior cycle (same day): E2E data purge from dev DB, `/uploads` handler,
  S3 config key fix, price-sort contract fix, image-error fallbacks,
  firstActiveStore catalogue-aware selection.

## Test evidence

- Playwright customer-web E2E: **31/31 PASS** on isolated env.
- Backend compile PASS; `CustomerDiscoveryCatalogIntegrationTest` PASS
  (Testcontainers). Full `mvn test` suite: 183 tests PASS per commit c4fbabb.
- customer-web + admin-web production builds PASS; vitest PASS.

## Outstanding (business-dependent, not code)

- Prices/stock for ~500 catalogue products — templates ready
  (`docs/database/import-templates/`).
- Image file restoration + license metadata (plan:
  `docs/audit/image-restoration-plan.md`).
- Outlet hours/settings/assortment decisions (report:
  `docs/audit/outlet-configuration-report.md`).
- Dedicated E2E MySQL :3309 Flyway rebuild.
- Mobile `EXPO_PUBLIC_API_BASE_URL` must be set to :8082 for local dev.
