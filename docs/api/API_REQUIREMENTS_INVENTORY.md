# Farmers2Customers — API Requirements Inventory

**Version:** 1.0 · **Status:** Implemented — the endpoint groups below now exist as controllers under `backend/src/main/java/com/farmers2customers/*/controller/`; retained as the requirements-to-API mapping.
This document lists the API *groups* needed and their purpose/authorization. Detailed request/response schemas live in `docs/api/api-contract.md` (draft contract, P0-06). The required endpoint concepts from the master prompt are mapped at the end.

**Conventions:** base `/api/v1`; JSON; `Authorization: Bearer` for protected routes; admin under `/api/v1/admin/**`; public = no auth; customer = any authenticated user; staff = role + outlet scope enforced server-side.

---

## API groups

| Group | Purpose | Auth | Phase |
|---|---|---|---|
| **Authentication** | OTP request/verify (customer), staff login, refresh rotation, logout | public | Foundation |
| **Users** | Profile read/update, account deletion | customer/staff | Foundation/P3 |
| **Addresses** | CRUD delivery addresses, default, geocoding support | customer | Foundation |
| **Store discovery** | `POST /store-discovery` — ranked eligible outlets for a location | public (+customer for saved address) | Foundation |
| **Outlets (stores)** | Public outlet list/detail; admin outlet CRUD, status, hours, holidays | public / staff | Foundation |
| **Categories** | Category tree read; admin manage | public / staff | P2 |
| **Products** | Outlet-scoped listing, detail, search, filter | public | P2 |
| **Variants** | Variant read (via product); admin manage | public / staff | P2 |
| **Pricing** | Outlet-specific price read; admin price set (effective-dated) | public / staff | P2 |
| **Availability** | Per-outlet availability status per product/variant | public | P2 |
| **Inventory** | Stock levels read; admin adjustments, movements | staff (outlet-scoped) | P2 |
| **Bulk import** | Template download, upload preview, apply, history | staff | P2 |
| **Cart** | Get/update cart, item add/update/remove, context set | customer | P3 |
| **Cart migration** | Preview + confirm on outlet/address change; validate | customer | P3 |
| **Wishlist** | List/add/remove | customer | P3 |
| **Checkout** | Quote, place order, delivery quote | customer | P3 |
| **Orders** | Customer order list/detail/cancel/reorder; outlet fulfilment queue + status transitions | customer / order staff | P3 |
| **Payments** | Razorpay verify, payment status; refund initiation | customer / finance staff | P4 |
| **Refunds** | Refund requests (customer COD channel), processing, status | customer / finance | P4 |
| **Delivery** | Provider admin config; booking, cancel, track; provider webhooks | staff / public(webhook) | P5 |
| **Coupons** | Validate at checkout; admin CRUD with outlet/category scope | customer(quote) / staff | P3–P4 |
| **Notifications** | List own notifications; register device tokens | customer | P6 |
| **Support** | Tickets create/list/reply | customer / support staff | P3+ |
| **Administration** | Staff management, roles, outlet assignment, settings, brand, audit logs | SUPER_ADMIN / BUSINESS_OWNER (+scoped managers) | Foundation+ |
| **Analytics** | Sales/inventory/order/payment reports, combined or per outlet | owner/manager/finance scoped | P2+ |
| **Brand** | `GET /brand` public config for clients | public | Foundation |
| **Health** | Actuator health for infra | public(internal) | Foundation |

## Required endpoint concepts (master prompt §15)

| Required concept | Mapped to | Status |
|---|---|---|
| `POST /api/v1/store-discovery` | Store discovery group | In contract as `POST /serviceability`-style discovery — **naming to be reconciled in API design phase** (see consistency audit) |
| `GET /api/v1/stores/selected` | Cart context / discovery result | Covered by cart `PUT /cart/context` + discovery response; explicit endpoint TBD in contract phase |
| `GET /api/v1/stores/{id}/products` | Products group | Covered (`/products?storeId=`) — path-style variant to be decided |
| `GET /api/v1/stores/{id}/availability` | Availability group | Covered conceptually; endpoint TBD |
| `POST /api/v1/cart/migration/preview` | Cart migration | **New — not yet in api-contract.md; add in contract phase** |
| `POST /api/v1/cart/migration/confirm` | Cart migration | **New — add in contract phase** |
| `POST /api/v1/cart/validate` | Cart validation | **New — add in contract phase** |
| `POST /api/v1/checkout/quote` | Checkout | Covered (`/checkout/quote`) |

## Design rules for the contract phase

1. All endpoints versioned under `/api/v1`; admin under `/api/v1/admin/**`.
2. Mutating checkout/payment/delivery calls accept `Idempotency-Key`.
3. Webhook endpoints are public but signature-verified and deduplicated (`webhook_events`).
4. Outlet-scoped reads filter by caller's authorised outlets; writes verify `store_users` membership.
5. Unavailable products are returned with status fields, not omitted.
6. Money as decimal INR; times ISO-8601 UTC.
7. Errors follow the RFC-7807-style envelope already defined in `api-contract.md`.
