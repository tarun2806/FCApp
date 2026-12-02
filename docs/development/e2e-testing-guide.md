# E2E testing guide

## Architecture

There is **one** application: customer-web, admin-web, one Spring Boot backend,
one dev MySQL database. E2E tests exercise that same code — no separate E2E
apps are maintained.

`npm run test:e2e` (root) → `scripts/e2e.sh` creates a **disposable database
per run** and tears it down on exit:

- MySQL: fresh `f2c_e2e` schema on the dev MySQL container (:3308), dropped on
  exit. (A throwaway `mysql:8.0` container was tried first; Docker Desktop on
  the dev host kept restarting/killing it, so the schema-per-run approach is
  used — same isolation, far more reliable.)
- Backend: same `mvn spring-boot:run` on **:18082**, profile `dev`,
  `F2C_DB_URL→f2c_e2e@3308`, `F2C_ENV_LABEL=e2e`, `F2C_DEV_OTP=on`,
  `F2C_RATE_LIMIT_ENABLED=false`, `F2C_CORS_ORIGINS` incl. :5199/:5298,
  `F2C_PAYMENTS_ONLINE_ENABLED=false`, `F2C_COOKIE_SECURE=false`,
  `F2C_BOOTSTRAP_ADMIN_*` → throwaway SUPER_ADMIN inside the disposable schema.
  Logs → temp file (path printed at teardown).
- Frontends: same vite dev servers — customer-web on **:5199**,
  admin-web on **:5298**, both with `VITE_API_BASE_URL→:18082`.
- Flyway migrates the disposable schema on backend boot.

The `f2c` business schema and dev servers (:8082/:5173/:5174) are never
touched by the test run.

## Run

```bash
npm run test:e2e        # repo root — runs customer-web + admin-web suites
```

Prereqs: Docker running, Playwright browsers installed
(`npx playwright install` in apps/customer-web once).

## Isolation guarantees

- `assertDisposableTarget()` (`e2e/helpers/env.js`) requires
  `GET /environment → env=="e2e"` before any fixture write — the dev backend
  (`env=dev`) fails closed. `F2C_E2E_ALLOW_SHARED_BACKEND=1` is the deliberate
  override; do not use it casually.
- All fixture rows are keyed `E2E-*`/`E2E*`; the disposable DB is destroyed
  after the run, so no cleanup against shared data is ever needed.
- Admin credentials are generated randomly per run and exist only inside the
  disposable DB — no permanent test SUPER_ADMIN anywhere.

## Last verified run

- 2026-12-02: customer-web suite **31/31 PASS** against the disposable stack.
