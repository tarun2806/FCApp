# Structure Reorganization Register

**Started:** 2026-12-01  
**Current phase:** Phase 7/8 complete — full backend regression passed; web/mobile per-phase checks passed; awaiting approval to commit.

## Baseline

- Tracked files inspected: **530**
- Directories: **153**
- Apps: `apps/customer-web`, `apps/admin-web`, `apps/mobile`, `backend`
- Git state at Phase 0 start: clean after commit `52258f7`

## Current canonical paths

```text
apps/customer-web/   React 19 + Vite storefront
apps/admin-web/      React 19 + Vite admin dashboard
apps/mobile/         Expo React Native app
backend/             Spring Boot modular monolith
infrastructure/      Terraform/ops assets
docs/                architecture/audit/project docs
scripts/             helper scripts
database/            schema docs/scripts (migrations live in backend resources)
```

## Phase 0 findings

- Phase-named production source files: **0**
- Phase-named backend test files: **0 remaining** (11 renamed in Phase 1 batch 1) → mapping in `docs/audits/phase-filename-audit.md`
- Identical file groups: **5** → mostly per-app scaffold/assets; keep separate unless a shared package is justified
- Near-duplicate backend tests: `ConcurrencyIntegrationTest` overlaps `RefreshCheckoutConcurrencyIntegrationTest` (formerly `PhaseConcurrencyIntegrationTest`)
- No database migration changes permitted or needed for restructuring

## Risk assessment

| Batch | Risk | Mitigation |
|---|---|---|
| Rename backend test classes | Low | `git mv`, update references if any, run focused Maven tests |
| Retire `ConcurrencyIntegrationTest` subset | Medium | Deferred: different `refresh-rotation-grace=0s` config; needs equivalence review |
| Cross-app shared package | High | Defer; separate deployables/auth/offline needs |
| Production source moves | Medium/High | Only after Phase 1 test rename proves process; update imports/build/tests per batch |

## Approval gates

- No commit/push/deploy without explicit approval.
- No destructive git commands.
- No migration rename/delete/reorder.
- No deletion without `deleted-file-verification.md` evidence.

## Next proposed batch

Awaiting explicit approval to commit/push; no further restructuring batches.
