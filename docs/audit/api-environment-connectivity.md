# API environment connectivity — verified 2026-12-02

## Verified connections

| Frontend | `VITE_API_BASE_URL` / env | Target | Backend DB | `/environment` |
|---|---|---|---|---|
| customer-web :5173 | `.env.local` → `:8082/api/v1` | dev | `f2c`@3308 | `{env:"dev"}` ✅ |
| admin-web :5174 | `.env.local` → `:8082/api/v1` | dev | `f2c`@3308 | `{env:"dev"}` ✅ |
| customer-web :5199 (E2E) | launch env → `:18082/api/v1` | e2e | `f2c_e2e`@3308 | `{env:"e2e"}` ✅ |
| mobile | `EXPO_PUBLIC_API_BASE_URL` — **no default matching dev; must be set to :8082** | dev | `f2c` | — |

## Transport & auth

- No Vite proxy, no API gateway, no ALB in dev — browsers call Spring Boot
  directly; CORS allowlist in `SecurityConfig` (`f2c.cors.allowed-origins`,
  default 5173/5174; E2E backend launched with :5199 added).
- Auth: Bearer access token (memory) + httpOnly refresh cookie; single-flight
  401→refresh in each app's `lib/api.js`. Staff login `/auth/staff/login`.
- Request IDs: backend logs `[requestId=…]` (verified in logs).
- Rate limiting: Redis-backed buckets; disabled on E2E backend
  (`F2C_RATE_LIMIT_ENABLED=false`); login throttle in-memory (clears on restart).

## Findings

- **P2 — mobile default mismatch**: mobile `api.js`/env defaults point at
  `:8080`; dev backend is `:8082`. Local mobile dev silently targets nothing
  unless `EXPO_PUBLIC_API_BASE_URL` is set. Fix: document + sane default.
- **P3 — `.env` duplication**: root `.env` vs per-app `.env.local` — documented
  in local-development-guide.md; no wrong-target cases found.
- E2E seed guard now verifies `GET /environment → env=="e2e"` (see
  test-data-isolation.md).
