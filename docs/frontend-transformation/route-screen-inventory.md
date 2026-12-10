# Route / Screen Inventory — All Three Apps

Consolidated from `src/app/router.jsx` (web apps) and `src/navigation/RootNavigator.js` (mobile).
Detailed per-screen quality/issues live in `customer-web-audit.md`, `admin-web-audit.md`, `mobile-audit.md`.

## customer-web — `apps/customer-web/src/app/router.jsx` (25 pages)

| Screen | Route | Source | Auth | Notes |
|---|---|---|---|---|
| Home | `/` | `pages/HomePage.jsx` | guest+ | Hero, category rails, product rails, banners |
| Location | `/location` | `pages/LocationPage.jsx` + `components/MapPicker.jsx` | guest+ | Search, GPS, saved addresses, map pin, serviceability |
| Categories | `/categories` | `pages/CategoriesPage.jsx` | guest+ | Top-level category grid |
| Category | `/c/:slug` | `pages/CategoryPage.jsx` | guest+ | Products + sort/filter |
| Products | `/products` | `pages/ProductsPage.jsx` | guest+ | Search/listing, URL-synced |
| Product detail | `/p/:slug` | `pages/ProductDetailPage.jsx` | guest+ | Variants, price, wishlist, add-to-cart |
| Cart | `/cart` | `pages/CartPage.jsx` + `lib/cart.jsx` | guest+ | Offline/pending banners, price breakdown |
| Cart migration | `/cart/migration` | `pages/MigrationPage.jsx` | auth | Guest→account cart merge |
| Checkout | `/checkout` | `pages/CheckoutPage.jsx` + `components/RazorpayCheckout.jsx` | auth | Quote, address, payment, idempotency |
| Order confirmed | `/order/:orderNumber/confirmed` | `pages/OrderConfirmedPage.jsx` | auth | Authoritative status, payment verify |
| Order detail | `/orders/:orderNumber` | `pages/OrderDetailPage.jsx` | auth | Timeline, reorder, cancel, resume pay |
| Orders | `/orders`, `/profile/orders` | `pages/OrdersPage.jsx` | auth | Duplicate route — canonicalise |
| Account | `/account`, `/profile/edit` | `pages/AccountPage.jsx` | auth | Profile edit + sign-out; overlaps ProfilePage |
| Profile | `/profile` | `pages/ProfilePage.jsx` | auth | Link hub; overlaps AccountPage |
| Addresses | `/profile/addresses`, `/account/addresses` | `pages/AddressesPage.jsx` | auth | CRUD + map pin + recipient |
| Wishlist | `/profile/wishlist`, `/wishlist` | `pages/WishlistPage.jsx` | auth | Duplicate route |
| Notifications | `/notifications`, `/profile/notifications` | `pages/NotificationsPage.jsx` | auth | Duplicate route |
| Support | `/profile/support`, `/support` | `pages/SupportPage.jsx` | auth | Tickets + create |
| Suggestions | `/profile/suggest-products` | `pages/SuggestPage.jsx` | auth | Product suggestion form |
| Notification prefs | `/profile/notification-preferences` | `pages/NotificationPrefsPage.jsx` | auth | Preference toggles |
| Delete account | `/profile/delete-account` | `pages/DeleteAccountPage.jsx` | auth | Type-DELETE confirm |
| Verify email | `/verify-email` | `pages/VerifyEmailPage.jsx` | auth | Email verification |
| Feedback | `/feedback/:token` | `pages/FeedbackPage.jsx` | public | Post-order feedback |
| Login | `/login` | `pages/LoginPage.jsx` + `components/LoginPopup.jsx` | public | OTP (SMS) — duplicated impl |
| Legal | `/about /contact /privacy-policy /terms /delivery-policy /cancellation-policy /refund-policy /faq` | `pages/LegalPage.jsx` + `content/legal.js` | public | ⚠️ DRAFT placeholder content |
| 404 | `*` | `Navigate to="/"` | — | No dedicated page |

Overlays (not routes): `Layout` header/footer + `MobileChrome`, `CartDrawer`, `LocationSheet`, `LoginPopup`, `ConnectivityBanner`, `ErrorBoundary`.

## admin-web — `apps/admin-web/src/app/router.jsx` (24 pages)

| Screen | Route | Source | Scope |
|---|---|---|---|
| Login | `/login` | `pages/LoginPage.jsx` | staff |
| Dashboard | `/` | `pages/DashboardPage.jsx` + `components/charts.jsx` | staff |
| Stores | `/stores` | `pages/StoresPage.jsx` | staff |
| Store detail | `/stores/:id` | `pages/StoreDetailPage.jsx` + ServiceAreasPanel + OutletLocationPicker | staff |
| Compare | `/outlets/compare` | `pages/ComparePage.jsx` | ALL_OUTLET |
| Products | `/products` | `pages/ProductsPage.jsx` | catalogue roles |
| Product form | `/products/new`, `/products/:id` | `pages/ProductFormPage.jsx` | catalogue roles |
| Categories | `/categories` | `pages/CategoriesPage.jsx` | catalogue roles |
| Imports | `/imports` | `pages/ImportsPage.jsx` | catalogue roles |
| Inventory | `/inventory` | `pages/InventoryPage.jsx` | inventory+ |
| Availability | `/availability` | `pages/AvailabilityPage.jsx` + OutletPicker | catalogue roles |
| Orders | `/orders` | `pages/OrdersPage.jsx` + OutletPicker | ops roles |
| Order detail | `/orders/:orderId` | `pages/OrderDetailPage.jsx` | ops roles |
| Delivery | `/delivery` | `pages/DeliveryPage.jsx` | ALL_OUTLET edit |
| Delivery areas | `/delivery-areas` | `pages/DeliveryAreasPage.jsx` + DeliveryZoneMap | ops roles |
| Payments | `/payments` | `pages/PaymentsPage.jsx` | FINANCE+ |
| Coupons | `/coupons` | `pages/CouponsPage.jsx` | ALL |
| Support | `/support`, `/support/:id` | `pages/SupportPage.jsx` | support roles |
| Suggestions | `/suggestions` | `pages/SuggestionsPage.jsx` | staff — ⚠️ pagination/filter broken |
| Staff | `/staff` | `pages/StaffPage.jsx` | ALL_OUTLET |
| Audit | `/audit-logs` | `pages/AuditPage.jsx` | ALL_OUTLET |
| Settings | `/settings` | `pages/SettingsPage.jsx` | ALL_OUTLET |
| Reports | `/reports` | `pages/ReportsPage.jsx` + charts | report roles |
| 404 | `*` | `pages/NotFoundPage.jsx` | any authed |

Shell: `components/Layout.jsx` (sidebar/topbar/outlet selector/mobile drawer), `lib/roles.js` (`navFor`, `isAllOutlet`, `scopeStoreFor`).

## mobile — `apps/mobile/src/navigation/RootNavigator.js` (19 screens, 5 tabs)

| Screen | Route | Source | Notes |
|---|---|---|---|
| Onboarding | inline carousel | `RootNavigator.js` | until `f2c.onboarded` |
| Home | `HomeMain` (Home tab) | `screens/HomeScreen.js` | ⚠️ missing `ProductImage` import |
| Product | `Product` (all stacks) | `screens/ProductScreen.js` | variants, wishlist, add-to-cart |
| Category products | `CategoryProducts` | `screens/CategoryProductsScreen.js` | paginated |
| Categories | `CategoriesMain` (Categories tab) | `screens/CategoriesScreen.js` | tree + sub-chips |
| Location | `Location` | `screens/LocationScreen.js` + `components/MapPicker.js` | ⚠️ public Nominatim, Bengaluru fallback |
| Cart | `CartMain` (Cart tab) | `screens/CartScreen.js` | offline/pending banners |
| Migration | `Migration` (modal) | `screens/MigrationScreen.js` | guest→account merge |
| Checkout | `Checkout` | `screens/CheckoutScreen.js` | idempotent place-order |
| Order confirmed | `OrderConfirmed` | `screens/OrderConfirmedScreen.js` | payment verify + polling |
| Orders | `OrdersMain` (Orders tab) | `screens/OrdersScreen.js` | status chips |
| Order detail | `OrderDetail` | `screens/OrderDetailScreen.js` | timeline/cancel/reorder |
| Profile | `ProfileMain` (Profile tab) | `screens/ProfileScreen.js` | guest/authed |
| Addresses | `Addresses` | `screens/AddressesScreen.js` | CRUD, reduced schema |
| Wishlist | `Wishlist` | `screens/WishlistScreen.js` | |
| Notifications | `Notifications` | `screens/NotificationsScreen.js` | |
| Support | `Support` | `screens/SupportScreen.js` | tickets |
| Login | `Login` | `screens/LoginScreen.js` | OTP, best-in-class keyboard/safe-area |
| Notification prefs | `NotificationPrefs` | `screens/NotificationPrefsScreen.js` | `RootNavigator.js` |
| Suggest product | `Suggest` | `screens/SuggestScreen.js` | `RootNavigator.js` |
