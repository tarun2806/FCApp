# Repository Structure

Canonical paths after restructuring:

```text
apps/customer-web/   React 19 + Vite storefront (customer)
apps/admin-web/      React 19 + Vite admin/outlet dashboard
apps/mobile/         Expo React Native customer app
backend/             Spring Boot modular monolith + Flyway migrations
database/            schema design notes only (not migration source)
infrastructure/      Terraform/ops assets
docs/                architecture, audit, project docs
scripts/             helper scripts
```

Rules:
- Backend migrations live only in `backend/src/main/resources/db/migration/` and are immutable once applied.
- Web apps keep route components in `src/pages`/`src/screens` and shared infrastructure in `src/lib`.
- No phase/temp/final/old/new filenames in production source.
- Detailed system design: `docs/architecture/system-architecture.md`; decisions: `ARCHITECTURE_DECISION_REGISTER.md`.
