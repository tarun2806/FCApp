# Frontend Transformation — Farmers2Customers

Source-level forensic audit and hardening pass across all three frontends:

- `apps/customer-web` — React 19 + Vite 6 + React Router 7 + Tailwind v4 storefront
- `apps/admin-web` — React 19 + Vite 6 + React Router 7 + Tailwind v4 ops console
- `apps/mobile` — Expo SDK ~58 / React Native 0.88 customer app

## Documents

| Doc | Contents |
| --- | --- |
| `current-state-audit.md` | Repo state, git inventory, tech stack snapshot |
| `design-system.md` | Shared visual identity: tokens, type, spacing, components |
| `route-screen-inventory.md` | Every route/screen across the three apps |
| `customer-web-audit.md` | Customer-web source-level audit |
| `admin-web-audit.md` | Admin-web source-level audit |
| `mobile-audit.md` | Mobile source-level audit |
| `functionality-audit.md` | Interaction/dead-control/flow verification |
| `responsive-audit.md` | Viewport and overflow verification |
| `accessibility-audit.md` | A11y findings (labels, focus, contrast, motion) |
| `performance-audit.md` | Bundle, loading, caching findings + fixes applied |
| `visual-qa-report.md` | Rendered-screen verification notes |
| `testing-report.md` | Per-change test selection, execution, results |
| `known-limitations.md` | Documented gaps and deferred items |
| `release-readiness.md` | PASS/FAIL/PARTIAL classification per area |

## Status

The three `*-audit.md` files are **point-in-time forensic records** written before
the fix pass — they describe defects that have since been repaired. The
`functionality/responsive/accessibility/performance/visual-qa/testing/
known-limitations/release-readiness` docs reflect the **current** state after
fixes. See `testing-report.md` for the fix list and `known-limitations.md` for
what remains.

No commits, pushes, merges or deploys were made. All work is uncommitted WIP on
the existing working tree.
