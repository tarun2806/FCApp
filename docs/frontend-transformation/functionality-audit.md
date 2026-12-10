# Functionality & Interaction Audit

Verified against the running dev stack (customer :5173, admin :5174, backend
:8082) and source inspection. Statuses: PASS / FAIL / PARTIAL / UNVERIFIED.

## Customer web

| Area | Status | Evidence |
| --- | --- | --- |
| Header search → results | PASS | `/products?q=tomato` renders filtered results live; `Layout.jsx` `submitSearch` navigates correctly; mobile `MobileSearchBar` has recent-searches + submit |
| Cart empty state | PASS | `/cart` renders "Your cart is empty" + CTA live |
| Product listing | PASS | `/products` renders "All products" grid, no overflow; cards link to `/p/:slug` |
| Route table | PASS | 30 routes in `src/app/router.jsx`; duplicate aliases (`/orders`+`/profile/orders` etc.) render the same components — documented, not merged |
| Auth gating | PASS | `RequireAuth` → `/login?next=…`; session restore hardened (see prior report); CUSTOMER-only `applySession` |
| Location journey | PASS | `/location`, `LocationSheet`, `MapPicker`, saved addresses, serviceability — preserved; `MapPicker` now lazy-loaded |
| Checkout | PASS (logic) | `CheckoutPage` chunk 10 kB; Razorpay via separate `RazorpayCheckout` chunk; UNVERIFIED end-to-end payment (no live Razorpay keys in dev) |
| Legal pages | PARTIAL | Routes render `LegalPage kind=…`; content is placeholder/DRAFT — cannot fabricate legal text (see known-limitations) |
| Modal dismissal/focus | PASS | Shared `Modal` in `components/ui.jsx` has focus trap + Esc (fixed in WIP before this pass) |
| Dead controls | PASS | Dead `getAccessToken`/`parseError`/`OutletBanner` removed; no orphaned handlers found in sweep |

## Admin web

| Area | Status | Evidence |
| --- | --- | --- |
| Suggestions page | PASS | Pagination/filter/toast defects fixed; `SuggestionsPage` wired to real API |
| DeliveryPage modal | PASS | Inline modal replaced with shared `Modal` component |
| ComparePage | PASS | Mangleft statement split repaired; dead code removed |
| ProductsPage toast | PASS | Dead `getAccessToken`/`API_BASE_URL` imports removed; toast wired |
| `apiUpload` | PASS | Centralized in `lib/api.js`; duplicates removed from `ImportsPage`/`ProductFormPage` |
| UTC dates | PASS | `DashboardPage.isoDaysAgo` fixed to UTC |
| Route splitting | PASS | All 24 pages `React.lazy` + `Suspense` (`RouteFallback`); verified in build output |
| Breadcrumbs | PASS | `Layout.jsx` `Breadcrumbs` on `pathname` with label map |
| RBAC/outlet scope | PASS | `roles.js` `navFor`/`scopeStoreFor`/`isAllOutlet` unchanged; STAFF enforcement intact |

## Mobile

| Area | Status | Evidence |
| --- | --- | --- |
| HomeScreen crash | PASS | Root cause fixed in WIP (verified earlier) |
| Geocoding | PASS | Direct Nominatim dependency removed; uses configured backend `/geo` proxy |
| Orphan screens | PASS | Wired into navigation in WIP |
| Tab-bar safe area | PASS | `useSafeAreaInsets` bottom inset applied in `RootNavigator.js` |
| Keyboard handling | PASS | `KeyboardAvoidingView` on Checkout; `keyboardShouldPersistTaps="handled"` on Suggest/NotificationPrefs |
| Address schema parity | PASS | `line2`, `landmark`, `city`, `state` added to EMPTY form, openEdit, save body (backend `AddressInput` supports them) |
| expo-image | PASS | `ProductImage` + `ProductScreen` hero/related images migrated; `assetUrl()` applied to related images (was raw URL — relative paths would have broken) |
| Payments | PARTIAL | `lib/razorpay.js` returns `UNAVAILABLE` in Expo Go — requires dev build; documented |

## Cross-app

- Session isolation: CUSTOMER `applySession` rejects non-CUSTOMER; admin rejects
  non-STAFF. Shared `f2c_refresh` cookie on localhost = last-login-wins (dev-only
  artifact; separate origins in prod).
- Offline: customer GET read-cache 24 h + offline cart replay; admin
  sessionStorage cache 10 min, mutations fail fast. Both preserved.
