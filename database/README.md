# Database design assets

**Status: HISTORICAL design reference.** The executable schema is the Flyway
history in `backend/src/main/resources/db/migration/` (V0001–V0020) — that is
the single source of truth for deployed databases (`ddl-auto=validate`).

| Path | Content | Currency |
|---|---|---|
| `schema/er-diagram.md` | Multi-outlet ER diagram (v2.0) | Current — includes later tables (cart migrations, consent, ticket messages) |
| `schema/data-dictionary.md` | Column-level data dictionary | Reference — verify exact types against migrations |
| `schema/schema-draft.sql` | Original draft DDL | **Superseded** — predates V0012+ tables (`cart_migrations`, `cart_migration_items`, `consent_records`, `support_ticket_messages`); do not execute |
| `reference-data/reference-data-draft.sql` | Draft reference rows | Superseded by `V0010__reference_data.sql` |

Per `docs/database/MIGRATION_STRATEGY.md` these drafts were retained as design
history rather than deleted. Do not add new schema here — write a Flyway
migration under `backend/src/main/resources/db/migration/`.
