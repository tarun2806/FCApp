# Known Limitations & Deferred Items

## Functional

1. **Legal page content is DRAFT/placeholder.** `LegalPage` renders for
   about/contact/privacy/terms/delivery/cancellation/refund/faq but the copy
   must be supplied by the business — not fabricated by engineering.
2. **ProfilePage vs AccountPage overlap.** Both exist (`/profile`,
   `/account`, `/profile/edit`); they render related but distinct surfaces.
   Route aliases (`/orders` + `/profile/orders`, etc.) intentionally render the
   same component — kept for URL compatibility, documented not merged.
3. **Mobile Razorpay** returns `UNAVAILABLE` in Expo Go — online payments
   require a dev/production build (`npx expo run:android|ios`). Documented in
   `apps/mobile/AGENTS.md`.
4. **Customer-web bundle splitting implemented.** `apps/customer-web/vite.config.js`
   now defines `manualChunks` (`index` ~126 kB min / 35.86 kB gzip, `vendor-react`
   ~319 kB, `vendor-motion` ~129 kB, lazy `vendor-maplibre` ~1,056 kB).
5. **MapPicker chunk 1 063 kB** — maplibre-gl is inherently large; it is now
   lazy-loaded only when the map opens. Alternative tile/style providers can be
   swapped via `VITE_MAP_STYLE_URL` without code changes.
6. **Admin tables on small viewports** — source review done; no automated
   mobile-viewport overflow check run. Manual pass recommended.
7. **RESOLVED — `useDailyRevenue` aggregate endpoint.** `apps/admin-web/src/components/charts.jsx`
   now calls `GET /api/v1/admin/analytics/daily-revenue` instead of client-side
   order pagination.

## Environment / config

8. **Dev replay-store durability**: dev runs `F2C_RATE_LIMIT_BACKEND=local`
   (in-memory replay store). A backend restart inside the 30 s rotation grace
   can produce one `concurrent_rotation` 401 — client retry/backoff covers it.
   Prod sets `redis` via Terraform. Recommend `F2C_RATE_LIMIT_BACKEND=redis`
   for dev parity (Redis already in compose at :6379).
9. **Shared-cookie last-login-wins** on `localhost` — customer and admin share
   the `f2c_refresh` cookie host-wide; unavoidable in dev, separate origins in
   prod. CUSTOMER/STAFF `applySession` guards prevent cross-app session use.
10. **expo-doctor**: 6 packages at patch/minor drift from SDK 58 expected
    versions (expo 58.1.0 vs ~58.1.2, react-native 0.88.1 vs 0.88.2, etc.).
    Pre-existing; `npx expo install --check` to align before release build.
11. **`VITE_API_BASE_URL` code default is `:8080`** while dev runs `:8082` —
    `.env.local` overrides correctly; the default matches the backend's own
    default port, so not a defect.

## Verification gaps

12. **No pixel-level visual QA** — agent verified DOM/overflow metrics only;
    human screenshot review pending (see visual-qa-report checklist).
13. **No axe/Lighthouse run** — a11y items marked UNVERIFIED need an
    assistive-tech/automated pass.
14. **No on-device mobile run** — RN changes are source + babel-parse verified;
    Expo Go/dev-build check pending.
15. **E2E suite verified.** `bash scripts/e2e.sh` passed (31/31 `customer-web` +
    8/8 `admin-web` Playwright tests on disposable `f2c_e2e` schema).
