# UI & Functional Issues Register — Farmers2Customers (FCApp)

**Phase:** 00 — Baseline Audit (Read-Only)  
**Classification:** Critical / High / Medium / Low

---

## 1. Critical Issues

| ID | App | Screen / Route | Source File | Problem | User Impact | Recommended Solution | Dependencies |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-01 | `customer-web` | Global Cart (`*`) | `apps/customer-web/src/lib/cart.jsx:3,118` | `ApiError` is referenced in `catch` / error handling without being imported from `./api` | Runtime `ReferenceError: ApiError is not defined` when cart API fails with an `ApiError` | Import `ApiError` from `./api` in `src/lib/cart.jsx` | None |
| C-02 | `mobile` | Cart (`CartScreen`) | `apps/mobile/src/screens/CartScreen.js:2,126` | `TextInput` is used in JSX (coupon input) without being imported from `react-native` | Runtime `ReferenceError: TextInput is not defined` opening Cart with items/coupon | Import `TextInput` from `react-native` | None |
| C-03 | `mobile` | Checkout & Order Confirmed | `apps/mobile/src/screens/CheckoutScreen.js`, `apps/mobile/src/screens/OrderConfirmedScreen.js` | Broken import path/symbol for `checkoutKey` helper | Checkout and confirmation screens fail to bundle/execute | Fix import path to `../lib/checkoutKey` and verify named exports | None |
| C-04 | `mobile` | Guest Migration | `apps/mobile/src/screens/MigrationScreen.js:18,49` | Calls `useCart().removeItem()` which does not exist on `CartContext` | Runtime `TypeError` during cart migration | Use the actual removal method exposed by `useCart()` (or add alias) | `src/lib/cart.js` |
| C-05 | `mobile` | Wishlist → Product | `apps/mobile/src/screens/WishlistScreen.js:59` | Navigates to `'Product'` route which does not exist in `ProfileStack` | Tapping a wishlist item crashes or fails navigation | Navigate to `'ProductDetail'` (or register shared screen in stack) | `RootNavigator.js` |

---

## 2. High Priority Issues

| ID | App | Screen / Route | Source File | Problem | User Impact | Recommended Solution | Dependencies |
| --- | --- | --- | --- | --- | --- | --- | --- |
| H-01 | `customer-web` | Home / Category / Product cards | `apps/customer-web/src/components/products/ProductCard.jsx` | Dense card chrome (badge + heart + ADD + weight pills + Kannada text) crowds 2-column mobile cards at 360px | Visual clutter, truncated titles, uneven card heights | Streamline card spacing, standardize image aspect ratio & clamp lines | Design tokens |
| H-02 | `customer-web` | Mobile Category View (`/c/:slug`) | `apps/customer-web/src/components/categories/MobileCategoryRail.jsx` | Left rail + 2-column grid has tight horizontal budget at 320px–360px | Cramped product cards and occasional tight text wrapping | Tune rail width (`68px–76px`) and 2-col card padding at `<= 390px` | `CategoryPage.jsx` |
| H-03 | `customer-web` | Product Detail (`/p/:slug`) | `apps/customer-web/src/pages/ProductPage.jsx` | Sticky/floating bottom Add-to-Cart bar and gallery spacing need cleaner hierarchy on desktop & mobile | Visual distraction while scrolling related products | Refine sticky bar visibility rules (mobile-only when primary CTA scrolled out) & gallery alignment | `ProductImageGallery.jsx` |
| H-04 | `customer-web` | Header & Location Pill | `apps/customer-web/src/components/Header.jsx` | Long outlet names truncate awkwardly at tablet (`768px`) and mobile (`360px`) | Unclear active delivery outlet | Responsive max-width + cleaner compact pill layout | `store.jsx` |
| H-05 | `customer-web` | Cart & Checkout | `apps/customer-web/src/pages/CartPage.jsx`, `CheckoutPage.jsx` | Multi-step visual hierarchy and error/empty state styling inconsistent with updated product pages | Reduced trust during checkout | Align surfaces, spacing, and sticky mobile summary bar | Design tokens |
| H-06 | `admin-web` | Store Detail (`/stores/:id`) | `apps/admin-web/src/pages/StoreDetailPage.jsx` | Missing UI for store holidays & delivery slots; `form.email` hardcoded to `''` | Admins cannot manage store holidays/slots or see saved store email | Bind `form.email` to store DTO and add holidays/slots sections | Backend store DTO |
| H-07 | `admin-web` | Delivery Dispatch (`/delivery`) | `apps/admin-web/src/pages/DeliveryPage.jsx` | Missing UI for delivery `config` endpoint | Delivery configuration parameters are not editable in UI | Add delivery config settings panel | Backend delivery API |
| H-08 | `admin-web` | Dashboard (`/`) | `apps/admin-web/src/pages/DashboardPage.jsx` | KPI cards and operational queues lack visual hierarchy and mobile responsiveness at 390px–768px | Hard to scan urgent orders/low-stock alerts on smaller viewports | Redesign KPI grid, quick-action queues, and responsive table/card switch | `Layout.jsx` |
| H-09 | `mobile` | Safe Area & Keyboard | `apps/mobile/src/screens/*.js` | Inconsistent `SafeAreaView` edges and `KeyboardAvoidingView` across form screens (Login, Checkout, Addresses) | Bottom buttons or inputs covered by Android nav bar or soft keyboard | Standardize `Screen` wrapper in `ui.jsx` with `react-native-safe-area-context` + `KeyboardAvoidingView` | `ui.jsx` |
| H-10 | `mobile` | Product Cards & Detail | `apps/mobile/src/screens/HomeScreen.js`, `ProductDetailScreen.js` | Product cards lack uniform aspect-ratio framing and crisp discount/MRP hierarchy compared to reference | Dated storefront look on mobile | Upgrade `ProductTile` and `ProductDetailScreen` layout & image framing | `ui.jsx` |
| H-11 | `mobile` | FlatList Performance | `apps/mobile/src/screens/CategoryProductsScreen.js`, `HomeScreen.js` | Missing `keyExtractor` memoization / `getItemLayout` / `expo-image` caching policies in product lists | Janky scrolling on lower-end Android devices | Use `expo-image` consistently with `contentFit="contain"` and tuned `FlatList` props | `expo-image` |
| H-12 | `mobile` | Touch Targets | `apps/mobile/src/components/ui.jsx` | Several icon buttons and stepper controls are below `44x44` dp minimum touch target | Mis-taps on quantity +/- and wishlist icons | Enforce `minWidth: 44, minHeight: 44` or `hitSlop` | `ui.jsx` |
| H-13 | `mobile` | Loading & Empty States | `apps/mobile/src/screens/*.js` | Generic `ActivityIndicator` instead of layout-matched skeletons on primary browsing screens | Perceived slowness during outlet switch | Add skeleton loaders in `ui.jsx` | `ui.jsx` |
| H-14 | `mobile` | Bottom Tab Bar | `apps/mobile/src/navigation/RootNavigator.js` | Tab bar styling & cart badge alignment need native polish and Android gesture bar clearance | Tab labels cramped on 320dp–360dp screens | Respect `useSafeAreaInsets().bottom` and refine badge positioning | `RootNavigator.js` |
| H-15 | `mobile` | Error Recovery | `apps/mobile/src/screens/*.js` | Several screens swallow or display raw error strings without a Retry action | Users stuck on transient network errors | Standardize `ErrorState` with retry callback | `ui.jsx` |

---

## 3. Medium & Low Priority Summary

### Customer Web
- **Medium (7):** Search bar autocomplete/recent searches polish (`Header.jsx`), Filter drawer ergonomics on mobile (`CategoryPage.jsx`), Order timeline step icons (`OrderTrackingPage.jsx`), Profile/Account redundancy (`/account` vs `/profile`), Support/Feedback form field alignment (`SupportPage.jsx`), Empty wishlist call-to-action (`WishlistPage.jsx`), Image lazy-loading `decoding="async"` consistency (`ProductCard.jsx`).
- **Low (3):** Footer link grouping on tablet (`Footer.jsx`), Focus-visible ring consistency across custom buttons (`index.css`), Minor Kannada font line-height clipping (`ProductCard.jsx`).

### Admin Web
- **Medium (10):** Sidebar collapse on tablet `768px–1024px` (`Layout.jsx`), Table horizontal scroll indicators (`DataTable.jsx`), Outlet Pricing bulk-edit clarity (`OutletPricingPage.jsx`), Product form multi-tab/section grouping (`ProductFormPage.jsx`), Delivery Areas toolbar density (`DeliveryAreasPage.jsx`), Coupon date-picker timezone clarity (`CouponsPage.jsx`), Customer detail order pagination (`CustomerDetailPage.jsx`), Support ticket thread contrast (`SupportPage.jsx`), Audit log filter reset (`AuditLogsPage.jsx`), Reports export feedback (`ReportsPage.jsx`).
- **Low (5):** Consistent empty-table illustrations (`DataTable.jsx`), Breadcrumb header alignment (`Layout.jsx`), Modal close-on-Escape consistency (`Modal.jsx`), Badge color contrast audit (`StatusBadge.jsx`), Print invoice styling (`OrderDetailPage.jsx`).

### Mobile App
- **Medium (6):** Location map pin drag feedback (`MapPicker.js`), Search history persistence (`SearchScreen.js`), Order status color semantics (`OrdersScreen.js`), Address label chips (`AddressesScreen.js`), Support ticket attachment/status clarity (`SupportScreen.js`), Pull-to-refresh consistency across list screens.
- **Low (3):** Haptic feedback on cart +/- (`ui.jsx`), Typography scale tokens (`ui.jsx`), Dark/light status bar contrast consistency (`RootNavigator.js`).
