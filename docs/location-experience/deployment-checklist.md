# Deployment checklist

> Part of `docs/location-experience/` — see [README](./README.md) for the index.

## 1. Environment variables

### Backend (`F2C_GEO_*` — all optional, sane defaults)

| Variable | Default | Production recommendation |
|---|---|---|
| `F2C_GEO_PROVIDER` | `auto` | `google` (explicit) |
| `F2C_GEO_GOOGLE_API_KEY` | *(empty)* | **required** for `google` — server-side only, never expose to the browser |
| `F2C_GEO_PHOTON_BASE_URL` | `https://photon.komoot.io` | leave default (only used by `photon`) |
| `F2C_GEO_CONNECT_TIMEOUT_MS` | `3000` | leave default |
| `F2C_GEO_READ_TIMEOUT_MS` | `5000` | leave default |
| `F2C_GEO_SEARCH_TTL` | `600` | leave default (seconds) |
| `F2C_GEO_REVERSE_TTL` | `21600` | leave default (seconds) |
| `F2C_GEO_CACHE_MAX` | `500` | raise on high-traffic instances |

`auto` = `google` when a key is set, otherwise `photon` (keyless, no SLA —
dev only). `disabled` fails the endpoints with an honest 503.

### Frontend (`apps/customer-web/.env` / `.env.local`)

| Variable | Default | Notes |
|---|---|---|
| `VITE_API_BASE_URL` | — | existing, unchanged |
| `VITE_MAP_STYLE_URL` | `https://tiles.openfreemap.org/styles/liberty` | optional; swap tile/style provider without a code change |

No secrets in the frontend: the geocoding key stays behind the backend.

## 2. Pre-deploy verification

```bash
# Backend — targeted then full (Docker/Testcontainers required)
cd backend && mvn test -Dtest='GeoServiceTest,GeoApiIntegrationTest,AddressCoordinateValidationIntegrationTest'
cd backend && mvn test                      # full regression before release

# Customer web
cd apps/customer-web && npm test && npm run build

# Admin web
cd apps/admin-web && npm test && npm run build

# Critical journeys (disposable stack)
./scripts/e2e.sh
```

Statuses for the current change set: see
[testing-report](./testing-report.md).

## 3. Deploy order

1. **Backend first** (geo endpoints are additive; old frontends ignore them).
   - New public GET routes `/api/v1/geo/search|reverse` are `permitAll` +
     rate-limited — no auth migration, no DB migration, no downtime.
2. **Customer web** (needs `/geo/*` for search; degrades to GPS/manual if
   the backend is older — search shows "unavailable", nothing breaks).
3. **Admin web** (search now calls `/geo/*`; picker still works manually if
   the endpoint is missing).
4. Smoke checks (below).

## 4. Post-deploy smoke checks

- [ ] `GET /api/v1/geo/search?q=bengaluru` → 200 with `results[]` (was 401/404 pre-deploy).
- [ ] `GET /api/v1/geo/reverse?lat=12.9716&lng=77.5946` → 200, `resolved:true`.
- [ ] `q=a` → 400 `VALIDATION_ERROR`; 40 requests in a burst → eventually 429 `RATE_LIMITED`.
- [ ] Customer header shows *"Delivering to …"* (address, not outlet name).
- [ ] Location screen: search suggestion → outlet recommendation card.
- [ ] Map pin drag → reverse address updates → confirm → *"Delivering from …"*.
- [ ] Address form: type chips incl. **Hotel**, *Someone else* recipient, map pin saved (`Exact pin set` on the card).
- [ ] Checkout preselects the globally selected address; inline new address saves coordinates.
- [ ] No `nominatim.openstreetmap.org` calls from customer or admin bundles
      (`grep -r nominatim apps/customer-web/src apps/admin-web/src` → only comments).
- [ ] Attribution "© OpenStreetMap contributors" visible on the map.

## 5. Monitoring / cost

- Watch upstream geocoding quota: Google India = 70k free calls/month per
  SKU then **$1.50/1k** (see [map-provider-cost-analysis](./map-provider-cost-analysis.md));
  server-side TTL cache absorbs repeated pin moves and searches.
- Log signals: `GeoProviderException` messages (`Google geocoding status: …`,
  `Photon unreachable`) — spikes mean provider trouble, the UI degrades to
  503/429 rather than 500s.
- Rate-limit hits show up as 429s on `/api/v1/geo/*`.

## 6. Rollback

1. Fastest (no redeploy): set `F2C_GEO_PROVIDER=disabled` → geo endpoints
   return 503; customers keep GPS/manual/pincode paths, address flow stays
   usable.
2. Frontend-only rollback: redeploy the previous customer-web bundle
   (`VITE_MAP_STYLE_URL`/`VITE_API_BASE_URL` unchanged).
3. Full rollback: revert the frontend + backend release; **no DB rollback
   needed** ([database-changes](./database-changes.md) — zero migrations).
