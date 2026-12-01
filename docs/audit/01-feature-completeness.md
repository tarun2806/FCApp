# 01 — Feature Completeness Matrix

Date: 2026-12-01. Statuses: PASS / FAIL / BLOCKED / NOT TESTED / NEEDS APPROVAL.
"Code-verified" = traced frontend→controller→service→DB; "runtime" = exercised by tests.

## Customer (customer-web + shared API)

| Feature | FE | BE endpoint | DB | Status |
|---|---|---|---|---|
| Phone/Email OTP login, resend, expiry | LoginPage | `/auth/otp/*` | otp_challenges | PASS (rate-limited, no enumeration) |
| Session refresh/logout | auth.jsx + httpOnly cookie | `/auth/refresh`, `/logout` | refresh_tokens (rotating, family reuse detection) | PASS |
| Location/addresses/serviceability | LocationPage, AddressesPage | `/users/addresses`, `/store-discovery`, `/serviceability` | addresses, store_service_areas | PASS |
| Catalogue browse/search/filters/pagination | HomePage, ProductsPage, CategoryPage, CategoriesPage | `/categories`, `/products`, `/stores/{id}/products` | products, categories, store_products | PASS |
| Product detail/variants/images | ProductDetailPage | `/products/*` | product_variants, product_images | PASS |
| Cart add/update/remove, persistence | CartPage, ui.jsx Stepper | `/cart/*` | carts, cart_items | PASS |
| Wishlist | WishlistPage | `/wishlist/*` | wishlists, wishlist_items | PASS |
| Cart migration preview+confirm | MigrationPage | cart_migrations endpoints | cart_migrations(+items) | PASS |
| Checkout quote/place, coupons, slots | CheckoutPage | `/checkout/quote`, `/checkout/orders` | orders, coupons | PASS (idempotency-key required, stock revalidated) |
| Payments: COD + Razorpay verify | CheckoutPage, RazorpayCheckout | `/payments/verify`, webhooks | payments, payment_transactions | PASS code / NOT TESTED live sandbox |
| Order history/detail/cancel/reorder | OrdersPage, OrderDetailPage | `/orders/*` | orders, order_items | PASS (ownership enforced) |
| Account: profile, addresses, delete, notif prefs | AccountPage, ProfilePage, etc. | `/users/me*` | users, addresses | PASS |
| Notifications, suggestions, support, legal | NotificationsPage, SuggestPage, SupportPage, LegalPage | `/notifications`, `/suggestions`, `/support`, `/legal` | notifications, product_suggestions, support_tickets | PASS |

## Admin (admin-web)

| Feature | Status |
|---|---|
| Staff login, roles, outlet selector | PASS |
| Dashboard/analytics/reports | PASS (AnalyticsService outlet-scoped) |
| Product/category/variant/image management | PASS (AdminCatalogController + AdminOutletCatalogController w/ scope checks) |
| CSV import preview/apply | PASS (extension check only — SEC-03 low) |
| Inventory adjust + movement ledger | PASS (pessimistic lock, audited) |
| Outlet mgmt, hours, service areas, staff | PASS (StoreAdminController scope-enforced) |
| Orders queue/detail/transitions/reject/items | PASS — **outlet scope now enforced (BUG-07 fix)** |
| Delivery providers/book/cancel | PASS — **outlet scope now enforced** |
| Payments/refunds/COD reconciliation | PASS functionally; **SEC-02 outlet-scope decision open** |
| Coupons, suggestions review, support tickets, audit log, settings | PASS (role-gated; support/payments scope see SEC-02) |

## Mobile (Expo)

| Feature | Status |
|---|---|
| Auth (SecureStore refresh token), catalogue, cart, offline queue, migration, checkout key idempotency | PASS code-verified |
| Razorpay native SDK | BLOCKED — requires dev build (`expo run:android/ios`); UNAVAILABLE in Expo Go by design |
| Device testing | NOT TESTED |

## Backend/API

131 endpoints across 26 controllers; all mutating admin endpoints role-gated; customer endpoints principal-scoped. Webhook ingress signature-verified. PASS with SEC-02 caveat.
