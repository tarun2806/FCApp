# Phase 0 — API & Screen Matrix

**Verified Totals:**
- **Backend Controllers:** 37 controllers under `com.farmers2customers.*`
- **Customer Web:** 26 pages (`apps/customer-web/src/pages/`)
- **Admin Web:** 25 pages (`apps/admin-web/src/pages/`)
- **Mobile App:** 19 screens (`apps/mobile/src/screens/`)

---

## 1. Backend Module & Endpoint Inventory

| Module | Controller | Base Path & Key Endpoints | Auth / Roles / Scope |
|---|---|---|---|
| **Auth** | `AuthController` | `/api/v1/auth`: `POST /otp/request`, `/otp/verify`, `/staff/login`, `/staff/mfa/verify`, `/refresh`, `/logout`; `POST /staff/mfa/{enroll,confirm,disable}` | Public for login/refresh/verify; `SUPER_ADMIN`/`BUSINESS_OWNER` for MFA enroll/confirm/disable |
| **Users** | `UserController` | `/api/v1/users/me`, `PATCH /users/me`, `POST /users/me/email/verification{,/confirm}`, `DELETE /users/me`, `/users/me/notification-preferences`, `/addresses/**` | Authenticated `CUSTOMER` (own records only) |
| **Admin Customers** | `AdminCustomerController`, `AdminAddressController` | `/api/v1/admin/customers/**`, `/api/v1/admin/users/{userId}/addresses/dedupe` | `SUPER_ADMIN`, `BUSINESS_OWNER`, `SUPPORT_STAFF`, `OUTLET_MANAGER` |
| **Stores & Brand** | `StorePublicController`, `StoreAdminController`, `BrandController` | `GET /api/v1/stores/**`, `GET /api/v1/brand`, `/banners`; `PUT /api/v1/admin/brand`; `/api/v1/admin/stores/**` (zones, staff, settings) | Public read; `SUPER_ADMIN`/`BUSINESS_OWNER`/`OUTLET_MANAGER` (`@outletGuard`) |
| **Serviceability & Geo** | `DiscoveryController`, `GeoController` | `POST /api/v1/store-discovery`, `GET /api/v1/serviceability`, `GET /api/v1/geo/{search,reverse}` | Public (`RateLimitFilter` throttled) |
| **Catalogue & Imports** | `PublicCatalogController`, `AdminCatalogController`, `AdminOutletCatalogController`, `ImportController`, `AdminExportController` | `GET /api/v1/{categories,products/**,stores/{id}/products}`; `/api/v1/admin/{categories,products/**,imports/**,exports/**}`; `/api/v1/admin/stores/{storeId}/products/**` | Public read; `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `INVENTORY_STAFF` (`@outletGuard` on store routes) |
| **Cart & Wishlist** | `CartController`, `WishlistController` | `/api/v1/cart/**` (guest `X-Guest-Token` + auth, `/merge`, `/migration/*`), `/api/v1/wishlist/**` | `permitAll` at filter for cart (requires principal or `X-Guest-Token`); `CUSTOMER` for wishlist |
| **Checkout & Orders** | `CheckoutController`, `OrderController`, `OrderFeedbackController`, `AdminOrderController`, `AdminAllOrdersController`, `CouponController`, `AdminCouponController` | `/api/v1/checkout/**`, `/api/v1/orders/**`, `/api/v1/feedback/**`, `/api/v1/coupons/**`, `/api/v1/admin/stores/{storeId}/orders/**`, `/api/v1/admin/orders`, `/api/v1/admin/coupons/**` | Customer own orders; Staff roles + `@outletGuard` for store orders |
| **Payments & Delivery** | `PaymentController`, `WebhookController`, `AdminPaymentController`, `AdminDeliveryController`, `DeliveryWebhookController` | `/api/v1/payments/**`, `/api/v1/webhooks/**`, `/api/v1/admin/{payments,reconciliation/cod,refunds}`, `/api/v1/admin/delivery-providers/**`, `/api/v1/admin/stores/{storeId}/orders/{orderId}/delivery/{quote,book,cancel}` | Customer own payments; Webhook HMAC verified; `FINANCE_STAFF`/`OUTLET_MANAGER`/`ORDER_STAFF`/`DISPATCHER` (`@outletGuard`) |
| **Support & Suggestions** | `SupportController`, `AdminSupportController`, `SuggestionController`, `AdminSuggestionController` | `/api/v1/support/tickets/**`, `/api/v1/admin/support/tickets/**`, `/api/v1/product-suggestions`, `/api/v1/admin/product-suggestions/**` | Customer own; `SUPER_ADMIN`/`BUSINESS_OWNER`/`SUPPORT_STAFF` global, outlet staff store/assignee scoped (`32264b5`) |
| **Notifications, Analytics, Audit** | `NotificationController`, `AdminNotificationController`, `AnalyticsController`, `AdminAuditController` | `/api/v1/notifications/**`, `/api/v1/admin/notifications/**`, `/api/v1/admin/analytics/{sales,daily-revenue,orders,inventory}`, `/api/v1/admin/audit-logs` | Customer own; Staff + outlet scoping |
| **MCP Server** | `McpController` | `POST /api/v1/admin/mcp` (`initialize`, `tools/list`, `tools/call`, `resources/list`, `resources/read` — 9 tools, 2 resources) | Staff roles + per-tool RBAC + `OutletScopeService` + `RateLimitFilter` (`60/60s`) |

---

## 2. Critical Journey Screen-to-API Trace

1. **Discover Outlet → Browse → Product Detail:**
   - Web: `LocationPage` (`POST /store-discovery`, `GET /geo/search`) → `HomePage`/`ProductsPage` (`GET /stores/{id}/products`) → `ProductDetailPage` (`GET /products/{slug}?storeId=...`, renders `ProductKeyDetails`, `ProductHighlights`, `ProductInformation`).
   - Mobile: `LocationScreen` → `HomeScreen` → `ProductScreen` (**Parity Gap:** renders `detailItems` and `infoSections`, **omits `product.highlights`**).
2. **Cart → Checkout → Order → Payment/COD:**
   - Web/Mobile: `CartPage`/`CartScreen` (`PUT /cart/items/{variantId}`, `POST /cart/validate`) → `CheckoutPage`/`CheckoutScreen` (`POST /checkout/quote`, `POST /checkout/orders` with `Idempotency-Key`) → `PaymentService` / Razorpay (`POST /payments/razorpay/verify`, `POST /webhooks/razorpay`).
3. **Admin Product Rich Metadata & Staff MFA:**
   - `ProductFormPage.jsx` → `PUT /admin/products/{id}` (**Regression:** cleared fields send `null`, which `CatalogAdminService.applyRichMetadata()` skips, retaining stale DB values).
   - `LoginPage.jsx` / `SettingsPage.jsx` → `POST /auth/staff/login`, `/auth/staff/mfa/{enroll,confirm,verify,disable}` (**Gap:** `StaffAuthService.login()` does not require/prompt MFA enrollment for unenrolled `SUPER_ADMIN`/`BUSINESS_OWNER`).
