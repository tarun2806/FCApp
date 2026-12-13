# 02 — System Architecture

## High-Level Architecture

```mermaid
flowchart LR
  CW["Customer Web (React 19 / Vite)"] -->|"HTTPS / REST + Cookie"| API["Spring Boot 4.1.3 API (:8082 / :8080)"]
  AW["Admin Web (React 19 / Vite)"] -->|"HTTPS / REST + Cookie"| API
  MOB["Mobile App (Expo 55 / RN)"] -->|"HTTPS / REST + Bearer/Refresh"| API
  API -->|"JPA / Flyway (UTC)"| DB[("MySQL 8.0")]
  API -->|"Optional Cache / Rate Limit"| REDIS[("Redis 7")]
  API -->|"HMAC / REST"| RZP["Razorpay Gateway"]
  API -->|"Profile-gated"| EXT["MSG91 OTP / AWS SES / OSRM / Geo"]
```

## Key Architectural Decisions
- **Stateless RS256 JWT + Refresh Token Rotation**: `JwtTokenProvider` (`nimbus-jose-jwt`) issues short-lived access tokens; web clients store refresh tokens in `HttpOnly` cookies (`f2c_refresh`), while mobile uses `SecureStore` + `Authorization`/body refresh. `RefreshRotationReplayStore` handles brief network-retry grace windows.
- **Outlet Scoping**: Staff permissions are enforced via `@outletGuard.canAccess(authentication, #storeId)` and `OutletScopeService` (cached in Redis `f2c:outlet-scope:{userId}` with DB fallback; excluded in backend tests).
- **Concurrency & Idempotency**:
  - `CheckoutService.place` runs `NOT_SUPPORTED` externally and uses `TransactionTemplate` for pessimistic store/coupon locks, atomic `incrementReservedIfAvailable` inventory updates, and `orders.idempotency_key` uniqueness. Razorpay gateway order creation runs post-commit in `REQUIRES_NEW`.
  - `SchedulerJobs` uses MySQL `GET_LOCK(?, 0)` on a dedicated JDBC connection for distributed job coordination.
- **Event Outbox**: `V0038__event_outbox.sql` + `OutboxRelay` support transactional outbox publishing (`PENDING` → `PROCESSING` → `PROCESSED`/`FAILED`/`DEAD` via `FOR UPDATE SKIP LOCKED`), gated by `f2c.events.outbox.types`.
