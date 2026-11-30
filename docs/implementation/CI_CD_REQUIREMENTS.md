# Farmers2Customers — CI/CD Requirements

**Version:** 1.0 (Phase 4) · Status: partially implemented — the four app CI workflows plus `customer-web-e2e.yml` (Playwright, added later) and `security-scan.yml` (Trivy) now exist. Deploy pipelines remain unimplemented. · Existing: `.github/workflows/{backend,customer-web,admin-web,mobile,customer-web-e2e,security-scan}.yml`

## 1. Current state (verified)

| Workflow | Triggers | Steps | Gaps |
|---|---|---|---|
| backend-ci | PR/push on `backend/**` | checkout, setup-java 21 temurin+maven cache, `mvn -B verify` | ✅ adequate; add Flyway validation step once migrations exist |
| customer-web-ci | PR/push on `apps/customer-web/**` | setup-node **24** + npm cache, `npm ci`, `npm test`, `npm run build` | Node already pinned to 24 ✅; missing lint step |
| admin-web-ci | PR/push on `apps/admin-web/**` | same pattern | same |
| mobile-ci | PR/push on `apps/mobile/**` | setup-node 24, `npm ci`, `npx expo-doctor`, `npm run export:android` | ✅ adequate; consider caching Expo/prebuild artifacts |

Node 24 is already pinned in all web/mobile workflows — matches `.nvmrc`.

Missing entirely: `deployment.yml` (listed in project-structure target), lint/format gates, contract-diff check, scheduled/nightly E2E, security scanning, release workflow.

## 2. Required pipeline stages

### Pull request (per app, path-filtered — already correct pattern)

1. Checkout + setup (Node from `.nvmrc`; Java temurin-21; Maven cache).
2. **Lint/format:** backend `spotless`/checkstyle (choose one, add plugin); web `eslint` + `prettier --check`; mobile `eslint`.
3. **Unit tests:** `mvn test` / `vitest run` / jest.
4. **Integration tests:** `mvn verify` incl. Testcontainers (backend only).
5. **Build:** `vite build` / `mvn package` / `expo export` smoke.
6. **Contract check:** if `docs/api/openapi.yaml` or controllers changed → validate YAML + flag manual review.
7. **Security scan (weekly/nightly):** `npm audit` (high+), OWASP dependency-check or Trivy on backend image, gitleaks secret scan on PR.

### Merge to main

- All PR checks green → squash merge (recommend enabling in repo settings).
- Tag-driven releases: `v*` tags → build artifacts/images.

### Deployment pipeline (`deployment.yml` — to create)

```mermaid
flowchart LR
  PR[PR checks] --> Merge[Merge to main]
  Merge --> Build[Build backend image → ECR]
  Merge --> Web[Build web/admin → S3+CloudFront invalidate]
  Merge --> Staging[Deploy backend → ECS staging]
  Staging --> Verify[Smoke tests + migration check]
  Verify --> Approval{{Manual approval}}
  Approval --> Prod[Deploy → ECS prod rolling]
  Prod --> Monitor[CloudWatch dashboards/alarms live]
```

- Backend deploy order: `flyway migrate` (staging→prod, prod gated) **before** new task definition serves traffic.
- Web/admin: `vite build` → S3 sync → CloudFront invalidation.
- Mobile: EAS Build profiles (development/preview/production already in eas.json) → store submission manual/gated.
- Rollback: previous task definition / image tag; schema forward-compatible per MIGRATION_STRATEGY.

## 3. Environment & secrets in CI

- GitHub Environments: `staging`, `production` (production requires reviewer approval).
- Secrets via GitHub Environment secrets → AWS Secrets Manager sync or direct OIDC→AWS role (recommend OIDC, no long-lived AWS keys).
- No secrets in workflow files; `.env.example` only.

## 4. Branch protection (repo settings — to configure)

- `main` protected: PR required, ≥1 review, status checks (all 4 CI + contract check), no force-push, linear history optional.
- `.nvmrc` + `node-version-file` in all Node workflows.

## 5. Scheduled jobs

| Job | Frequency | Purpose |
|---|---|---|
| Nightly E2E | daily | Playwright critical paths vs staging |
| Dependency audit | weekly | npm audit / Trivy / OWASP dep-check |
| Secret scan | every PR | gitleaks |
| Docker image scan | on build | Trivy → block critical CVEs |

## 6. Acceptance criteria for CI/CD readiness

- [ ] All 4 existing workflows green on baseline commit
- [ ] Lint steps added per app
- [ ] `deployment.yml` created (build→ECR→staging; prod gated)
[ ] Branch protection + required checks configured
- [ ] OIDC AWS auth configured (no static keys)
- [ ] Nightly E2E + weekly security scans scheduled
