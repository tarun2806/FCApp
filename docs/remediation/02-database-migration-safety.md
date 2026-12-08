# 02 — Database & Flyway Migration Safety

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Migration inventory

24 migrations `V0001`–`V0024` in `backend/src/main/resources/db/migration/`. Hibernate `ddl-auto: validate` + `open-in-view: false`. Flyway enabled via `spring-boot-starter-flyway` + `flyway-mysql`.

| Range | Content |
|---|---|
| V0001–V0009 | identity/access, stores/serviceability, catalogue, outlet inventory, cart/wishlist/coupons, orders, payments, delivery, engagement/support/audit |
| V0010 | roles + reference data: 3 launch outlets (HSR Layout, Devarachikkanahalli ACTIVE; Mangammanapalya DRAFT), 5 categories, store settings (5 km radius, ₹25 delivery fee), service areas, delivery providers |
| V0011–V0018 | catalogue contract columns, cart address context, order checkout columns, delivery provider priority, coupon free-delivery, ticket category, import preview, OTP channel |
| V0019 | placeholder comment only (no-op) |
| V0020–V0021 | webhook retry backoff, product suggestions |
| V0022 | no-op (notify_* columns already in V0001) |
| V0023 | real fix: `chk_stores_status` allows INACTIVE |
| V0024 | `products.name_kn` (Kannada names) |

## Checksum-drift analysis (git-verified)

Modified after original commit `6fe8ea3` in `3733f1d`:

- **V0010** — escaped apostrophe (`outlet''s`) + appended seed data (stores, categories, settings, service areas, delivery providers).
- **V0012** — stub → real `ALTER carts ADD address_id` + FK.
- **V0013** — stub → real `ALTER orders.customer_note`, `order_items.fulfilment_status/packed_quantity`.
- **V0014** — removed duplicate ALTERs (columns already in V0007/V0008), kept OWN_FLEET seed.
- **V0015** — stub → real coupon `chk_coupon_type` expansion to include FREE_DELIVERY.
- **V0022** — reduced to documented no-op.

**Risk:** any database that applied the *original* (pre-`3733f1d`) content of these versions has different recorded checksums AND, critically, V0012/V0013/V0015 originals were no-op stubs — a `flyway repair` alone would align checksums but would NOT add `carts.address_id`, `orders.customer_note`, `order_items.fulfilment_status/packed_quantity`, or the coupon CHECK fix. Such a DB would then fail Hibernate `validate` or coupon inserts.

## Validation performed this session

| Check | Result | Evidence |
|---|---|---|
| Fresh install, full chain | PASS | Testcontainers MySQL 8.0.46: "Successfully applied 24 migrations … v0024" during `mvn test`; `DatabaseSchemaMigrationTest` 8/8 |
| Hibernate schema parity on fresh DB | PASS | All `@SpringBootTest` classes boot with `ddl-auto: validate` |
| Existing dev DB (`f2c`@localhost:3308) | PASS | `flyway_schema_history` shows V0001–V0024 all `success=1`; `DbValidate: Successfully validated 24 migrations`; backend booted clean on :18099 (Flyway validate + Hibernate validate + Tomcat start, 13.7 s) |
| Dev DB schema spot-check | PASS | `carts.address_id`, `order_items.fulfilment_status`, `chk_coupon_type`, 3 stores with correct statuses/coords present |
| Repeated startup | PASS | App booted against already-migrated dev DB without re-applying or failing |
| `flyway repair` | NOT RUN | Not needed for `f2c` — checksums already match. Required ONLY for environments that applied pre-`3733f1d` migration content (see remediation below) |

## Required remediation for stale environments (approval-gated)

For any DB whose `flyway_schema_history` checksums for V0010/V0012–V0015/V0022 differ from current files:

1. Inspect `flyway_schema_history` checksums for those versions.
2. Check whether the missing columns exist (`carts.address_id`, `orders.customer_note`, `order_items.fulfilment_status`, `order_items.packed_quantity`, coupon CHECK incl. FREE_DELIVERY).
3. If columns missing: apply a **new forward migration** (e.g. `V0025__repair_stub_migrations.sql`) containing the same ALTERs guarded for idempotency, OR run the ALTERs manually then `flyway repair` to align checksums — never edit the historical files again.
4. `flyway repair` only aligns checksums; it does not execute missing DDL.
5. Test against a snapshot of the target DB before production.

Dev DB `f2c` needs nothing. `f2c_migtest` schema exists but has no `flyway_schema_history` (empty scratch DB — safe to drop or ignore).

## Other observations

- V0019 (placeholder) + V0023 (real fix) share a description — cosmetic only; versions are distinct so Flyway is unaffected.
- Seed data is `INSERT ... ON DUPLICATE KEY UPDATE` — idempotent, safe.
- No destructive operations (DROP TABLE/data deletion) in any migration.
- `backend/uploads/` is runtime image storage, untracked — not migration-managed; S3 backend used in deployed envs.

**Status: VERIFIED for fresh installs and the dev database. BLOCKED pending approval only for hypothetical stale staging/prod databases — none are accessible from this environment.**
