# Farmers2Customers — REST API Contract

**Version:** 2.0 (Phase 2) · Canonical name: `API_CONTRACT.md` · Companion spec: `openapi.yaml` (same directory)
**Status:** Implemented baseline — endpoints exist under `backend/.../controller/`; this contract may have drifted from code (e.g. webhook retry fields, refund flow). Verify against controllers before relying on exact shapes.

## 0. Conventions

- Base path `/api/v1`; JSON (`application/json`); UTF-8.
- Times ISO-8601 UTC. Money: JSON number, INR, 2 decimals. Quantities: number, ≤3 decimals.
- Auth header: `Authorization: Bearer <accessToken>`.
- **Auth levels:** `public` = none · `customer` = any authenticated user · `staff` = staff role · `outlet` = staff + `store_users` membership for `{storeId}` (SUPER_ADMIN/BUSINESS_OWNER bypass) · `admin` = SUPER_ADMIN/BUSINESS_OWNER only.
- **Idempotency:** `Idempotency-Key` header (UUID) required on `POST /checkout/place`, `POST /payments/razorpay/verify`, and all provider booking mutations. Same key + same payload → same result; same key + different payload → `409 IDEMPOTENCY_CONFLICT`.
- **Pagination:** `?page=0&size=20&sort=field,asc` → `{ "content": [...], "page": 0, "size": 20, "totalElements": n, "totalPages": n }`. Max `size=100`.
- **Errors** (RFC-7807 style):

```json
{ "type": "about:blank", "title": "Unprocessable Entity", "status": 422,
  "detail": "Cart contains unavailable items",
  "code": "CART_INVALID",
  "errors": [{ "field": "items[2].quantity", "message": "exceeds available stock" }] }
```

Standard codes: `VALIDATION_ERROR` 400 · `UNAUTHENTICATED` 401 · `FORBIDDEN`/`OUTLET_ACCESS_DENIED` 403 · `NOT_FOUND` 404 · `CONFLICT`/`IDEMPOTENCY_CONFLICT`/`INVALID_STATE_TRANSITION` 409 · `UNPROCESSABLE`/`OUT_OF_STOCK`/`OUTLET_NOT_SERVICEABLE`/`CART_MIGRATION_REQUIRED`/`PAYMENT_FAILED`/`COUPON_INVALID` 422 · `RATE_LIMITED` 429 · `EXTERNAL_SERVICE_ERROR` 502.

- **Status codes:** 200 read/update · 201 create · 202 accepted-async · 204 delete.
- Webhook endpoints are `public` transport but require provider signature verification; failures return 4xx so providers retry.

---

## 1. Authentication

| Method | Path | Auth | Idempotent | Description |
|---|---|---|---|---|
| POST | `/auth/otp/request` | public | — | `{ "phone": "+9198XXXXXX20" }` → `{ "expiresInSeconds": 300 }`. Rate-limited per phone+IP. Always 200 (no user enumeration). |
| POST | `/auth/otp/verify` | public | — | `{ "phone", "code" }` → `TokenResponse`. Creates customer on first verify. Errors: `OTP_INVALID`, `OTP_EXPIRED`, `OTP_ATTEMPTS_EXCEEDED` (429 after N requests). |
| POST | `/auth/staff/login` | public | — | `{ "email", "password" }` → `TokenResponse`. Errors: `INVALID_CREDENTIALS` 401, `ACCOUNT_DISABLED` 403. Rate-limited. |
| POST | `/auth/refresh` | public | — | `{ "refreshToken" }` → new `TokenResponse` (rotation). Reuse of rotated token → family revoked, `TOKEN_REUSE_DETECTED` 401. |
| POST | `/auth/logout` | public | — | `{ "refreshToken" }` → 204; revokes token. |

`TokenResponse`:
```json
{ "accessToken": "eyJ…", "refreshToken": "rt_…", "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { "id": 12, "userType": "CUSTOMER", "fullName": "…", "phone": "+91…",
            "email": null, "roles": ["CUSTOMER"], "storeIds": [] } }
```
Staff `user` additionally carries `roles: ["OUTLET_MANAGER",…]`, `storeIds: [1,2]`.

## 2. Customers & addresses

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/users/me` | any | Own profile |
| PATCH | `/users/me` | any | `{fullName?, email?, marketingConsent?}` |
| DELETE | `/users/me` | customer | Account deletion request → 202 (DPDP); PII anonymised per policy |
| GET | `/addresses` | customer | Own non-deleted addresses |
| POST | `/addresses` | customer | Create (fields below) |
| PUT | `/addresses/{id}` | customer | Update own |
| DELETE | `/addresses/{id}` | customer | Soft delete → 204 |
| POST | `/addresses/{id}/default` | customer | Set default |

Address body:
```json
{ "label": "Home", "contactName": "Ravi", "contactPhone": "+9198…",
  "line1": "12, 5th Main", "line2": null, "landmark": "Near park",
  "area": "HSR Layout", "city": "Bengaluru", "state": "Karnataka",
  "pincode": "560102", "latitude": 12.9121, "longitude": 77.6471 }
```
Validation: phone E.164 Indian mobile; pincode 6 digits; lat∈[−90,90], lng∈[−180,180]. `latitude/longitude` optional but **paired** — one without the other → 400 `VALIDATION_ERROR`; clients resolve coordinates first via `GET /geo/search` (below) or the map pin-drop; pin-drop accepted.

## 3. Brand, stores, discovery

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/brand` | public | Brand/business config for clients |
| GET | `/stores` | public | Active outlets (public fields only: id, code, name, area, city, distance when `?lat&lng` given) |
| GET | `/stores/{id}` | public | Outlet detail (public fields) |
| POST | `/store-discovery` | public/customer | **Canonical discovery endpoint** (resolves D-1). Body: `{ "latitude"?, "longitude"?, "addressId"?, "pincode"? }` — exactly one location source required. Returns ranked eligible outlets. |
| GET | `/geo/search?q=&limit=&lat=&lng=` | public | Geocoding proxy (backend-proxied provider; rate-limited 300/min/IP). → `{ query, results: [{ id, label, locality, city, state, pincode, latitude, longitude }] }`. 429 `RATE_LIMITED`, 503 `SERVICE_UNAVAILABLE` on provider failure. |
| GET | `/geo/reverse?lat=&lng=` | public | Reverse geocode a map pin → `{ latitude, longitude, label, locality, city, state, pincode, resolved }`; `resolved:false` still returns the requested coordinates. |
| GET | `/serviceability?lat=&lng=` | public | Convenience alias → same result as store-discovery for a bare coordinate (kept for contract compatibility) |
| GET | `/serviceability/address/{addressId}` | customer | Discovery for a saved address |
| GET | `/stores/{id}/products` | public | Outlet-scoped catalogue — **returns ALL assigned products with `availabilityStatus`** (In Stock / Low Stock / Out of Stock / Not Offered / Inactive). Query: `categoryId, q, availability, minPrice, maxPrice, sort, page, size` |
| GET | `/stores/{id}/availability` | public | Bulk availability map `{ "items": [{ "variantId", "status", "availableQty" }] }` for cart validation/preload |
| GET | `/products/{slug}?storeId=` | public | Product detail for an outlet context: variants + outlet price + availability status |

`POST /store-discovery` request:
```json
{ "latitude": 12.9121, "longitude": 77.6471 }
```
Response:
```json
{ "serviceable": true,
  "location": { "latitude": 12.9121, "longitude": 77.6471, "resolvedAddress": "…" },
  "outlets": [
    { "storeId": 1, "code": "OUT-001", "name": "HSR Layout", "area": "HSR Layout",
      "distanceKm": 1.8, "etaMinutes": 32, "deliveryFee": 25.00,
      "openNow": true, "rank": 1, "recommended": true,
      "reasons": ["closest", "in_stock_for_cart"] }
  ],
  "recommendedStoreId": 1 }
```
Rules: distance = Haversine straight-line vs `delivery_radius_km`; road distance/ETA via geo provider at quote time only; outlets must be ACTIVE + `accepting_orders` + within hours + have coordinates; ranking = deliveryFee asc → ETA asc → distance asc → cart-coverage desc (when cart context supplied via `cartId`). `serviceable=false` + empty `outlets` when outside all areas. Never invent coordinates — outlets with NULL coords are excluded.

## 4. Catalogue (admin)

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/categories` | public | Category tree (active only for public; `?all=true` staff) |
| GET/POST | `/admin/categories`, `/admin/categories/{id}` PUT/DELETE | admin(catalogue) | Manage tree; delete = deactivate if referenced |
| GET/POST | `/admin/products`, `/admin/products/{id}` GET/PUT | admin(catalogue) | Product CRUD; DELETE → deactivate |
| POST | `/admin/products/{id}/images` | admin(catalogue) | Multipart upload; MIME+size validated |
| DELETE | `/admin/products/{id}/images/{imageId}` | admin(catalogue) | Remove image |
| POST/PUT/DELETE | `/admin/products/{id}/variants[/{variantId}]` | admin(catalogue) | Variant CRUD |
| GET | `/admin/imports/template` | admin(catalogue) | CSV/XLSX template download |
| POST | `/admin/imports` | admin(catalogue) | Upload → validation; returns importId + preview summary |
| GET | `/admin/imports/{id}` | admin(catalogue) | Preview rows + errors + duplicate SKUs |
| POST | `/admin/imports/{id}/apply` | admin(catalogue) | `{ "mode": "CREATE_ONLY" \| "UPDATE_EXISTING", "confirm": true }` — UPDATE_EXISTING requires explicit confirm; never silently overwrites |
| GET | `/admin/imports` | admin(catalogue) | Import history (paginated) |

## 5. Outlet catalogue, pricing, inventory (admin)

All paths outlet-scoped → auth `outlet` (or `admin`); SUPER_ADMIN/BUSINESS_OWNER bypass.

| Method | Path | Description |
|---|---|---|
| GET | `/admin/stores/{storeId}/products` | Outlet catalogue rows: product + variant + availability + current price + stock flag |
| PUT | `/admin/stores/{storeId}/products/{productId}/availability` | `{ "available": true }` — toggles `store_products.available` |
| PUT | `/admin/stores/{storeId}/variants/{variantId}/price` | `{ "sellingPrice": 42.00, "mrp": 50.00 }` → closes current price row, inserts new (history preserved) |
| GET | `/admin/stores/{storeId}/inventory?lowStock=true&page=` | Stock levels (on_hand, reserved, available, threshold) |
| POST | `/admin/stores/{storeId}/inventory/{inventoryId}/adjustments` | `{ "type": "ADJUSTMENT\|WASTAGE\|RECEIPT\|RETURN", "quantityDelta": -2.5, "reason": "…" }` — reason mandatory; writes stock_movements + audit |
| GET | `/admin/stores/{storeId}/stock-movements?from=&to=&type=` | Movement ledger (paginated) |

## 6. Cart, migration, wishlist

| Method | Path | Auth | Idempotent | Description |
|---|---|---|---|---|
| GET | `/cart` | customer | — | Cart priced live for `store_id` context; each item: variant, qty, unitPrice, lineTotal, availabilityStatus |
| PUT | `/cart/context` | customer | — | `{ "addressId" }` → runs discovery, sets browsing outlet, returns migration preview if items affected (or `migrationRequired: true`) |
| PUT | `/cart/items/{variantId}` | customer | — | `{ "quantity": 2 }` (0 removes). Rejects unavailable items `422 OUT_OF_STOCK`/`NOT_OFFERED`. Never reserves stock. |
| DELETE | `/cart/items/{variantId}` | customer | — | Remove |
| POST | `/cart/validate` | customer | — | Re-validate cart vs current outlet/prices/stock → `{ valid, issues[] }`; issues trigger migration preview |
| POST | `/cart/migration/preview` | customer | — | `{ "addressId"? }` or `{ "storeId" }` → computes diff vs candidate outlet(s): per-item action (RETAINED/UNAVAILABLE/QTY_REDUCED/REPRICED/REMOVED), old/new prices, new totals, delivery fee, ETA. Creates `cart_migrations` PREVIEWED row (expires ~10 min). Response includes `migrationId`. |
| POST | `/cart/migration/confirm` | customer | ✅ Idempotency-Key | `{ "migrationId" }` → atomically applies preview (new store_id, adjusted quantities); rejects if preview expired/superseded (`409`). Never removes items silently — only applies what preview showed. |
| POST | `/cart/migration/cancel` | customer | — | `{ "migrationId" }` → CANCELLED; cart untouched |
| GET/POST/DELETE | `/wishlist`, `/wishlist/items/{productId}` | customer | — | Wishlist management |

Migration preview response excerpt:
```json
{ "migrationId": 88, "fromStore": { "id": 1, "name": "HSR Layout" },
  "toStore": { "id": 2, "name": "Devarachikkanahalli", "distanceKm": 2.4 },
  "expiresAt": "2026-11-22T10:10:00Z",
  "items": [
    { "variantId": 501, "productName": "Tomatoes", "variantName": "1 kg",
      "action": "REPRICED", "oldQuantity": 2, "newQuantity": 2,
      "oldUnitPrice": 40.00, "newUnitPrice": 38.00,
      "oldLineTotal": 80.00, "newLineTotal": 76.00 },
    { "variantId": 777, "action": "UNAVAILABLE", "reason": "OUT_OF_STOCK" }
  ],
  "totals": { "oldGrandTotal": 210.00, "newGrandTotal": 196.50,
              "deliveryFee": { "old": 25.00, "new": 20.00 } },
  "requiresItemRemoval": true }
```
If `requiresItemRemoval`, client must let customer remove flagged items before confirm; confirm rejects while REQUIRED removals pending.

## 7. Checkout & orders (customer)

| Method | Path | Auth | Idempotent | Description |
|---|---|---|---|---|
| POST | `/checkout/quote` | customer | — | `{ "addressId", "couponCode"?, "paymentMethod": "ONLINE"\|"COD", "deliveryMode": "ON_DEMAND"\|"SCHEDULED", "slotId"? }` → totals, deliveryFee, etaMinutes, eligibility errors. Revalidates cart live. |
| POST | `/checkout/place` | customer | ✅ | Same body + `customerNote?` → creates order (PENDING_PAYMENT for ONLINE, CONFIRMED for COD), reserves stock in one TX. Returns `{ orderNumber, status, payment?: { razorpayOrderId, amount, currency, keyId } }`. Errors: `OUT_OF_STOCK`, `MIN_ORDER_NOT_MET`, `COD_NOT_ELIGIBLE`, `CART_MIGRATION_REQUIRED`, `OUTLET_NOT_SERVICEABLE`. |
| GET | `/orders` | customer | — | Own orders, paginated, filter `status` |
| GET | `/orders/{orderNumber}` | customer | — | Detail: items, totals, status history, payment summary, delivery tracking |
| POST | `/orders/{orderNumber}/cancel` | customer | — | Allowed until configured status (PBD pending; default PACKED); → 202, triggers release/refund flow |
| POST | `/orders/{orderNumber}/reorder` | customer | — | Copies currently-available items into cart; returns `{ added, unavailable[] }` |

Quote response:
```json
{ "storeId": 1, "storeName": "HSR Layout",
  "items": [{ "variantId": 501, "quantity": 2, "unitPrice": 40.00, "lineTotal": 80.00, "taxAmount": 0 }],
  "itemsSubtotal": 180.00, "discountTotal": 10.00, "deliveryCharge": 25.00,
  "taxTotal": 0.00, "grandTotal": 195.00,
  "coupon": { "code": "FRESH10", "valid": true },
  "delivery": { "mode": "ON_DEMAND", "etaMinutes": 32, "slot": null },
  "paymentMethods": ["ONLINE", "COD"], "minOrderValue": 99.00, "eligible": true }
```

## 8. Orders (outlet fulfilment, admin)

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/admin/stores/{storeId}/orders?status=&from=&to=` | outlet | Order queue, paginated |
| GET | `/admin/stores/{storeId}/orders/{orderId}` | outlet | Detail incl. items + history |
| POST | `/admin/stores/{storeId}/orders/{orderId}/status` | outlet | `{ "toStatus": "PREPARING", "note": "…" }` — validated state machine; invalid → `409 INVALID_STATE_TRANSITION` |
| PUT | `/admin/stores/{storeId}/orders/{orderId}/items/{itemId}` | outlet | `{ "packedQuantity": 1.9, "fulfilmentStatus": "PACKED"\|"UNAVAILABLE"\|"SUBSTITUTED" }` — weight-variance capture |
| POST | `/admin/stores/{storeId}/orders/{orderId}/reject` | outlet | `{ "reason" }` → REJECTED → auto refund path |
| POST | `/admin/stores/{storeId}/orders/{orderId}/delivery/quote` | outlet | Quotes from enabled providers → `[{provider, amount, etaMinutes}]` |
| POST | `/admin/stores/{storeId}/orders/{orderId}/delivery/book` | outlet | `{ "providerCode", "deliveryCharge" }` Idempotent — books via adapter |
| POST | `/admin/stores/{storeId}/orders/{orderId}/delivery/cancel` | outlet | Cancel booking via adapter |
| GET | `/admin/delivery-providers` / PUT `/{code}` | admin | List/configure providers (enable, priority, non-secret config) |

## 9. Payments & refunds

| Method | Path | Auth | Idempotent | Description |
|---|---|---|---|---|
| POST | `/payments/razorpay/verify` | customer | ✅ | `{ "razorpayOrderId", "razorpayPaymentId", "razorpaySignature" }` → HMAC verify → order CONFIRMED. Errors: `PAYMENT_SIGNATURE_INVALID`, `PAYMENT_FAILED` |
| POST | `/webhooks/razorpay` | public+sig | — | `X-Razorpay-Signature` verified; dedup via `webhook_events`; handles `payment.captured/failed`, `refund.*` |
| POST | `/webhooks/delivery/{providerCode}` | public+sig | — | Provider-specific signature; dedup; maps to delivery_events + order status |
| GET | `/admin/payments?storeId=&status=&from=&to=` | finance/admin | — | Payment list (finance sees all; outlet sees own COD totals only per matrix) |
| GET | `/admin/payments/{id}/transactions` | finance | — | Transaction ledger |
| POST | `/admin/orders/{orderId}/refunds` | finance | ✅ | `{ "amount", "reason", "channel": "GATEWAY\|UPI\|BANK\|STORE_CREDIT" }` → refund row + gateway call for GATEWAY |
| GET | `/admin/refunds?status=` | finance | — | Refund queue |
| GET | `/admin/reconciliation/cod` | finance | — | COD collected vs remitted reconciliation |

## 10. Coupons, notifications, support, analytics

| Method | Path | Auth | Description |
|---|---|---|---|
| GET/POST/PUT | `/admin/coupons[/{id}]` | admin | CRUD; scope fields storeId/categoryId nullable |
| POST | `/coupons/validate` | customer | `{ "code", "cartContext" }` → discount preview (also embedded in quote) |
| GET | `/notifications` | customer | Own notifications, paginated; `?unread=true` |
| POST | `/notifications/{id}/read` | customer | Mark read |
| POST | `/notifications/devices` | customer | `{ "platform", "token" }` register FCM device |
| DELETE | `/notifications/devices/{token}` | customer | Unregister |
| GET/POST | `/support/tickets`, `/support/tickets/{id}` GET | customer | Create/list/detail own tickets |
| POST | `/support/tickets/{id}/messages` | customer | Reply `{ "body" }` |
| GET/PUT | `/admin/support/tickets[/{id}]`, `…/messages` | support | Queue, assign, reply, resolve |
| GET | `/admin/analytics/sales?storeId=&from=&to=` | admin/owner/manager | Revenue, orders, AOV; storeId omitted = combined (admin roles only) |
| GET | `/admin/analytics/inventory?storeId=` | outlet/admin | Stock valuation, low stock, wastage |
| GET | `/admin/analytics/orders?storeId=&from=&to=` | admin/owner/manager | Status distribution, cancellations, delivery failures |

## 11. Administration

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/admin/stores` | staff | Outlets visible to caller (all for admin roles; assigned for managers) |
| GET | `/admin/stores/{storeId}` | outlet | Outlet detail |
| POST | `/admin/stores` | admin | Create outlet `{code,name,address…,latitude,longitude,deliveryRadiusKm}` |
| PUT | `/admin/stores/{storeId}` | outlet(own)/admin | Update profile/coords/radius/contact |
| PUT | `/admin/stores/{storeId}/status` | outlet(own)/admin | `{ "status": "DRAFT\|ACTIVE\|PAUSED\|CLOSED\|INACTIVE", "acceptingOrders": true }` |
| GET/PUT | `/admin/stores/{storeId}/hours`, `/admin/hours` | outlet(own)/admin | Shared hours + per-outlet overrides, holidays |
| GET | `/admin/stores/{storeId}/service-areas?active=&pincode=&q=` | outlet | Service areas (pincode/geo coverage) driving pincode discovery |
| POST | `/admin/stores/{storeId}/service-areas` | outlet(own)/admin | Add `{name?,pincode?\|lat+lng,radiusKm?,active?}` — pincode unique per outlet, 6 digits |
| PUT | `/admin/stores/{storeId}/service-areas/{areaId}` | outlet(own)/admin | Update area; same duplicate-pincode rule |
| PUT | `/admin/stores/{storeId}/service-areas/{areaId}/status` | outlet(own)/admin | `{ "active": true\|false }` |
| DELETE | `/admin/stores/{storeId}/service-areas/{areaId}` | outlet(own)/admin | Remove area (204) |
| GET/POST/PUT | `/admin/staff[/{userId}]` | admin | Staff CRUD: `{fullName,email,password,roles[],storeIds[]}` |
| GET/PUT | `/admin/brand` | admin | Brand + business identity |
| GET/PUT | `/admin/settings?storeId=` | admin | store_settings keys (min order, delivery charges, COD rules, TTL) |
| GET | `/admin/audit-logs?entityType=&storeId=&actorId=` | admin | Audit trail, paginated |
| GET | `/admin/reports/**` | scoped | Sales/inventory/order/payment/customer reports per matrix |

## 12. Webhook security contract

- Razorpay: verify `X-Razorpay-Signature` = HMAC_SHA256(body, webhook_secret). Reject 401 on mismatch.
- Delivery providers: per-adapter signature/token verification documented when provider selected.
- All: insert `webhook_events(source,event_id)` first — `UK(source,event_id)` makes duplicates return 200 `{"status":"duplicate"}` without reprocessing; process async; mark PROCESSED/FAILED.
- Replay protection: event timestamp tolerance window (e.g. 5 min) + dedup table.
- Payloads stored raw (JSON) for audit/replay.

## 13. Endpoint → requirement traceability (key)

| Requirement | Endpoint(s) |
|---|---|
| FR-DISC-001..009 | POST /store-discovery, GET /serviceability* |
| FR-CAT-006/007 | GET /stores/{id}/products, GET /products/{slug} |
| FR-OCAT-002/006 | GET /stores/{id}/products, GET /stores/{id}/availability |
| FR-CART-004/005 | POST /cart/migration/preview, /confirm, /cancel |
| FR-CART-007 | POST /cart/validate |
| FR-CHK-001/006 | POST /checkout/quote, /checkout/place |
| FR-INV-003/004 | (internal) reservation inside /checkout/place; sweeper job |
| FR-PAY-001/002 | /payments/razorpay/verify, /webhooks/razorpay |
| FR-DLV-003/004 | delivery booking endpoints, /webhooks/delivery/{provider} |
| FR-ADM-002 | all `/admin/stores/{storeId}/**` |
