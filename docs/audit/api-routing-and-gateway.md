# API routing & gateway — 2026-12-02

## Actual architecture (verified — no assumptions)

```
Browser/Expo ──CORS──► Spring Boot :8082 (dev) / :18082 (e2e)
                            │
                            ├─► MySQL :3308 (f2c | f2c_e2e)
                            └─► Redis :6379 (rate-limit buckets)
```

- **No API gateway, no ALB, no reverse proxy, no CDN** in dev. Vite serves
  only static assets; `VITE_API_BASE_URL` points browsers straight at Spring.
- Production plan (terraform/ECS in repo): ALB → ECS tasks → RDS + ElastiCache;
  CloudFront optional for web assets. No AWS API Gateway present or needed —
  Spring handles routing; adding a gateway is unjustified at this scale.
- API base path: single `/api/v1` prefix on all endpoints; static `/uploads/**`
  served by `WebConfig` resource handler (added this cycle).

## Headers / propagation

- `Authorization: Bearer` access token; refresh via httpOnly cookie
  (`F2C_COOKIE_SECURE` false in dev, true in prod).
- Idempotency: `Idempotency-Key` header on place-order etc.; `newIdempotencyKey()`.
- Request IDs: `[requestId=]` in logs; `X-Request-Id` not currently echoed to
  clients (P3 observability gap).
- Timeouts: client fetch default; backend Tomcat defaults — acceptable.
- Rate limiting: Redis buckets + in-memory login throttle; disabled on E2E.
- Health: `/actuator/health`, `/actuator/metrics` exposed.
- Trusted proxies: not configured (direct connections; set
  `server.forward-headers-strategy` when behind ALB in prod — P3).

## CORS

`f2c.cors.allowed-origins` — dev: 5173,5174; e2e launch adds 5199.
Credentials allowed (refresh cookie). Correct.
