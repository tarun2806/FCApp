# Component Inventory — Farmers2Customers (FCApp)

**Phase:** 00 — Baseline Audit (Read-Only)  
**Verified from source:** `apps/customer-web/src`, `apps/admin-web/src`, `apps/mobile/src`

---

## 1. Customer Web (`apps/customer-web/src`)

### Layout & Shell (`src/components/`)
- `Header.jsx` — Top navigation bar, outlet selector pill, search input, wishlist, cart badge, user menu
- `Footer.jsx` — Storefront footer with quick links and legal links
- `MobileBottomNav.jsx` — Fixed bottom navigation bar on mobile (`Home`, `Categories`, `Orders`, `Cart`, `Profile`)
- `ErrorBoundary.jsx` — React error boundary wrapper
- `LoginPopup.jsx` — Modal OTP + profile completion flow
- `LocationSheet.jsx` — Slide-over / modal outlet & delivery address selector
- `MapPicker.jsx` — MapLibre GL interactive pin picker for delivery addresses
- `CartDrawer.jsx` — Quick-view cart modal/drawer
- `OrderStatusBadge.jsx` — Status pill for orders
- `Skeletons.jsx` — Loading placeholder skeletons
- `EmptyState.jsx` — Reusable empty state card

### Product Components (`src/components/products/`)
- `ProductCard.jsx` — Product tile (image, wishlist heart, badge, ADD / qty stepper, price, MRP, discount, Kannada name, weight)
- `ProductGrid.jsx` — Responsive grid container for product cards
- `ProductImageGallery.jsx` — Main image, thumbnail strip, zoom/preview controls
- `ProductPrice.jsx` — Selling price, MRP strikethrough, discount pill
- `ProductHighlights.jsx` — Structured product attributes card
- `ProductKeyDetails.jsx` — 2-column key details grid
- `ProductInformation.jsx` — Expandable product information accordion/card
- `ProductOverviewFaq.jsx` — Product-specific overview and FAQ accordion
- `RelatedProducts.jsx` — "You might also like" horizontal/grid shelf

### Category Components (`src/components/categories/`)
- `CategorySidebar.jsx` — Desktop vertical category sidebar
- `MobileCategoryRail.jsx` — Mobile sticky left category rail paired with product grid
- `CategoryStrip.jsx` — Horizontal category strip with category logos

### State & API Libraries (`src/lib/`)
- `api.js` — Fetch wrapper, JWT refresh serialization (`navigator.locks`), `ApiError`
- `auth.jsx` — `AuthProvider`, `useAuth`, session restore & backoff
- `store.jsx` — `StoreProvider`, `useStore`, selected outlet & location persistence
- `cart.jsx` — `CartProvider`, `useCart`, cart sync with backend & guest cart
- `wishlist.jsx` — `WishlistProvider`, `useWishlist`, wishlist sync
- `toast.jsx` — `ToastProvider`, `useToast`
- `geocode.js` — Address/geocoding helpers
- `format.js` — Currency (`₹`), weight, date formatters

---

## 2. Admin Web (`apps/admin-web/src`)

### Layout & Shared Components (`src/components/`)
- `Layout.jsx` — Left sidebar navigation, role-gated menu items, outlet switcher, top bar
- `DataTable.jsx` — Sortable/paginated table wrapper
- `Modal.jsx` — Reusable dialog container
- `ConfirmDialog.jsx` — Destructive action confirmation modal
- `StatusBadge.jsx` — Color-coded order/payment/ticket status pills
- `KpiCard.jsx` — Dashboard metric card
- `OutletLocationPicker.jsx` — Leaflet map picker for outlet coordinates
- `ServiceAreasPanel.jsx` — Zone list, overlap inspection, active/priority controls
- `ProductImageManager.jsx` — Multi-image upload, reorder, primary selection
- `ErrorBoundary.jsx` — Admin error boundary

### State & API Libraries (`src/lib/`)
- `api.js` — Admin fetch wrapper, refresh token rotation & `navigator.locks`
- `auth.jsx` — Staff auth context & role resolution
- `roles.js` — RBAC route/sidebar visibility matrix
- `storeContext.jsx` — Active outlet filter context
- `geocode.js` — Address search & reverse geocoding
- `format.js` — Currency, date, percentage formatters
- `csv.js` — CSV export helper
- `toast.jsx` — Admin notification toasts

---

## 3. Mobile Application (`apps/mobile/src`)

### Shared UI Components (`src/components/`)
- `ui.jsx` — Design system primitives (`Screen`, `AppHeader`, `Card`, `Button`, `Badge`, `ProductTile`, `QuantityStepper`, `EmptyState`, `Skeleton`)
- `MapPicker.js` — `react-native-maps` interactive location selector
- `ConnectivityBanner.js` — Offline / API unreachable banner

### Navigation (`src/navigation/`)
- `RootNavigator.js` — Auth stack, `MainTabs` bottom tab navigator, shared modal/detail stack

### State & API Libraries (`src/lib/`)
- `api.js` — HTTP client with `expo-secure-store` token storage & refresh
- `auth.js` — Auth context & OTP login/session restore
- `store.js` — Selected outlet & location persistence
- `cart.js` — Cart state & backend sync
- `wishlist.js` — Wishlist state & backend sync
- `checkoutKey.js` — Idempotency key persistence for checkout retries
- `config.js` — Environment-validated API base URL builder
- `format.js` — Currency & unit formatters
