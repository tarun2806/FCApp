# Naming Conventions

- Java: classes `PascalCase`, methods `camelCase`, constants `UPPER_SNAKE_CASE`; packages are domain names.
- React/React Native: components `PascalCase`, hooks `use*`, utilities `camelCase`; files match exported component/hook names where practical.
- Tests: `*Test` for unit, `*IntegrationTest` for Spring/Testcontainers integration; names describe domain behavior, not development phases.
- Migrations: `V####__description.sql` under `backend/src/main/resources/db/migration/`; never rename/reorder/delete applied migrations.
- API paths: `/api/v1/...`; admin APIs under `/api/v1/admin/**`.
- Roles/statuses: `UPPER_SNAKE_CASE` (e.g. `SUPER_ADMIN`, `READY_FOR_DISPATCH`).
- Avoid phase/temp/final/old/new/backup/copy names in production source and tests.
