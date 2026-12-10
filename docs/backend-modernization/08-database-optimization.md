# 08 — Database & Persistence Optimization

## Migrations (V0001–V0037, verified inventory)

Covers: core schema, refresh tokens, audit log, RBAC/staff, outlet scoping,
products/variants/categories (hierarchy V0026), tax, coupons, guest carts
(V0032), address dedupe (V0033), store location confirmation (V0034),
schema hardening + **spatial indexes** (V0035), dispatch roles/provider
priorities (V0036), variant backfill (V0037). `ddl-auto: validate` — entity
schema is migration-owned; no drift allowed.

## Verified good patterns

- Unique constraints: `orders.idempotency_key`, `orders.order_number`,
  `payments.provider ids`, `webhook_events` dedup key, coupons code,
  refresh-token hashes.
- Indexes for hot paths: order queue filters (store/status/date/q/payment),
  reservation expiry (`status + expires_at`), webhook retry
  (`provider+status+received_at`), spatial indexes on store/address geo.
- `@Version` on Order; pessimistic locks where needed; SKIP LOCKED reapers.
- Pagination capped (`max-page-size` 100, REL-01); N+1 already fixed in
  `OrderService.list`/`summaries` (batch store names, item counts, payments,
  delivery statuses — REL-05).
- UTC enforced (`hibernate.jdbc.time_zone=UTC`, `connectionTimeZone=UTC`).

## Gaps / recommendations

- **DB1:** No `orders.status` + `placed_at` composite index verification —
  `queue()` filters by store+status+date; confirm EXPLAIN on realistic data
  (Phase 14 measurement, not speculative indexing).
- **DB2:** `stock_movements` and `audit_log` are append-only and unbounded —
  plan retention/archival (e.g., partition or periodic archive) before they
  dominate backup/restore time. No purge job exists today.
- **DB3:** `webhook_events.payload` stores raw bodies (≤256 KB) forever —
  add retention cleanup for PROCESSED events older than N days (dead-letter
  rows kept).
- **DB4:** `delivery_events`, `order_status_history` similar unbounded-growth
  note — low risk at current scale; document.
- **DB5:** Backup/restore: RDS automated backups assumed (Terraform); document
  RPO/RTO + a tested restore runbook — currently undocumented.
- No evidence of missing FKs on core relations (spot-check migrations during
  implementation phase; `validate` would catch entity-level drift but not
  missing FK constraints — verify V0001–V0037 declare FKs for
  order_items→orders, payments→orders, reservations→inventory).

## Migration safety

- Rule honored: historical migrations untouched; new changes = new V#### files.
- `DatabaseSchemaMigrationTest` exists — keeps Flyway↔entity parity honest.
