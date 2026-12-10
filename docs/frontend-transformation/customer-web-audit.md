# Customer Web — Source-Level Forensic Audit

Read-only audit of `apps/customer-web` (React 19 + Vite 6 + React Router 7 + Tailwind v4 + Motion v12).
App under audit: **Farmers2Customers customer storefront**.
Repo root: `/Users/pc/Documents/Famers2Customers/F2C App`. All paths below are relative to repo root.
Every claim cites a file (and line range where useful); **no source file was modified** — the only write is this document.

---

## 1. Overview

### Entry points
- `apps/customer-web/src/main.jsx` — `createRoot(...).render(<StrictMode><App /></StrictMode>)` and `import './styles/index.css'`.
- `apps/customer-web/src/app/App.jsx` — `const router = createBrowserRouter(routes)` wrapped in `ErrorBoundary` (`src/components/ErrorBoundary.jsx`) + `RouterProvider`.
- `apps/customer-web/src/app/providers.jsx:13-32` — provider nesting:
  `MotionConfig reducedMotion="user"` → `ToastProvider` → `AuthProvider` → `LoginModalProvider` → `CartProvider` → `LocationSheetProvider` → `CartDrawerProvider` → `Layout<Outlet/>` + `LoginPopup`.
- `apps/customer-web/src/app/router.jsx:45-89` — full route table (see §2). `RequireAuth` (`:31-37`) redirects to `/login?next=<path>`.

### Tech stack (`apps/customer-web/package.json`)
- Runtime deps (`:12-19`): `react 19.3.0`, `react-dom 19.3.0`, `react-router-dom ^7.6.0`, `motion ^12.43.0`, `maplibre-gl ^5.24.1`, `lucide-react ^1.89.0`.
- Dev deps (`:20-29`): `vite ^6.3.0`, `@vitejs/plugin-react ^4.5.0`, `tailwindcss ^4.1.0` + `@tailwindcss/vite`, `vitest ^4.1.12`, `@testing-library/react ^16.3.0`, `jsdom ^26.1.0`, `@playwright/test ^1.51.0`.
- Scripts (`:6-11`): `dev` (`vite`), `build` (`vite build`), `preview` (`vite preview --port 5199`), `test` (`vitest run`). No lint/typecheck script.
- `vite.config.js` — react + tailwind plugins; vitest `environment:'jsdom'`, `environmentOptions.jsdom.url='http://localhost/'`.
- `playwright.config.js` — `testDir:'./e2e'`, single worker (chromium), `globalSetup`, baseURL default `:5199`.
- `index.html` — Inter + Plus Jakarta Sans via Google Fonts; `theme-color #1b7a43`; OG/meta tags.

### Styling (`apps/customer-web/src/styles/index.css`)
- Tailwind v4 `@import "tailwindcss"` with `@theme` design tokens (`:3-38`): `--color-brand #1b7a43`, `--color-canvas #faf9f6`, `--color-ink`, semantic success/warning/danger/info, `--radius-*`, `--shadow-*`, `--font-sans` Inter, `--font-display` Plus Jakarta Sans.
- Utilities: `.font-tabular` (`:52-54`), `.shimmer` keyframes (`:57-66`), global `:focus-visible` ring (`:77-80`), and a `prefers-reduced-motion` override that collapses all animations (`:68-74`).

### Config / env
- `src/constants/config.js` — `APP_NAME` from `VITE_APP_NAME` (default `Farmers2Customers`); `API_BASE_URL` from `VITE_API_BASE_URL` (**code default** `http://localhost:8080/api/v1`).
- `apps/customer-web/.env.example` — documents `VITE_API_BASE_URL` (**example** value `http://localhost:8082/api/v1`), `VITE_APP_NAME`, optional `VITE_MAP_STYLE_URL`. ⚠️ **Default mismatch:** the code default (:8080) differs from the example (:8082) — a local run without `.env.local` will point at :8080 while docs/E2E assume :8082.

---

## 2. Route / screen inventory

All routes are declared in `apps/customer-web/src/app/router.jsx:45-89`. 25 page files live in `src/pages/`.

| Screen | Route | Source files | Current quality | Issues | Proposed changes |
|---|---|---|---|---|---|
| Home | `/` | `src/pages/HomePage.jsx` | Good | Re-resolves browse outlet on every mount (`HomePage.jsx:7,72`); hero + rails composed inline; no "continue where you left off" for signed-in users. | Memoize outlet resolution; consider persisted personalised rails. |
| Location | `/location` | `src/pages/LocationPage.jsx`, `src/components/MapPicker.jsx` | **Strong** | Search debounced 350 ms / min 3 chars with stale-guard (`LocationPage.jsx:18-51`); manual submit geocodes best-effort and uses exactly one discovery source (`submitManual`); `NotifyForm` raises an `OTHER` ticket. | — |
| Categories | `/categories` | `src/pages/CategoriesPage.jsx` | Good | Flat top-level tree; not used by much else (Home builds its own rails). | Reuse for home nav. |
| Category | `/c/:slug` | `src/pages/CategoryPage.jsx` | Good | Fetches `/categories` then walks the tree to resolve slug (`:27-38`); `categoryId` starts `undefined` and gates the products hook (`:20-22`). Sort/availability filters inline. | Cache resolved slug→id; extract filter bar. |
| Products (search/all) | `/products` | `src/pages/ProductsPage.jsx` | Good | URL-synced `q/page/sort/availability` (`:17-24`); page size 24 hard-coded in two places (`:23,28`). | Lift page size to a constant. |
| Product detail | `/p/:slug` | `src/pages/ProductDetailPage.jsx`, `src/components/BotanicalArt.jsx` | Good | Single image, no gallery; fallback botanical SVG when no photo (`:214`); resolves outlet lazily. | Add gallery / thumbnails if assets exist. |
| Cart | `/cart` | `src/pages/CartPage.jsx`, `src/lib/cart.jsx`, `src/components/CartDrawer.jsx` | Good | Rich offline + pending-payment banners; `loading` from context is never true (see §3). | Remove dead `loading`; unify cart UI between page and drawer. |
| Cart migration | `/cart/migration` | `src/pages/MigrationPage.jsx` | **Good (complex)** | Preview → confirm → cancel; `state` machine `idle/loading/ready/error` (`:32,44`); auth-only. | — |
| Checkout | `/checkout` | `src/pages/CheckoutPage.jsx`, `src/components/RazorpayCheckout.jsx` | **Strong (complex)** | Idempotency by quote body; explicit `CART_MIGRATION_REQUIRED` handling; revalidates server-side every run; auth-only (no guest checkout). | — |
| Order confirmed | `/order/:orderNumber/confirmed` | `src/pages/OrderConfirmedPage.jsx` | **Strong** | Re-fetches authoritative order after Razorpay verify (`:48-52`); handles `?payment=pending`. | — |
| Order detail | `/orders/:orderNumber` | `src/pages/OrderDetailPage.jsx` | Good | Timeline + reorder + cancel + resume payment; `CANCELABLE` set narrow. Auth-only. | — |
| Orders | `/orders` **and** `/profile/orders` | `src/pages/OrdersPage.jsx` | Good | Served at two routes; status filter chips. | Pick one canonical URL; redirect the other. |
| Account | `/account` **and** `/profile/edit` | `src/pages/AccountPage.jsx` | Good | Real profile edit form + sign-out. **Duplicates** `Section`/`Card` helpers and link set with `ProfilePage.jsx`. | Consolidate with `ProfilePage`; one canonical route. |
| Profile | `/profile` | `src/pages/ProfilePage.jsx` | **Needs work** | Overlaps `AccountPage.jsx` (duplicate helpers + overlapping links) → two "profile" surfaces with drifting content. | Merge into a single profile shell; make the other a redirect. |
| Delete account | `/profile/delete-account` | `src/pages/DeleteAccountPage.jsx` | Good | Type-`DELETE` confirm (`:51`); clear data-retention copy. | — |
| Suggest product | `/profile/suggest-products` | `src/pages/SuggestPage.jsx` | Good | Standalone; `title.replace('_',' ')` only replaces first underscore (`:86`), fine for 2-word statuses. | `replaceAll` for safety. |
| Notification prefs | `/profile/notification-preferences` | `src/pages/NotificationPrefsPage.jsx` | Good | Reachable here (unlike mobile); optimistic toggle, `PATCH` on save. | — |
| Notifications | `/notifications` **and** `/profile/notifications` | `src/pages/NotificationsPage.jsx` | Good | Duplicate route. | Canonicalise. |
| Wishlist | `/wishlist` **and** `/profile/wishlist` | `src/pages/WishlistPage.jsx` | Good | Duplicate route; module-global wishlist promise cache lives in `ui.jsx`. | Canonicalise. |
| Addresses | `/profile/addresses` **and** `/account/addresses` | `src/pages/AddressesPage.jsx`, `src/components/MapPicker.jsx` | Good | Only page using the shared `Modal` for delete-confirm; full address schema incl. `line2/landmark/area/state` (`AddressesPage.jsx:13`). Duplicate route. | Canonicalise route. |
| Support | `/support` **and** `/profile/support` | `src/pages/SupportPage.jsx` | **Strong** | Ticket list + new ticket + chat; polls messages every 4 s and status every 12 s; multipart attachments, 5 MB image cap; reopen for RESOLVED. Duplicate route. | Canonicalise; consider moving polling to SSE/long-poll. |
| Login | `/login` | `src/pages/LoginPage.jsx`, `src/components/LoginPopup.jsx` | Good | SMS-only OTP; `LoginPopup` is a richer modal duplicate of the same flow. | Share one OTP component between page and popup. |
| Verify email | `/verify-email` | `src/pages/VerifyEmailPage.jsx` | Good | Token from query; requires sign-in; refreshes user on success. | — |
| Feedback | `/feedback/:token` | `src/pages/FeedbackPage.jsx` | Good | Public token link, `noCache`, star rating with `role="radiogroup"` (`:96`); handles already-submitted. | — |
| Legal (×8) | `/about`, `/contact`, `/privacy-policy`, `/terms`, `/delivery-policy`, `/cancellation-policy`, `/refund-policy`, `/faq` | `src/pages/LegalPage.jsx`, `src/content/legal.js` | **Poor (content)** | All documents are **DRAFT** with `[BRACKETS]` placeholders for unconfirmed business details; `LAST_UPDATED = '30 November 2026'` is a future date (`src/content/legal.js`). | Replace placeholders with real policy text before launch; fix date. |
| Not found | `*` | `src/app/router.jsx:87` | Good | Redirects to `/`. | Consider a real 404. |

**Route duplication summary:** `AddressesPage` (`/profile/addresses` + `/account/addresses`), `WishlistPage`, `SupportPage`, `NotificationsPage`, `OrdersPage`, `AccountPage` are each served from **two** routes (`router.jsx:60-77`). `LocationSheet.jsx` "See all" and `ProfileMenu.jsx:10` both link to `/account/addresses`, while the router's canonical sibling is `/profile/addresses` — confirm the intended canonical path.

---

## 3. Cross-cutting subsystems

### Providers / contexts (`src/lib/`)
- `auth.jsx` — `AuthContext`; access token kept in module memory (surfaced via `api.js`), silent refresh on mount, httpOnly refresh cookie; `toE164Phone`; persists `LS_LOCATION='f2c.location'`, `LS_ADDRESS='f2c.addressId'`. `loginWithOtp` also supports an `EMAIL` channel that **no UI uses**.
- `cart.jsx` — overlay/reconcile, guest merge, offline queue via `offlineCart.js`. ⚠️ **Dead state:** `loading` is declared (`cart.jsx:18`) and exposed in the context value (`:208,211`) but `setLoading` is **never called** — the flag is permanently `false`.
- `toast.jsx` — max 4 toasts, error TTL 8000 ms, timers cleared on unmount. Solid.
- `connectivity.js` — 30 s probe of `/categories?size=1&noCache=true`, first probe deferred 1.5 s. Adequate (real network cost per probe).
- `locationSheet.jsx`, `cartDrawer.jsx`, `loginModal.jsx` — modal contexts; auto-prompt once/session (`f2c.loginPrompted`, `f2c.locationPrompted`); location prompt yields to the login popup. Good.
- `providers.jsx:15-30` — ordering is correct (auth above cart; drawer/sheet innermost).

### API client (`src/lib/api.js`)
- `ApiError{status, code, message, details}` (`:18-25`); network failure → `ApiError(0,'OFFLINE')` (`:145`).
- Single-flight `tryRefresh()` (`:48-68`) shared by boot + 401 retry; **one** retry on 401 (`:148-158`).
- Timeouts via `AbortSignal.timeout`: request 30 s, refresh 15 s (`:38-46`).
- Read cache for public catalogue GETs only (`CACHEABLE_GET :78`), keyed `f2c.catCache.<pathname+search>` (`:86`), mutable TTL 15 min / static 24 h (`:80-84`), entries >400 KB skipped (`:101`). Offline read falls back to cache then throws OFFLINE (`:137-146`).
- `newIdempotencyKey()` → `crypto.randomUUID()` (`:170-172`).
- ⚠️ **Dead code:** `getAccessToken()` (`:10-12`) and `parseError()` (`:27-34`) are exported/defined but **unused** anywhere in `src/`.

### Location / address
- `LocationPage.jsx`, `AddressesPage.jsx`, `components/LocationSheet.jsx`, `components/MapPicker.jsx`.
- `lib/addresses.js` — `dedupeAddresses` (used by `CheckoutPage.jsx:49`).
- `lib/geo.js` — `requestCurrentPosition` with a permission pre-check returning a discriminated result.
- `lib/geocode.js` — all provider traffic via backend proxy `/geo/search` + `/geo/reverse`; **explicitly avoids public Nominatim** (`:3-18`); `candidateQueries` builds ordered fallbacks; `geocodeAddress` never fabricates coordinates (`:85-100`).
- `lib/mapConfig.js` — `MAP_STYLE_URL` (env-swappable), `DEFAULT_CENTER {12.9716,77.5946}`, zoom levels, `prefersReducedMotion`.
- `lib/browseOutlet.js` — `discoveryPayload`, `discoverStore`, `servingStoreIds`, `outletFromDiscovery`, `resolveBrowseOutlet`, `locationSyncPatch`, `rememberBrowseOutlet` (`f2c.browseOutlet`), `firstActiveStore` (`:175`). Central outlet-resolution logic shared by Home/Product/Category/products hook.
- `MapPicker.jsx` — single `place()` entry point; 400 ms debounced reverse-geocode + search with stale-guarded `reverseSeq`/`searchSeq` refs; confirm payload exactly `{latitude, longitude, address}`; confirm disabled until a pin exists.
- Assessment: **coherent and well-guarded**; the main risk is the duplicated address routes and the nav asymmetry noted in §2.

### Cart / checkout
- `lib/cart.jsx`, `lib/guestCart.js` (UUID capability token via `X-Guest-Token`), `lib/offlineCart.js` (`f2c.cartOverlay.v1`, `f2c.cartSnapshot.v1`; ignores ops without `variantId`), `lib/pendingPayment.js`.
- `CartPage.jsx`, `CheckoutPage.jsx`, `OrderConfirmedPage.jsx`, `CartDrawer.jsx`, `RazorpayCheckout.jsx`.
- Store status: `lib/storeStatus.js` `useStoreStatus` (`noCache`) + `outletBlockedReason`.
- `CartDrawer.jsx` — `FREE_DELIVERY_THRESHOLD=499` fallback, fetches `/stores/{id}/config`, `outletMismatch` warning, Escape + body-scroll lock.
- `RazorpayCheckout.jsx` — dynamic script load, `autoOpen` once via ref, verify via `/payments/razorpay/verify` with an idempotency key.
- Assessment: checkout is the strongest subsystem (idempotency-by-body + server revalidation + explicit migration handling). See §2 route-quality notes.

### Product discovery
- `lib/products.js` — `useOutletProducts` (store resolution: explicit > saved > discovery) and `useAddToCart`.
- `HomePage.jsx`, `CategoriesPage.jsx`, `CategoryPage.jsx`, `ProductsPage.jsx`, `ProductDetailPage.jsx`, `components/ProductRail.jsx`, `components/BannerCarousel.jsx` (`/banners`, auto-advance 5 s, hidden when empty), `components/BotanicalArt.jsx` (category-keyed inline SVG fallback).
- Assessment: consistent loading/empty/error states via shared primitives; `ProductRail` width classes are responsive snap rail.

### Orders
- `lib/format.js` — `ORDER_STATUS_LABELS`, `STATUS_STEPS`, `money`, `etaLabel`, date fns, `assetUrl`, `variantLabel`, `joinAddr`, `qty`.
- `OrdersPage.jsx`, `OrderDetailPage.jsx`. `OrderDetailPage` supports timeline, reorder, cancel, resume payment. Assessment: solid.

### Design system
- `components/ui.jsx` — `AvailabilityBadge`, `canAdd`, module-global `wishlistPromise` + `useWishlist`, `ProductCard`, `ProductGrid`, `Skeleton`, `ProductGridSkeleton`, `CategoryRowSkeleton`, `EmptyState`, `ErrorCard`, `Button`, `IconButton`, `Badge`, `OrderStatusBadge`, `Modal` (`:402-438`), `Stepper`, `Field`, `inputCls` (`:469`), `OutletStatusNotice`.
- ⚠️ `Modal` has **no focus trap / focus restore** — Escape-close only (`ui.jsx:403-408`); used for confirm-delete in `AddressesPage.jsx`.
- `components/animate.jsx` — `SPRINGS`, `EASE_OUT`, `useReduced()`, `FadeIn`/`Fade`/`Stagger`/`StaggerItem`/`PageTransition`/`Pressable`, all reduced-motion aware; `CAN_OBSERVE` IntersectionObserver fallback.
- `components/BotanicalArt.jsx` — palette + keyword classifier + inline SVG scenes (original art; no network assets).
- `components/BannerCarousel.jsx`, `components/MobileChrome.jsx`, `components/ProfileMenu.jsx`.
- Assessment: token-driven (Tailwind v4 theme) and consistent; the weak spot is modal a11y (no focus management) and no spacing scale beyond Tailwind utilities.

### Layout / shell (`components/Layout.jsx`)
- `Header` (desktop nav + mega-menu) and `Footer`; `Layout` switches desktop/mobile chrome; `MobileChrome.jsx` holds `NAV_ITEMS` + `NAV_HIDDEN = ['/login','/checkout','/order/','/cart/migration']`; `MobileSearchBar` with recent searches (`f2c.recentSearches`) and `role="combobox"`.
- ⚠️ **Dead code:** `OutletBanner` (`Layout.jsx:289-297`) is exported but never rendered.

### Image loading
- `lib/format.js` `assetUrl()` prefixes relative paths. `<img>`s use `loading="lazy"` + `decoding="async"` in cards/details (`ui.jsx:141`, `ProductDetailPage.jsx:214`, `CategoriesPage.jsx:48`, `MobileChrome.jsx:144`). Fallbacks: `CategoryFallbackIllustration` (botanical SVG) when no `imageUrl`. ⚠️ `CategoriesPage.jsx:48` uses raw `c.imageUrl` **without** `assetUrl()` (unlike cards) — may break for relative paths.

### Form validation
- Phone: `/^[6-9]\d{9}$/` (Indian mobile) enforced in `LoginPopup.jsx:11,51` and `LoginPage.jsx`. Address forms validate required fields inline. Mostly local; no shared schema library.

### Error / empty / loading states
- Shared `ErrorCard`, `EmptyState`, `Skeleton`, `ProductGridSkeleton`; a `state` machine (`loading|ready|error|empty`) is a repeated pattern across pages. `ErrorBoundary.jsx` catches render errors (logs message + componentStack only). `ConnectivityBanner.jsx` distinguishes `cause==='browser'` vs API-unreachable.

### Accessibility
- Strengths: global `:focus-visible` ring (`index.css:77`), reduced-motion handling in CSS + `animate.jsx`, `aria-label`s on icon buttons, `role="combobox"`/`role="radiogroup"`/`aria-modal` on several widgets.
- Gaps: `<Modal>` has no focus trap/restore (`ui.jsx:402-438`); `LoginPopup`/`CartDrawer`/`LocationSheet` lock scroll + Escape but do not move/restore focus; carousel dots are labelled but the carousel itself is not a live region.

### Tests
Unit (`apps/customer-web/tests/unit/`, vitest + jsdom; `tests/setup.js` provides Storage + `Request` shims):
`App.test.jsx`, `apiCache.test.js`, `AddressesPage.test.jsx`, `CheckoutAddress.test.jsx`, `LocationPage.test.jsx`, `LocationSheet.test.jsx`, `LoginPopup.test.jsx`, `MapPicker.test.jsx`, `SupportPage.test.jsx`, `addresses.test.js`, `browseOutlet.test.js`, `geo.test.js`, `geocode.test.js`, `guestCart.test.js`, `joinAddr.test.js` — i.e. coverage is concentrated on **location/address/geocode/cart-guest** plus a few component smokes.

E2E (`apps/customer-web/e2e/`, Playwright, disposable stack via `scripts/e2e.sh`; helpers enforce `env="e2e"`):
`auth.spec.js`, `checkout.spec.js`, `discovery.spec.js`, `journey.spec.js`, `offline.spec.js`, `security.spec.js`; `global-setup.js`; `helpers/{api,customer,otp,env,fixtures,admin}.js`.
⚠️ `helpers/customer.js` documents that the committed login UI **cannot submit an E.164 phone** ("see defect report") and works around it with a page-eval — E2E login does not exercise the shipped `LoginPage`/`LoginPopup` input path.

---

## 4. Top issues (prioritized)

1. **Legal pages are drafts / placeholder content** — `src/content/legal.js` marks every policy DRAFT, contains `[BRACKETS]` for unconfirmed business details, and sets `LAST_UPDATED='30 November 2026'` (future). Shipping these publicly is a content/compliance risk. File: `src/content/legal.js`, `src/pages/LegalPage.jsx`. *(High)*
2. **Duplicate profile surfaces** — `src/pages/ProfilePage.jsx` and `src/pages/AccountPage.jsx` duplicate `Section`/`Card` helpers and overlapping link sets; served at `/profile`, `/account`, and `/profile/edit`. Users see drifting content across "profile" URLs. *(High)*
3. **Route duplication & nav asymmetry** — six pages served from two routes each (`router.jsx:60-77`); `LocationSheet.jsx`/`ProfileMenu.jsx:10` link to `/account/addresses` while the router sibling is `/profile/addresses`. File: `src/app/router.jsx`, `src/components/ProfileMenu.jsx`, `src/components/LocationSheet.jsx`. *(Medium–High)*
4. **`Modal` has no focus trap / focus restore** — `src/components/ui.jsx:402-438` (used for delete-account confirm in `AddressesPage.jsx`). Keyboard/screen-reader users can tab behind the dialog. *(Medium–High, a11y)*
5. **Dead `loading` in cart context** — `src/lib/cart.jsx:18,208,211` (`setLoading` never called). Misleading API; any future consumer would always see `false`. *(Medium)*
6. **Dead exports** — `getAccessToken` (`src/lib/api.js:10-12`), `parseError` (`:27-34`), `OutletBanner` (`src/components/Layout.jsx:289-297`), `wrap` helper (`src/app/router.jsx:39-43`). *(Low–Medium)*
7. **Broken image path** — `CategoriesPage.jsx:48` uses `c.imageUrl` raw, unlike every other `<img>` which goes through `assetUrl()` (`format.js`). Relative/asset-relative URLs will 404. *(Medium)*
8. **Env default mismatch** — code default `http://localhost:8080/api/v1` (`src/constants/config.js:2`) vs example/docs `:8082` (`.env.example:4`); local runs without `.env.local` silently target the wrong port. *(Medium)*
9. **E2E bypasses the real login UI** — `e2e/helpers/customer.js` recognises that the shipped login cannot submit E.164 and uses a page-eval workaround, so the auth spec does not verify the production OTP input path. *(Medium)*
10. **Duplicate OTP implementations** — `src/pages/LoginPage.jsx` and `src/components/LoginPopup.jsx` re-implement the same SMS OTP flow; behaviour can drift. *(Low–Medium)*
11. **No test coverage for core commerce** — no unit/E2E for `api.js` refresh/cache edge cases, `cart.jsx` overlay merge, `products.js`/outlet resolution, or the checkout idempotency quote-body logic (only address/geo/guest-cart suites exist). *(Medium)*
12. **`location.preferences` optimistic `PATCH`** — `NotificationPrefsPage.jsx` toggles local state and `PATCH`es the whole object on save; a failed save keeps the stale server copy with no per-field rollback. *(Low)*

---

## 5. Evidence — files inspected

App root: `apps/customer-web/`

- **Config/entry:** `package.json`, `vite.config.js`, `playwright.config.js`, `index.html`, `.env.example`, `AGENTS.md`, `src/main.jsx`, `src/app/App.jsx`, `src/app/providers.jsx`, `src/app/router.jsx`, `src/constants/config.js`, `src/styles/index.css`, `src/content/legal.js`
- **Components:** `ui.jsx`, `animate.jsx`, `BotanicalArt.jsx`, `BannerCarousel.jsx`, `ProductRail.jsx`, `MobileChrome.jsx`, `ProfileMenu.jsx`, `Layout.jsx`, `CartDrawer.jsx`, `LocationSheet.jsx`, `MapPicker.jsx`, `LoginPopup.jsx`, `RazorpayCheckout.jsx`, `ConnectivityBanner.jsx`, `ErrorBoundary.jsx`
- **Pages (all 25):** `HomePage.jsx`, `LocationPage.jsx`, `CategoriesPage.jsx`, `CategoryPage.jsx`, `ProductsPage.jsx`, `ProductDetailPage.jsx`, `CartPage.jsx`, `MigrationPage.jsx`, `CheckoutPage.jsx`, `OrderConfirmedPage.jsx`, `OrderDetailPage.jsx`, `OrdersPage.jsx`, `AccountPage.jsx`, `ProfilePage.jsx`, `DeleteAccountPage.jsx`, `SuggestPage.jsx`, `NotificationPrefsPage.jsx`, `NotificationsPage.jsx`, `WishlistPage.jsx`, `AddressesPage.jsx`, `SupportPage.jsx`, `LoginPage.jsx`, `VerifyEmailPage.jsx`, `FeedbackPage.jsx`, `LegalPage.jsx`
- **Lib:** `api.js`, `auth.jsx`, `cart.jsx`, `guestCart.js`, `offlineCart.js`, `pendingPayment.js`, `products.js`, `storeStatus.js`, `connectivity.js`, `toast.jsx`, `locationSheet.jsx`, `cartDrawer.jsx`, `loginModal.jsx`, `format.js`, `addresses.js`, `geo.js`, `geocode.js`, `mapConfig.js`, `browseOutlet.js`
- **Unit tests:** `tests/setup.js`, `tests/unit/{App,AddressesPage,CheckoutAddress,LocationPage,LocationSheet,LoginPopup,MapPicker,SupportPage}.test.jsx`, `tests/unit/{apiCache,addresses,browseOutlet,geo,geocode,guestCart,joinAddr}.test.js`
- **E2E:** `e2e/{auth,checkout,discovery,journey,offline,security}.spec.js`, `e2e/global-setup.js`, `e2e/helpers/{api,customer,otp,env,fixtures,admin}.js`
- **Template reference:** `docs/frontend-transformation/mobile-audit.md`
