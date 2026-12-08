# Database design assets

**Status: design reference only.** The executable schema is the Flyway
history in `backend/src/main/resources/db/migration/` (V0001–V0031) — that is
the single source of truth for deployed databases (`ddl-auto=validate`).

| Path | Content | Currency |
|---|---|---|
| `schema/er-diagram.md` | Multi-outlet ER diagram (v2.0) | Reference — includes later tables (cart migrations, consent, ticket messages); verify column-level detail against the migrations |
| `import-templates/` | CSV templates for catalogue import / pricing import via the admin import API | Active — see `import-templates/README.md` |

Earlier draft DDL and data-dictionary files were removed once the Flyway
history became authoritative; their history remains in Git. Do not add new
schema here — write a Flyway migration under
`backend/src/main/resources/db/migration/`.

See `docs/database/migration-strategy.md` and `docs/database/database-design.md`.
