# Final Repository Audit Report

**Branch**: `chore/remediation-splash-docs` (branched from `main` at `cee246d`)

## 1. Repository Inventory & Classification

| Area / Path | Type | Purpose & References | Status | Classification |
|---|---|---|---|---|
| `README.md`, `AGENTS.md`, `CONTRIBUTING.md`, `LICENSE` | Root docs | Entry point, agent rules, contribution guide, MIT license | Updated `README.md` | **Keep** |
| `package.json`, `package-lock.json`, `.nvmrc`, `.editorconfig`, `.gitignore`, `.env.example` | Root config | npm workspaces (`apps/*`), Node 22 pin, CI & dev scripts | Active | **Required** |
| `Eco F2C App Icon.png`, `Farmers2Customers Farm-to-Doorstep Logo.png`, `Farmers2Customers Green Leaf Logo.png` | Untracked root PNGs | Zero references in `apps/`, `backend/`, `scripts/`, or `docs/` | Unused | **Removed** |
| `products/` | Local product photo folders | Raw source photos intentionally untracked in `daa2c74` | Local only | **Keep (untracked)** |
| `apps/customer-web/` | React 19 + Vite 6 storefront | Customer web app, unit tests (`tests/unit/`), E2E (`e2e/`) | Active & fixed | **Required** |
| `apps/admin-web/` | React 19 + Vite 6 admin | Admin operations portal, unit tests, E2E (`e2e/`) | Active & fixed | **Required** |
| `apps/mobile/` | Expo 55 + RN 0.83 app | Mobile app (`src/`), `app.json`, `assets/` | Active & fixed | **Required** |
| `apps/mobile/assets/icon.png` | Duplicate PNG | Unused duplicate of `apps/mobile/assets/app-icon.png` | Duplicate | **Removed** |
| `backend/` | Java 21 / Spring Boot 4.1.3 | REST API, Flyway `V0001–V0039`, `Dockerfile` | Active & fixed | **Required** |
| `database/` | Schema & CSV templates | `README.md`, `schema/er-diagram.md`, `import-templates/` | Active (minor doc drift noted) | **Keep** |
| `infrastructure/terraform/` | AWS Terraform IaC | `main.tf`, `variables.tf`, `versions.tf`, `.terraform.lock.hcl` | Config-only (not deployed) | **Required** |
| `.github/workflows/` | GitHub Actions CI | `backend.yml`, `web.yml`, `mobile.yml`, `infra.yml` | Active | **Required** |
| `scripts/` | Operational scripts | `dev-backend.sh`, `e2e.sh`, `split-and-upload-product-images.mjs`, UX audit scripts | Active | **Keep** |
| `docs/01-*` … `docs/10-*` | Rebuilt documentation | Source-verified 10-section documentation + `06-api-reference/openapi.yaml` | Created | **Required** |
| Old `docs/*` (`api`, `architecture`, `backend-modernization`, `branding`, `database`, `deployment`, `development`, `frontend-transformation`, `location-experience`, `operations`, `requirements`, `security`, `ui-ux-upgrade`, `production-readiness.md`) | Legacy / fragmented docs | Superseded by `docs/01-*`–`docs/10-*` (final 4 screenshots preserved in `docs/03-frontend/screenshots/`) | Consolidated | **Removed** |
| `docs/branding/screenshots/leaf-tabs-{before,after,badge}*.png` | Intermediate QA PNGs | Unreferenced iterative browser tab screenshots | Temporary | **Removed** |

## 2. Files Retained vs Removed
- **Removed**: 3 unused root PNGs, `apps/mobile/assets/icon.png`, 12 intermediate `leaf-tabs-*` PNGs, and the superseded fragmented `docs/` directories after extracting verified facts.
- **Retained**: All source code, CI workflows, Docker/Terraform configs, Flyway migrations `V0001–V0039`, `openapi.yaml` (moved to `docs/06-api-reference/openapi.yaml`), operational scripts, and 4 final branding screenshots in `docs/03-frontend/screenshots/`.
