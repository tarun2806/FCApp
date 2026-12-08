# Farmers2Customers — Database Migration Strategy

**Version:** 1.0 (Phase 2) · Status: implemented — Flyway migrations V0001–V0020 exist and are applied via `ddl-auto=validate`. · Authoritative migration system: **Flyway** in `backend/src/main/resources/db/migration/`

## 1. Source of truth

- Flyway migrations are the **only** executable schema changes. `database/schema/*` files are design assets — on approval they are converted into versioned migrations, then the drafts may be removed or kept as documentation.
- Hibernate `ddl-auto=validate` (already configured) — entities must match migrations exactly; no `update`/`create` in any environment.

## 2. Conventions

| Rule | Detail |
|---|---|
| Naming | `V<major><minor><patch>__<description>.sql`, e.g. `V0001__identity_and_access.sql`, `V0002__outlets_and_catalogue.sql`. Sequential, zero-padded, never reuse/rename applied versions |
| One concern per migration | Identity, outlets, catalogue, inventory, cart, orders, payments, delivery, engagement — grouped logically; each migration independently runnable |
| SQL dialect | MySQL 8; always qualify with backticks for reserved words (`` `orders` ``) |
| Reference data | Seed rows (roles, 3 outlets, 5 categories, brand, provider stubs) go in `R__` repeatable? **No** — use versioned `V…__reference_data.sql` so they apply once; dev/test fixtures live outside migrations |
| Down migrations | Flyway Community has no down migrations — recovery is via **new forward migration** or restore (see §5) |
| Validation | `flyway validate` in CI; `migrate` on app start per environment |

## 3. Schema evolution rules

- **Additive-first:** new columns nullable or with defaults; new tables freely.
- **Breaking changes** (drop/rename/type-narrow) require expand-contract: add new → backfill → switch reads → drop old in later releases.
- Never edit an applied migration; fix forward.
- Data migrations (backfills) are separate `V…__backfill_*.sql` files, idempotent (`INSERT … ON DUPLICATE KEY UPDATE` / `UPDATE … WHERE`).
- Every migration reviewed for: lock impact on large tables (use `ALGORITHM=INPLACE` where possible), index creation strategy, UTC timestamps.

## 4. Environments

| Env | DB | Migration source | Notes |
|---|---|---|---|
| dev | docker-compose MySQL 8 | local `mvn spring-boot:run` auto-migrate | seed reference data via migration V000x |
| test | Testcontainers MySQL | `mvn verify` runs all migrations | clean each run |
| staging | RDS staging instance | deploy pipeline runs `flyway migrate` before app rollout | realistic data volume for perf checks |
| prod | RDS prod | **manual approval gate** in GitHub Actions → `flyway migrate` → rolling ECS deploy | migrations run before new code serves traffic |

## 5. Rollback & recovery

- **App rollback:** redeploy previous image; schema stays (migrations are backward-compatible by convention).
- **Bad migration:** write a compensating `V…` migration; if data corrupted → PITR restore to before migration window.
- **Restore drill:** quarterly restore from snapshot/PITR into a scratch RDS instance; verify `flyway info` clean and app health.
- **Pre-prod gate:** staging migration rehearsal required before prod deploy.

## 6. Seed/reference data separation

| Data | Where |
|---|---|
| Roles, 3 outlets (coords NULL), 5 categories, brand row, 3 disabled provider stubs | Versioned migration (applies everywhere) |
| Dev demo products/stock/orders | `database/seeds/development/` scripts run manually — **never** in migrations |
| Test fixtures | Testcontainers/JUnit setup code |
| Super Admin bootstrap | Env vars at first start (FR-AUTH-006), not a migration |

## 7. Initial migration plan (on approval)

| Migration | Contents |
|---|---|
| V0001 | roles, users, user_roles, otp_challenges, refresh_tokens, consent_records, addresses |
| V0002 | stores, store_users, store_service_areas, store_operating_hours, store_holidays, delivery_slots, store_settings, brand_settings |
| V0003 | categories, tax_classes, products, product_variants, product_images, product_imports |
| V0004 | store_products, store_product_prices, store_inventory, stock_movements, stock_reservations |
| V0005 | carts, cart_items, cart_migrations, cart_migration_items, wishlists, wishlist_items, coupons, coupon_redemptions |
| V0006 | orders, order_items, order_status_history |
| V0007 | payments, payment_transactions, refunds, webhook_events |
| V0008 | delivery_providers, delivery_bookings, delivery_events |
| V0009 | notifications, device_tokens, support_tickets, support_ticket_messages, reviews, audit_logs |
| V0010 | reference data (roles, outlets, categories, brand, providers) |

## 8. Verification checklist per migration

- [ ] Applies cleanly on empty DB and on copy of previous version
- [ ] `flyway validate` passes; `ddl-auto=validate` passes against entities
- [ ] No invented business values (NULL for pending outlet coords etc.)
- [ ] Indexes present per DATABASE_DESIGN; no missing FK indexes
- [ ] Lock/time estimate acceptable for table size
