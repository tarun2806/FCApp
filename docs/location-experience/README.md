# Location experience — documentation set

Redesign of the complete customer location experience (Zepto-style address
flow): landing-page selector, select-location screen, saved addresses,
address form, interactive map pin picker, geocoding, serviceability
validation and modern, commercially-permitted map infrastructure.

**Status:** implemented, tested — see [testing-report](./testing-report.md)
for per-requirement PASS/FAIL evidence.

## Documents

| # | Document | Contents |
|---|---|---|
| 1 | [current-architecture-audit](./current-architecture-audit.md) | Phase 0 baseline: frontend/backend/admin findings, gap table G1–G17 |
| 2 | [map-provider-comparison](./map-provider-comparison.md) | 8 providers, official pricing/policy fetched 2026-12-09 |
| 3 | [map-provider-cost-analysis](./map-provider-cost-analysis.md) | 1k/10k/50k MAU cost models per stack |
| 4 | [customer-location-flow](./customer-location-flow.md) | The redesigned UX: header selector, location screen, address form, map picker, failure matrix |
| 5 | [address-api-contracts](./address-api-contracts.md) | `GET /geo/search|reverse`, address CRUD validation, discovery contract, client contracts |
| 6 | [delivery-serviceability-integration](./delivery-serviceability-integration.md) | What feeds the (unchanged) serviceability engine and what was deliberately not touched |
| 7 | [database-changes](./database-changes.md) | Zero-migration rationale, existing migrations relied on, coordinate conventions |
| 8 | [testing-report](./testing-report.md) | Commands, counts, durations, selection reasons, per-requirement statuses |
| 9 | [known-limitations](./known-limitations.md) | Deferred gaps (G16/G17/mobile/admin tiles), intentional behaviors, fixed-gap record |
| 10 | [deployment-checklist](./deployment-checklist.md) | Env vars, deploy order, smoke checks, monitoring/cost, rollback |

## Headline decisions

- **Renderer:** MapLibre GL JS + **OpenFreeMap** vector tiles — keyless,
  $0, commercial use permitted (chosen over MapTiler free/non-commercial,
  Mapbox, Mappls, Google-all stacks; see comparison + cost analysis).
- **Geocoding:** backend-proxied `GET /api/v1/geo/search|reverse` —
  `F2C_GEO_PROVIDER=auto|google|photo[n]|disabled`, Google Geocoding India
  for production (70k free calls/month, then $1.50/1k), Photon (OSM) for
  dev. Public Nominatim is no longer called by customer or admin code.
- **Address types** ride on the existing `label` column (Home/Work/Hotel/Other)
  and **recipients** on `contactName/Phone` — **no DB migration**.
- **Serviceability engine untouched** — only input quality improved
  (validated, real coordinates; honest pincode fallback).

## Quick start

```bash
# backend (Docker required for Testcontainers)
cd backend && mvn test

# customer web
cd apps/customer-web && npm test && npm run build

# admin web
cd apps/admin-web && npm test && npm run build

# critical journeys
./scripts/e2e.sh
```

Environment: backend `F2C_GEO_*` (see [.env.example](../../.env.example)),
frontend `VITE_MAP_STYLE_URL` (see
[apps/customer-web/.env.example](../../apps/customer-web/.env.example)).
