# Repository Structure

Canonical layout after the 2026-12 repository cleanup. See
`docs/audits/repository-refactoring-report.md` for the change record.

```text
FCApp/
├── README.md                  Project overview, setup, testing
├── CONTRIBUTING.md            Ground rules, branching, verification
├── LICENSE                    MIT
├── .editorconfig / .nvmrc / .env.example / .gitignore
├── docker-compose.yml         Local MySQL 8 + Redis 7
│
├── apps/
│   ├── customer-web/          React 19 + Vite storefront
│   │   ├── src/{app,components,constants,content,lib,pages,styles}
│   │   ├── public/  tests/{unit,setup.js}  e2e/  playwright.config.js
│   │   └── package.json       (deps resolved via root workspaces)
│   ├── admin-web/             React 19 + Vite admin/outlet dashboard (same layout)
│   └── mobile/                Expo SDK ~58 / RN 0.88 app
│       └── src/{app,components,constants,lib,navigation,screens}
│
├── backend/                   Spring Boot 4.1 modular monolith (Java 21, Maven)
│   ├── src/main/java/com/farmers2customers/<domain>/{controller,service,
│   │   repository,dto,entity,...}
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   ├── db/migration/V*.sql   Flyway — immutable once applied
│   │   └── dev-seed/             dev-profile seed data + images
│   ├── src/test/java/...          JUnit + Testcontainers integration tests
│   └── pom.xml
│
├── database/                  Design references only (Flyway is source of truth)
│   ├── README.md
│   ├── schema/er-diagram.md
│   └── import-templates/      CSV templates for the admin import API
│
├── original-product-catalogue/  Source dataset: 500-product bilingual
│   │                            catalogue (data/, assets/images/,
│   │                            image-prompts/) — used by
│   │                            scripts/fetch-product-images.py
│
├── docs/
│   ├── architecture/          system-architecture, backend/customer-web/
│   │                          admin/mobile architecture, ADRs,
│   │                          customer-experience-redesign, repository-structure
│   ├── api/                   api-contract, openapi.yaml, inventories
│   ├── database/              database-design, migration-strategy
│   ├── security/              security-architecture, legal-review
│   ├── deployment/            deployment-guide (env, docker, migrations,
│   │                          backup, health checks)
│   ├── development/           developer-setup, technology-stack,
│   │                          naming-conventions, e2e-testing-guide
│   ├── operations/            catalogue-onboarding (operator guide)
│   ├── requirements/          SRS, role-permission-matrix
│   └── audits/                Historical audits, remediation reports,
│                              verification evidence, screenshots
│
├── infrastructure/terraform/ AWS infrastructure (defined, never applied)
├── scripts/                   e2e.sh, fetch-product-images.py,
│                              customer-web-*-audit.mjs — see scripts/README.md
└── .github/workflows/         backend / web / mobile / infra CI
```

## Placement rules

- **Backend code** lives in domain packages under
  `com.farmers2customers.<domain>`; new schema only via new Flyway versions.
- **Web/mobile source** stays in each app's `src/`; route components in
  `pages/`/`screens/`, shared infrastructure in `lib/`, primitives in
  `components/` — do not add `features/`/`stores/`/`services/` layers unless a
  real need appears (current layout is the convention; see each app's
  `AGENTS.md`).
- **Docs** go in the `docs/` subdirectory matching their audience; historical
  point-in-time reports go in `docs/audits/` and are not rewritten.
- **Scripts** are repo-level tooling in `scripts/`; app-specific one-offs do
  not belong inside `src/`.
- **Naming:** kebab-case for docs/scripts/config files; PascalCase components;
  `V####__description.sql` for migrations. Full rules:
  `docs/development/naming-conventions.md`.
