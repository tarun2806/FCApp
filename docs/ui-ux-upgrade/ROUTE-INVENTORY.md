# Route Inventory — Farmers2Customers (FCApp)

**Phase:** 00 — Baseline Audit (Read-Only)  
**Verified from source:** `apps/customer-web/src/App.jsx`, `apps/admin-web/src/router.jsx`, `apps/mobile/src/navigation/RootNavigator.js`

---

## 1. Customer Web (`apps/customer-web`) — 39 Routes

Source: `apps/customer-web/src/App.jsx` (wrapped in `BrowserRouter` via `ErrorBoundary` → `AuthProvider` → `StoreProvider` → `CartProvider` → `ToastProvider`).

| Path | Page Component | Auth / Guard | Notes |
| --- | --- | --- | --- |
| `/` | `HomePage` | Public | Outlet-aware storefront, categories, featured & best-selling products |
| `/categories` | `CategoriesPage` | Public | All categories browse |
| `/c/:slug` | `CategoryPage` | Public | Category product listing, sort, filter, mobile rail |
| `/p/:slug` | `ProductPage` | Public | Product detail, gallery, variants, highlights, key details, FAQ, related |
| `/search` | `SearchPage` | Public | Search results with filters |
| `/store` | `StorePage` | Public | Active outlet info & catalogue |
| `/location` | `LocationPage` | Public | Address/location picker & outlet discovery |
| `/cart` | `CartPage` | Public (guest/auth) | Cart items, coupon, totals, free delivery threshold |
| `/checkout` | `CheckoutPage` | Customer auth | Address, delivery slot, payment method (Razorpay / COD), place order |
| `/wishlist` | `WishlistPage` | Customer auth | Saved wishlist items |
| `/orders` | `OrdersPage` | Customer auth | Order history |
| `/orders/:id` | `OrderDetailPage` | Customer auth | Order detail, invoice/receipt, cancellation, reorder |
| `/orders/:id/track` | `OrderTrackingPage` | Customer auth | Live order status timeline |
| `/order-confirmed/:id` | `OrderConfirmedPage` | Customer auth | Order confirmation screen |
| `/profile` | `ProfilePage` | Customer auth | Customer profile editing |
| `/addresses` | `AddressesPage` | Customer auth | Saved delivery addresses CRUD + map pin |
| `/login` | `LoginPage` | Guest / Public | Phone OTP & Google/email login |
| `/account` | `AccountPage` | Customer auth | Account hub |
| `/support` | `SupportPage` | Public / Auth | Help & support tickets |
| `/feedback` | `FeedbackPage` | Public / Auth | Customer feedback form |
| `/suggestions` | `ProductSuggestionsPage` | Public / Auth | Product request/suggestions |
| `/faq` | `FaqPage` | Public | Storefront FAQ |
| `/offers` | `OffersPage` | Public | Active promo codes & offers |
| `/deals` | `DealsPage` | Public | Discounted products |
| `/about` | `AboutPage` | Public | About Farmers2Customers |
| `/contact` | `ContactPage` | Public | Contact page |
| `/privacy` | `PrivacyPolicyPage` | Public | Privacy policy |
| `/terms` | `TermsPage` | Public | Terms & conditions |
| `/refund-policy` | `RefundPolicyPage` | Public | Refund & cancellation policy |
| `/shipping-policy` | `ShippingPolicyPage` | Public | Delivery & shipping policy |
| `/outlets` | `OutletsPage` | Public | Physical outlets directory |
| `/recipes` | `RecipesPage` | Public | Recipes / seasonal ideas |
| `/subscriptions` | `SubscriptionsPage` | Public / Auth | Subscription info |
| `/referrals` | `ReferralsPage` | Customer auth | Referral program |
| `/notifications` | `NotificationsPage` | Customer auth | Customer notifications |
| `/payments` | `PaymentsPage` | Customer auth | Saved payment methods / history |
| `/404` | `NotFoundPage` | Public | Explicit 404 route |
| `*` | `NotFoundPage` | Public | Fallback catch-all |
| (Modal overlay) | `LoginPopup` | Global overlay | Auto-opens for guests on `/` |

---

## 2. Admin Web (`apps/admin-web`) — 26 Routes

Source: `apps/admin-web/src/router.jsx` + `apps/admin-web/src/components/Layout.jsx` + `apps/admin-web/src/lib/roles.js`.

| Path | Page Component | Role / Access | Notes |
| --- | --- | --- | --- |
| `/login` | `LoginPage` | Public (staff) | Email + password / OTP staff login |
| `/` | `DashboardPage` | Authenticated staff | KPIs, order summary, recent activity |
| `/orders` | `OrdersPage` | Staff (outlet-scoped) | Order queue, status filtering |
| `/orders/:id` | `OrderDetailPage` | Staff (outlet-scoped) | Order fulfillment, status transitions, refund |
| `/products` | `ProductsPage` | Catalog / Admin | Master product list, search, export |
| `/products/new` | `ProductFormPage` | Catalog / Admin | Create master product |
| `/products/:id/edit` | `ProductFormPage` | Catalog / Admin | Edit product, metadata, images |
| `/categories` | `CategoriesPage` | Catalog / Admin | Category tree & category logos |
| `/inventory` | `InventoryPage` | Store / Admin | Outlet stock & pricing management |
| `/outlet-pricing` | `OutletPricingPage` | Store / Admin | Outlet-level price overrides & MRP |
| `/stores` | `StoresPage` | Admin / Ops | Physical outlets list |
| `/stores/:id` | `StoreDetailPage` | Admin / Ops | Outlet details, hours, settings |
| `/delivery-areas` | `DeliveryAreasPage` | Admin / Ops | Map polygon zones, road isochrone, point test |
| `/delivery` | `DeliveryPage` | Dispatch / Admin | Delivery fleet, assignments, dispatch board |
| `/customers` | `CustomersPage` | Support / Admin | Customer directory |
| `/customers/:id` | `CustomerDetailPage` | Support / Admin | Customer profile, orders, addresses |
| `/staff` | `StaffPage` | Super Admin / HR | Staff accounts & RBAC roles |
| `/coupons` | `CouponsPage` | Marketing / Admin | Promo codes & discount rules |
| `/payments` | `PaymentsPage` | Finance / Admin | Payment ledger & settlements |
| `/refunds` | `RefundsPage` | Finance / Support | Refund requests & processing |
| `/support` | `SupportPage` | Support / Admin | Customer support tickets & replies |
| `/suggestions` | `SuggestionsPage` | Catalog / Support | Customer product suggestions |
| `/feedback` | `FeedbackPage` | Support / Admin | Customer feedback & ratings |
| `/reports` | `ReportsPage` | Finance / Admin | Sales, product & outlet reports |
| `/audit-logs` | `AuditLogsPage` | Admin | Staff & system audit trail |
| `/settings` | `SettingsPage` | Super Admin | Platform configuration |

---

## 3. Mobile Application (`apps/mobile`) — 19 Screens

Source: `apps/mobile/src/navigation/RootNavigator.js`.

### Auth / Onboarding Stack
1. `SplashScreen` — Session restore & initial routing
2. `LoginScreen` — Phone number entry & OTP request
3. `OtpScreen` — 6-digit OTP verification
4. `ProfileSetupScreen` — First-time name/email onboarding

### Main Bottom Tab Navigator (`MainTabs`)
5. `HomeTab` → `HomeScreen` — Outlet header, search bar, categories, featured/recommended products
6. `CategoriesTab` → `CategoriesScreen` — Category browsing
7. `CartTab` → `CartScreen` — Cart summary, coupon input, checkout trigger
8. `OrdersTab` → `OrdersScreen` — Active & past orders
9. `ProfileTab` → `ProfileScreen` — Account menu, saved addresses, wishlist, support

### Shared / Stack Screens
10. `CategoryProductsScreen` — Category-filtered product grid
11. `ProductDetailScreen` — Product gallery, variants, price, highlights, add-to-cart
12. `SearchScreen` — Product search
13. `LocationScreen` — GPS / map address picker & outlet serviceability
14. `AddressesScreen` — Saved addresses list & add/edit
15. `CheckoutScreen` — Address selection, payment method (Razorpay / COD), place order
16. `OrderConfirmedScreen` — Post-checkout confirmation
17. `OrderDetailScreen` — Order items, tracking timeline, support
18. `WishlistScreen` — Saved wishlist items
19. `SupportScreen` — Customer support tickets & chat/help
20. `MigrationScreen` — Guest/legacy cart/account migration helper (when triggered)
