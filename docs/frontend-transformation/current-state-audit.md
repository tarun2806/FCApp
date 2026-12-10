# Current-State Audit — FCApp Frontends

Baseline recorded **2026-12-10**, branch `main`, HEAD `e1e7012`, **103 uncommitted changed/untracked paths** (geo/MapLibre migration, delivery zones, RBAC/audit/dispatch backend WIP, plus this session's auth-hardening changes). All WIP preserved; nothing committed.

Deep per-app forensic audits (file-level evidence) already exist in this directory:

- `customer-web-audit.md` — 66 src files, 25 routes, full subsystem + test/E2E coverage analysis
- `admin-web-audit.md` — 47 src files, 24 routes, shell + per-page operational assessment
- `mobile-audit.md` — 39 src files, 19 screens, navigation + location-parity analysis

## Headline findings (verified in source)

### customer-web
- **Legal pages are DRAFT placeholder content** with `[BRACKETS]` and a future `LAST_UPDATED` — compliance risk if shipped (`src/content/legal.js`).
- Duplicate profile surfaces: `ProfilePage` vs `AccountPage` at `/profile`, `/account`, `/profile/edit`; six pages served at two routes each.
- `Modal` lacks focus trap/restore (`components/ui.jsx`).
- Dead code: `OutletBanner`, `getAccessToken`, `parseError`, `wrap`; cart `loading` never set.
- `CategoriesPage.jsx` uses raw `c.imageUrl` (no `assetUrl()`) — broken relative images.
- Env default mismatch: code `:8080` vs example `:8082`.
- E2E login bypasses the real OTP input (page-eval workaround).
- Two duplicated OTP implementations (`LoginPage`, `LoginPopup`).

### admin-web
- **SuggestionsPage broken**: `Pagination page=` receives object not number → never renders; status filter is client-side per-page only; errors use `toast` not `toastError`.
- DeliveryPage bespoke modal (no portal/Escape/focus) vs shared `Modal`.
- Dashboard/Compare UTC `toISOString` date windows → IST off-by-one.
- `useDailyRevenue` caps 100 orders × 8 stores — under-counts busy outlets.
- `ComparePage` dead `ordersByStore`; `ProductsPage` unused toast binding; `apiUpload` duplicated in ProductForm/Imports.
- No breadcrumbs; all pages statically imported (no code-splitting; Suspense fallback dead).
- Coverage gap: no unit tests for Suggestions/Orders/Inventory/Payments/Products/Dashboard.

### mobile
- **Crash**: `HomeScreen.js` renders `<ProductImage>` without importing it.
- **Policy violation**: `MapPicker.js` calls public Nominatim directly, bypassing backend `/geo/search|reverse` provider abstraction; hardcoded Bengaluru fallback; device `reverseGeocodeAsync`.
- Manual address never geocoded; reduced schema (no `state`/`line2`/`landmark`).
- `NotificationPrefsScreen` and `SuggestScreen` are registered in `RootNavigator.js` (`NotificationPrefs`, `Suggest`).
- Only `LoginScreen` has SafeAreaView + KeyboardAvoidingView; tab bar ignores safe-area insets.
- `expo-image` installed but unused; RN `Image` everywhere; no a11y labels; emoji icons.
- No `android.package`/iOS bundle id in `app.json` — not release-configured.
- Tests: only 2 pure-logic suites (`checkoutKey`, `config`); zero component tests.

## Prior fixes already landed this cycle (do not regress)

- admin-web + customer-web refresh hardening: `navigator.locks` single-flight, recoverable-401 retry, bounded restore backoff, CUSTOMER/STAFF profile isolation (`f2c.admin.auth.refresh` / `f2c.customer.auth.refresh`).
- Backend rotation replay durability verified (`RefreshReplayDurabilityIntegrationTest`, Redis-backed).
- MapLibre v5 worker fix in `MapPicker.jsx`.

## Environment baseline

- Backend Spring Boot `:8082` (dev profile, `F2C_DEV_OTP=on` for testing), MySQL `:3308`, Redis `:6379` — docker compose, healthy.
- customer-web Vite `:5173`, admin-web Vite `:5174` — both HTTP 200.
- Mobile: Expo Go workflow; no emulator session in this environment → mobile visual QA is **UNVERIFIED** (source-level only).
