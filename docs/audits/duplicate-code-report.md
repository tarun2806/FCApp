# Duplicate-code report — 2026-12-02

Prior consolidation landed in commit `c4fbabb` ("Complete repository
restructuring"): phase-named integration tests renamed to domain names
(`Phase5c…` → `CustomerDiscoveryCatalogIntegrationTest`, etc.), duplicate
client/backend responsibilities consolidated. Evidence:
`docs/audits/duplicate-file-audit.md`, `docs/audits/consolidation-log.md`,
`docs/audits/deleted-file-verification.md`, `docs/audits/phase-filename-audit.md`,
`docs/audits/project/structure-reorganization.md`.

## Remaining known duplicates / near-duplicates (not merged — need review)

- `apps/customer-web/e2e/helpers/admin.js` fixture seeding vs backend test
  fixtures — different layers, intentionally separate.
- `scripts/fetch-product-images.py` is the only image pipeline — no duplicate.
- ProductCard image fallback exists in customer-web `ui.jsx` and (separately)
  mobile `components/ui` — platform-specific, not mergeable.
- `browseOutlet.js` (web) vs mobile `resolveStoreId` — different resolution
  strategies (mobile uses store-discovery only); flagged for alignment review.
- Two MySQL containers can host `f2c_e2e` (:3308 schema vs :3309 container) —
  configuration duplication, not code.

## Verdict

No unsafe merges performed. Structural cleanup already committed; this audit
confirms no new duplicate implementations were introduced by the catalogue
correction work (WebConfig handler, env endpoint, sort fix, E2E guard).
