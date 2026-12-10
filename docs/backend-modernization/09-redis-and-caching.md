# 09 — Redis & Caching Review

## Usage inventory (verified)

| Consumer | Class | Backend | Purpose | Failure mode |
|---|---|---|---|---|
| Rate limiter | `RedisRateLimiter` / `LocalRateLimiter` | redis/local via `rate-limit-backend` | per-IP/endpoint limits | auth endpoints **fail closed** (SEC-06); others degrade |
| Login throttle | `RedisLoginThrottle` / `LocalLoginThrottle` | same switch | staff login lockout | verify fail-mode per endpoint |
| Refresh replay | `RedisRefreshRotationReplayStore` / `Local…` | same switch | rotation grace replay | fails open → `concurrent_rotation` 401 (safe, verified) |
| Outlet scope cache | `store/service/OutletScopeService` | Redis | outlet-scope resolution cache | check invalidation on outlet changes |
| Geo cache | in-memory Caffeine-style (`f2c.geo.cache`) | local | geocode search/reverse TTLs | n/a |

## Key formats / TTLs

- Refresh replay: `f2c:refresh-replay:<sha256(token)>` → `userId|availableAt|rawToken`, TTL = grace (30s prod/dev default).
- Rate limit/login throttle keys — per implementation; Redis TTL-based windows.
- Geo cache: search 600s, reverse 21600s, max 500 entries (local).

## Scoping / leakage

- Refresh replay keys are token-hash scoped; `TokenService` additionally
  verifies `userId` + `familyId` — no cross-user replay. PASS.
- Outlet-scope cache: verify keys include store/user scope — spot-check
  `OutletScopeService` during implementation (PARTIAL).
- Rate-limit keys are IP/endpoint-scoped — no customer-data leakage.

## Redis-as-truth check

- Redis is **never** the source of truth for orders/payments/inventory —
  all authoritative state is MySQL. PASS.
- Dev/prod divergence is intentional and env-selected; prod Terraform sets
  `redis` + ElastiCache. Dev defaults `local` — documented gap (replay
  durability on restart); recommend `F2C_RATE_LIMIT_BACKEND=redis` for dev
  parity since compose already runs Redis :6379.

## Gaps

- **R1:** No Redis health indicator unless `F2C_REDIS_HEALTH_ENABLED=true`
  (deliberate for local). In prod, enable it + alert on DOWN.
- **R2:** `OutletScopeService` cache invalidation on outlet staff/scope
  changes — verify events/eviction exist; stale scope = authorization drift.
  Check during implementation.
- **R3:** No Redis metrics beyond actuator `redis` health — consider
  Micrometer Redis command metrics if provider exists in Boot 4 micrometer
  (verify; otherwise command-level latency is unobserved).
