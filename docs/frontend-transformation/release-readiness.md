# Release Readiness

Classification per acceptance criteria (PASS = UI complete + interactions +
real API + responsive verified + error/empty states + relevant tests).

## customer-web

| Area | Status | Notes |
| --- | --- | --- |
| Home / discovery | PASS | Live-verified; real catalogue data; skeleton + error states |
| Search | PASS | `/products?q=` live-verified |
| Product listing/detail | PASS | Grid + detail chunks; image fallbacks via `assetUrl` |
| Location journey | PASS | Preserved; MapPicker lazy; mobile sheet parity |
| Cart / checkout | PARTIAL | Logic + chunks verified; payment UNVERIFIED end-to-end (no live Razorpay keys in dev) |
| Orders / account / addresses | PASS | 125/125 unit tests; auth gating verified |
| Auth/session | PASS | Hardened refresh state machine; CUSTOMER isolation; live reload/restart verified previously |
| Performance | PASS | Route splitting −65% main bundle; map deferred |
| Legal pages | PARTIAL | Render correctly; content is DRAFT — business must supply copy |
| A11y | PARTIAL | Source-level PASS; no axe/screen-reader run |

## admin-web

| Area | Status | Notes |
| --- | --- | --- |
| Shell (sidebar/topbar/breadcrumbs) | PASS | Lazy routes + breadcrumbs; 77/77 tests |
| Dashboard | PASS | UTC fix; real API metrics only |
| Products/categories/imports/inventory | PASS | apiUpload centralized; defects fixed |
| Orders/delivery/payments/coupons | PASS | DeliveryPage modal fix; RBAC intact |
| Suggestions/staff/audit/reports/settings | PASS | Suggestions pagination/filter/toast fixed |
| Compare/outlet tools | PASS | Dead code removed; leaflet chunk isolated |
| Mobile viewport tables | PARTIAL | Manual pass recommended |

## mobile

| Area | Status | Notes |
| --- | --- | --- |
| Navigation/safe areas | PASS | Tab-bar inset fix; orphan screens wired |
| Location/addresses | PASS | `/geo` proxy; full address schema parity |
| Product imagery | PASS | expo-image + assetUrl everywhere |
| Checkout keyboard | PASS | KAV + keyboardShouldPersistTaps |
| Payments | PARTIAL | UNAVAILABLE in Expo Go — needs dev build |
| On-device verification | PARTIAL | No simulator/device run this pass |

## Cross-cutting

| Item | Status |
| --- | --- |
| Unit tests | PASS — customer 125/125, admin 77/77, mobile 11/11 |
| Builds | PASS — both Vite builds clean |
| Security (auth/RBAC/rotation) | PASS — no weakening; isolation guards verified |
| Offline behavior | PASS — caches/replay preserved |
| Full regression / E2E | NOT RUN — required before production release per AGENTS.md |
| Human visual + a11y pass | NOT RUN — required before release |

## Verdict

**PARTIAL → ready for a final regression + human QA gate.** All known
defects found in the audit are fixed and unit-verified; no security or
contract regressions. Before production: run `scripts/e2e.sh`, a human
visual-qa pass (checklist in `visual-qa-report.md`), an axe/Lighthouse pass,
an on-device mobile check, and align Expo dep versions (`expo-doctor`).
