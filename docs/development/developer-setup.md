# Developer setup

## Prerequisites

Java 21, Maven 3.9+, Node.js 22 (pinned in `.nvmrc`), Docker Desktop (for
MySQL/Redis and Testcontainers). See `docs/development/technology-stack.md`
for the full stack.

## First-time setup

```bash
cp .env.example .env          # set F2C_DB_PASSWORD and F2C_DB_ROOT_PASSWORD
docker compose up -d          # MySQL 8 (:3308) + Redis (:6379)
npm install                   # repo root — npm workspaces install all apps
```

Do **not** run `npm install` inside `apps/*` — the repo uses a single root
`package-lock.json`; per-app lockfiles are gitignored.

## Services & ports

| Service | Port | Start command |
|---|---:|---|
| Infra (mysql:3308, redis:6379) | — | `docker compose up -d` (repo root) |
| Backend dev | 8082 | `cd backend && PORT=8082 F2C_DB_URL=jdbc:mysql://localhost:3308/f2c?connectionTimeZone=UTC F2C_DB_USERNAME=f2c F2C_DB_PASSWORD=$F2C_DB_PASSWORD F2C_COOKIE_SECURE=false F2C_ENV_LABEL=dev mvn spring-boot:run -Dspring-boot.run.profiles=dev` |
| Customer web | 5173 | `npm run dev` (repo root) |
| Admin web | 5174 | `cd apps/admin-web && npm run dev` |
| Mobile | Expo | `cd apps/mobile && EXPO_PUBLIC_API_BASE_URL=http://localhost:8082/api/v1 npm start` |

Never commit credentials — copy `.env.example` → `.env` and fill locally.
Backend env vars used above mirror `.env`; `F2C_ENV_LABEL` defaults to `dev`.

## Tests

- Backend unit+integration: `cd backend && mvn test` (Testcontainers — needs Docker).
- Customer web: `cd apps/customer-web && npm test && npm run build`.
- Admin web: `cd apps/admin-web && npm test && npm run build`.
- Mobile: `cd apps/mobile && npx expo-doctor`.
- Playwright E2E: `npm run test:e2e` (repo root) — spins up a disposable
  MySQL container + backend (:18082) + vite servers (:5199/:5298), runs both
  suites, tears down. Never touches the dev `f2c` DB. See
  `docs/development/e2e-testing-guide.md`.

## Logs

- Backend (when started via the commands above): stdout of the maven process;
  request IDs appear as `[requestId=…]` in log lines.
- Vite: terminal output; `apps/*/dist` for builds.

## Stop safely

- `Ctrl-C` the maven/npm processes; `docker compose down` stops infra only —
  volumes persist (`docker compose down -v` destroys DBs — dev data loss).

## Verify which DB a frontend uses

- Web apps: check `VITE_API_BASE_URL` in `.env.local` / launch env.
- Backend: `curl localhost:8082/api/v1/environment` → `{env:"dev"}`.
- E2E backend (only while `npm run test:e2e` is running): :18082 →
  `{env:"e2e"}`, backed by the disposable `f2c_e2e` schema on :3308.

## Reset disposable test data only

- E2E data lives in the `f2c_e2e` schema, recreated and dropped by
  `scripts/e2e.sh` each run — nothing persists. If a run is interrupted,
  `DROP SCHEMA f2c_e2e` cleans up.
- **Never** reset `f2c` (dev) as part of startup or tests.
