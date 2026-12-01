# Backend Architecture

`backend` — Spring Boot modular monolith, package-per-domain under `com.farmers2customers`.

Domains: `auth`, `catalog`, `store`, `cart`, `inventory`, `order`, `payment`, `delivery`, `user`, `notification`, `support`, `suggestion`, `serviceability`, `analytics`, `common`.

`common` contains cross-cutting infrastructure only: `security` (JWT, filters, rate limit, request id), `error` (`ApiException`, `ErrorCode`, `GlobalExceptionHandler`), `audit`, `event`, `scheduler`, `config`.

Key rules:
- `store.service.OutletScopeService` is the canonical outlet-scope helper (`isAllOutlet`, `storeIdsForUser`, `hasAccess`).
- Idempotency is domain-specific per aggregate (orders, payments, refunds, cart migration, delivery bookings).
- Flyway migrations in `backend/src/main/resources/db/migration/` are immutable once applied.
- Controllers are thin; services own transactions/business rules; repositories stay inside their domain.
- Tests use Testcontainers MySQL; renamed integration tests live in `backend/src/test/java/com/farmers2customers/`.
