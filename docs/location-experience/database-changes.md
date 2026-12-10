# Database changes

> Part of `docs/location-experience/` — see [README](./README.md) for the index.

## Summary

**No new migrations are required for the location-experience redesign.**
The address model already carries everything the new UX needs, and the
geocoding proxy is stateless.

## Why no schema change

| Requirement | How it is satisfied |
|---|---|
| Address **types** (Home/Work/Hotel/Other) | `addresses.label` — free text (≤ 50) already used as the type; the UI now offers a fixed chip set including `Hotel`. No enum column needed. |
| **Recipient** (Myself / Someone else) | `addresses.contact_name` / `addresses.contact_phone` already model the recipient independently of the account. |
| **Exact pin** per address | `addresses.latitude` / `addresses.longitude` (`DECIMAL(10,7)`, nullable) exist since **V0001**; nullable = pincode-only address is a valid state. |
| **Geocoding** | No persistence — `GET /api/v1/geo/*` proxies providers and caches in-process with a TTL (see below). |
| **Coordinate validation** | Enforced in `AddressService` (G14) at the API boundary, not by CHECK constraints (MySQL 8 CHECK would also block admin imports and legacy rows). |

## Existing migrations this project relies on (all pre-existing)

| Migration | Relevance |
|---|---|
| `V0001__identity_and_access.sql` | `addresses` table incl. `latitude`/`longitude DECIMAL(10,7)` |
| `V0033__address_dedupe_index.sql` | address dedupe support (used by `matchedExisting`) |
| `V0034__store_location_confirmation.sql` | `location_confirmed` flag for outlet coordinates (admin flow, untouched) |
| `V0035__schema_hardening_and_spatial_indexes.sql` | `store_service_areas.polygon GEOMETRY SRID 4326` + spatial indexes (dormant write path — G17, untouched) |
| `V0036__dispatch_roles_and_provider_priorities.sql` | pre-existing working-tree WIP, untouched |

The working tree contains **uncommitted backend hardening** (audit package,
delivery adapters, V0035/V0036 test coverage, etc.) that predates this
project. It was preserved as-is; this project's migrations folder was not
modified.

## Geo caching (in-memory, not in the DB)

`GeoService` keeps a `ConcurrentHashMap` cache:

- keys: `s|<provider>|<query>|<limit>|<bias>` and
  `r|<provider>|<lat,lng on a ~1 m grid>`;
- TTLs: search 600 s (`F2C_GEO_SEARCH_TTL`), reverse 21600 s
  (`F2C_GEO_REVERSE_TTL`);
- bounded at 500 entries (`F2C_GEO_CACHE_MAX`) with expiry-then-coarse
  eviction.

Implications: cache is **per-instance** (a restart or multi-instance deploy
re-warms naturally — no consistency issue because entries are pure
provider responses); no DB table, no cleanup job, no migration.

## Coordinate conventions (recorded to prevent future bugs)

| Layer | Order |
|---|---|
| REST API (`/geo/*`, `/addresses`, `/store-discovery`) | **lat-first**: `latitude`, `longitude` as decimals |
| MySQL `DECIMAL(10,7)` columns | named columns, lat/lng individually |
| GeoJSON / MySQL `GEOMETRY` (polygons, `PolygonGeometry.Point`) | **`[longitude, latitude]`** per RFC 7946 |
| MapLibre GL (`map.setLngLat`) | **`[lng, lat]`** |

Conversions happen explicitly at the boundaries (`PhotonGeoProvider`
maps `[lng, lat]` → lat-first; `MapPicker` passes `[lng, lat]` to the map
and `{latitude, longitude}` to the API).

## Rollback

Nothing to roll back at the schema level. To remove the feature itself see
[deployment-checklist](./deployment-checklist.md) §Rollback (env-flag
`F2C_GEO_PROVIDER=disabled` degrades the endpoints to an honest 503 without
a redeploy of data).
