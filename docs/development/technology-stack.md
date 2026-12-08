# Technology stack

Verified from manifests, build files and CI as of 2026-12-08. This document
describes what the repository *actually* uses — it is not a proposal.

## Applications

| App | Path | Language | Framework | Package mgr | Build | Tests |
|---|---|---|---|---|---|---|
| Customer web | `apps/customer-web` | JavaScript (JSX) | React 19.3, Vite 6, React Router 7, Tailwind CSS 4, Leaflet | npm (workspaces) | `vite build` | Vitest 3 + jsdom (`tests/unit`), Playwright (`e2e/`) |
| Admin web | `apps/admin-web` | JavaScript (JSX) | Same as customer-web | npm (workspaces) | `vite build` | Vitest 3 + jsdom, Playwright config present |
| Mobile | `apps/mobile` | JavaScript (JSX) | Expo SDK ~58, React Native 0.88.1, React Navigation 7, expo-secure-store/location/image, react-native-razorpay | npm (workspaces) | `expo export` | `node --test` (`src/lib/__tests__`) |
| Backend | `backend` | Java 21 | Spring Boot 4.1.3, Spring Data JPA, Spring Security, Spring Data Redis, Flyway, AWS SDK BOM 2.49.6, Actuator | Maven | `mvn package` | JUnit + Testcontainers (MySQL, Redis) |

## Data & infrastructure

| Concern | Technology |
|---|---|
| Database | MySQL 8 (`docker-compose.yml`, port 3308 locally) |
| Migrations | Flyway — `backend/src/main/resources/db/migration/V0001–V0031`, immutable once applied |
| Cache / rate limiting | Redis 7 (`docker-compose.yml`, port 6379); local in-memory fallback for auth limits |
| Local infra | Docker Compose at repo root |
| Cloud infra (defined, never applied) | Terraform → AWS: VPC, ALB+WAF+ACM, ECS Fargate, RDS MySQL, ElastiCache, S3+CloudFront, Secrets Manager, CloudWatch |
| CI/CD | GitHub Actions — `.github/workflows/{backend,web,mobile,infra}.yml` |

## Cross-cutting

- **API:** REST under `/api/v1`; modular monolith (domain packages under
  `com.farmers2customers.*`). No microservices.
- **Auth:** OTP (customer) + BCrypt staff passwords; JWT access token (15 min)
  + rotating opaque refresh token (HttpOnly cookie on web, SecureStore on
  mobile), reuse detection, Redis-backed lockout and rate limits.
- **Payments:** Razorpay behind a provider interface; webhooks with signature
  verification, dedup and backoff retry. COD supported.
- **Node version:** pinned to **22** via `.nvmrc` and used by CI
  (`node-version-file`).
- **Java version:** 21 (`java.version` in `backend/pom.xml`, CI temurin-21).

## Known inconsistencies / notes

- Historical docs (now under `docs/audits/`) reference older Node versions
  (24/25) and migration ranges — they are point-in-time records, not current
  state.
- `scripts/fetch-product-images.py` is a Python dev utility for catalogue
  onboarding; it is not part of the application runtime.
- Mobile has no dedicated `package-lock.json` — it is covered by the root
  workspace lockfile like the web apps.
- No lint/format CI gate exists beyond `terraform fmt -check`; code style is
  enforced by convention (`docs/development/naming-conventions.md`,
  `.editorconfig`).
