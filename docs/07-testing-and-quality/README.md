# 07 — Testing & Quality

## Commands

| Suite | Command | Notes |
|---|---|---|
| Backend local full suite (Unit + Testcontainers MySQL) | `cd backend && mvn test` | Runs all test classes sequentially; each Testcontainers integration class starts its own isolated MySQL container. |
| Backend CI shard planner | `cd backend && node scripts/run-test-shard.mjs 1 6 --plan` | Prints the deterministic six-shard assignment without running Maven. CI executes all six shards in parallel; no test classes are omitted. |
| Customer Web Unit + Build | `npm test --workspace apps/customer-web -- --run && npm run build --workspace apps/customer-web` | Vitest + Vite |
| Admin Web Unit + Build | `npm test --workspace apps/admin-web -- --run && npm run build --workspace apps/admin-web` | Vitest + Vite |
| Mobile Unit + Android Export | `npm test --workspace apps/mobile && npm run export:android --workspace apps/mobile` | `node --test` + `expo export --platform android` |
| Full E2E Stack | `npm run test:e2e` (`bash scripts/e2e.sh`) | Disposable `f2c_e2e` schema on MySQL `:3308`, backend `:18082`, customer `:5199`, admin `:5298`, Playwright |

## Backend CI performance strategy

- GitHub Actions runs the complete backend test set in **six parallel jobs**. Every job gets an independent hosted runner and Docker daemon, so integration tests retain their fresh-MySQL-container isolation.
- The shard planner discovers the same Surefire source patterns (`Test*.java`, `*Test.java`, `*Tests.java`, and `*TestCase.java`) instead of maintaining a hand-written test list.
- A deterministic longest-processing-time-first planner estimates Testcontainers classes as weight 100, Spring Boot context tests without Testcontainers as 25, and plain unit tests as 1. It assigns expensive classes first to balance expected work across shards.
- Each shard uploads its own Surefire reports, even when tests fail. Failed shards remain visible independently because matrix `fail-fast` is disabled.
- A newer commit cancels stale backend runs for the same PR/ref. Each shard has a 25-minute guard against hangs.
- CI still runs **all** discovered test classes. The change parallelizes execution; it does not reduce test coverage or disable Testcontainers.

## CI Workflows (`.github/workflows/`)
- `backend.yml`: Runs the full backend suite as six balanced matrix shards; on `main`, packages the JAR and builds `f2c-backend:${{ github.sha }}` after all shards pass.
- `web.yml`: Runs `customer-web` and `admin-web` unit tests + builds, then runs `bash scripts/e2e.sh` against Docker Compose MySQL/Redis.
- `mobile.yml`: Runs `npm test` and `npm run export:android` in `apps/mobile`.
- `infra.yml`: Runs `terraform fmt -check`, `terraform init -backend=false`, `terraform validate`.
