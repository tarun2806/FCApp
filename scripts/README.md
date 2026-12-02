# Scripts

Reusable development, database, testing and deployment scripts.

| Script | Purpose |
|---|---|
| `load-test.sh` | ApacheBench baseline load test against a running backend (`BASE=`, `N=`, `C=` env overrides) |
| `e2e.sh` | Playwright E2E against a disposable per-run stack (disposable f2c_e2e schema + backend :18082 + vite :5199/:5298); run via `npm run test:e2e` |
