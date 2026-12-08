# Repository Refactoring Report

Date: 2026-12-08 · Branch: `chore/repository-cleanup` · Base: `main` @ `98830c8`
Audits: `repository-structure-audit.md` (same directory)

## 1. Original repository structure

npm-workspaces monorepo: `apps/{customer-web,admin-web,mobile}`,
`backend/` (Spring Boot modular monolith), `database/` (2 files), `docs/`
(89 files across 12 subdirectories), `infrastructure/terraform/`,
`scripts/` (3 files), `docker-compose.yml`, `.github/workflows/` (4 files),
`Farmers2Customers_Original_Catalogue/` at root (27 files).

## 2. Problems identified

See the audit document for the full table. Summary:

- `.github/` was untracked before commit `98830c8` (fixed upstream before
  this refactor — verified tracked).
- Stray per-app `package-lock.json` files duplicating the workspace lock.
- Dev artifacts inside app source dirs (`audit-detail.mjs`, `audit-ux.mjs`).
- PascalCase/snake_case dataset directory at root.
- Documentation sprawl: `audit/`, `remediation/`, `project/`,
  `implementation/`, `ui-ux/`, `catalogue/` overlapping; SCREAMING_SNAKE
  filenames; missing `deployment/` and `operations/` sections.
- Stale docs: README claimed Node 24 / migrations V0001–V0020 / nonexistent
  `load-test.sh` and `infrastructure/docker/`; `scripts/README.md` listed a
  missing script; `database/README.md` referenced deleted draft files.
- Missing `CONTRIBUTING.md`, `LICENSE`, `.editorconfig`.

## 3. Verified technology stack

Unchanged — see `docs/development/technology-stack.md`. React 19.3 / Vite 6 /
React Router 7 / Tailwind 4 (web ×2), Expo ~58 / RN 0.88 (mobile), Java 21 /
Spring Boot 4.1.3 / Maven / Flyway / MySQL 8 / Redis 7 (backend), Terraform
AWS (defined, never applied), GitHub Actions ×4, Node 22 (`.nvmrc`).

## 4. Directory structure — before → after

| Before | After |
|---|---|
| `docs/audit/` (40 files) | `docs/audits/` |
| `docs/remediation/` | `docs/audits/remediation/` |
| `docs/project/` | `docs/audits/project/` |
| `docs/implementation/` | `docs/audits/` (kebab-case filenames) |
| `docs/ui-ux/CUSTOMER_EXPERIENCE_REDESIGN.md` | `docs/architecture/customer-experience-redesign.md` |
| `docs/catalogue/01-manual-onboarding-guide.md` | `docs/operations/catalogue-onboarding.md` |
| `docs/catalogue/00-audit-and-implementation.md` | `docs/audits/catalogue-audit-and-implementation.md` |
| `docs/legal-review.md` | `docs/security/legal-review.md` |
| `docs/database/import-templates/` | `database/import-templates/` |
| `docs/architecture/naming-conventions.md` | `docs/development/naming-conventions.md` |
| `docs/development/local-development-guide.md` | `docs/development/developer-setup.md` |
| SCREAMING_SNAKE doc filenames (10 files) | kebab-case equivalents |
| `apps/customer-web/audit-{ux,detail}.mjs` | `scripts/customer-web-{ux,detail}-audit.mjs` |
| `Farmers2Customers_Original_Catalogue/` | `original-product-catalogue/` (+ inner kebab-case) |
| — | `docs/deployment/deployment-guide.md` (new) |
| — | `docs/development/technology-stack.md` (new) |
| — | `.editorconfig`, `CONTRIBUTING.md`, `LICENSE` (new) |

App source trees (`src/` layouts), backend packages, Flyway migrations,
CI workflows and `docker-compose.yml` were **not** moved — they already
followed consistent conventions.

## 5. Files renamed / moved / consolidated / removed

- **Renamed:** 10 SCREAMING_SNAKE docs → kebab-case; `local-development-guide.md`
  → `developer-setup.md`; `image_prompts/` → `image-prompts/`;
  `image_generation_manifest.csv` → `image-generation-manifest.csv`;
  `IMAGE_QA_CHECKLIST.md` → `image-qa-checklist.md`;
  `ONLINE_IMAGE_URLS_README.txt` → `online-image-urls-readme.txt`.
- **Moved:** all rows in §4 (via `git mv` — history preserved; git reports
  renames at 93–100% similarity).
- **Consolidated:** `docs/audit` + `remediation` + `project` + `implementation`
  → single `docs/audits/` archive; `docs/catalogue` split between
  `audits/` (report) and `operations/` (guide).
- **Removed:** `apps/customer-web/package-lock.json`,
  `apps/admin-web/package-lock.json` (regenerable artifacts; superseded by
  the root workspace lock — now gitignored).
- **Deliberately preserved:** all Flyway migrations (untouched),
  `backend/src/main/resources/dev-seed/`, `original-product-catalogue/`
  (source dataset, relocated not deleted), all audit history under
  `docs/audits/`, Terraform files, `.github/workflows/`, mobile `dist/`
  output (gitignored build artifact, left on disk).

## 6. Configuration and import changes

- `scripts/fetch-product-images.py`: default `F2C_DATASET` →
  `original-product-catalogue`.
- `scripts/customer-web-*-audit.mjs`: `BASE` now honors `F2C_WEB_URL`.
- `.gitignore`: added `apps/*/package-lock.json`.
- Doc/reference updates: README rewrite; `scripts/README.md` rewrite;
  `database/README.md` + `schema/er-diagram.md` corrected (removed references
  to deleted draft files); path references updated across `docs/`,
  `apps/mobile/.env.example`, `apps/admin-web/src/lib/roles.js`,
  `SecurityConfig.java`, `TokenService.java` comments.
- **No source imports, Java packages, API routes, Flyway files, workflow
  paths or package scripts were changed** — the refactor moved files and
  fixed references only.

## 7. Build and test results (all actually executed)

| Check | Result |
|---|---|
| customer-web `npm test` | **38/38 pass** |
| customer-web `vite build` | ✅ (679 kB bundle, existing chunk-size warning only) |
| admin-web `npm test` | **37/37 pass** |
| admin-web `vite build` | ✅ |
| mobile `npm test` (`node --test`) | **11/11 pass** |
| mobile `expo export --platform android` | ✅ Android bundle exported (1014 modules) |
| backend `mvn test` (Testcontainers) | ✅ **146 tests, 0 failures/errors** across all 20 test classes; Flyway validated + applied V0001–V0031 on fresh schemas. Note: surefire printed a post-run "kill self fork JVM" teardown warning (Hikari pool threads vs stopped containers) after `System.exit(0)` — cosmetic, exit code 0 |
| `terraform fmt -check` + `init -backend=false` + `validate` | ✅ valid |
| Flyway migration validation | ✅ 31 migrations validated during backend test boot |

## 8. Remaining technical debt

- No lint/format gate in CI (no ESLint/Prettier configured); style is by
  convention + `.editorconfig`.
- No dependency-audit or secret-scanning CI job; `docs/audits/ci-cd-requirements.md`
  lists a planned `security-scan.yml` that does not exist.
- `customer-web` bundle >500 kB — code-splitting opportunity (pre-existing).
- `docs/audits/` retains historical docs that reference pre-cleanup paths in
  prose; they are point-in-time records and intentionally not rewritten.
- `apps/*/src/lib/locationSheet.jsx` / `loginModal.jsx` are provider-style
  modules in `lib/` — consistent with current app conventions; documented in
  `docs/architecture/repository-structure.md` rather than moved.
- Terraform never applied; deploy pipelines unimplemented (pre-existing).
- Surefire forked-JVM teardown hangs ~30s after `System.exit(0)` on this
  machine (Hikari/Testcontainers shutdown race) — cosmetic; CI unaffected.

## 9. Risks requiring approval

- **LICENSE:** added MIT at owner request; change before tagging a release
  if a different license is intended.
- **`original-product-catalogue/`** remains at repo root per owner decision
  (kebab-case rename only).
- Backend `mvn test` and mobile `expo export` results recorded in §7 notes;
  both were executed on this branch after restructuring.
