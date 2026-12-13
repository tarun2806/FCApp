# 07 — Testing & Quality

## Commands
| Suite | Command | Notes |
|---|---|---|
| Backend (Unit + Testcontainers MySQL) | `cd backend && mvn test` | Uses Testcontainers MySQL (`~40–90s/class`); Redis autoconfig excluded in `src/test/resources/application.properties` |
| Customer Web Unit + Build | `npm test --workspace apps/customer-web -- --run && npm run build --workspace apps/customer-web` | Vitest + Vite |
| Admin Web Unit + Build | `npm test --workspace apps/admin-web -- --run && npm run build --workspace apps/admin-web` | Vitest + Vite |
| Mobile Unit + Android Export | `npm test --workspace apps/mobile && npm run export:android --workspace apps/mobile` | `node --test` + `expo export --platform android` |
| Full E2E Stack | `npm run test:e2e` (`bash scripts/e2e.sh`) | Disposable `f2c_e2e` schema on MySQL `:3308`, backend `:18082`, customer `:5199`, admin `:5298`, Playwright |

## CI Workflows (`.github/workflows/`)
- `backend.yml`: Runs `mvn -B test`, packages JAR, and builds `f2c-backend:${{ github.sha }}` Docker image on `main`.
- `web.yml`: Runs `customer-web` and `admin-web` unit tests + builds, then runs `bash scripts/e2e.sh` against Docker Compose MySQL/Redis.
- `mobile.yml`: Runs `npm test` and `npm run export:android` in `apps/mobile`.
- `infra.yml`: Runs `terraform fmt -check`, `terraform init -backend=false`, `terraform validate`.
