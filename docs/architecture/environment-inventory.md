# Environment inventory — verified 2026-12-02

## Running services (verified via lsof/curl/docker)

| Service | Port | Process | Backing store | Env label |
|---|---:|---|---|---|
| Customer-web dev | 5173 | `npm run dev` (vite) | API :8082 via `VITE_API_BASE_URL` (.env.local) | — |
| Admin-web dev | 5174 | `npm run dev` (vite) | API :8082 | — |
| Backend dev | 8082 | `mvn spring-boot:run` (profile `dev`) | MySQL `f2c` @3308 | `env=dev` (`GET /api/v1/environment`) |
| MySQL dev | 3308 | container `f2c-mysql-3308` | DBs: `f2c`, `f2c_migtest` | — |
| Redis | 6379 | container `f2capp-redis-1` | rate-limit/cache (backend `rate-limit-backend=local` by default) | — |

E2E is **not** a running service — `npm run test:e2e` (`scripts/e2e.sh`) creates
a disposable schema per run and drops it on exit:

| Ephemeral service | Port / location | Lifetime |
|---|---|---|
| E2E schema `f2c_e2e` | inside MySQL container :3308 | run duration only |
| E2E backend (`F2C_ENV_LABEL=e2e`) | 18082 | run duration only |
| E2E customer-web vite | 5199 | run duration only |
| E2E admin-web vite | 5298 | run duration only |

Other containers on this host (unrelated projects): fashionstore-*, gympro-mysql, airesumescreener-*, testcontainers ryuk — **not part of F2C**.

## Configuration sources

- Root `.env` / `.env.example`: `F2C_DB_*`, `F2C_PAYMENTS_ONLINE_ENABLED`, `VITE_API_BASE_URL`.
- `apps/customer-web/.env.local`: `VITE_APP_NAME`, `VITE_API_BASE_URL=http://localhost:8082/api/v1`.
- `apps/admin-web/.env.local`: `VITE_API_BASE_URL=http://localhost:8082/api/v1`.
- `backend/src/main/resources/application.yml`: all `f2c.*` config; env overrides via `F2C_*`.
- `docker-compose.yml`: mysql:8.0 + redis:7-alpine only (app processes run via maven/npm, not compose).
- `scripts/e2e.sh`: all E2E env vars (ports, `F2C_*`, generated admin creds).
- Mobile: `EXPO_PUBLIC_API_BASE_URL` (defaults to `http://localhost:8080/api/v1` — **must be set to :8082 for local dev**).

## Dependency graph

```
customer-web :5173 ──► backend :8082 ──► mysql :3308/f2c (+redis :6379 optional)
admin-web    :5174 ──► backend :8082 ──► mysql :3308/f2c
mobile       ────────► backend :8082 (via EXPO_PUBLIC_API_BASE_URL)

per `npm run test:e2e` only:
customer-web :5199 ──► backend :18082 ──► mysql :3308/f2c_e2e (dropped after run)
admin-web    :5298 ──► backend :18082 ──► mysql :3308/f2c_e2e
```

## Verified anomalies (resolved or documented)

- `GET /api/v1/environment` added — returns `{env, profiles}`; dev=`dev`, e2e=`e2e`. Used by the E2E seed guard (port alone is not proof of disposability).
- Dedicated `f2c-e2e-mysql` (:3309) container and any persistent `f2c_e2e` schema were removed 2026-12-02 — replaced by the per-run disposable schema in `scripts/e2e.sh` (exists only while tests run).
- Mobile default API port (8080) does not match dev backend (8082) — set `EXPO_PUBLIC_API_BASE_URL` explicitly.
