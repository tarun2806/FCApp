# Map Provider Comparison

**Research date:** 2026-12-09
**Method:** official pricing/documentation pages fetched directly (URLs listed per provider). Secondary sources are marked as such.

> Scope note: **MapLibre GL JS is a renderer, not a data or geocoding provider.** It can render any MapLibre-compatible vector tile source. The comparison below covers (a) vector tile/basemap providers and (b) geocoding/autocomplete providers separately, because they can be mixed.

---

## 1. Options compared

| # | Provider | Role | Commercial use permitted? | Public pricing? |
|---|----------|------|---------------------------|-----------------|
| 1 | MapLibre GL JS (npm `maplibre-gl`) | Client renderer only | Yes — BSD-3-Clause open source | n/a (free) |
| 2 | MapTiler Cloud | Vector tiles + geocoding | **Free plan: no** ("personal, or non-commercial use"). Paid plans: yes | Yes — Flex $30/mo |
| 3 | OpenFreeMap | Vector tiles (OSM-derived), keyless | **Yes** (site FAQ: "Is commercial usage allowed? Yes.") | Yes — $0, donation-funded |
| 4 | `tile.openstreetmap.org` (OSMF raster) | Raster tiles | Allowed only under strict [Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/); explicitly **not** production infrastructure ("access may be withdrawn at any point") | $0 but no SLA |
| 5 | Google Maps Platform (India pricing) | Maps JS SDK + Places + Geocoding | Yes | Yes — per-SKU India price sheet |
| 6 | Mapbox | GL JS + Search/Geocoding | Yes | Yes — public price list |
| 7 | Mappls / MapmyIndia | India-focused tiles + geocoding | Yes (mandatory MapmyIndia logo per terms — third-party source) | **No public per-call rates**; AWS Marketplace listings exist (below) |
| 8 | Ola Maps | India-only tiles + APIs | Yes | Partial (secondary sources only; not verified from official page) |

---

## 2. Vector tile / basemap providers

### 2.1 MapTiler Cloud
- Source: https://www.maptiler.com/pricing/ and https://docs.maptiler.com/guides/maps-apis/maps-platform/tile-requests-and-map-sessions-compared/ (fetched 2026-12-09)
- **Free plan is explicitly "personal, or non-commercial use"** → cannot be used for FCApp production.
- **Flex plan: $30/month**, includes 25k map sessions + 3k search (geocoding) sessions + 500k API requests.
- Overage: $2.50/1k map sessions, $2.50/1k search sessions, $0.15/1k API requests.
- Session = one page load containing a map init; unlimited interaction within a session.
- 99.9% uptime SLA only on the Custom plan.
- Works with MapLibre (SDK JS) or raw tile endpoints with third-party clients (billed per request).

### 2.2 OpenFreeMap
- Source: https://openfreemap.org/ (fetched 2026-12-09)
- Public instance: **completely free, no map-view/request limits, no API keys, no registration.**
- FAQ: **"Is commercial usage allowed? Yes."**
- Map data from OpenStreetMap; styles MIT-licensed; OpenMapTiles schema.
- Attribution required: `OpenFreeMap © OpenMapTiles Data from OpenStreetMap` (MapLibre adds it automatically).
- **No SLA, no personalized support** — donation-funded single-operator project. This is the main risk.
- Terms: offline area downloads limited (≤3,000 tiles, ≤50 MB, ≤4 parallel requests, unique User-Agent).

### 2.3 OSM Foundation public raster tiles (`tile.openstreetmap.org`)
- Source: https://operations.osmfoundation.org/policies/tiles/ (fetched 2026-12-09)
- Not bulk-downloadable, must cache ≥7 days, must identify app via User-Agent/Referer.
- "Availability is best-effort: there is no SLA or guarantee… Commercial services… access may be withdrawn at any point."
- Used today by the existing Leaflet `MapPicker.jsx` and admin `DeliveryZoneMap.jsx` — **acceptable for development, not production-grade.**

### 2.4 Google Maps Platform (India)
- Source: https://developers.google.com/maps/billing-and-pricing/india (fetched 2026-12-09)
- India pricing (eligible India-billed accounts), free monthly threshold per SKU, then:
  - Dynamic Maps (India): 70,000 free/month, then $2.10/1k
  - Map Tiles API 2D Map Tiles (India): **700,000 free/month**, then $0.18/1k
  - Geocoding (India): 70,000 free/month, then $1.50/1k
  - Autocomplete Requests (India): 70,000 free/month, then $0.85/1k
  - Places Text Search / Place Details (Pro): 35,000 free/month, then $9.60 / $5.10 per 1k
- Proprietary renderer (not MapLibre); strongest Bengaluru address coverage.

### 2.5 Mapbox
- Source: https://www.mapbox.com/pricing/ (fetched 2026-12-09)
- Mapbox GL JS (Map Loads): 50k loads free/month, then $5.00/1k (tiles included in a map load).
- Vector Tiles API (raw): 200k tile requests free, then $0.25/1k.
- Search Box sessions: 500 free, then $3.00/1k; per-request search: 50k free, then $1.00/1k.
- Temporary Geocoding: 100k free/month, then $0.75/1k (no caching of results); Permanent Geocoding $5/1k, no free tier.
- Works with MapLibre-compatible tooling for tiles; Mapbox GL JS itself is a separate renderer fork.

### 2.6 Mappls / MapmyIndia
- Official pricing pages (https://apis.mappls.com/, https://docs.mappls.com/) returned HTTP 412 to automated fetches on 2026-12-09 → **no verifiable public price list**.
- Verified alternative official channel — AWS Marketplace listings sold by "Mappls MapmyIndia" (fetched 2026-12-09):
  - **Map SDK (web): $220.00/month, includes 100,000 requests, overage $0.0022/request**
  - **Geocoding API: $160.00/month, includes 100,000 requests, overage $0.0016/request**
- Strongest India-native address/POI data claims; terms reportedly require a visible MapmyIndia logo (secondary source: maps.guru comparison, 2026-07 — **not independently verified against official terms**).
- Not MapLibre-renderer based (own web SDK).

---

## 3. Geocoding / autocomplete providers

| Provider | Forward geocode | Reverse geocode | Autocomplete | Notes |
|---|---|---|---|---|
| **Google Places/Geocoding (India)** | ✅ | ✅ | ✅ 70k free/mo then $0.85/1k | Best Bengaluru coverage; requires billing account; key must be HTTP-referrer-restricted for client use |
| **MapTiler Search** | ✅ | ✅ | ✅ 3k search sessions free on Flex ($30/mo) | Commercial use requires paid plan |
| **Mapbox Search/Geocoding** | ✅ | ✅ | ✅ session-based | Temp geocode results may not be stored |
| **Mappls Geocoding** | ✅ | ✅ | ✅ | $160/mo per 100k via AWS Marketplace; pricing not public on vendor site |
| **Public Nominatim (nominatim.openstreetmap.org)** | ⚠️ | ⚠️ | ❌ | Policy explicitly forbids heavy/autocomplete use; **must not be used** (see https://nominatim.org/release-docs/latest/api/Overview/#policy and OSMF tile policy) |
| **Photon (Komoot, OSM data)** | ✅ | ✅ | ⚠️ rate-limited public instance | Free public instance, no SLA; self-hostable |
| **Backend proxy → any provider** | ✅ | ✅ | ✅ | Keeps provider key server-side; required when the provider forbids client-side keys |

---

## 4. Recommendation (summary)

**Basemap:** MapLibre GL JS + **OpenFreeMap** (keyless, commercial-permitted, zero cost) as default, with the tile source behind a configurable style URL so it can be swapped to MapTiler Flex / Google Map Tiles without touching the address workflow.

**Geocoding/autocomplete:** backend-proxied provider abstraction with two candidate implementations:
1. **Google Geocoding + Places Autocomplete (India)** — best address quality, 70k free calls/month/SKU covers early scale.
2. **MapTiler Search (Flex)** — MapLibre-native, session pricing, good fallback.

Justification and cost modeling at 1k/10k/50k MAU: see [map-provider-cost-analysis.md](./map-provider-cost-analysis.md).
