# 02 — Module Dependency Map & Boundary Findings

Method: static import analysis of all `import com.farmers2customers.<module>`
statements across `src/main/java`. Edges = module A imports classes from module B.

## Dependency graph (verified)

```
auth        -> common, store, user
user        -> auth, cart, common
catalog     -> cart, common, inventory, store
store       -> common, serviceability, user
inventory   -> cart, catalog, common
cart        -> catalog, common, serviceability, store, user
order       -> auth, cart, catalog, common, inventory, notification, payment, store, user
payment     -> common, order
delivery    -> common, order, payment, store
serviceability -> common, store, user
geo         -> common
notification-> auth, common, order, support, user
suggestion  -> common
support     -> catalog, common, notification, order, store, user
analytics   -> catalog, common, order, store
common      -> auth, delivery, inventory, notification, payment, store, user   ← INVERTED
```

## Finding M1 — Package cycle `auth ↔ user` (CONFIRMED)

- `auth → user`: `TokenService`, `StaffAuthService`, `ProfileAssembler` use
  `UserAccountService`, `UserAccount`, `UserRepository`, `User` entity.
- `user → auth`: `EmailVerificationService` uses `auth.service.TokenService` +
  `EmailSender`; `UserController` returns `auth.dto.UserProfileDto` via
  `auth.service.ProfileAssembler`.
- Java compiles package cycles fine, but it blocks clean modularization,
  enables accidental internals coupling, and would fail any future
  module-boundary enforcement (Modulith/ArchUnit).

## Finding M2 — Package cycle `order ↔ payment` (CONFIRMED)

- `order → payment`: `CheckoutService`, `OrderService`, `AdminOrderService`
  call `PaymentService` (gateway init, capture-on-delivery, refund flagging).
- `payment → order`: `PaymentService`, `RefundService`, `AdminPaymentService`
  use `Order`, `OrderItem`-adjacent entities + `OrderRepository`,
  `OrderStatusHistoryRepository`.
- Partially natural (payments belong to orders), but the bidirectional
  *service* dependency is the problem: order orchestration reaches into
  payment internals while payment reaches into order internals.

## Finding M3 — `common` is not a bottom layer (CONFIRMED)

`common` imports domain modules:
- `common/scheduler/SchedulerJobs` → `delivery`, `inventory`, `notification`,
  `payment` services. It is an **application orchestrator misplaced in common**.
- `common/audit/AuditLogMapper`, `AdminAuditController` → `store` + `user`
  entities/repositories (audit read-model reaching into domain internals).
- `common/config/WebConfig` → `auth.security.UserStatusInterceptor` (wiring —
  tolerable, but shows the layering leak).

## Finding M4 — Cross-module repository/entity access is the norm (CONFIRMED)

There is no enforced boundary: `CheckoutService` (order) directly injects
`cart`, `catalog`, `store`, `user` repositories; `InventoryService` (inventory)
uses `cart.entity.StockReservation` + `cart.repository.*` and `catalog`
repositories; `payment` uses `order` repositories. This is a **distributed-data
modular monolith** — acceptable if intentional, but currently undocumented and
unenforced, so it will silently grow.

## Finding M5 — No architecture tests

No ArchUnit/Spring Modulith dependency rules exist. Cycles M1–M3 are
undetectable by build today.

## Target direction (proposal — see 01)

1. Introduce explicit **module API surfaces** only where cycles force it:
   - `user` owns `UserAccountService`/`EmailSender` contract; `auth` depends on
     it. Move `TokenService`/`EmailSender` usage in `EmailVerificationService`
     behind a `user`-local port or relocate email-verification token issuance
     into `auth` (it already issues tokens).
   - `payment` exposes `PaymentFacade` (capture/refund-flag/init) consumed by
     `order`; `payment → order` reduced to order **read ports** (order lookup,
     status history write) or moved behind `order`'s own API.
2. Move `SchedulerJobs` → `common/jobs` is wrong; relocate to an
   `application`/`jobs` package or distribute jobs into owning modules with a
   shared `SchedulerLock` component left in `common`.
3. Audit read-model (`AuditLogMapper`/`AdminAuditController`) should consume
   store/user **DTOs**, not entities — or move audit query endpoints into the
   owning modules.
4. Adopt **ArchUnit** (lightweight, no infra) or **Spring Modulith**
   (verify Boot 4.1.3 compat — Modulith 2.x line) for enforced rules:
   `common` imports nothing domain; no cycles; cross-module access via
   `*.api`/`*.service` public types only.
5. Do NOT force `api/application/domain/infrastructure` folders into every
   module — current `controller/service/entity/repository/dto` layout is
   consistent and readable; formalize *allowed dependency directions* instead.

## Verification status

- M1, M2, M3, M4: **verified by direct import inspection** (files cited above).
- Modulith-on-Boot-4 compatibility: **UNVERIFIED** — check before adopting;
  ArchUnit is the low-risk default.
