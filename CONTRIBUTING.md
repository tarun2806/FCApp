# Contributing to Farmers2Customers

Thanks for contributing. This document covers the ground rules; see
`docs/development/` for detailed conventions.

## Ground rules

- **Never commit secrets.** `.env` is gitignored; use `.env.example` as the
  template. Backend secrets in deployed environments come from AWS Secrets
  Manager.
- **Do not modify applied Flyway migrations** (`backend/src/main/resources/db/migration/V*.sql`).
  Schema changes go in a new `V<n>__description.sql` file.
- **One lockfile.** This is an npm-workspaces repo — run `npm install` at the
  repository root only. Per-app `package-lock.json` files are gitignored.
- **Preserve Git history.** Use `git mv` for moves/renames.
- **Verify before pushing.** Run the relevant tests and builds (below).

## Branching

- `main` is the integration branch; do not push directly to it.
- Use short-lived branches: `feature/…`, `fix/…`, `chore/…`.
- Keep commits logically scoped (see the repository cleanup commit series for
  an example of chore/refactor/test separation).

## Setup

```bash
cp .env.example .env          # then set F2C_DB_PASSWORD / F2C_DB_ROOT_PASSWORD
docker compose up -d          # MySQL 8 (:3308) + Redis (:6379)
npm install                   # installs all workspaces (customer-web, admin-web, mobile)
```

Full instructions: `docs/development/developer-setup.md`.

## Verify your change

```bash
# Web apps (from repo root or inside each app)
npm test --workspace apps/customer-web && npm run build --workspace apps/customer-web
npm test --workspace apps/admin-web   && npm run build --workspace apps/admin-web

# Mobile
npm test --workspace apps/mobile
npm run export:android --workspace apps/mobile   # bundle validation

# Backend (requires Docker for Testcontainers)
cd backend && mvn test
```

E2E (disposable per-run stack, does not touch dev DB): `npm run test:e2e`.

## Code conventions

- Java: standard Spring Boot conventions; packages under
  `com.farmers2customers.<domain>` (controller/service/repository/dto/entity).
- React: `src/pages/` = route components only; shared hooks/providers in
  `src/lib/`; primitives in `src/components/ui.jsx`. See each app's
  `AGENTS.md` and `docs/development/naming-conventions.md`.
- Naming: kebab-case for docs/scripts/config files; PascalCase React
  components; camelCase JS/Java members; SCREAMING_SNAKE for env vars.

## Pull requests

- Describe the *why*, list verification actually run, and link related issues.
- CI (`.github/workflows/`) runs backend tests, web unit tests + builds,
  mobile export validation, and Terraform validation on every PR.
