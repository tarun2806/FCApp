# Known limitations

> Part of `docs/location-experience/` — see [README](./README.md) for the index.
> G-numbers refer to the gap table in [current-architecture-audit](./current-architecture-audit.md).

## In scope, consciously deferred

| # | Limitation | Impact | Suggested follow-up |
|---|---|---|---|
| G16 | `CheckoutService` does **not** re-run discovery at place-order time — it trusts the cart's `storeId` | An address changed mid-session is re-quoted per address, but a stale outlet could theoretically serve a now-out-of-zone point | Re-validate serviceability in `POST /checkout/place` (block or re-discover) |
| G17 | `V0035` `store_service_areas.polygon` has no production write path (admin UI/API doesn't create polygons yet) | Polygon precedence code + spatial indexes are dormant; zones are effectively radius/pincode today | Admin UI for drawing delivery zones, then enable polygon writes |
| G12 (partial) | **Mobile app** (`apps/mobile/src/components/MapPicker.js`) still calls public Nominatim directly | Same policy exposure as the customer app had; out of this project's app scope | Point the mobile client at `GET /api/v1/geo/*` (same shape) |
| G12 (partial) | **Admin outlet picker** still renders **Leaflet + OSM raster tiles**; only its *search* was moved to the backend proxy | Raster OSM tiles are a policy risk for heavy production use; admin usage is low-volume internal | Port `OutletLocationPicker` to MapLibre + `VITE_MAP_STYLE_URL`, mirroring the customer picker |
| — | Address **type** is free text (`label`); chips are client-side only | API accepts any label (≤50) — no server-side enum | Optional: validate against a set in `AddressService` if types start driving logic |
| — | Geo cache is **per JVM instance** | Multi-instance deploys each warm their own cache (pure provider responses — correctness unaffected, only upstream quota efficiency) | Move to Redis only if upstream quota becomes a cost issue |
| — | Geo rate limit is **per IP** (300 req/min) | Users behind one NAT/proxy share a bucket | Tune per deployment; add authenticated burst headroom if needed |
| — | Photon (default provider when no Google key) is a **public instance with no SLA** | Dev/default search can be slow or intermittent | Set `F2C_GEO_PROVIDER=google` + `F2C_GEO_GOOGLE_API_KEY` in production |
| — | Reverse geocode can return `resolved:false` | Customer sees "couldn't read an exact address" for sparse areas — by design (never fabricated) | Acceptable; consider a second provider fallback if it recurs often |
| — | `MapPicker` min search length 3 chars, 350–400 ms debounce | Very short queries return nothing (by design, protects quota) | none |
| — | Bundle: `maplibre-gl` pushes the main chunk past the 500 kB warning | Slower first load on slow networks (gzip ≈ +150 kB) | Lazy-load `MapPicker` via `React.lazy` when the picker first opens |
| — | E2E admin-location spec needs `F2C_ADMIN_EMAIL/PASSWORD`; skipped otherwise | Admin picker e2e not exercised without creds | provide creds in CI secrets |
| — | `scripts/e2e.sh` covers critical journeys only | Long-tail regressions rely on unit/integration suites | extend specs for the new search-autocomplete path |

## Behavior that looks like a bug but is intentional

- **No silent Bengaluru fallback**: an empty/failed geocode returns `null`
  and flows fall back to pincode — the map's initial Bengaluru view is
  *view-only* and never submitted as a location.
- **Pincode-only addresses remain valid**: coordinates are optional; only
  *half-set or out-of-range* coordinates are rejected (G14).
- **`resolved:false` reverse geocode is 200, not an error**: the customer
  may confirm the exact pin without address text.
- **Provider failures are 503/429, never 500**: the UI degrades to
  manual entry instead of breaking the address flow.

## Fixed in this project (for the record)

| Gap | Status |
|---|---|
| G1 header shows outlet, not address | ✅ fixed — address-first selector (desktop + mobile) |
| G2 hardcoded Nominatim + OSM tiles (customer) | ✅ fixed — MapLibre + OpenFreeMap + backend proxy |
| G3 no env-configurable map/geocode provider | ✅ fixed — `VITE_MAP_STYLE_URL`, `F2C_GEO_*` |
| G4 addresses page has no map pin/coords/GPS | ✅ fixed — inline picker + exact-pin indicator |
| G5 checkout form saves no coordinates, ignores global address | ✅ fixed — geocodes on save, honors `f2c.addressId` |
| G10 no Hotel type / no recipient flow | ✅ fixed — 4 types + Myself/Someone-else |
| G11 no tests for location/addresses/checkout address flows | ✅ fixed — 14 new tests across 3 files |
| G12 duplicated geocode implementations | ✅ customer + admin now share one backend proxy (mobile remaining, above) |
| G13 no backend geocoding | ✅ fixed — `/api/v1/geo/*` |
| G14 `AddressInput` unvalidated | ✅ fixed — pairing + range checks |
| G15 no rate limiting on geo endpoints | ✅ fixed — 300/min/IP geo bucket |
