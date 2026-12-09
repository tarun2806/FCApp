# Frontend Reports — customer-web & admin-web

## customer-web

- Unit tests: **72/72 pass** (vitest, jsdom) — includes guestCart token,
  addresses dedupe, api cache, geo/geocode, browseOutlet suites.
- `App.test.jsx` `window is not defined`: **not reproduced** — full suite
  green on Node 25 (stricter than CI's Node 22 for realm issues).
  `tests/setup.js` already contains explicit shims for Node 22.4+/25
  localStorage/Request realm mismatches — the historical CI failure class
  is covered. No code change made; flagged as resolved-by-prior-fix.
- Production build: `vite build` ✓ (685 kB JS, gzip 202 kB — chunk-size
  warning only, pre-existing).
- Guest flows verified earlier end-to-end (guest context→add→priced cart;
  guest order POST → 401).

## admin-web

- Unit tests: **41/41 pass**.
- Production build: `vite build` ✓.
- Orders dashboard: search/date/payment/status filters, customer+payment+
  delivery columns, pagination — covered by unit tests + manual verification.

## E2E (Playwright) — this pass

`scripts/e2e.sh` completed teardown cleanly after the mktemp fix.

- admin-web suite: **7/7 pass**.
- customer-web suite: 28 pass / **3 fail** — all three UI specs expected the
  E2E fixture product on the home page's top-20 name-sorted rail, but the
  dev-profile `DevCatalogueSeeder` (87 products) buried it. **Root cause:
  e2e environment pollution, not app bug.** Fix: `DevCatalogueSeeder` now
  skips when `f2c.env-label=e2e` (the label e2e.sh already sets). Re-run in
  progress — see test-results section of executive summary for final counts.
