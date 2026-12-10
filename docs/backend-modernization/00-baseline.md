# 00 — Baseline Architecture

Verified against the working tree on 2026-12-10. Branch `main`, HEAD `e1e7012`.
123 uncommitted changed/untracked files (frontend WIP + backend WIP: geo module,
delivery adapters, audit writer, dispatch roles). All preserved; nothing committed.

## Stack (verified `backend/pom.xml`)

- Java 21, Spring Boot **4.1.3**, `spring-boot-starter-webmvc`, `data-jpa`,
  `data-redis`, `security`, `validation`, `actuator`, `flyway` + `flyway-mysql`,
  `mysql-connector-j`, `nimbus-jose-jwt`, AWS SDK `s3` + `sesv2`.
- Tests: `spring-boot-starter-test`, `webmvc-test`, `spring-boot-testcontainers`,
  `testcontainers-junit-jupiter`, `testcontainers-mysql`.

## Shape

- **304** main Java files, **30** test classes, **32** controllers,
  **~190** mapping annotations, **37** Flyway migrations (V0001–V0037).
- Single deployable `Farmers2CustomersApplication`; package-per-domain under
  `com.farmers2customers` (16 modules + `common`).

## Module inventory (actual)

| Module | Files role | Key services |
|---|---|---|
| auth | OTP, JWT, refresh rotation | `TokenService`, `StaffAuthService`, `ProfileAssembler`, replay stores (`Local`/`Redis`) |
| user | profiles, addresses, email verify, account deletion | `UserAccountService(Impl)`, `AddressService`, `EmailVerificationService` |
| catalog | products/variants/categories/imports/outlet catalog | `OutletCatalogService`, seed, pricing |
| store | outlets, settings, slots, operating status, scope | `StoreManagementService`, `OutletScopeService`, geo helpers |
| inventory | stock, reservations, movements | `InventoryService` (atomic reserve, SKIP LOCKED reaper) |
| cart | carts (guest+user), wishlist | `CartService`, repositories |
| order | checkout, lifecycle, coupons, feedback | `CheckoutService`, `OrderService`, `AdminOrderService`, `CouponService` |
| payment | Razorpay, webhooks, refunds | `PaymentService`, `RefundService`, `WebhookDedupService`, `RazorpayGateway` |
| delivery | zones, bookings, provider adapters, dispatch | `DeliveryService`, `DeliveryDispatchService`, 5 adapters |
| serviceability | pincode/geo checks | discovery services |
| geo | geocoding abstraction (NEW WIP) | `GeoProvider`: Google/Photon, controller `/geo/*` |
| notification | email/push/prefs/scheduled | `NotificationService`, listeners, `email/` |
| suggestion | product suggestions | service+repos |
| support | tickets/chat | `TicketService` |
| analytics | sales/outlet metrics | controllers+services |
| common | error, security, audit, events, scheduler, config | see 02 for inversion findings |

## Data & infra

- MySQL 8 via HikariCP (`F2C_DB_POOL_SIZE` default 10); Flyway `validate`;
  spatial indexes (V0035); UTC JDBC.
- Redis optional: rate limiter, login throttle, refresh replay store —
  `f2c.security.rate-limit-backend` = `local` (dev) / `redis` (prod Terraform).
- Flyway migrations V0001–V0037; newest: dispatch roles/provider priorities
  (V0036), default variant backfill (V0037).

## Async / scheduled / events

- `SchedulerJobs` (5 jobs, MySQL `GET_LOCK` multi-instance guard):
  reservation expiry (60s), delivery SLA reaper (60s), notification dispatch
  (30s), webhook retry (5m), payment reconcile (15m).
- Domain events via `ApplicationEventPublisher` → `@Async` +
  `@TransactionalEventListener(AFTER_COMMIT)` listeners (email, delivery
  dispatch). **In-memory only — no durable outbox** (see 07).
- Provider integrations behind interfaces: `PaymentGateway` (Razorpay),
  `DeliveryProviderAdapter` ×5, `GeoProvider` ×2.

## Config highlights (`application.yml`)

- Graceful shutdown 30s; request-id in log pattern; actuator `health,metrics`.
- JWT: RSA keys via env (ephemeral dev), access 15m / refresh 30d,
  rotation grace 30s, OTP 5m/5 attempts/3-per-10m.
- CORS env-driven; trusted-proxies for XFF; `cookie-secure` flag;
  `f2c.payments.online-enabled` flag; geo provider auto/google/photon.

## Test baseline

30 test classes — heavy Testcontainers MySQL 8 integration coverage:
auth flows, refresh concurrency + replay durability (added previously),
checkout/order lifecycle, payment+delivery, inventory scheduler, geo,
RBAC/outlet isolation, guest carts, coupons/notifications, schema migration.
Selective-run policy per AGENTS.md.
