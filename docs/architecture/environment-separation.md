# Environment separation — dev / e2e / production

## Rules enforced in code

1. `GET /api/v1/environment` exposes `{env, profiles}` (permitAll, non-sensitive).
   Backends must be launched with `F2C_ENV_LABEL=dev` (default) or `e2e`.
2. `apps/customer-web/e2e/helpers/env.js → assertDisposableTarget()` — called by
   `seedFixtures()` before any fixture write. Requires `env=="e2e"` from the
   target backend; `F2C_E2E_ALLOW_SHARED_BACKEND=1` is the only override and is
   for deliberate exceptions only.
3. Port number is **not** treated as proof — the check queries the backend.
4. Cleanup paths only touch rows created by fixtures (SKU `E2E-%`, codes
   `E2E*`) inside the disposable DB; they cannot reach dev/prod because the
   guard blocks seeding there in the first place.

## Launch matrix

| Env | Frontend | Backend | DB | Required env |
|---|---|---|---|---|
| dev | :5173 / :5174 | :8082 | `f2c`@3308 | `F2C_ENV_LABEL=dev` (default) |
| e2e (per-run, disposable) | :5199 / :5298 | :18082 | `f2c_e2e` schema @3308, dropped on exit | created/destroyed by `scripts/e2e.sh`: `F2C_ENV_LABEL=e2e`, `F2C_DEV_OTP=on`, `F2C_CORS_ORIGINS` incl. :5199/:5298 |
| prod | built assets | ECS | RDS | `F2C_ENV_LABEL=prod`, real secrets — never E2E fixtures |

The e2e row is not a maintained environment — `npm run test:e2e` builds it for
the duration of a test run and tears it down. There is no long-lived E2E
frontend, backend, or database to operate.

## What is NOT allowed

- E2E `seedFixtures()` against dev (:8082) or any non-`e2e` backend — blocked.
- No permanent E2E database: the test schema is created inside the dev MySQL
  container by `scripts/e2e.sh` per run and dropped on exit. `f2c`@3308
  contains only dev data.
- No E2E product/coupon/customer fixtures in Flyway migrations or dev seed data.
