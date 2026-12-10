# 01 — Target Architecture

## Decision: keep the modular monolith — confirmed correct

Evidence supports it: single RDS/MySQL, single ECS service, bounded team,
transaction-heavy domain (order+inventory+payment must be atomic). No
microservice driver exists. Spring Modulith optional — see below.

## Target layering (evolution, not rewrite)

Keep current `module/{controller,service,entity,repository,dto}` layout —
it is consistent and readable. Formalize **dependency rules** instead of
forcing folder restructuring:

```
common      → java/stdlib only (+ maybe shared kernel types it owns)
geo         → common
serviceability → common, store(read), user(read)
user        → common, auth-interfaces
catalog     → common, store(read), inventory(service)
store       → common, serviceability, user(read)
cart        → common, catalog(read), store(read), serviceability, user(read)
inventory   → common, cart(entities — stock_reservation/movement live here), catalog(read)
order       → cart, catalog, store, user, inventory, notification, payment(api), auth(read)
payment     → common, order(read-model port)
delivery    → common, order(read), payment(webhook-inbox reuse), store(read)
notification→ common, auth, user, order(read), support(read)
suggestion  → common
support     → common, catalog, store, user, notification, order(read)
analytics   → common, catalog, order(read), store(read)
auth        → common, store, user(interfaces)
```

Rules to enforce (ArchUnit or Modulith):
1. `common` imports **no** domain module. (Move `SchedulerJobs` out — see M3.)
2. No package cycles (break auth↔user, order↔payment).
3. Cross-module access only to `*.service`/`*.api` public types + entities
   where the entity is genuinely shared (cart stock tables owned by cart).
4. `payment` never calls `order` write-paths; `order` calls `payment` via a
   narrow `PaymentFacade`.

## Module API surfaces (introduce only where cycles demand)

- `user.api`: `UserAccountService` (already exists), `EmailSender` port —
  `auth` depends on it; move `TokenService` dependency out of
  `EmailVerificationService` (issue verification tokens via a `user`-local
  mechanism or move the service).
- `payment.api`: `PaymentFacade` — `initializeGatewayOrder`, `captureCodOnDelivery`,
  `flagRefundIfNeeded`, `verifyRazorpay`, `handleRazorpayWebhook`. `order`
  depends only on this.
- `order.api`: read ports for payment/delivery (`findOrder`, `recordStatusHistory`)
  — or keep payment→order entity reads (payment legitimately knows its order)
  and only cut the *service* back-edge.

## Application services layer (new, small)

`common/scheduler/SchedulerJobs` → move to `application/jobs/` (new top-level
package) or split per owning module with a shared `SchedulerLock` in common.
This is the only structural move required — it fixes the `common` inversion
without touching domain code.

## Events (target)

MySQL `event_outbox` + relay (see 07). Listeners unchanged
(`@Async` consumers); publishers write outbox rows in-TX. Optional later:
Spring Modulith Event Publication Registry — only if it proves compatible
with Boot 4.1.3 and adds value over the hand-rolled table.

## What we explicitly do NOT do

- No `api/application/domain/infrastructure` folders per module.
- No Kafka/RabbitMQ/ElastiCache-Streams — MySQL outbox suffices.
- No microservices, no Kubernetes, no ES, no Python.
- No Spring Boot upgrade (4.1.3 current; revisit only with proven need).
- No API route changes.
