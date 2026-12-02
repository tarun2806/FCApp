# Test-data isolation audit — 2026-12-02

## Historical leakage (confirmed & cleaned)

- `e2e/helpers/admin.js seedFixtures()` wrote `E2E-*` products/variants/prices/
  inventory/store_products + `E2E*` coupons via the admin API.
- On 2026-11-30 it was run with `E2E_API_URL=:8082` → leaked into dev DB `f2c`.
- Cleanup executed 2026-12-01 (single transaction): 6 E2E products, 2 coupons,
  4 test orders + dependents, 9 cart_items, 104 stock_movements, 4
  stock_reservations, all offer/price/inventory rows. Backup:
  `/tmp/f2c-backup/catalogue-tables.sql`. Dev DB now: 508 products, 0 E2E rows.

## Safeguards now in place

| Layer | Mechanism |
|---|---|
| Seed guard | `assertDisposableTarget()` requires `GET /environment → env=="e2e"`; port check removed as sole criterion; override requires explicit `F2C_E2E_ALLOW_SHARED_BACKEND=1` |
| Backend identity | `GET /api/v1/environment` returns `{env, profiles}` from `f2c.env-label` |
| E2E launch | documented env: `F2C_ENV_LABEL=e2e`, dedicated `f2c_e2e` schema, `F2C_DEV_OTP=on`, CORS incl. :5199 |
| Fixture scope | all fixture rows keyed `E2E-%`/`E2E*`; cleanup only deletes those keys |
| Dev startup | no path from normal dev boot to `seedFixtures()` (Playwright global-setup only) |

## Residual risks

- Guard trusts the label the launcher sets — a determined user can still set
  `F2C_ENV_LABEL=e2e` on a dev DB; the override env var makes intent explicit.
- Mobile app has no E2E seeding path (uses same public APIs).

## Update 2026-12-02 — disposable per-run stack

- `scripts/e2e.sh` (`npm run test:e2e`) now recreates a disposable `f2c_e2e`
  schema on :3308, runs the same backend (:18082, `F2C_ENV_LABEL=e2e`) and the
  same vite dev servers (:5199/:5298), then drops the schema and kills the
  processes on exit. No maintained E2E environment exists. (A throwaway
  container was tried first; Docker Desktop instability on the dev host made
  the schema-per-run approach more reliable.)
- The stale dedicated `f2c-e2e-mysql` (:3309, broken Flyway history) and the
  `f2c_e2e` schema inside `f2c`@3308 were removed.
- A second accidental run against dev `f2c` on 2026-12-02 was fully reverted:
  6 E2E products + variants/prices/stock, 2 coupons, 4 orders + dependents,
  ~19 OTP test customers, carts/addresses/OTP challenges, and the temporary
  `e2e-admin@f2c.local` SUPER_ADMIN (incl. its audit rows) — all deleted by
  explicit ID range in one transaction. Real admins (users 1, 6, 7) and all
  508 business products verified intact.

## Verification

- Guard blocks `:8082` (env=dev) — verified manually.
- Full Playwright suite 31/31 PASS against `env=e2e` backend (:18082) on
  2026-12-02 (both the old shared-schema run and the disposable-container run).
