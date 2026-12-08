# 09 — Performance & UX Report

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Executed this session

| Check | Result |
|---|---|
| customer-web production build | PASS — JS 486 kB / 144 kB gzip, CSS 34 kB / 7 kB gzip, HTML 1 kB |
| admin-web production build | PASS — JS 471 kB / 135 kB gzip, CSS 25 kB / 5 kB gzip |
| mobile Android export | PASS — Hermes bundle 2.6 MB |

## Bundle analysis (measured)

- Both SPAs ship a **single ~480 kB JS chunk** (no code-splitting). At 144 kB gzip this is acceptable for a grocery SPA on 4G but lazy-loading routes (checkout, admin tables) would improve first paint. P2 recommendation, not a defect.
- No heavy deps spotted in package.json (react, router, tailwind only) — bundle is mostly app code + router.

## Backend performance posture (code inspection)

- HikariCP explicit bounds (`maximum-pool-size=10` default, env-tunable) — REL-07 noted in config.
- Pageable `max-page-size=100` cap (REL-01) prevents unbounded result sets.
- `open-in-view=false`, bounded JPA page size, graceful shutdown 30 s.
- Public catalogue GETs cached client-side 24 h (customer-web `api.js`, mobile `api.js`); admin GETs cached 10 min sessionStorage.
- Rate limiter backend selectable local/Redis for multi-instance.
- Actuator exposes health+metrics only.

## NOT measured (honest gaps)

- **No Lighthouse/Core Web Vitals run** — requires a running deployment or preview server + lab profile.
- **No load test** — no k6/JMeter/Gatling harness exists in the repo. Concurrency correctness is covered by integration tests (parallel checkout, refresh races), but throughput/latency numbers (RPS, p50/p95/p99, DB connection saturation) are **unmeasured**.
- No slow-query log analysis or index audit beyond schema review.

## Prior art

`docs/audits/07-quality-performance.md` + `docs/audits/screenshots/` (21 responsive captures, 0 overflow defects) cover responsive layout — not re-run this session.

**Status: PARTIAL** — builds/bundles measured; runtime performance NOT TESTED. Recommend: Lighthouse CI on preview deploys, k6 smoke script against staging, slow-query log review post-deploy.
