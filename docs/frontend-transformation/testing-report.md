# Testing Report

Per AGENTS.md policy: targeted tests per change, no blanket full-suite runs.
All results below are from the **current** source state.

## Customer web (`apps/customer-web`)

| Change | Tests selected | Result | Duration |
| --- | --- | --- | --- |
| Refresh hardening (`api.js`, `auth.jsx`) | `api.test.js` (22), `auth.test.jsx` (7), 5 mock-fix files | 29/29 PASS | ~10 s |
| Dead-code removal (`api.js`, `Layout.jsx`) | full suite regression | PASS | — |
| Route-level code splitting (`router.jsx`) | full suite | **125/125 PASS (17 files)** | 29.4 s |
| `MapPicker` lazy-load (`LocationSheet`, `LocationPage`, `AddressesPage`) | `LocationSheet`/`LocationPage`/`AddressesPage`/`MapPicker` tests | **18/18 PASS (4 files)** | 6.6 s |
| `vite build` after splitting | build | PASS — main 566 kB, map chunk 1 063 kB lazy | 13.5 s |

## Admin web (`apps/admin-web`)

| Change | Tests selected | Result | Duration |
| --- | --- | --- | --- |
| `apiUpload` → `lib/api.js`, dead imports, ComparePage/DeliveryPage/Dashboard fixes | `api.test.js` + full suite | **77/77 PASS (8 files)** | 13.7 s |
| Lazy routes (already in WIP) + breadcrumbs | covered by suite | PASS | — |
| `vite build` | build | PASS — 492 kB main, per-page chunks | — |

## Mobile (`apps/mobile`)

| Change | Tests selected | Result |
| --- | --- | --- |
| Address schema fields, tab-bar insets, KAV, keyboard taps, `/geo` migration, orphans, crash fix (WIP + this pass) | `node --test src/lib/__tests__` | **11/11 PASS** (~4 s) |
| expo-image migration (`ui.jsx`, `ProductScreen.js`) | babel parse of all touched files | 9/9 files parse OK |
| `npx expo-doctor` | environment check | 19/20 — patch/minor dep drift only (pre-existing, see limitations) |

## Backend

No backend source changed in this pass. Prior session's targeted suites remain
the evidence: `RefreshReplayDurabilityIntegrationTest` 2/2, refresh checkout
concurrency 5/5.

## Live verification

- Customer :5173 — home/products/search/cart DOM checks (overflow 0, real data).
- Admin :5174 — login page render check.
- Mobile — no runtime; source + parse verification only.

## Not run

- E2E (`scripts/e2e.sh`) — not triggered; no auth/payment/order contract changed
  in this pass.
- Full backend suite — not applicable (no backend changes).
- Full cross-app regression — recommended before release (see release-readiness).
