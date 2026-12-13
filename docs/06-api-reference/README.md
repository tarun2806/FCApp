# 06 — API Reference

The OpenAPI 3 specification is maintained at [openapi.yaml](./openapi.yaml).

## Endpoint Groups (`/api/v1`)
- **Auth (`/api/v1/auth/**`)**: Phone OTP request/verify, staff password login, token refresh (`f2c_refresh` cookie or body), logout.
- **Public Discovery & Catalogue**: `GET /api/v1/categories`, `GET /api/v1/stores/{storeId}/products`, `GET /api/v1/stores/{storeId}/products/{id}`, `POST /api/v1/store-discovery`, `GET /api/v1/geo/{search,reverse}`, `GET /api/v1/brand`.
- **Cart & Wishlist**: `/api/v1/cart/**` (JWT or `X-Guest-Token` UUID), `/api/v1/wishlist/**`, cart migration endpoints.
- **Checkout, Orders & Payments**: `POST /api/v1/checkout` (`Idempotency-Key`), `GET /api/v1/orders/**`, `POST /api/v1/payments/verify`, `POST /api/v1/webhooks/razorpay` (HMAC-SHA256 verified), `POST /api/v1/webhooks/delivery/{provider}`.
- **Customer Account & Support**: `/api/v1/profile`, `/api/v1/addresses/**`, `/api/v1/notifications/**`, `/api/v1/support/**`, `/api/v1/suggestions`, `/api/v1/feedback`.
- **Admin (`/api/v1/admin/**`)**: Role-gated & outlet-scoped (`OutletGuard`) operations for stores, products, categories, CSV imports, inventory, pricing, orders, refunds, delivery dispatch/zones, coupons, staff, customers, support, audit logs, reports, and settings.
- **Standard Error Envelope (`ErrorResponse`)**: `{ code, message, details, timestamp, requestId }`.
