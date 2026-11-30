# Farmers2Customers — Architecture Decision Register (ADR)

**Version:** 1.0 · **Status:** Implemented — decisions below were approved and are now realized in code/infra. Retain as the architectural rationale record; later changes (e.g. Phase 6 evaluation) are documented in implementation reports.
Each entry: context, options, decision, rationale, trade-offs, future implications. Decisions marked **[Approved]** come from the business/stack approval and must not be silently changed.

---

## ADR-001 — Modular monolith backend **[Approved]**

- **Context:** 3 outlets, modest transaction volume, small team.
- **Options:** Microservices vs modular monolith.
- **Decision:** Single Spring Boot deployable; package-per-module (`com.farmers2customers.<module>`); modules communicate via service interfaces only.
- **Rationale:** Operational simplicity, single DB transaction boundary for checkout/inventory/payment, easier local dev; extraction path preserved by module boundaries.
- **Trade-offs:** Module discipline must be enforced in review (no cross-module repository access).
- **Future:** A module (e.g. delivery, notifications) can be extracted to a service if scale demands.

## ADR-002 — Shared backend for all clients **[Approved]**

- **Context:** Website, Android, iOS, admin dashboard.
- **Decision:** One REST API (`/api/v1`) serves all clients; business rules live only in backend.
- **Rationale:** Single source of truth for pricing, stock, authorization; no duplicated logic across React/React Native.
- **Trade-offs:** API must be designed for all client capabilities (e.g. push tokens, deep links).

## ADR-003 — Central product catalogue with outlet-specific listing **[Approved]**

- **Context:** Same products sold at 3 outlets with different prices/stock/availability.
- **Decision:** `products`/`product_variants` are global; `store_products` (availability), `store_product_prices`, `store_inventory` are per outlet.
- **Rationale:** One onboarding, independent outlet control; matches "created once" requirement.
- **Trade-offs:** Catalogue reads must join outlet tables; mitigated by indexes and caching.

## ADR-004 — Outlet-specific pricing with history

- **Context:** Prices change; orders must remain historically accurate.
- **Decision:** `store_product_prices` rows effective-dated (`effective_from`/`effective_to`); order items snapshot price at purchase.
- **Rationale:** Auditability and correct order totals.
- **Trade-offs:** Slightly more complex "current price" queries; index on `(store_id, variant_id, effective_to)`.

## ADR-005 — Outlet-specific inventory, two stock-tracking modes

- **Context:** Loose produce sold by weight (shared pool consumed per variant) vs packaged goods (per-variant stock).
- **Decision:** `products.stock_tracking` = `SHARED` | `PER_VARIANT`; `store_inventory` keyed accordingly.
- **Rationale:** Avoids over/under-selling both product shapes.
- **Trade-offs:** Two code paths for stock math; contained in inventory module.

## ADR-006 — Automatic outlet discovery **[Approved]**

- **Context:** Customer must not choose an outlet; overlapping 5 km radii possible.
- **Decision:** `POST /api/v1/store-discovery` ranks eligible outlets by fee, ETA, distance, stock coverage; returns recommended + list; customer sees disclosure and may explicitly switch.
- **Rationale:** Best fulfilment outcome; matches approved policy.
- **Trade-offs:** Requires coordinates (pending business data) and geospatial queries; Haversine in SQL/Java is sufficient at this scale.

## ADR-007 — ~5 km initial delivery radius, configurable **[Approved]**

- **Decision:** Per-outlet `delivery_radius_km` (default 5.00); optional `store_service_areas` (pincodes/polygons) for exceptions.
- **Rationale:** Business-confirmed coverage; configurable per outlet.
- **Trade-offs:** Straight-line distance may include unreachable spots; road distance only at checkout quote (cost control).

## ADR-008 — Compatible-items cart migration with confirmation **[Approved]**

- **Context:** Address/outlet change invalidates cart items/prices.
- **Decision:** Preview endpoint computes retained/unavailable/reduced/repriced items; confirm endpoint commits only on explicit customer confirmation; never silent removal or outlet switch.
- **Rationale:** Approved policy; prevents revenue leakage and customer distrust.
- **Trade-offs:** Two-step UX; preview must be fresh (revalidate on confirm).

## ADR-009 — One outlet per order **[Approved]**

- **Decision:** Order stores `store_id`; no split fulfilment; cart migration resolves to a single outlet.
- **Rationale:** Operational simplicity for fresh-produce fulfilment.
- **Trade-offs:** If no single outlet covers the cart, customer must remove items or the platform later supports explicit multi-order suggestion (P3).

## ADR-010 — Transactional stock reservation at checkout **[Approved]**

- **Decision:** Reserve only during order placement; `quantity_on_hand − quantity_reserved` = available; row locking/atomic updates; TTL expiry; release on failure/cancel.
- **Rationale:** Prevents overselling without cart-time lock contention.
- **Trade-offs:** Needs a sweeper job for expired reservations; reservation TTL configurable.

## ADR-011 — Provider-independent delivery adapter **[Approved]**

- **Context:** Provider not yet selected (Shiprocket Quick / Shadowfax / Porter candidates).
- **Decision:** `DeliveryProvider` interface: serviceability, quote, book, cancel, track, webhook-parse; one adapter per provider; `delivery_providers` table enables/configures.
- **Rationale:** Commercial choice remains open; webhooks and bookings isolated per provider.
- **Trade-offs:** Adapter must model lowest-common-denominator capabilities; provider-specific features behind capability flags.

## ADR-012 — Centralized backend authorization with outlet scoping **[Approved]**

- **Decision:** Spring Security JWT; roles + `store_users` membership checked server-side per request; SUPER_ADMIN/BUSINESS_OWNER all-outlet.
- **Rationale:** Security requirement; frontend guards insufficient.
- **Trade-offs:** Membership lookup per request — mitigated by caching with short TTL.

## ADR-013 — Environment separation dev/staging/prod

- **Decision:** Separate Spring profiles (`dev`/`staging`/`prod`), separate DBs/secrets, ECS Fargate deployment via GitHub Actions → ECR.
- **Rationale:** Safe releases, realistic staging.
- **Trade-offs:** More infra to maintain; Terraform under `infrastructure/` planned.

## ADR-014 — Images in object storage, not MySQL

- **Decision:** Product images in S3 (or Cloudinary — decision deferred to deployment phase) behind a storage interface; DB stores URLs/keys.
- **Rationale:** DB stays lean; CDN-friendly; cheap scaling.
- **Trade-offs:** Two candidate providers undecided (S3 vs Cloudinary — see srs-review 6.6).

## ADR-015 — UTC storage, IST business rules; INR money **[Approved]**

- **Decision:** `DATETIME` in UTC; hours/slots evaluated in `Asia/Kolkata`; money `DECIMAL(12,2)`/`BigDecimal`.
- **Rationale:** Correctness across timezones and rounding.

## ADR-016 — Authentication model

- **Decision:** Customers = phone + OTP (hashed challenge, expiry, attempt limit); staff = email + BCrypt password; JWT access (~15 min) + rotating opaque refresh (~30 days, hashed, family revocation on reuse).
- **Rationale:** OTP suits Indian mobile-first customers; passwords suit staff; rotation limits token-theft impact.
- **Alternatives:** Passwords for customers (rejected — UX), sessions (rejected — mobile + multi-client).
- **Dependency:** SMS OTP provider + DLT registration (pending).

## ADR-017 — Database: MySQL 8 + Flyway **[Approved]**

- **Decision:** Single MySQL 8 database; Flyway migrations in `backend/src/main/resources/db/migration/` are the only migration system; `database/` holds design drafts only.
- **Rationale:** Approved stack; avoids dual migration sources.
- **Trade-offs:** `schema-draft.sql` must be converted to versioned migrations on approval.

## ADR-018 — Redis usage (scoped)

- **Decision:** Redis for caching (catalogue, brand), rate limiting, short-lived locks — not required for Phase-1 correctness.
- **Rationale:** Approved "where justified"; avoids premature dependence.
- **Trade-offs:** Cache invalidation must be designed per use.

## ADR-019 — Web/Mobile clients: React+Vite+Tailwind (web), React Native+Expo (mobile) **[Approved]**

- JavaScript (not TypeScript) per approved stack — noted risk in srs-review §7; revisit if contract errors grow.

## ADR-020 — Payment: Razorpay candidate, verification-first **[Approved direction]**

- **Decision:** Server-created Razorpay orders; confirmation only via signature/webhook verification; idempotency keys; `webhook_events` dedup; refunds via gateway; COD as second method.
- **Rationale:** Never trust client callbacks; Razorpay is the approved candidate pending KYC.
- **Trade-offs:** KYC/compliance on critical path (PBD-INT-001).

---

# Phase 2 additions

## ADR-021 — Canonical store-discovery endpoint

- **Context:** Phase-1 docs used `GET /serviceability` + `PUT /cart/context`; master prompt requires `POST /api/v1/store-discovery`.
- **Decision:** `POST /api/v1/store-discovery` is canonical (accepts lat/lng, addressId, pincode, optional cartId for ranking). `GET /serviceability` and `/serviceability/address/{id}` remain as documented compatibility aliases returning the same payload.
- **Rationale:** Single discovery algorithm; POST allows cart-context ranking without overloading query strings.
- **Trade-offs:** Two paths serve the same logic — alias delegates to the same service; acceptable for transition.

## ADR-022 — Product listing returns unavailable items with status

- **Context:** Draft contract said `GET /products` returns "only available items" — contradicted approved show-unavailable policy (resolves audit item D-4).
- **Decision:** All outlet-assigned products returned; each variant carries `availabilityStatus` (IN_STOCK/LOW_STOCK/OUT_OF_STOCK/NOT_OFFERED/INACTIVE) + `availableQty`. Optional `?availability=` filter for clients that want only purchasable items.
- **Rationale:** Approved business policy; prevents cart confusion and supports outlet-switch offers.

## ADR-023 — Cart migration as explicit state machine

- **Context:** Preview/confirm needed persistence, expiry, idempotent confirm, and concurrency safety.
- **Decision:** `cart_migrations` (PREVIEWED→CONFIRMED|CANCELLED|EXPIRED|SUPERSEDED) + `cart_migration_items` per-item diff; preview ~10 min TTL; confirm requires Idempotency-Key and validates preview freshness; cart rows untouched until confirm TX.
- **Rationale:** Customer-confirmation policy; prevents double-apply and stale-price commits.
- **Trade-offs:** Two extra tables; justified by auditability and concurrency requirements.

## ADR-024 — Cart prices never stored

- **Decision:** `cart_items` holds only variant+quantity; prices resolved live from `store_product_prices` for the cart's `store_id`.
- **Rationale:** Eliminates stale-price class of bugs; single price source.
- **Trade-offs:** Every cart read joins pricing — cheap at this scale; cached per outlet.

## ADR-025 — `store_products` carries availability only

- **Decision:** The outlet↔product link stores `available` flag only; price lives in `store_product_prices`, stock in `store_inventory`.
- **Rationale:** Separates concerns; prevents accidental confusion between central catalogue and outlet data (Phase-2 requirement §6).
- **Trade-offs:** Three-table joins for outlet catalogue reads — indexed and cached.

## ADR-026 — Order item discount snapshot

- **Context:** Master prompt requires discounts preserved per item; draft schema lacked `discount_amount`.
- **Decision:** Added `order_items.discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0`; item snapshots immutable post-insert.
- **Rationale:** Historical accuracy for promotions.

## ADR-027 — New tables: consent_records, cart_migrations(+items), support_ticket_messages

- **Decision:** Added for DPDP consent capture, migration state, and ticket threading respectively. No other redundant tables introduced.
- **Rationale:** Each maps to an explicit requirement (FR-CUST-005, FR-CART-004/005, BR-SUP-001).

## ADR-028 — Guests cannot hold carts (initial release)

- **Decision:** `carts.user_id NOT NULL`; guest browsing allowed but cart/checkout require login (guest-cart merge deferred to P2/P3).
- **Rationale:** Avoids anonymous-cart abuse and merge complexity at launch; documented in SOFTWARE_REQUIREMENTS FR-CART-009 (P2).
- **Trade-offs:** Slightly higher checkout friction; revisit post-launch.

## ADR-029 — Webhook processing: insert-dedup then async process

- **Decision:** Webhook handlers insert `webhook_events` (UK source+event_id) in a short TX, commit, then process async; duplicates return 200 immediately.
- **Rationale:** Provider retries safe; handler failures retryable without blocking provider.
- **Trade-offs:** Brief eventual-consistency window on order status — acceptable, tracked via event status.

## ADR-030 — JWT asymmetric signing (RS256/ES256)

- **Decision:** Asymmetric JWT signatures; public key verifiable, private key in Secrets Manager; leaves room for token introspection/revocation service later.
- **Rationale:** Stronger key management posture than shared-secret HMAC.
- **Trade-offs:** Key rotation procedure needed (documented in SECURITY_ARCHITECTURE).
