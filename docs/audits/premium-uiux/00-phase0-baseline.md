# Phase 0 — Repository & CI Baseline Stabilization

Baseline commit audited: `4f26593` (main HEAD at start of engagement; the
prompt's reference `1508281` is one commit behind — `4f26593` is the motion
downgrade fix on top of it).

## Audit findings & actions

### 1. Vitest teardown error (customer-web)
- `npm test` run 4× locally (vitest 3.2.7, Node 25): **11 files / 72 tests,
  clean exit every time — error not reproducible**. The `--localstorage-file`
  worker warnings are cosmetic (vitest passes the flag; Node warns about the
  empty path).
- Likely CI/Node-22-specific flake. Hardening applied:
  - `src/lib/toast.jsx`: pending dismiss `setTimeout`s are now cleared on
    `ToastProvider` unmount — a stray 5–8s timer was the only plausible
    worker-hang source found in the suite.
  - Upgraded `vitest` 3.2.7 → **4.1.12** in both web workspaces (see §5).
- If the teardown error persists on CI, the next step is capturing the CI
  log — no reproduction available locally.

### 2. E2E MySQL credential configuration
- `scripts/e2e.sh` already parameterizes `F2C_DB_ROOT_PASSWORD`,
  `F2C_DB_USERNAME`, `F2C_DB_PASSWORD` (defaults match `docker-compose.yml`).
- The script grants `ALL PRIVILEGES ON f2c_e2e.*` to the app user as root
  after `CREATE SCHEMA` — required because `MYSQL_USER` only gets rights on
  `MYSQL_DATABASE` (`f2c`) at container init. This is correct and was
  verified working (full suite green, see §7).
- Workflow env now also feeds the MySQL readiness probe password instead of
  a hardcoded literal.

### 3. CI test isolation
- `.github/workflows/web.yml`: split the single `build-test` job into
  independent `customer-web` and `admin-web` jobs — an admin-web failure no
  longer masks customer-web results and vice versa. `npm ci` runs at repo
  root in each job (workspaces hoist correctly).

### 4. npm vulnerabilities — remediated
- `npm audit` before: **6 vulnerabilities (2 critical, 4 moderate)** —
  `vitest`/`@vitest/mocker`/`tinypool` (critical, dev-only) plus an
  `expo`/`minimatch` chain in `apps/mobile`.
- Upgraded `vitest` → `^4.1.12` in `apps/customer-web` and `apps/admin-web`.
- `npm audit` after: **0 vulnerabilities**. Both suites still green
  (72 + 70 tests).
- Note: vitest 4 is a major bump; suites pass unchanged. `vite build`
  unaffected (vitest is dev-only).

### 5. Baseline tests & builds
| Suite | Result |
|---|---|
| customer-web vitest | 11 files / **72 tests PASS** |
| admin-web vitest | 8 files / **70 tests PASS** |
| customer-web `vite build` | PASS |
| admin-web `vite build` | PASS |
| Playwright customer | **31/31 PASS** (last full `scripts/e2e.sh` run) |
| Playwright admin | **8/8 PASS** |

### 6. Baseline screenshots
Captured at `docs/audits/baseline/screenshots/`:
- `customer-desktop/` (1440×900): home, products, cart, wishlist, location, login
- `customer-mobile/` (390×844): home, products, cart
- `admin-desktop/` (1440×900): login, dashboard, orders, inventory, products, settings, support
- `admin-mobile/` (390×844): dashboard

A temporary dev-DB staff user `baseline-admin@f2c.local` (SUPER_ADMIN,
dev database only) was created to capture authenticated admin screens; it
can be reused for after-screenshots and should be removed before any real
deployment.

## Known limitations carried into later phases
- `apps/mobile` (Expo) untouched — out of scope.
- Vitest 4 upgrade is dev-tooling only; no app code changed for it.
- The customer-web vitest teardown error could not be reproduced locally;
  if it recurs in CI we will need the CI log to pinpoint it.
