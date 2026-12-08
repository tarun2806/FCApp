# Repository Structure Audit — FCApp

Date: 2026-12-08. Branch audited: `feature/outlet-online-offline` (169 uncommitted changes at audit time — see §7).

## 1. Repository inventory (summary)

| Path | Purpose | Type | Status | Proposed action | Risk |
|---|---|---|---|---|---|
| `package.json`, `package-lock.json` | npm workspaces root (`apps/*`) | config | Active | Keep | Low |
| `.nvmrc` | Node version pin (`22`) | config | Active | Keep | Low |
| `.env`, `.env.example` | Local env / template | config | Active | Keep (`.env` correctly ignored) | Low |
| `.gitignore` | Ignore rules | config | Active | Extend if needed | Low |
| `docker-compose.yml` | Local MySQL 8 + Redis 7 | config | Active | Keep | Low |
| `README.md` | Project overview | doc | Active but **stale** (Node 24 claim, V0001–V0020, `load-test.sh` ref) | Rewrite | Low |
| `.github/workflows/*.yml` (4 files) | CI: backend/web/mobile/infra | config | **Untracked — never committed** | Commit | Low |
| `apps/customer-web/` | Storefront (React 19/Vite/Tailwind 4) | app | Active | Keep; minor internal tidy | Low |
| `apps/admin-web/` | Admin/outlet dashboard | app | Active | Keep; minor internal tidy | Low |
| `apps/mobile/` | Expo SDK ~58 / RN 0.88 app | app | Active | Keep | Low |
| `apps/customer-web/audit-detail.mjs`, `audit-ux.mjs` | One-off Playwright audit scripts | dev artifact | Tracked; superseded by `e2e/` suite | Move to `scripts/` or remove | Low |
| `apps/*/package-lock.json` (customer-web, admin-web) | Stray per-app lockfiles | generated | **Untracked duplicates** of workspace lock | Remove | Low |
| `apps/*/dist/`, `test-results/`, `playwright-report/` | Build/test output | generated | Correctly gitignored | Local cleanup only | Low |
| `apps/mobile/dist/` | Expo export output | generated | Gitignored | Local cleanup only | Low |
| `backend/` | Spring Boot 4.1.3 modular monolith, Java 21, Maven | app | Active; clean package layout | Keep | — |
| `backend/.../db/migration/V0001–V0031` | Flyway migrations | schema | Active — **do not touch applied files** | Keep | High if modified |
| `backend/src/main/resources/dev-seed/` | Dev seed data + images | asset | Active (dev profile) | Keep | Low |
| `backend/target/` | Maven output | generated | Gitignored | Local cleanup | Low |
| `database/` | `README.md` + `schema/er-diagram.md` only | doc | Mostly placeholder — live schema is Flyway | Consolidate/expand docs | Low |
| `docs/` | 89 files across 12 subdirs | doc | Active but scattered; several stale | Restructure per §5 | Medium (link updates) |
| `docs/audit/` (singular, ~40 files) | Prior audit/remediation reports | doc | Historical record | Move to `docs/audits/` archive | Medium |
| `docs/remediation/`, `docs/project/`, `docs/implementation/`, `docs/ui-ux/`, `docs/catalogue/` | Scattered project docs | doc | Mixed active/historical | Merge into target structure | Medium |
| `docs/legal-review.md` | Legal review | doc | Active | Move to `docs/security/` or `docs/` root | Low |
| `infrastructure/terraform/` | AWS infra (never applied) | config | Active | Keep; `.terraform/` local binaries are gitignored | Low |
| `scripts/e2e.sh` | Disposable-stack Playwright runner | script | Active | Keep | Low |
| `scripts/README.md` | Script index | doc | **Stale** — references missing `load-test.sh` | Fix | Low |
| `scripts/fetch-product-images.py` | One-off catalogue image loader (Python) | dev tool | Tracked; depends on `Farmers2Customers_Original_Catalogue` | Keep (documented dev tool) or archive | Low |
| `Farmers2Customers_Original_Catalogue/` | Original product images/data/CSV manifests | asset/data | Tracked; referenced by `fetch-product-images.py` + `docs/catalogue` | Move to `database/source-catalogue/` or `docs/catalogue/assets/` | Medium (script path update) |
| `*.tmp.cjs` e2e scripts (untracked) | Temporary verification scripts from prior sessions | dev artifact | Untracked | Delete | Low |
| `.vscode/` | Editor settings | config | Local; gitignored | Leave | Low |

## 2. Verified technology stack

| App | Stack | Package mgr | Build | Tests | Runtime |
|---|---|---|---|---|---|
| customer-web | React 19.3, Vite 6, React Router 7, Tailwind 4, Leaflet | npm (workspaces) | `vite build` | Vitest 3 + jsdom; Playwright e2e | Node 22 (`.nvmrc`) |
| admin-web | Same as customer-web | npm (workspaces) | `vite build` | Vitest 3 + jsdom | Node 22 |
| mobile | Expo ~58, RN 0.88.1, React Navigation 7, expo-secure-store/location/image, Razorpay | npm (workspaces; **no own lockfile**) | `expo export` | `node --test` | Node 22 |
| backend | Java 21, Spring Boot 4.1.3, Spring Data JPA, Security, Redis, Flyway, AWS SDK BOM 2.49.6, Razorpay adapter | Maven | `mvn package` | JUnit + Testcontainers (MySQL/Redis) | JVM 21 |
| database | MySQL 8 (docker-compose :3308), Flyway V0001–V0031, Redis 7 | — | — | `DatabaseSchemaMigrationTest` | — |
| infra | docker-compose local; Terraform AWS (VPC/ALB/ECS/RDS/ElastiCache/S3/CloudFront — never applied) | Terraform 1.17.3 | — | `terraform validate` in CI | — |
| CI | GitHub Actions ×4 (backend test+package, web test+build ×2, mobile test+export, terraform validate) | — | — | — | ubuntu-latest |

Auth: OTP (customer) + BCrypt staff login; JWT access (15 min) + rotating opaque refresh (HttpOnly cookie web / SecureStore mobile), reuse detection, Redis-backed lockout/rate limits.
API: REST `/api/v1`, modular monolith — no microservices.

## 3. Problems identified

1. **`.github/` entirely untracked** — CI workflows exist locally but are not in version control.
2. **Stray per-app `package-lock.json`** (customer-web, admin-web) — untracked duplicates alongside the workspace root lock; mobile has none. Mixed lockfile strategy.
3. **Dev clutter tracked in repo**: `audit-detail.mjs`, `audit-ux.mjs`; `Farmers2Customers_Original_Catalogue/` at root (PascalCase, non-standard name).
4. **Untracked `*.tmp.cjs` verification scripts** in `apps/*/` from prior sessions.
5. **Docs sprawl**: 12 subdirectories, overlapping purposes (`audit/` vs `audits/`, `remediation/` vs `audits/`, `implementation/` vs `development/`, `project/` vs root README). Spec target structure partially exists (`architecture/`, `api/`, `database/`, `development/`, `security/`); `deployment/` and `operations/` missing.
6. **Stale documentation**: README claims Node 24 (`.nvmrc`=22), migrations V0001–V0020 (actual V0031), references nonexistent `scripts/load-test.sh` and `infrastructure/docker/`; `scripts/README.md` lists missing `load-test.sh`.
7. **`customer-web/src/lib/locationSheet.jsx` + `loginModal.jsx`** — context/provider components living in `lib/`; naming blurs the lib/components boundary (AGENTS.md says lib = infrastructure).
8. **Missing root files**: `CONTRIBUTING.md`, `LICENSE`, `.editorconfig`.
9. **`docs/legal-review.md`** at docs root — orphan file.
10. **Flyway cosmetic**: V0019 and V0023 share description `store_status_inactive` (legal, applied — leave untouched).
11. **`infrastructure/terraform/.terraform/`** provider binaries present locally — gitignored, harmless, but worth noting.
12. **169 uncommitted changes** on the feature branch spanning multiple features (delivery zones, order feedback, email verification, support chat, admin session work, customer outlet work) — refactoring on top of this is risky; needs a commit strategy decision first.

## 4. Outdated/incorrect technology references

- README "Node.js 24" → actual pin is Node 22 (`.nvmrc`, CI `node-version-file`).
- README migration range V0001–V0020 → actual V0001–V0031.
- README/scripts references to `load-test.sh` and `infrastructure/docker/` → neither exists.
- No other stack drift found: manifests, workflows, docker-compose and docs otherwise agree.

## 5. Proposed target structure (adapted to reality)

```
FCApp/
├── README.md / CONTRIBUTING.md / LICENSE? / .editorconfig / .nvmrc / .env.example
├── docker-compose.yml
├── apps/{customer-web,admin-web,mobile}/        (unchanged layout)
├── backend/                                     (unchanged; Flyway stays in resources)
├── database/
│   ├── README.md  (Flyway = source of truth; this dir = design assets + import templates)
│   ├── schema/er-diagram.md
│   ├── import-templates/   (move from docs/database/import-templates)
│   └── source-catalogue/   (move Farmers2Customers_Original_Catalogue → kebab-case)
├── docs/
│   ├── architecture/  development/  api/  database/  security/   (existing, keep)
│   ├── deployment/    (NEW — env config, docker, migrations, backups, health checks)
│   ├── operations/    (NEW — or fold runbooks here)
│   └── audits/        (rename docs/audit → docs/audits; absorb remediation/, project/,
│                        implementation/, ui-ux/, catalogue/ docs that are historical)
├── scripts/{e2e.sh, fetch-product-images.py, audit-*.mjs or removed}
├── infrastructure/terraform/
└── .github/workflows/
```

Minimal-move principle: Java package names, React file names, Flyway files, framework configs untouched. Only docs/scripts/assets relocate; imports updated where paths are referenced.

## 6. Migration plan (phases)

- **Phase A — Safety**: commit or stash decision for the 169 uncommitted changes; create `chore/repo-cleanup` branch. Track `.github/`.
- **Phase B — Clutter**: delete `*.tmp.cjs`; remove stray app `package-lock.json`; relocate/remove `audit-*.mjs`; move `Farmers2Customers_Original_Catalogue` → `database/source-catalogue/` (update `fetch-product-images.py` default + docs refs).
- **Phase C — Docs**: create `docs/audits/`, `docs/deployment/`, `docs/operations/`; relocate historical dirs; fix stale README/scripts-README; write the 6 required docs.
- **Phase D — Standards**: add `.editorconfig`, `CONTRIBUTING.md`, naming-conventions doc; decide LICENSE.
- **Phase E — Verify**: `npm test` + `vite build` ×2, mobile `npm test` + `expo export`, `mvn test` (or at least compile+key suites), `terraform validate`, link check of moved docs.

## 7. Risks requiring approval

- **Uncommitted work**: 169 changes include features beyond this session's scope. Options: (a) I commit them as WIP on the current branch first, (b) leave uncommitted and refactor around them, (c) user commits first.
- **Moving `Farmers2Customers_Original_Catalogue`** changes a path referenced by a script and docs — low risk, needs the script default updated.
- **`docs/audit` → `docs/audits` rename**: ~40 files; internal cross-links need checking.
- **Deleting vs archiving** `audit-*.mjs`: they may still be useful for manual UX audits — propose move to `scripts/` rather than delete.
- **LICENSE**: repo has none; adding one is a legal decision — propose adding or leaving absent per owner preference.
