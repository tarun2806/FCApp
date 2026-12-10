# Admin Web — Source-Level Audit

Read-only forensic audit of `apps/admin-web` (Farmers2Customers admin / outlet-operations dashboard).
All paths are relative to the repository root. Findings are grounded in file contents inspected at audit time; **no source was modified** and the uncommitted working-tree WIP was left untouched.

---

## 1. Overview

### Entry points
| File | Role |
| --- | --- |
| `apps/admin-web/src/main.jsx` | React root; mounts `<App />` in `StrictMode`, imports `styles/index.css`. |
| `apps/admin-web/index.html` | HTML shell — `#root`, Inter + Plus Jakarta Sans fonts, `robots: noindex`, brand theme-color `#1b7a43`. |
| `apps/admin-web/src/app/App.jsx` | Builds `router = createBrowserRouter(routes)` from `./router.jsx`; renders `<ErrorBoundary><RouterProvider router={router} /></ErrorBoundary>`. |
| `apps/admin-web/src/app/providers.jsx` | `AppProviders` composes `MotionConfig (reducedMotion="user")` → `ToastProvider` → `AuthProvider` → `<Outlet/>`; exports `ProtectedLayout = <Layout><Outlet/></Layout>`. |
| `apps/admin-web/src/app/router.jsx` | The full `routes` array (see §2). Pages are **statically imported** (no `React.lazy`). |
| `apps/admin-web/src/styles/index.css` | Tailwind v4 `@import "tailwindcss"`, `@theme` tokens, `.shimmer`, `.btn-*` component classes. |

### Tech stack (`apps/admin-web/package.json`)
- React **19.3.0**, React DOM 19.3.0, `react-router-dom` **7.6** (`createBrowserRouter`/`RouterProvider`).
- Vite **6.3** + `@vitejs/plugin-react` + **Tailwind CSS v4** via `@tailwindcss/vite`.
- `leaflet` ^1.9.4 (maps), `lucide-react` (icons), `motion` ^12.43 (animation).
- Tests: **Vitest 4** + jsdom + `@testing-library/react`; **Playwright** for e2e.
- Scripts: `dev`, `build`, `preview`, `test` (`vitest run`). API base URL from `VITE_API_BASE_URL` (`src/constants/config.js`).

### Styling / design tokens (`src/styles/index.css`)
- Brand green `#1b7a43`, ink/canvas/line/muted/success/warning/danger/info tokens, `.btn-primary/.btn-secondary/.btn-danger/.btn-ghost`, `.shimmer` skeleton, focus-visible ring, `prefers-reduced-motion` handling, `font-display` (Plus Jakarta Sans) + `font-tabular` (inter numerals).

### Runtime model (verified)
- **Auth**: in-memory access token + httpOnly refresh cookie; single-flight refresh with session-death latch vs transient failure guards (`src/lib/api.js`, `src/lib/auth.jsx`).
- **Offline read-only**: GETs cached in `sessionStorage` (`f2c.adminCache.<path><query>`, 10-min TTL, `__stale` flag); mutations never cached/queued → fail fast `ApiError(0,'OFFLINE')`.
- **Scope**: `isAllOutlet` (SUPER_ADMIN / BUSINESS_OWNER), `scopeStoreFor`, `navFor`, `roleLabel` (`src/lib/roles.js`); selected outlet persisted in `localStorage` key `f2c.admin.storeId`.

---

## 2. Route / screen inventory

Every route in `src/app/router.jsx` (24 page files under `src/pages/`).

| Screen | Route | Source files | Current quality | Permission/role scope | Issues | Proposed changes |
| --- | --- | --- | --- | --- | --- | --- |
| Login | `/login` | `src/pages/LoginPage.jsx` | Good | Public (staff) | `?next=` redirect is sanitized; session-expired notice present. | Nothing critical. |
| Dashboard | `/` | `src/pages/DashboardPage.jsx`, `src/components/charts.jsx` | Good | NAV "staff" (any staff role) | `isoDaysAgo` uses `Date.toISOString()` (UTC) → off-by-one date window near IST midnight. `useDailyRevenue` caps each outlet at `size:100` orders and first 8 stores. | Use Asia/Kolkata bucketing for the from/to window; page through per-store orders or add an analytics daily-series endpoint. |
| Stores list | `/stores` | `src/pages/StoresPage.jsx`, `src/components/OutletLocationPicker.jsx` | Good | NAV "staff"; create/switch enforced by backend | Create-outlet + online/offline modal with location picker; no search/filter/sort. | Add search + ownership/status filter for many outlets. |
| Store detail | `/stores/:id` | `src/pages/StoreDetailPage.jsx`, `src/components/ServiceAreasPanel.jsx`, `src/components/OutletLocationPicker.jsx`, `src/components/DeliveryZoneMap.jsx` | Good | NAV "staff"; mutation gated by backend | Tabs profile/areas/hours/settings, lifecycle + operating status, status history, map confirm. Dense single file. | Split tabs into components; consider accessibility review of tab controls. |
| Outlet comparison | `/outlets/compare` | `src/pages/ComparePage.jsx` | Needs work | NAV ALL (SUPER_ADMIN, BUSINESS_OWNER) only | **Dead code** `const ordersByStore = null;` (line 34) — leftover, per-store orders never rendered. No export. | Remove dead variable; drop or wire the aggregate-only note. |
| Products | `/products` | `src/pages/ProductsPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF | **Unused** `const { toast, error: toastError } = useToast();` (line 9) — neither used. Search (name/SKU) + pagination work. No sort UI (server `sort=name,asc` hard-coded), no filter. | Remove unused toast binding; expose sort/filter controls. |
| Product form (new/edit) | `/products/new`, `/products/:id` | `src/pages/ProductFormPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF | Variants, image upload (local `apiUpload` helper), price comparison. Multipart helper **duplicated** with `ImportsPage.jsx`. | Extract shared `apiUpload` into `src/lib/api.js`. |
| Categories | `/categories` | `src/pages/CategoriesPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF | CRUD list. | Minor: no bulk ops. |
| Bulk import | `/imports` | `src/pages/ImportsPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF | CSV upload → validate → apply, template download, history + pagination. Duplicated `apiUpload`. | Share upload helper; surface row-level error counts in history. |
| Inventory | `/inventory` | `src/pages/InventoryPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF + ORDER_STAFF | All-outlets summary vs scoped; stock/movements tabs; quick ±adjust; supports `?filter=low_or_out` deep link from dashboard. | Confirm bulk adjust for scoped outlets. |
| Availability | `/availability` | `src/pages/AvailabilityPage.jsx`, `src/components/OutletPicker.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF | Offer/hide products, per-variant pricing modal, outlet picker when "All outlets". | None critical. |
| Orders | `/orders` | `src/pages/OrdersPage.jsx`, `src/components/OutletPicker.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF + ORDER_STAFF + SUPPORT_STAFF | Filters (search / date / payment status / status pills), pagination, outlet picker. | Add saved views / bulk actions. |
| Order detail | `/orders/:orderId` | `src/pages/OrderDetailPage.jsx` | Good | Same as Orders (backend-enforced) | Items packed qty, status transitions, reject, delivery quotes/book/cancel with idempotency keys. | None critical. |
| Delivery providers | `/delivery` | `src/pages/DeliveryPage.jsx` | Needs work | NAV ALL + OUTLET_MANAGER; edit gated by `isAllOutlet` | **Bespoke inline modal** (lines 73–91) instead of shared `Modal` — no portal, no Escape handling, no focus trap; backdrop click closes but `stopPropagation` only. | Replace with `components/ui.jsx` `Modal`. |
| Delivery areas | `/delivery-areas` | `src/pages/DeliveryAreasPage.jsx`, `src/components/DeliveryZoneMap.jsx` | Good | NAV ALL + OUTLET_MANAGER | Leaflet polygon draw, test-point serviceability preview, overlap bbox warning, priority. Uses shared `Modal`. | None critical. |
| Payments | `/payments` | `src/pages/PaymentsPage.jsx` | Good | NAV ALL + FINANCE_STAFF | Payments/refunds/COD tabs, ledger modal, refund modal. | None critical. |
| Coupons | `/coupons` | `src/pages/CouponsPage.jsx` | Good | NAV ALL | CRUD + pagination. | None critical. |
| Support inbox | `/support`, `/support/:id` | `src/pages/SupportPage.jsx` | Good | NAV ALL + OUTLET_MANAGER + SUPPORT_STAFF | 3-pane inbox, polling, notes, attachments, compensation refunds. Both routes render the same page (id deep-links selection). | None critical. |
| Suggestions | `/suggestions` | `src/pages/SuggestionsPage.jsx` | **Poor** | NAV "staff" | **Pagination broken**: `<Pagination page={page} …/>` (line 99) passes the `{number,totalPages}` object where `Pagination` expects `page` as a **number** → `Pagination` returns `null`, so pagination UI never renders. **Status filter is client-side on the current page only** (`rows.filter(...)` line 24) → cross-page filtering incorrect. Errors use `toast(e.message)` (line 40) instead of `toastError`. | Pass `page={page.number} totalPages={page.totalPages}`; move status filter to server params; use `toastError`. |
| Staff & permissions | `/staff` | `src/pages/StaffPage.jsx` | Good | NAV ALL (SUPER_ADMIN, BUSINESS_OWNER) | CRUD, role chips, outlet assignment. | None critical. |
| Audit logs | `/audit-logs` | `src/pages/AuditPage.jsx` | Good | NAV ALL + OUTLET_MANAGER | Filters entityType / store / actor; pagination. | Add date-range filter. |
| Settings | `/settings` | `src/pages/SettingsPage.jsx` | Good | NAV ALL + OUTLET_MANAGER | Global / brand / outlet tabs. | None critical. |
| Reports | `/reports` | `src/pages/ReportsPage.jsx`, `src/components/charts.jsx` | Good | NAV ALL + OUTLET_MANAGER + INVENTORY_STAFF + ORDER_STAFF + FINANCE_STAFF | Sales / orders / inventory reports. | Add CSV export. |
| Login redirect | `/login-redirect` | (inline `<Navigate to="/login" replace />`) | n/a | n/a | Alias route only. | none |
| Not found | `*` | `src/pages/NotFoundPage.jsx` | Good | Any authed | Catch-all inside protected layout. | none |

---

## 3. Admin shell — `src/components/Layout.jsx`

- **Sidebar (desktop)**: `aside` is `hidden … lg:flex`, collapsible between `w-16` / `w-60` (state `collapsed`). Grouped `NavItems` from `navFor(roles)`; active item styled via `NavLink` `isActive` (`bg-brand-soft text-brand`). Group headers hidden when collapsed; item labels hidden + `title` tooltip used instead.
- **Active nav**: `NavLink` `isActive`; Dashboard uses `end: true`. Correct.
- **Topbar**: outlet context `<select>` (`aria-label="Outlet"`) is rendered when `allOutlets || stores.length > 1`; otherwise a static outlet chip. Account menu is a bespoke dropdown (backdrop + `AnimatePresence`), `aria-label="Account menu"`, `aria-expanded`. Shows user name + joined `roleLabel`s.
- **Outlet context selector**: single global switcher. `needsOutlet` = `['/inventory','/availability','/orders','/reports','/settings','/delivery-areas']`; when a required outlet is missing a warning/empty state is shown. Selection persists via `setStoreId` → `localStorage`.
- **Outlet picker**: `src/components/OutletPicker.jsx` is a card-grid `EmptyState`+per-store "Manage" flow, but it is **NOT used by the shell** — only by pages that need it (Availability/Orders). The shell uses the header `<select>`.
- **Mobile drawer**: `navOpen` drawer is `lg:hidden`, closes on route change (`useEffect` on `location.pathname`), locks body scroll and closes on `Escape`, has backdrop + `role="dialog"`, `aria-modal`, `aria-label="Navigation"`.
- **Breadcrumbs**: **NONE.** No breadcrumb component or trail exists anywhere in the shell or pages.
- **Responsiveness**: `<main className="mx-auto w-full max-w-[1440px] flex-1 p-4 sm:p-6">`; header collapses to a hamburger below `lg`. Boot states: spinner (`!ready`), session-restore failed screen with Retry + "Sign in with a different account" (`bootFailed`), redirect to `/login?next=` (`!isAuthed`).
- **Suspense**: `<Suspense fallback={<RouteFallback />}>` wraps `<PageTransition key={pathname}><Outlet/></PageTransition>`, but since `router.jsx` statically imports every page, no lazy chunk ever suspends → the fallback never shows and there is **no code-splitting**.

---

## 4. Operational modules — per-page assessment

Convention notes: tables generally use `<Card className="overflow-x-auto">` with `min-w-[…]` inner tables, `Skeleton`/`TableSkeleton` for loading, `EmptyState`/`ErrorState` for empty/error, `Pagination` for server paging, `Modal`/`Drawer`/`ConfirmButton`/`IconButton`/`Tooltip` from `src/components/ui.jsx`.

| Page | Search | Filter/sort | Pagination | Status/bulk | Row actions / confirm | Loading/empty/error | Responsive |
| --- | --- | --- | --- | --- | --- | --- | --- |
| ProductsPage | ✅ name/SKU | sort hard-coded, no filter UI | ✅ (server) | status badge | link to edit | ✅ | ✅ scroll table |
| ProductFormPage | n/a | — | n/a | variant rows | image upload, price compare | ✅ | form layout |
| CategoriesPage | — | — | CRUD | status | `ConfirmButton` | ✅ | ok |
| ImportsPage | — | — | ✅ history | apply/validate states | template download | ✅ | ok |
| InventoryPage | ✅ (via deep link filter) | stock/movements tabs | ✅ | low/out badges; quick ±adjust | ✅ | ✅ | ok |
| AvailabilityPage | ✅ | outlet picker | — | offer/hide | pricing modal | ✅ | ok |
| OrdersPage | ✅ | date / payment status / status pills | ✅ | status pills | row → detail | ✅ | ok |
| OrderDetailPage | — | — | — | status transitions, reject | delivery quote/book/cancel (idempotent) | ✅ | ok |
| DeliveryPage | — | — | — | enable/priority edit | **bespoke modal (a11y gap)** | ✅ | table scroll |
| DeliveryAreasPage | — | — | — | zone priority; test-point preview; overlap warning | polygon draw + save | ✅ | map responsive |
| PaymentsPage | — | payments/refunds/COD tabs | — | refund states | ledger + refund modals | ✅ | ok |
| CouponsPage | — | — | ✅ | active/expired | CRUD | ✅ | ok |
| SupportPage | ✅ | status filters | polling | status update | notes/attachments/refunds | ✅ | 3-pane |
| SuggestionsPage | — | status (client-side only ✗) | **broken ✗** | review statuses | note + review | ✅ | table scroll |
| StaffPage | — | — | — | role chips, outlet assignment | CRUD | ✅ | ok |
| AuditPage | — | entityType / store / actor | ✅ | — | — | ✅ | ok |
| ReportsPage | — | report type tabs | — | — | charts | ✅ | ok |
| SettingsPage | — | global/brand/outlet tabs | — | — | save | ✅ | ok |
| ComparePage | — | date range | — | — | — | ✅ | scroll table |
| DashboardPage | — | last-7-days | — | — | drill-down links | ✅ | stacked cards <sm |
| StoresPage | — | — | — | online/offline toggle modal | create + location | ✅ | ok |
| StoreDetailPage | — | tabs | — | lifecycle/operating status | map confirm, areas CRUD | ✅ | ok |
| LoginPage | — | — | — | — | — | ✅ | fits 320px |
| NotFoundPage | — | — | — | — | link home | ✅ | ok |

Confirmed defects (see §8): `SuggestionsPage` pagination + filter + toast; `DeliveryPage` modal; `ComparePage` dead code; `ProductsPage` unused toast; duplicated `apiUpload`.

---

## 5. Outlet & delivery management

| File | Findings |
| --- | --- |
| `src/components/DeliveryZoneMap.jsx` | Leaflet map with OSM tiles, India fallback center, zone polygon palette, live draft vertices/line/polygon, store marker, test-point marker, floating "Finish zone" button. Used by DeliveryAreasPage. |
| `src/components/OutletLocationPicker.jsx` | Modal map picker: geocode search, click-to-place, draggable marker, invalid-coordinate guard, `invalidateSize()` after the modal animation, **staged coordinates until explicit confirm**. Covered by an e2e spec. |
| `src/components/ServiceAreasPanel.jsx` | Service-area table CRUD by pincode **or** lat/lng, client validation, `ConfirmButton` for deactivate. |
| `src/lib/geocode.js` | `GeocodeError` kinds (rate-limit / unavailable / network / invalid), `GEOCODE_MESSAGES`, `searchPlaces` via backend proxy `/geo/search`, `resultLabel`. |
| `src/lib/roles.js` | `ALL_OUTLET_ROLES = {SUPER_ADMIN, BUSINESS_OWNER}`, `isAllOutlet`, `scopeStoreFor`, `navFor`, `ROLE_LABELS`/`roleLabel`, grouped `NAV`, `ASSIGNABLE_ROLES`. |
| Outlet online/offline | `StoresPage.jsx` online/offline toggle modal; `acceptsOrders` surfaced as a "closed" badge on Dashboard/Compare. |
| Coordinates | Stored/confirmed via `StoreDetailPage` + `OutletLocationPicker`; confirmed badge + `Coordinates:` line. |

Map interactions, zone assignment, serviceability config, outlet online/offline, and coordinates are all implemented and test-covered (see §7).

---

## 6. Design system

- `src/components/ui.jsx` primitives: `PageHeader, Card, Badge, statusTone, EmptyState, ErrorState, Skeleton, TableSkeleton, Modal, Field, inputCls, Select, Pagination, IconButton, Tooltip, Dropdown, DropdownItem, Drawer, StatCard, ConfirmButton`. `Modal`/`Drawer` use `createPortal` + `AnimatePresence`, `role="dialog"`, `aria-modal`, Escape close; `Dropdown` closes on outside click + Escape. `Pagination({ page, totalPages, onPage })` — **`page` must be a number**; returns `null` when `totalPages <= 1`.
- `src/components/charts.jsx`: `useDailyRevenue` (per-outlet `/admin/stores/{id}/orders`, `size:100`, first 8 stores, Asia/Kolkata day bucketing, capped 62 days), `RevenueAreaChart` (responsive SVG, motion path, reduced-motion aware), `StatusBreakdown` (100% stacked + legend), `CompareBars`.
- `src/components/animate.jsx`: `SPRINGS`, `EASE_OUT`, `useReduced`, `FadeIn/Fade/Stagger/StaggerItem/PageTransition/Pressable`, `overlayMotion/panelMotion/drawerMotion`. Global `MotionConfig reducedMotion="user"` in `providers.jsx`.

---

## 7. Tests

### Unit / component (`tests/unit/`)
| File | Coverage |
| --- | --- |
| `App.test.jsx` | Unauthenticated → login redirect; transient boot retry; `?next=` preserved. |
| `DeliveryAreasPage.test.jsx` | 11 tests: centering on confirmed location, provisional/missing warnings, list/create/validate/overlap/test-point/toggle. |
| `OutletLocationPicker.test.jsx` | Open, invalid input, click, drag, search, failure kinds, confirm-failure. |
| `ServiceAreasPanel.test.jsx` | List/empty/error/read-only/add/validate/server-error/deactivate. |
| `SupportPage.test.jsx` | Inbox/empty/status update/reply/note. |
| `api.test.js` | `api()` client + full refresh lifecycle. |
| `apiCacheInvalidation.test.js` | Targeted cache invalidation after mutations. |
| `geocode.test.js` | Geocoding client + error kinds. |
| `tests/setup.js` | Storage + `Request` shims. |

### E2E (`e2e/`)
| File | Coverage |
| --- | --- |
| `admin.spec.js` | Unauthenticated redirect without render-phase warnings; login 320px fit; boot issues ≤1 refresh; layout fits an 8-viewport matrix (≤1024 sidebar/drawer); mobile drawer + tables/forms; logout. Requires `F2C_ADMIN_EMAIL` / `F2C_ADMIN_PASSWORD`. |
| `admin-location.spec.js` | Outlet location picker lifecycle incl. geo-proxy 503 → manual pick still works → success → confirm persists across reload. |

Config: `playwright.config.js` (baseURL default `:5174`), `vite.config.js` (port 5174, vitest jsdom, setupFiles, `tests/**/*.test.{js,jsx}`).

Notable **coverage gap**: no unit tests for `SuggestionsPage` (which contains the worst defects), `OrdersPage`, `InventoryPage`, `PaymentsPage`, `ProductsPage`, `DashboardPage`.

---

## 8. Top issues (prioritized)

1. **Suggestions pagination is completely broken** — `src/pages/SuggestionsPage.jsx` line 99 passes the `{number,totalPages}` object to `Pagination page=`, which expects a number and returns `null`; pagination UI never renders.
2. **Suggestions status filter is client-side on the current page only** — `src/pages/SuggestionsPage.jsx` lines 23–24; cross-page results are wrong.
3. **Suggestions error reporting uses `toast` instead of `toastError`** — `src/pages/SuggestionsPage.jsx` line 40 (errors not styled/telemetry-consistent).
4. **Delivery provider edit uses a bespoke inline modal (a11y gap)** — `src/pages/DeliveryPage.jsx` lines 73–91; no portal/Escape/focus handling vs the shared `Modal`.
5. **Dashboard / Compare date windows use UTC** — `src/pages/DashboardPage.jsx` `isoDaysAgo` (`toISOString().slice(0,10)`) and `src/pages/ComparePage.jsx` same pattern → off-by-one day around IST midnight.
6. **Revenue trend under-counts** — `src/components/charts.jsx` `useDailyRevenue` fetches each outlet's orders with `size: 100` and only the first 8 stores; busy days/outlets beyond that are silently dropped.
7. **No code-splitting** — `src/app/router.jsx` statically imports all 24 pages while `src/components/Layout.jsx` holds a `Suspense`/`RouteFallback` that never triggers → larger initial bundle than the shell implies.
8. **Duplicated multipart upload helper** — `apiUpload` reimplemented in `src/pages/ProductFormPage.jsx` and `src/pages/ImportsPage.jsx`; belongs in `src/lib/api.js`.
9. **Dead / unused code** — `src/pages/ComparePage.jsx` line 34 `const ordersByStore = null;`; `src/pages/ProductsPage.jsx` line 9 unused `{ toast, error: toastError }`.
10. **No breadcrumbs** — `src/components/Layout.jsx` and all pages; deep screens (e.g. `/stores/:id`, `/orders/:orderId`) offer no location trail.

---

## 9. Evidence — files inspected

Entry/config: `apps/admin-web/package.json`, `apps/admin-web/index.html`, `apps/admin-web/vite.config.js`, `apps/admin-web/playwright.config.js`, `apps/admin-web/src/main.jsx`, `apps/admin-web/src/app/App.jsx`, `apps/admin-web/src/app/providers.jsx`, `apps/admin-web/src/app/router.jsx`, `apps/admin-web/src/styles/index.css`, `apps/admin-web/src/constants/config.js`.

Lib: `src/lib/api.js`, `src/lib/auth.jsx`, `src/lib/roles.js`, `src/lib/format.js`, `src/lib/geocode.js`, `src/lib/connectivity.js`, `src/lib/toast.jsx`.

Components: `src/components/Layout.jsx`, `src/components/OutletPicker.jsx`, `src/components/DeliveryZoneMap.jsx`, `src/components/OutletLocationPicker.jsx`, `src/components/ServiceAreasPanel.jsx`, `src/components/ConnectivityBanner.jsx`, `src/components/ErrorBoundary.jsx`, `src/components/ui.jsx`, `src/components/charts.jsx`, `src/components/animate.jsx`.

Pages: `DashboardPage, LoginPage, NotFoundPage, StoresPage, StoreDetailPage, ComparePage, ProductsPage, ProductFormPage, CategoriesPage, ImportsPage, InventoryPage, AvailabilityPage, OrdersPage, OrderDetailPage, DeliveryPage, DeliveryAreasPage, PaymentsPage, CouponsPage, SupportPage, SuggestionsPage, StaffPage, AuditPage, ReportsPage, SettingsPage` (all under `src/pages/`).

Tests: `tests/unit/{App,DeliveryAreasPage,OutletLocationPicker,ServiceAreasPanel,SupportPage,api,apiCacheInvalidation,geocode}.test.js(x)`, `tests/setup.js`, `e2e/admin.spec.js`, `e2e/admin-location.spec.js`.

Docs: `apps/admin-web/AGENTS.md`.
