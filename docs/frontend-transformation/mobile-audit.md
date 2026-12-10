# Mobile App — Source-Level Forensic Audit

Read-only audit of `apps/mobile` (Expo SDK ~58 / React Native 0.88, iOS + Android).
App under audit: **Farmers2Customers customer app**.
Repo root: `/Users/pc/Documents/Famers2Customers/F2C App`. All paths below are relative to repo root.
Every claim cites a file; nothing was modified.

---

## 1. Overview

### Entry point
- `apps/mobile/index.js` → `registerRootComponent(App)`; `main` is `index.js` (`apps/mobile/package.json:5`).
- `apps/mobile/src/app/App.js` composes providers: `SafeAreaProvider` → `AuthProvider` → `CartProvider` → `StatusBar` → `RootNavigator` (`src/app/App.js:8-18`). No error boundary, no global error/toast provider.

### Navigation
- `apps/mobile/src/navigation/RootNavigator.js`:
  - Root native stack (`RootNavigator`): `Main` (= Tabs), `Location`, `Login` (modal). Guest browse allowed; auth enforced by backend (`RootNavigator.js:184-196`).
  - 5 bottom tabs: Home, Categories, Cart, Orders, Profile (`RootNavigator.js:124-129`).
  - Per-tab nested native stacks: `HomeStack` (`HomeMain`,`Product`,`CategoryProducts`,`Location`), `CategoriesStack`, `CartStack` (+`Migration` modal, `Checkout`, `OrderConfirmed`), `OrdersStack` (+`OrderDetail`,`Product`), `ProfileStack` (+`Addresses`,`Wishlist`,`Notifications`,`Support`,`Login`) (`RootNavigator.js:60-110`).
  - Onboarding is an inline carousel (`OnboardingScreen`, `RootNavigator.js:133-160`) shown until `onboarded`; persisted via SecureStore key `f2c.onboarded`.
  - Global `ConnectivityBanner` overlay rendered above `NavigationContainer` (`RootNavigator.js:166-170,194`).
  - `navTheme` derives from `DefaultTheme` with `COLORS` (`RootNavigator.js:34-37`).

### Tech stack (`apps/mobile/package.json`)
- `expo ~58.1.0`, `react 19.3.0`, `react-native 0.88.1`.
- Navigation: `@react-navigation/native ^7.5.2`, `native-stack ^7.21.1`, `bottom-tabs ^7.22.0`, `react-native-screens ^4.30.1`, `react-native-safe-area-context ^5.11.1`.
- Native/infra: `expo-secure-store`, `expo-location`, `expo-image` (installed, **unused — see §6**), `expo-status-bar`, `@react-native-async-storage/async-storage 2.2.0`, `react-native-maps 1.29.11`, `react-native-razorpay ^3.0.0`.
- Scripts: `start` (`expo start`), `export:android`, `test` (`node --test src/lib/__tests__/*.test.js`). No lint/typecheck/unit-component script.

### Expo config (`apps/mobile/app.json`)
- name `Farmers2Customers`, slug `farmers2customers`, `orientation: portrait`, `userInterfaceStyle: light`.
- Plugins: `expo-secure-store`, `expo-image`, `expo-location` (permission string). No `expo-location` background, no `expo-notifications` plugin despite a Notifications screen.
- `ios.supportsTablet: true`; Android adaptive icon set. **No bundle identifiers, no `android.package`/`ios.bundleIdentifier`, no `eas` block** → not release-ready config.

### Env (`apps/mobile/constants/config.js`, `.env.example`)
- `API_BASE_URL` from `EXPO_PUBLIC_API_BASE_URL`; dev default `http://localhost:8082/api/v1`; production **must** set it explicitly and local hosts are rejected (`config.js:18-38`). `assertApiConfig()` warns only once.
- `EXPO_PUBLIC_APP_NAME` optional. No map/geocoding provider env var (see §4).

---

## 2. Screen inventory

Mapping to routes in `src/navigation/RootNavigator.js`. 19 screen files enumerated.

| Screen | Navigator route | Source file | Current quality | Issues | Proposed changes |
|---|---|---|---|---|---|
| Home | `HomeMain` (HomeStack) | `src/screens/HomeScreen.js` | **Needs work** | Uses `<ProductImage>` at `HomeScreen.js:106` but `ProductImage` is **not imported** (`import` at `HomeScreen.js:9` omits it) → `ReferenceError` when any banner has `imageUrl`. Banners also rendered via nested horizontal `FlatList` inside a `FlatList` header. | Import `ProductImage` (from `../components/ui`); extract header/banner components. |
| Categories | `CategoriesMain` | `src/screens/CategoriesScreen.js` | Good | Fake delay before refresh (`setTimeout 400`, `:28`); child sub-chips are nested `Pressable` inside a parent `Pressable`. | Drop artificial delay; make child press explicit. |
| Category Products | `CategoryProducts` (Home/Categories stack) | `src/screens/CategoryProductsScreen.js` | Good | Imports `useAddToCart` but never uses it (`:7`). Pagination via dedupe Map (`:32-38`). `total` may be `undefined` → `{total} items` prints "undefined" (`:44`). | Remove dead import; hide count when `total == null`. |
| Product | `Product` (all stacks) | `src/screens/ProductScreen.js` | Good | Single image only (no gallery); uses RN `Image` not `expo-image` (`:95`); wishlist state not hydrated from server on load (always starts `false`, `:25`). | Use `expo-image`; read initial wishlist state. |
| Cart | `CartMain` | `src/screens/CartScreen.js` | Good | Rich offline/pending/blocked banners. `Subtotal` coupon discount applied client-side for estimate (`:141`) — display only. | — |
| Migration | `Migration` (modal) | `src/screens/MigrationScreen.js` | Good | Solid preview→confirm→cancel contract with 409 handling (`:57-59`). | — |
| Checkout | `Checkout` | `src/screens/CheckoutScreen.js` | **Good (complex)** | Strong idempotency/recovery design (`:91-210`). **No `KeyboardAvoidingView`** on the `ScrollView` (`:273`) → iOS keyboard can hide the place-order button/inputs. Requires auth (`:263`); guests cannot complete checkout. | Wrap in keyboard-avoiding view; expose guest checkout path if intended. |
| Order Confirmed | `OrderConfirmed` | `src/screens/OrderConfirmedScreen.js` | **Strong** | Polls authoritative status, retires idempotency record on terminal state (`:44-62`). | — |
| Orders | `OrdersMain` | `src/screens/OrdersScreen.js` | Good | Status filter chips; tolerant field extraction (`:58-59`). | — |
| Order Detail | `OrderDetail` | `src/screens/OrderDetailScreen.js` | Good | Timeline, reorder, cancel, resume payment. `CANCELABLE` only `PLACED` (`:12`). | — |
| Profile | `ProfileMain` | `src/screens/ProfileScreen.js` | Good | Guest and authed variants. "Edit profile" links to Login (`:71`) — no real profile editor. | Build an edit-profile screen or relabel. |
| Addresses | `Addresses` | `src/screens/AddressesScreen.js` | Good | Inline add/edit form; no map/geocode capture (see §4). | Add geocode-backed address entry (parity). |
| Wishlist | `Wishlist` | `src/screens/WishlistScreen.js` | Good | Move-to-cart + remove; no image (emoji thumb). | — |
| Notifications | `Notifications` | `src/screens/NotificationsScreen.js` | Good | Inbox with read state; unread toggle. | — |
| Support | `Support` | `src/screens/SupportScreen.js` | Good | Ticket list + create form. Uses raw `TextInput` instead of `Input` for subject/description (`:65-66`). | Use shared `Input`/`Field` sizes. |
| Login | `Login` (ProfileStack + root modal) | `src/screens/LoginScreen.js` | **Strong** | OTP flow with autofocus, backspace nav, resend timer, error state. Only screen using `SafeAreaView` + `KeyboardAvoidingView`. | Reuse its safe-area/keyboard patterns app-wide. |
| Location | `Location` (HomeStack + root) | `src/screens/LocationScreen.js` | **Needs work** | Public-Nominatim map + parity gaps (§4); guest manual submit ignores line1/area; hardcoded `city:'Bengaluru'`, no `state`. | See §4/§8. |
| Notification Prefs | **NOROUTE (orphan)** | `src/screens/NotificationPrefsScreen.js` | Good (unreachable) | File exists but is never imported/registered anywhere (`grep SuggestScreen|NotificationPrefsScreen` → only its own definition). Users cannot manage notification prefs. | Register in `ProfileStack` and link from Profile. |
| Suggest Product | **NOROUTE (orphan)** | `src/screens/SuggestScreen.js` | Good (unreachable) | Never imported/registered. Feature unreachable. | Register a route (e.g. ProfileStack) or remove. |

---

## 3. Design system

### Primitives & theme — `src/components/ui.jsx`
- Primitives: `Screen`, `Card`, `H1/H2/Muted`, `Badge` (6 tones), `availBadge`, `ProductImage`, `ProductCard`, `Stepper`, `PrimaryButton`, `SecondaryButton`, `Field`, `Input`, `EmptyState`, `ErrorState`, `Skeleton`, `ListSkeleton`, `Divider` (`ui.jsx:19-215`).
- Colors are centralized in `src/lib/format.js:46-55` (`COLORS`: brand `#1b7a43`, canvas, line, ink, soft/tone variants). Typography and spacing are **inline per-component**, not tokens — the only shared text styles are `h1/h2/muted/badgeText`.
- **Type scale inconsistency:** `H1` = 22/800 (`ui.jsx:223`), but `CategoriesScreen` title = 22/800 inline (`CategoriesScreen.js:65`), `NotificationPrefsScreen.h1` = 20/700 (`NotificationPrefsScreen.js:78`), `SuggestScreen.h1` = 20/700 (`SuggestScreen.js:94`), `CategoryProducts.h1` = 20/800 (`CategoryProductsScreen.js:91`). Same role, four different styles.
- **Spacing tokens absent:** paddings/margins are magic numbers scattered through screens (14/16/12/32/40).

### Touch targets & accessibility
- Good: buttons fix height 46 (`ui.jsx:243,245`), stepper buttons 36×36 (`ui.jsx:240`), `Input` height 44 (`ui.jsx:249`).
- Weak: category chips `catChip` and nested child chips can be < 44pt (`CategoriesScreen.js:71-74`); banner "Apply"/"Go" pressables are text-sized.
- `PrimaryButton`/`SecondaryButton` set `accessibilityRole="button"` (`ui.jsx:149,159`). **No `accessibilityLabel` anywhere** in `src/` (grep → 0 hits). Icon-only controls (wishlist heart `ProductScreen.js:161-163`, banner retry) are unlabeled; most imagery is emoji, not accessible.

### Safe area
- Only `LoginScreen` uses `SafeAreaView` (`LoginScreen.js:3,78`). No screen uses `useSafeAreaInsets` (grep → 0). Content screens rely on native headers or raw padding (`{ padding: 14 }`). Tabs set a fixed `tabBarStyle.height: 60, paddingBottom: 8` (`RootNavigator.js:120`) — no inset math, so the bar can sit under a home indicator.

### Native feel
- Custom bottom tab bar with emoji/Ionicons and a bespoke badge (`RootNavigator.js:47-54,120-123`).
- `expo-image` is a dependency and an app.json plugin but is **never imported** (grep → 0); all imagery is RN `Image`/`ProductImage` (`ui.jsx:72-78`, `ProductScreen.js:95,172`). No blurhash/placeholder/transition, no disk cache tuning.

---

## 4. Location parity vs customer web

Customer web routes all geocoding through the **backend proxy** and explicitly avoids public Nominatim; mobile does the opposite.

### Web (reference)
- `apps/customer-web/src/lib/geocode.js:1-25` calls `api('/geo/search')` and `api('/geo/reverse')`; comment (`:9-11`): *"The public Nominatim endpoint is deliberately NOT used: its policy forbids autocomplete-style traffic."*
- `apps/customer-web/src/components/MapPicker.jsx` renders MapLibre GL with env-swappable tiles (`mapConfig.js:10-11`); search/reverse go through `searchAddresses`/`reverseGeocode` (`MapPicker.jsx:5,104,133`).
- Backend endpoints exist and are public: `backend/.../geo/controller/GeoController.java` (`/api/v1/geo/search`, `/api/v1/geo/reverse`), with provider abstraction `google | photon | disabled` (`GeoProvider.java`, `GoogleGeoProvider.java`, `PhotonGeoProvider.java`).
- Web manual address is geocoded before discovery: `LocationPage.jsx:208` `const geo = await geocodeAddress(form)`; `geocode.js:54-100` builds ordered fallback queries (`candidateQueries`) and never fabricates coordinates.
- Web address form has `line1, line2, landmark, area, city, state, pincode` (`AddressesPage.jsx:13`).

### Mobile (this app)
- **Direct public Nominatim dependency:** `src/components/MapPicker.js:9` `const NOMINATIM = 'https://nominatim.openstreetmap.org'`; `searchNominatim()` fetches `${NOMINATIM}/search?...` directly at `MapPicker.js:11-16`, called from the debounced search effect `MapPicker.js:63-66`. **No backend `/geo/*` call anywhere in mobile** (grep for `geo/search`/`geo/reverse` → none). This bypasses the documented policy and the backend provider/quota abstraction.
- **Fixed Bengaluru fallback:** `MapPicker.js:8` `const BENGALURU = { latitude: 12.9716, longitude: 77.5946, ... }`, used as `initialRegion={point || BENGALURU}` (`MapPicker.js:118`). Same coordinate literal as web `mapConfig.js:17`, but Android/Expo delivers it unconditionally.
- **Reverse geocode uses the device geocoder, not the backend:** `MapPicker.js:42` `Location.reverseGeocodeAsync(...)` (expo-location). Results/format differ from `/geo/reverse`, and no `resolved:false` contract.
- **Manual address is not geocoded:** `LocationScreen.js:65-76` `submitManual` either POSTs the raw form (`:68`) or, for guests, `runDiscovery({ pincode: form.pincode })` (`:75`) — line1/area are dropped for guests and no coordinates are ever derived. Web sends geocoded coordinates.
- **Form parity gaps:** `LocationScreen.js:21` form = `{ line1, area, city:'Bengaluru', pincode, contactName, contactPhone }` — **no `state`, no `line2`, no `landmark`**. `AddressesScreen.js:10` EMPTY *does* include `state:'Karnataka'` but still no `line2`/`landmark`. Customer-web has all four fields.
- **No address autocomplete** in the manual tab (web has a suggestion list via `LocationPage.jsx:172-177`).
- No map/geocoding provider abstraction or env seam on mobile (`mapConfig` equivalent absent; only `NOMINATIM`/`BENGALURU` constants).

Net: mobile is **not at parity** with web for location — it uses an unpolicied public geocoder, a hardcoded region, device-side reverse geocoding, no manual-address coordinate resolution, and a reduced address schema.

---

## 5. Subsystems (`src/lib/`)

| Module | Role | Assessment |
|---|---|---|
| `api.js` | Fetch client, Bearer auth, single-flight `tryRefresh`, AsyncStorage read-cache for public GETs, `newIdempotencyKey`. | Solid. 401 → one refresh + retry; `ApiError(0,'OFFLINE')` on network failure (`:126`). Cache regex `CACHEABLE_GET` (`:39-44`) with 15 min mutable / 24 h static TTL; entries >400 KB skipped (`:58`). Guest writes via `X-Guest-Token`. Single base URL only (no per-request/per-condition target). |
| `auth.jsx` | `AuthContext`; SecureStore session (`f2c.refreshToken`, location, addressId, onboarded). Access token memory-only. | Strong. Single-flight refresh on boot (`:41-47`); session-expired handler clears tokens (`:55-65`). Location & address persisted in SecureStore (not AsyncStorage). |
| `cart.jsx` | `CartContext`; guest token; offline overlay replay; merge-on-sign-in; AppState refresh. | Strong. Idempotent `set-quantity` replay (`:34-64`), network-only overlay (`:175-187`), guest merge (`:67-74`), foreground refresh (`:143-146`). |
| `offlineCart.js` | Overlay + snapshot store; `isNetworkError`. | Solid, dependency-injectable/pure-ish. `isNetworkError` covers `TypeError`/`AbortError`/`OFFLINE`/status 0 (`:84-87`). |
| `guestCart.js` | AsyncStorage guest UUID capability token. | Good; note UUID uses `Math.random()` (not crypto). |
| `payments.js` | `verifyRazorpayPayment` → `/payments/razorpay/verify`. | Thin; correct (server verifies signature). |
| `razorpay.js` | Native wrapper; `isRazorpayAvailable()` proves native module presence; maps errors to `PAYMENT_CANCELLED/FAILED/UNAVAILABLE`. | Strong; correctly guards Expo Go (`:31-47`). |
| `checkoutKey.js` | Pure fingerprint/`decideKey`/`isRetryablePlaceError` (CommonJS for node tests). | Good, unit-tested. |
| `connectivity.js` | `useConnectivity` API-probe every 30 s + AppState + 1.5 s kick. | Adequate; probe hits `/categories` (real network cost). |
| `format.js` | `money`, `qty`, date fns, status/avail label maps, `COLORS`. | Good; label maps are the single source of truth. |
| `products.js` | `resolveStoreId` (web-parity discovery), `useOutletProducts`, `useAddToCart`. | Strong; mirrors customer-web `browseOutlet.js` logic incl. offline-surrogate ordering (`:63-77`). |
| `storeStatus.js` | `useStoreStatus` + `outletBlockedReason`. | Good. |

**Caching/offline summary:** read-cache applies only to `auth:false` catalogue GETs; cart has an overlay + snapshot; connectivity is API-probe based. Checkout always revalidates server-side (`api.js:37-38`). **Error contract** is consistently `ApiError{status, code, message, details}`; network → `ApiError(0,'OFFLINE')`; screens surface `e.message`.

---

## 6. Cross-cutting concerns

- **Navigation patterns:** Native stack + bottom tabs; per-tab stacks duplicate `Product`/`CategoryProducts` route names (fine, isolated). Modals: `Migration` (presentation `modal`) and root `Login`. No deep-link/linking config (`NavigationContainer` has no `linking` prop).
- **Headers:** custom `screenOpts()` white header for inner screens (`RootNavigator.js:56-58`); main tab screens are `headerShown:false` and render their own in-body titles (Home hero, "Categories", "My orders", etc.).
- **Sheets/modals:** no bottom-sheet library; modals are native stack presentations. `CheckoutScreen`/`LoginScreen`/`MigrationScreen` are full screens.
- **Keyboard-aware forms:** only `LoginScreen` (`KeyboardAvoidingView`, `:79`). `CheckoutScreen` (`:273`), `SuggestScreen` (`:41`), `NotificationPrefsScreen` have inputs without keyboard avoidance → risk of obscured fields on iOS.
- **Image loading:** RN `Image` everywhere; `expo-image` installed + plugin-configured but unused; no placeholders/transitions.
- **Animations:** essentially none — only `mapRef.animateToRegion` (`MapPicker.js:76,88`); tab switching relies on defaults; no `LayoutAnimation`/Reanimated.
- **Accessibility:** roles on buttons only; no labels, no `accessible`, no reduced-motion handling (web has `prefersReducedMotion`). Emoji used as icons.
- **iOS/Android compat:** `KeyboardAvoidingView` behavior gated to iOS (`LoginScreen.js:79`); `KeyboardAvoidingView` uses default for Android. Fixed tab-bar height/no insets. Android is the `export` target. No `android.package`/iOS bundle id in `app.json`.

---

## 7. Tests

`apps/mobile/src/lib/__tests__/` (run via `node --test`):

| File | Coverage |
|---|---|
| `checkoutKey.test.js` | Fingerprint stability, item-order invariance, forced new key on any input change, corrupt-record discard, retryable vs 4xx `isRetryablePlaceError` (`checkoutKey.test.js:17-70`). |
| `config.test.js` | `resolveApiBaseUrl` dev default, trailing-slash trim, production requires explicit URL, rejects local/dev hosts, accepts https, invalid URL throws (`config.test.js:6-34`). |

**Coverage gaps:** only 2 pure-logic suites. No tests for `api.js`, `cart.jsx`/`offlineCart.js`, `products.js`/`resolveStoreId`, `connectivity.js`, `storeStatus.js`, `razorpay.js`/`payments.js`. No component/screen/render tests at all. No snapshot or E2E. `package.json` has no lint/typecheck script.

---

## 8. Top issues (prioritized)

1. **Crash on Home banners** — `HomeScreen.js:106` renders `<ProductImage>` but never imports it (`HomeScreen.js:9`). Any banner with `imageUrl` throws a `ReferenceError`, blanking the Home list header. *(High)*
2. **Mobile uses public Nominatim directly, bypassing the backend geocoder** — `MapPicker.js:9,11-16,63-66`. Violates the documented policy (`customer-web/src/lib/geocode.js:9-11`) and the backend `/geo/search`+`/geo/reverse` provider/quota abstraction (`backend/.../geo/controller/GeoController.java`). Download/quota/policy risk. *(High)*
3. **Hardcoded Bengaluru map fallback** — `MapPicker.js:8,118`. Non-Bengaluru users open a mis-centered map; no env seam. *(High)*
4. **Manual address never geocoded on mobile (parity gap)** — `LocationScreen.js:65-76`; guests drop `line1`/`area` and send `pincode` only (`:75`). Web geocodes via `geocodeAddress` (`LocationPage.jsx:208`). *(High)*
5. **Two unreachable screens** — `NotificationPrefsScreen.js` and `SuggestScreen.js` are defined but never imported/registered in `RootNavigator.js`. Notification preferences (a compliance-relevant control) cannot be reached. *(High)*
6. **Reduced address schema on mobile** — `LocationScreen.js:21` lacks `state`/`line2`/`landmark`; `AddressesScreen.js:10` lacks `line2`/`landmark`. Inconsistent with web (`AddressesPage.jsx:13`) and creates `state`-less saved addresses. *(Medium)*
7. **Keyboard occlusion in forms** — no `KeyboardAvoidingView` in `CheckoutScreen.js:273`/`SuggestScreen.js:41`/`NotificationPrefsScreen.js`; only `LoginScreen.js:79` handles it. *(Medium)*
8. **Safe-area / tab-bar gap** — no `useSafeAreaInsets` anywhere; fixed `tabBarStyle.height:60` (`RootNavigator.js:120`) and top-anchored `ConnectivityBanner` overlay at `RootNavigator.js:211` can overlap the status bar/notch/home indicator. *(Medium)*
9. **`expo-image` dependency present but unused** — installed + plugin (`app.json:25`, `package.json:18`) yet all imagery is RN `Image` (`ui.jsx:72-78`). Either adopt it (caching/placeholder) or drop it. *(Medium)*
10. **Accessibility debt** — zero `accessibilityLabel` in `src/`; icon-only controls unlabeled (`ProductScreen.js:161-163`); undersized chips (`CategoriesScreen.js:71-74`). *(Medium)*
11. **No release config in `app.json`** — missing iOS bundle id / Android package / `eas` block. *(Medium)*
12. **Type-scale & spacing drift** — same heading role styled 4 ways (`ui.jsx:223`, `CategoriesScreen.js:65`, `CategoryProductsScreen.js:91`, `NotificationPrefsScreen.js:78`, `SuggestScreen.js:94`); no spacing tokens. *(Low)*
13. **Minimal test coverage** — only `checkoutKey.test.js` + `config.test.js`; no cart/api/geocode/component tests. *(Low–Medium)*
14. **Minor** — unused `useAddToCart` import (`CategoryProductsScreen.js:7`); synthetic 400 ms refresh delay (`CategoriesScreen.js:28`); `total` can render "undefined items" (`CategoryProductsScreen.js:44`); `guestCart.js` UUID via `Math.random()` (`guestCart.js:10`). *(Low)*

---

## 9. Evidence — files inspected

Mobile app root: `apps/mobile/`

- Config/entry: `index.js`, `package.json`, `app.json`, `.env.example`, `AGENTS.md`, `src/app/App.js`, `src/constants/config.js`, `src/navigation/RootNavigator.js`
- Components: `src/components/ui.jsx`, `src/components/MapPicker.js`, `src/components/ConnectivityBanner.js`
- Screens (all 19): `AddressesScreen.js`, `CartScreen.js`, `CategoriesScreen.js`, `CategoryProductsScreen.js`, `CheckoutScreen.js`, `HomeScreen.js`, `LocationScreen.js`, `LoginScreen.js`, `MigrationScreen.js`, `NotificationPrefsScreen.js`, `NotificationsScreen.js`, `OrderConfirmedScreen.js`, `OrderDetailScreen.js`, `OrdersScreen.js`, `ProductScreen.js`, `ProfileScreen.js`, `SuggestScreen.js`, `SupportScreen.js`, `WishlistScreen.js`
- Lib: `api.js`, `auth.jsx`, `cart.jsx`, `guestCart.js`, `offlineCart.js`, `payments.js`, `razorpay.js`, `checkoutKey.js`, `connectivity.js`, `format.js`, `products.js`, `storeStatus.js`
- Tests: `src/lib/__tests__/checkoutKey.test.js`, `src/lib/__tests__/config.test.js`
- Cross-references (customer web + backend): `apps/customer-web/src/lib/geocode.js`, `apps/customer-web/src/lib/mapConfig.js`, `apps/customer-web/src/components/MapPicker.jsx`, `apps/customer-web/src/pages/LocationPage.jsx` (lines 100–180), `apps/customer-web/src/pages/AddressesPage.jsx` (line 13), `backend/src/main/java/com/farmers2customers/geo/controller/GeoController.java`
