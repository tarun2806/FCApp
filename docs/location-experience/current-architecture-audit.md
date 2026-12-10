# Current Architecture Audit — Customer Location Experience

**Audit date:** 2026-12-09
**Repo:** `https://github.com/tarun2806/FCApp` · branch `main` @ `e1e7012` (7 commits ahead of origin)
**Note:** The working tree contains substantial **uncommitted changes** (backend hardening, dispatch adapters, V0035/V0036 migrations, audit package). All were preserved untouched during this audit.

This document is the Phase 0 baseline. Sections 1–4 are evidence-backed; the backend section is appended from the backend audit.

---

## 1. Repository layout

| Area | Path | Stack |
|---|---|---|
| Customer frontend | `apps/customer-web` | React 19.3, Vite 6, React Router 7 (data router), Tailwind 4, **Context-only state**, Leaflet 1.9.4, Vitest 4 + RTL, Playwright |
| Admin frontend | `apps/admin-web` | React 19.3, Vite 6, React Router 7, Tailwind 4, Leaflet 1.9.4, Vitest + Playwright |
| Backend | `backend` | Java / Spring Boot, MySQL, Flyway, Maven (`mvn test`) |
| Docs | `docs/` | architecture, audits (incl. `docs/audit/full-system-audit/09-outlet-delivery-audit.md`), api, database |
| E2E harness | `scripts/e2e.sh` | disposable MySQL :3308 + backend :18082 + customer :5199 + admin :5298 |

No `docs/location-experience/` existed before this work (now created by this effort).

## 2. Customer frontend — current location implementation

### 2.1 Entry points (two competing conventions)
- **Header pills open a modal:** `src/components/Layout.jsx` (desktop lines 77–80, mobile-menu lines 144–146, banner 157–164) and `src/components/MobileChrome.jsx` (49–53) call `useLocationSheet().openLocation()`.
- **Other surfaces navigate to `/location`:** `HomePage.jsx` 150–158, `CartPage.jsx` 79–82, `CartDrawer.jsx` 114, `ui.jsx OutletStatusNotice` 473–485.
- **Header shows the outlet name first**, not the street address (`outletName || label`), so the "Delivering to — <address>" pattern required by the brief is not present.

### 2.2 Location selection surfaces
- **Modal:** `src/components/LocationSheet.jsx` + `src/lib/locationSheet.jsx`. Auto-prompts once per session on `/` (`f2c.locationPrompted`). Features: current location (permission-aware `lib/geo.js`), share-to-friend (navigator.share / clipboard link), saved addresses (top 3, select → `POST /store-discovery {addressId}`), inline `MapPicker` select-on-map, "Search" → navigates to `/location`. `applyDiscovery()` sets `{storeId, outletName, label, addressId, latitude, longitude, pincode}` + `cart.refreshContext()`.
- **Page:** `src/pages/LocationPage.jsx` (route `/location`), 3 tabs: map (MapPicker → discovery), GPS (raw `navigator.geolocation`, **not** the permission-aware wrapper), manual entry (authed → `POST /addresses` with label forced `'Home'` → discovery by addressId; guest → geocode → discovery by coords/pincode). Result card shows serviceable outlets (distance/ETA/fee/recommended), unavailable outlets with reasons, or "We don't deliver yet" + notify form.

### 2.3 Address CRUD
- `src/pages/AddressesPage.jsx` (routes `/profile/addresses` + `/account/addresses`, both `RequireAuth`): fields label(Home/Work/Other)/contactName/contactPhone/pincode/line1/line2/landmark/area/city/state; best-effort `geocodeAddress()` at save; **no map picker, no lat/lng display, no GPS, no inline field validation** (HTML `required` + toast only). Endpoints: `GET/POST /addresses`, `PUT/DELETE /addresses/{id}`, `POST /addresses/{id}/default`.
- `src/pages/CheckoutPage.jsx` inline mini-form (136–165): **subset of fields, no geocoding → sends no coordinates**; preselects `isDefault ?? first` and **ignores the globally selected `f2c.addressId`**.

### 2.4 Map picker
- `src/components/MapPicker.jsx`: **Leaflet** + hardcoded `https://tile.openstreetmap.org/{z}/{x}/{y}.png` (OSM public raster — production policy risk), default center **Bengaluru 12.9716,77.5946 zoom 13** (fallback only for initial view), `L.divIcon` teardrop pin, click/drag → `reverseNominatim()` with **raw-coordinates string fallback** that leaks into `form.line1`/label. Search box: 450 ms debounce → `searchNominatim()`. Confirm emits `{latitude, longitude, address}` (contract asserted by `tests/unit/MapPicker.test.jsx`).

### 2.5 Geocoding (frontend)
- `src/lib/geocode.js`: **hardcoded `https://nominatim.openstreetmap.org`** — no env var, no key, no backend proxy, no User-Agent/email param. Functions: `searchNominatim`, `reverseNominatim`, `resultLabel`, `addressQuery`/`candidateQueries` (progressive fallback), `geocodeAddress` (returns `null` on failure — never fabricates coordinates).
- **Repo-wide: no `VITE_MAP_*`, no provider keys anywhere.** Only env vars: `VITE_APP_NAME`, `VITE_API_BASE_URL`.

### 2.6 State & persistence
- `src/lib/auth.jsx` (AuthProvider) owns `location` + `addressId`; storage keys: `f2c.location` (localStorage: storeId, outletName, label, addressId, latitude, longitude, pincode), `f2c.addressId`, `f2c.browseOutlet` (sessionStorage), `f2c.locationPrompted`, plus cart keys.
- **Outlet revalidation exists:** `src/lib/browseOutlet.js` re-runs `POST /store-discovery` on product/home loads, treats saved storeId as a hint only, keeps explicit choice while it serves, else recommended-online → nearest offline, and writes corrections back via `locationSyncPatch()`. Browse-only fallback `firstActiveStore()` (`GET /stores` + product probe) never sets delivery location.

### 2.7 API client
- `src/lib/api.js`: `fetch` wrapper, `credentials:'include'`, in-memory access token + `Authorization: Bearer`, single-flight 401→`POST /auth/refresh`→retry-once, `ApiError{status,code,message,details}`, `OFFLINE` on network failure, 30 s `AbortSignal.timeout`, localStorage read-cache for catalog GETs (note: `store-discovery` cache regex is dead config — discovery is always POST).

### 2.8 Serviceability calls (frontend)
Single source of truth: **`POST /store-discovery`** with exactly one of `{latitude,longitude} | {addressId} | {pincode}` → `{serviceable, recommendedStoreId, outlets[…], unavailableOutlets[…], location{latitude,longitude}}`. Also `POST /checkout/quote {addressId,…}`, `PUT /cart/context` (guest `{storeId}` / authed `{addressId}`), `GET /stores/{id}` status. **No polygon/zone endpoint is called client-side** — geometry evaluation is server-side.

### 2.9 Existing tests (location-relevant)
Unit (Vitest, `npm test` in `apps/customer-web`): `LocationSheet.test.jsx`, `MapPicker.test.jsx`, `geocode.test.js`, `geo.test.js`, `addresses.test.js`, `browseOutlet.test.js`. E2E (Playwright, `npm run test:e2e`): `discovery.spec.js`, `checkout.spec.js`, `journey.spec.js`, `offline.spec.js`, `security.spec.js`.
**Untested:** `LocationPage`, `AddressesPage`, checkout address UI, auth location persistence.

## 3. Admin frontend — location tooling (existing, reusable)

- **Outlet coordinates:** `src/pages/StoresPage.jsx` (create-outlet lat/lng + radius), `src/pages/StoreDetailPage.jsx` (`confirmLocation` POST, radius edit, `OutletLocationPicker` at line 343), `src/components/OutletLocationPicker.jsx` (Leaflet modal, draggable pin, Nominatim search with typed `GeocodeError` fallbacks, manual pick never blocked).
- **Delivery zones:** `src/pages/DeliveryAreasPage.jsx` (route `/delivery-areas`): GeoJSON polygon vertex drawing, point-in-zone test `POST … {latitude, longitude}`, active zones **replace radius/pincode fallback**, warns when outlet location unconfirmed. `src/components/DeliveryZoneMap.jsx` (Leaflet, OSM tiles, store marker, test-point mode).
- **Service areas:** `src/components/ServiceAreasPanel.jsx` → `GET/POST /admin/stores/:id/service-areas` (`name, pincode, latitude, longitude, radiusKm, active`; "pincode OR lat/lng pair" validation).
- Admin also has its **own Nominatim client** `src/lib/geocode.js` — a third duplicate geocoding implementation.

## 4. Screenshots & docs conventions
- Screenshots live in `docs/audits/screenshots/` (`<page>-<W>x<H>.png` + `responsive-matrix.json`) and `docs/audits/baseline/screenshots/{customer-desktop,customer-mobile,admin-*}/`.
- Prior art: `docs/audit/full-system-audit/09-outlet-delivery-audit.md`, `docs/architecture/customer-experience-redesign.md`, `docs/audits/outlet-configuration-report.md`, `docs/database/database-design.md`.

---

## 5. Backend architecture & API contracts (evidence)

### 5.1 Address model — `backend/src/main/java/com/farmers2customers/user/`
- `entity/Address.java` → table `addresses` (`V0001__identity_and_access.sql` L83–105): `id`, `userId` (raw FK, cascade delete), `label` ≤50, `contactName` NOT NULL ≤150, `contactPhone` NOT NULL ≤20, `line1` NOT NULL, `line2`, `landmark`, `area`, `city` NOT NULL, `state` NOT NULL, `pincode` NOT NULL ≤10, **`latitude`/`longitude` `decimal(10,7)` (lat-first convention, nullable)**, `isDefault`, `deletedAt` (soft delete), `createdAt`/`updatedAt`.
- **No dedicated address-type column** — `label` plays that role (frontend uses Home/Work/Other; Hotel is representable as free-text label ≤50 → **no migration needed for Phase 3**).
- Recipient data already modeled: `contactName` + `contactPhone` (= Myself / Someone Else target).
- **Coordinate convention:** API + DB = separate `latitude`/`longitude` (lat-first); GeoJSON `delivery_zones.boundary_json` and MySQL `POINT` = **`[lng, lat]`** (`PolygonGeometry.java` enforces `[longitude, latitude]`, closed single ring, no holes).
- Repository `AddressRepository`: user-scoped finders, `clearDefault` mutating query, `countByUserIdAndDeletedAtIsNull`.

### 5.2 Address APIs — `user/controller/UserController.java` (`/api/v1`, authenticated)
| Method | Path | Request → Response | Notes |
|---|---|---|---|
| GET | `/addresses` | → `{"content":[AddressResponse]}` | default-first |
| POST | `/addresses` | `AddressInput` → 201 `AddressResponse` | first address auto-default; dedupe returns existing row (`matchedExisting=true`) |
| GET | `/addresses/{id}` | → `AddressResponse` | 404 if not owned (never 403 — no ID enumeration) |
| PUT | `/addresses/{id}` | `AddressInput` → `AddressResponse` | 409 on duplicate |
| DELETE | `/addresses/{id}` | → 204 | soft delete + cart `reassignAddress(id,null)` |
| POST | `/addresses/{id}/default` | → `AddressResponse` | single-default invariant |

- `AddressInput` has **no jakarta validation annotations**; service (`user/service/AddressService.java`) validates only pincode `\d{6}` → 400 `VALIDATION_ERROR`. **No lat/lng range validation, no required-field checks** (gap → Phase 6).
- Dedupe: pincode match + (text key match ∧ haversine ≤0.25 km) OR (line1/line2/area match ∧ ≤0.05 km); per-user pessimistic lock; label collisions auto-numbered ("Home 2").
- `AddressService.requireOwned()` is the ownership gate used by discovery, cart context, checkout.
- Admin: `POST /api/v1/admin/users/{userId}/addresses/dedupe?dryRun` (SUPER_ADMIN only).
- `docs/api/api-contract.md:69` claims server-side geocoding "when absent" — **not implemented anywhere in backend** (documented as a gap; clients geocode).

### 5.3 Customer profile
`user/entity/User.java`: `fullName` ≤150, `phone` unique (OTP login identity), optional `email`. `ProfileUpdateRequest` = (fullName, email, marketingConsent) — phone not profile-editable. Enough to auto-fill "Myself".

### 5.4 Store/outlet model — `store/entity/Store.java`
`code`, `name`, `status DRAFT|ACTIVE|PAUSED|CLOSED|INACTIVE`, address fields, `latitude/longitude decimal(10,7)`, **`locationConfirmed` (+at/by)** — only admin map-confirm makes coords trusted, **`acceptsOrders`**, `offlineReason/Until`. **No radius column on `stores`** — radius lives in `store_settings.delivery_radius_km` / `store_service_areas.radius_km`.

### 5.5 Serviceability & outlet discovery — `serviceability/` package (single source of truth)
- **Endpoints:** `POST /api/v1/store-discovery` (permitAll), `GET /api/v1/serviceability?lat=&lng=` (permitAll), `GET /api/v1/serviceability/address/{id}` (authenticated).
- **Input rule:** exactly one of `{lat+lng} | {addressId} | {pincode}` → else 400. `addressId` → `requireOwned` (404 foreign).
- **Coverage precedence per outlet** (`StoreDiscoveryService.coverage`, L133–184):
  1. Active `delivery_zones` polygons for the outlet → if **any exist, they win absolutely**: only polygon containment counts; radius and pincode are disabled for that outlet.
  2. Else radius (`store_settings.delivery_radius_km` → active `store_service_areas.radius_km` → if neither set, **any distance qualifies**), requires `store.locationConfirmed == true` (provisional coords never qualify).
  3. Else pincode equality against active `store_service_areas.pincode` (only when outlet has no active zones).
- **Eligibility** (`blockedReason`): `status != ACTIVE` → "Outlet is {status}"; `!acceptsOrders` → offline reason + expected back; `openNow == false` → closed; `openNow == null` (hours unconfigured) → still eligible.
- **Ranking:** `distanceKm` asc → `deliveryFee` asc → `storeId` asc; `recommendedStoreId` = rank 1; zone priority never affects outlet ordering (only which overlapping zone is credited within one outlet).
- Admin zone preview: `POST .../preview` reuses same coverage code; `DeliveryZoneService.check()` point-in-zone test; `StoreManagementService.confirmLocation()` range-validates + cascades coords to first service area.

### 5.6 Zones / GeoJSON / spatial
- `delivery_zones` (`V0028`): `boundary_json JSON`, `priority`, `is_active`, CHECK `boundary_type='POLYGON'`.
- `store/geo/PolygonGeometry.java`: parses/validates single-ring closed `[lng,lat]` GeoJSON, ray-casting `contains(lng,lat)`.
- `V0035` (uncommitted worktree): `store_service_areas.polygon GEOMETRY SRID 4326` + spatial index + native `ST_Contains` queries — **currently only referenced by tests; `delivery_zones` JSON remains authoritative** (per V0035's own header comment).

### 5.7 Geocoding in backend
**None.** Only `RestClient` users are Razorpay + MSG91. No `f2c.geo*` config, no provider keys. (→ Phase 5/6: introduce provider abstraction + `/geo/search`, `/geo/reverse` endpoints.)

### 5.8 Flyway
36 migrations `V0001`–`V0036` (latest `V0036__dispatch_roles_and_provider_priorities.sql`, uncommitted). Address/geo-relevant: `V0001` (addresses, lat/lng `decimal(10,7)`, `idx_addresses_user`), `V0002` (stores, service areas), `V0012` (`carts.address_id`), `V0028` (delivery zones), `V0033` (`idx_addresses_user_pincode`), `V0034` (store location confirmation), `V0035` (spatial index — dormant).
**No destructive change needed for the redesign**; optional index/`address_type` work must be additive (see database-changes.md).

### 5.9 Security
`common/security/SecurityConfig.java`: stateless JWT (RS256), permitAll includes `POST /store-discovery`, `GET /serviceability`, stores/products/cart/webhooks; **everything else (addresses, cart context, serviceability-by-address) → `authenticated()`**. Customer auth = phone OTP; principal `AppUserPrincipal(userId, userType, roles)`. Address access is ownership-scoped via `owned()`/`requireOwned()` → 404. Rate limiting only on `/auth/**` + guest cart (geo endpoints will need their own bucket).

### 5.10 Backend tests (all location-relevant, Testcontainers MySQL 8, `cd backend && mvn test`)
`AddressDedupIntegrationTest` (11), `CustomerDiscoveryCatalogIntegrationTest`, `ServiceAreaDiscoveryIntegrationTest` (7), `DeliveryZoneIntegrationTest` (24 — zone>radius>pincode, priority, offline, spatial index), `StoreLocationIntegrationTest` (11 — provisional vs confirmed), `OutletStatusDiscoveryIntegrationTest`, `OutletOperatingStatusIntegrationTest`, `DatabaseSchemaMigrationTest`, plus cart/checkout/auth tests touching addresses.

### 5.11 Config
`backend/src/main/resources/application.yml`: **no geo/map properties exist**. Existing patterns to follow: `f2c.*` namespaces fed by env (`F2C_*`). `server.port ${PORT:8080}`.

## 6. Gap summary (baseline → target)

| # | Gap | Evidence |
|---|---|---|
| G1 | Header shows outlet name, not "Delivering to — address" | `Layout.jsx` 77–80, `MobileChrome.jsx` 49–53 |
| G2 | Hardcoded public Nominatim + OSM tiles (policy + no provider abstraction) | `lib/geocode.js:1`, `MapPicker.jsx:38` |
| G3 | No env-configurable map/geocode provider | repo-wide grep: only `VITE_APP_NAME`, `VITE_API_BASE_URL` |
| G4 | `AddressesPage` has no map pin / coordinate visibility / GPS | `AddressesPage.jsx` |
| G5 | Checkout inline address form saves **no coordinates** and ignores globally selected address | `CheckoutPage.jsx` 41–90, 136–165 |
| G6 | Inconsistent GPS permission handling (3 implementations) | `LocationSheet` vs `LocationPage` vs `MapPicker` |
| G7 | Reverse-geocode failure leaks raw "lat, lng" into address text | `MapPicker.jsx` reverse fallback → `LocationPage.jsx:150` |
| G8 | Validation inconsistency (pincode/phone patterns; no inline errors) | `AddressesPage` vs `LocationPage` |
| G9 | Two entry-point conventions (modal vs `/location` page) | §2.1 |
| G10 | No address-type Hotel; no Myself/Someone-Else recipient flow; no share/edit/delete in location sheet | `AddressesPage.jsx`, `LocationSheet.jsx` |
| G11 | No test coverage for Location/Addresses/checkout address flows | §2.9 |
| G12 | Three duplicated geocode implementations (customer/admin/mobile) | `geocode.js` ×2, `mobile/MapPicker.js` |
| G13 | No backend geocoding at all; `api-contract.md:69` promises it | grep: no geo code/config in `backend/src/main` |
| G14 | `AddressInput` unvalidated (no lat/lng range, no required-field 400s) | `AddressInput.java`, `AddressService.validatePincode` only |
| G15 | No rate limiting on discovery/geo endpoints | `RateLimitFilter` buckets = auth + guest cart only |
| G16 | Checkout never re-validates serviceability (trusts `cart.storeId`) | `CheckoutService` L441–446 |
| G17 | V0035 spatial polygon column dormant (no write path) | `StoreServiceAreaRepository` referenced by tests only |
