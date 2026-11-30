# Farmers2Customers — System Architecture

**Version:** 2.0 (Phase 2) · **Status:** Implemented — deployed shape matches this design (modular monolith, ALB+WAF, ECS Fargate, RDS MySQL, ElastiCache Redis, S3+CloudFront). Terraform exists but has never been applied.
Supersedes the Phase-0 draft. Requirements baseline: `docs/requirements/*`; decisions: `ARCHITECTURE_DECISION_REGISTER.md`.

## 1. Overall architecture

Modular monolith: one Spring Boot 4 / Java 21 deployable serving all clients over versioned REST (`/api/v1`). One MySQL 8 database (Flyway migrations). Redis for caching/rate-limiting/locks. Object storage for images. External providers behind adapter interfaces.

```mermaid
flowchart LR
  subgraph Clients
    WEB[Customer Website<br/>React 19 + Vite + Tailwind v4]
    ADM[Admin + Outlet Dashboard<br/>React 19 + Vite + Tailwind v4]
    MOB[Mobile App<br/>React Native + Expo<br/>Android / iOS]
  end

  subgraph AWS["AWS ap-south-1"]
    CF[CloudFront + S3<br/>static web/admin builds]
    LB[ALB + TLS]
    API[Spring Boot API<br/>Modular Monolith]
    DB[(RDS MySQL 8<br/>Flyway-managed)]
    RD[(ElastiCache Redis)]
    S3[(S3 product images)]
    CW[CloudWatch<br/>logs, metrics, alarms]
  end

  subgraph External["External services"]
    RZP[Razorpay]
    DLV[Delivery Provider<br/>adapter-selected]
    MAPS[Geocoding/Maps]
    SMS[SMS OTP<br/>DLT-registered]
    FCM[Firebase Cloud Messaging]
  end

  WEB --> CF
  ADM --> CF
  MOB --> LB
  WEB --> LB
  ADM --> LB
  LB --> API
  API --> DB
  API --> RD
  API --> S3
  API --> CW
  API <--> RZP
  API <--> DLV
  API --> MAPS
  API --> SMS
  API --> FCM
  RZP -- webhooks --> LB
  DLV -- webhooks --> LB
```

## 2. Application communication

- All clients call the same REST API; no client talks to the DB or to external providers directly.
- Auth: `Authorization: Bearer <JWT access>`; refresh via `/auth/refresh`.
- Admin clients use `/api/v1/admin/**`; outlet scope enforced server-side per request.
- Webhooks arrive at public `/api/v1/webhooks/**` endpoints — signature-verified, deduplicated.
- Web/admin are static builds behind CloudFront+S3 (or served by the same CDN); mobile ships via EAS to stores.

```mermaid
sequenceDiagram
  participant C as Client (web/mobile/admin)
  participant API as Spring Boot
  participant DB as MySQL
  participant RD as Redis
  participant EXT as External provider
  C->>API: HTTPS request + Bearer token
  API->>API: authenticate + authorize (role + outlet scope)
  API->>RD: cache lookup (catalogue/brand/rate-limit)
  API->>DB: transactional read/write
  API->>EXT: provider call (payment/delivery/maps/sms)
  API-->>C: JSON response / error envelope
```

## 3. Backend module structure

Package-per-module under `com.farmers2customers`. Each module owns its tables; cross-module access only via service interfaces. Dependency direction is acyclic:

```mermaid
flowchart TB
  common[common<br/>errors, security, audit, config, money/time]
  auth[auth<br/>OTP, staff login, JWT, refresh]
  user[user<br/>profiles, addresses, consent]
  store[store<br/>outlets, hours, holidays, slots, staff links, service areas, settings]
  svc[serviceability<br/>discovery, ranking, distance]
  brand[brand<br/>brand + business identity]
  catalog[catalog<br/>categories, products, variants, images, import]
  inventory[inventory<br/>stock, movements, reservations]
  cartmod[cart + wishlist]
  ordermod[checkout + orders<br/>state machine, snapshots]
  payment[payment<br/>Razorpay, COD, refunds]
  delivery[delivery<br/>provider adapters, bookings, webhooks]
  promo[promotion<br/>coupons]
  notify[notification]
  support[support]
  analytics[analytics/reports]

  auth --> user
  svc --> store
  svc --> cartmod
  catalog --> store
  inventory --> catalog
  cartmod --> svc
  ordermod --> cartmod
  ordermod --> svc
  ordermod --> inventory
  ordermod --> promo
  ordermod --> payment
  ordermod --> delivery
  payment --> ordermod
  delivery --> ordermod
  notify -.events.-> ordermod
  analytics --> ordermod
  analytics --> inventory
```

Rules:
- No module imports another module's `repository`/`entity` packages — only its `service` API and DTOs.
- `ordermod` is the only module that orchestrates multi-module transactions (checkout, cancel, refund). It calls inventory/payment/delivery services; those services expose transaction-aware operations (`REQUIRED`/`MANDATORY` propagation).
- `common` has zero business dependencies.
- Circular dependencies are forbidden; module dependency review is part of PR checklist.

## 4. Per-client architecture

### 4.1 Customer website (`apps/customer-web`)

- React 19 + Vite + Tailwind v4, React Router, plain JavaScript.
- Feature-folder structure (`src/features/{auth,location,store-discovery,catalog,cart,cart-migration,checkout,payments,orders,tracking,profile,addresses,notifications,support}`) per `project-structure.md`.
- Thin `services/api` layer over fetch; JWT in memory + refresh token in httpOnly cookie (web) / secure storage (mobile).
- Guest browsing allowed; cart merge on login.

### 4.2 Admin dashboard (`apps/admin-web`)

- Same stack. Role-aware shell: nav filtered by permissions (cosmetic only — backend enforces).
- Feature folders per `project-structure.md`: dashboard, outlets, staff, products, inventory, bulk-import, orders, delivery, payments, refunds, coupons, analytics, reports, audit-logs, settings.
- Outlet context switcher for multi-outlet staff; all requests carry outlet scope implicitly via path/body.

### 4.3 Mobile (`apps/mobile`)

- React Native + Expo (managed), Android + iOS from one codebase.
- Feature parity with customer web for shopping flows; push via FCM (`expo-notifications`), device tokens registered through `/notifications/devices`.
- Location permission optional — manual address entry always available.
- Deep links for order tracking and payment return.

## 5. Backend architecture (detail in BACKEND_ARCHITECTURE.md)

- Layered per module: `controller → service → repository → entity`, plus `dto`, `mapper`, `validation`, module `exception`.
- Spring Security filter chain: JWT auth → role checks → outlet-scope check (`OutletAuthorizationService`) → controller.
- Transactions: `@Transactional` at service level; checkout/reservation/order-placement in single TX; external calls never inside DB transactions where avoidable (payment verify webhook TX is DB-only after signature check).
- Scheduling: `@Scheduled` jobs for reservation expiry sweeper, delivery-booking retries, import cleanup.
- Async: notification dispatch via `@Async`/event listeners; provider webhooks processed asynchronously after dedup insert.

## 6. Database architecture (detail in DATABASE_DESIGN.md)

- Single MySQL 8 (InnoDB, utf8mb4), UTC timestamps, `Asia/Kolkata` business rules.
- Central catalogue (`categories`, `products`, `product_variants`, `product_images`, `tax_classes`) + per-outlet tables (`store_products`, `store_product_prices`, `store_inventory`, `stock_movements`, `stock_reservations`, `store_users`, `store_settings`, `store_operating_hours`, `store_holidays`, `delivery_slots`, `store_service_areas`).
- Orders snapshot all commercial data; `orders.store_id` NOT NULL → one outlet per order.
- Money `DECIMAL(12,2)`; quantities `DECIMAL(12,3)`; coordinates `DECIMAL(10,7)`.

## 7. External integrations

| Integration | Interface | Failure handling |
|---|---|---|
| Razorpay | `PaymentGateway` adapter (create order, verify signature, refund, parse webhook) | Webhook retry-safe via `webhook_events`; manual reconciliation |
| Delivery provider | `DeliveryProvider` adapter (serviceability, quote, book, cancel, track, webhook) | Retry/backoff, staff alert, alternate provider |
| Geocoding/maps | `GeoService` (geocode address, distance) | Haversine fallback from stored coordinates; degrade gracefully |
| SMS OTP | `OtpSender` (hashed challenges in `otp_challenges`) | Dev mode logs OTP; rate limits |
| FCM | `PushSender` via device tokens | Notification status tracked; retries |

All provider credentials live in AWS Secrets Manager / env — never in repo or DB (`delivery_providers.config_json` holds non-secret config only).

## 8. Authentication architecture

- Customers: phone + OTP → JWT access (15 min) + rotating refresh (30 days, hashed, family revocation on reuse).
- Staff: email + BCrypt password → same token pair; roles in JWT; outlet scope resolved per request.
- OTP: hashed in `otp_challenges`, ≤10 min expiry, max attempts, single-use, rate-limited.
- First SUPER_ADMIN bootstrapped from env vars once.

## 9. Authorization architecture

- Spring Security: `@PreAuthorize` role checks + custom `OutletAccessEvaluator`.
- Every `/admin/stores/{storeId}/**` verifies `store_users` membership (cached ≤60 s); SUPER_ADMIN/BUSINESS_OWNER bypass.
- Customer resources scoped by `user_id` from JWT — never from request params.
- Detail: `SECURITY_ARCHITECTURE.md`.

## 10. File & image storage

- Product/import images → S3 (or Cloudinary — decision deferred, ADR-014) via `StorageService` interface; DB stores URLs/keys only.
- Uploads validated (MIME, size, image re-encode option), served via CDN.

## 11. Notification architecture

- `notifications` table = outbox; dispatcher sends via channel adapters (FCM push, SMS, email, in-app).
- Order/delivery/payment events emit domain events → notification module composes messages.
- Per-event channel matrix configurable; low-stock alerts target outlet staff.

## 12. Caching strategy

- Redis: public catalogue reads (per outlet), brand config, serviceability results (short TTL), rate-limit counters, distributed locks for reservation-critical sections (defence-in-depth alongside DB locking).
- Invalidation: catalogue/price/availability mutations evict affected keys; TTL bounds staleness.
- Never cache: carts, checkout quotes, orders, payments, authorization decisions beyond short-TTL membership.

## 13. Background jobs

| Job | Frequency | Purpose |
|---|---|---|
| Reservation sweeper | every 1 min | Expire `stock_reservations` past TTL → release stock, movement log |
| Delivery retry | every 5 min | Retry failed bookings w/ backoff; escalate to staff |
| Notification retry | every 5 min | Retry FAILED notifications |
| Import cleanup | daily | Purge stale uploaded files/previews |
| Reconciliation report | daily | Payment/COD settlement summary |

## 14. Error handling

- RFC-7807-style envelope: `{type,title,status,detail,code,errors[]}`; domain error codes (`OUT_OF_STOCK`, `OUTLET_NOT_SERVICEABLE`, `CART_MIGRATION_REQUIRED`…).
- Global `@ControllerAdvice`; validation errors mapped field-level; unexpected errors → 500 with correlation ID, never stack traces to client.

## 15. Logging & monitoring

- Structured JSON logs (logback + encoder), correlation ID per request (MDC), no PII/secret logging.
- Actuator health only exposed; CloudWatch dashboards/alarms on latency, error rate, DB connections, queue depth; planned error tracker.

## 16. Scalability

- Stateless API → horizontal ECS scaling; DB is the scaling boundary (read replicas later if needed).
- Pagination mandatory on all lists; indexes per DATABASE_DESIGN; catalogue caching.
- Designed for 3 outlets now, N outlets later — no outlet-count constants anywhere.

## 17. Reliability

- Checkout/order placement atomic; idempotency keys; optimistic locking (`version`) on mutable aggregates.
- Webhook dedup (`webhook_events` unique source+event_id) + replay-safe processors.
- RDS automated backups + point-in-time recovery; RPO ≤24 h / RTO ≤4 h (proposed).

## 18. Deployment architecture

```mermaid
flowchart LR
  GH[GitHub] -- Actions: test, build, push image --> ECR[Amazon ECR]
  ECR --> ECS[ECS Fargate service<br/>backend]
  ECS --> RDS[(RDS MySQL 8)]
  ECS --> EC[(ElastiCache Redis)]
  CF[CloudFront + S3] --> WEB[customer-web + admin-web builds]
  EAS[Expo EAS] --> STORES[Play Store / App Store]
  SM[Secrets Manager] --> ECS
```

- Profiles: `dev` (local docker compose MySQL+Redis), `staging`, `prod` — env-only config, no defaults for secrets.
- CI: backend `mvn verify` (Testcontainers), web `vitest` + `vite build`, mobile `expo-doctor` + export.
