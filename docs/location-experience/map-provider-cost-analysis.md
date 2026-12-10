# Map Provider Cost Analysis

**Research date:** 2026-12-09
**Companion doc:** [map-provider-comparison.md](./map-provider-comparison.md) (sources & licensing)
All prices USD/month, sourced from official pricing pages fetched on the research date.

## 1. Usage model & assumptions

"MAU" = monthly active customers. Per-MAU monthly assumptions (documented so they can be re-tuned):

| Behavior | Assumption | Rationale |
|---|---|---|
| Map opens (map sessions / map loads) | **3 / MAU** | Select-location screen + pin adjust + one revisit (e.g., adding a new address) |
| Address search interactions (autocomplete / search sessions) | **3 / MAU** | One debounced search session per map open |
| Reverse-geocode calls (pin moves) | **5 / MAU** | Debounced + cancelled per spec; ≈5 resolved reverse calls per picker use |
| Landing-page header | **0 map tiles** | Header shows text only; no map loads until the picker opens |

Provider billing units differ (sessions vs requests vs map loads); each model below converts these assumptions into the provider's own unit.

## 2. Cost by scale

### 2.1 Google Maps Platform — India pricing
Free thresholds (per SKU/month): Dynamic Maps 70k, Autocomplete Requests 70k, Geocoding 70k. Then: Maps $2.10/1k, Autocomplete $0.85/1k, Geocoding $1.50/1k.

| MAU | Map loads | Autocomplete | Reverse geocode | **Monthly cost** |
|---|---|---|---|---|
| 1,000 | 3k (free) | 3k (free) | 5k (free) | **$0** |
| 10,000 | 30k (free) | 30k (free) | 50k (free) | **$0** |
| 50,000 | 150k → 70k free + 80k×$2.10 = $168 | 150k → 70k free + 80k×$0.85 = $68 | 250k → 70k free + 180k×$1.50 = $270 | **≈ $506** |

### 2.2 MapTiler Flex (commercial plan required — Free plan is non-commercial)
$30/mo incl. 25k map sessions + 3k search sessions; overage $2.50/1k each.

| MAU | Map sessions | Search sessions | **Monthly cost** |
|---|---|---|---|
| 1,000 | 3k (in quota) | 3k (in quota) | **$30** |
| 10,000 | 30k → 5k over = $12.50 | 30k → 27k over = $67.50 | **≈ $110** |
| 50,000 | 150k → 125k over = $312.50 | 150k → 147k over = $367.50 | **≈ $710** |

### 2.3 OpenFreeMap (basemap) + Google Geocoding (backend-proxied)
Tiles $0 (keyless, commercial permitted). Geocoding cost = Google row above minus map loads.

| MAU | **Monthly cost** |
|---|---|
| 1,000 | **$0** |
| 10,000 | **$0** |
| 50,000 | **≈ $338** (autocomplete $68 + geocoding $270) |

### 2.4 Mapbox
GL JS map loads: 50k free then $5.00/1k. Search sessions: 500 free then $3.00/1k. Reverse geocode (per-request search): 50k free then $1.00/1k.

| MAU | **Monthly cost** |
|---|---|
| 1,000 | ≈ **$8** |
| 10,000 | ≈ **$89** |
| 50,000 | ≈ **$1,149** ($500 loads + $449 search + $200 reverse) |

### 2.5 Mappls / MapmyIndia (AWS Marketplace, sold by Mappls MapmyIndia)
Map SDK: $220/mo incl. 100k requests, overage $0.0022/req. Geocoding: $160/mo incl. 100k requests, overage $0.0016/req. Vendor site publishes no price list (HTTP 412 on 2026-12-09).

| MAU | Map requests (≈30/MAU) | Geocode requests (≈8/MAU) | **Monthly cost** |
|---|---|---|---|
| 1,000 | 30k → $220 | 8k → $160 | **$380** (floor) |
| 10,000 | 300k → $220 + 200k×$0.0022 = $660 | 80k → $160 | **≈ $820** |
| 50,000 | 1.5M → $220 + 1.4M×$0.0022 ≈ $3,300 | 400k → $160 + 300k×$0.0016 = $640 | **≈ $3,940** |

### 2.6 Baseline: current implementation (Leaflet + OSM public raster tiles)
$0 today, but violates the spirit of the OSMF Tile Usage Policy for production traffic (no SLA, blocking without notice — https://operations.osmfoundation.org/policies/tiles/). Not viable for production.

## 3. Summary table

| Provider stack | 1k MAU | 10k MAU | 50k MAU | Commercial OK | Lock-in |
|---|---|---|---|---|---|
| **OpenFreeMap tiles + Google Geocoding (recommended)** | $0 | $0 | ≈ $338 | ✅ | Low (swap style URL / geocode adapter) |
| MapTiler Flex + MapTiler Search | $30 | ≈ $110 | ≈ $710 | ✅ (paid only) | Low |
| Google Maps (all-in) | $0 | $0 | ≈ $506 | ✅ | High (renderer + data) |
| Mapbox (all-in) | ≈ $8 | ≈ $89 | ≈ $1,149 | ✅ | High |
| Mappls (AWS Marketplace) | $380 | ≈ $820 | ≈ $3,940 | ✅ | High |
| Leaflet + OSM public tiles (current) | $0 | $0 | $0 | ⚠️ policy-risk | Low |

## 4. Decision

- **Renderer:** MapLibre GL JS (BSD-3) — provider-neutral.
- **Basemap:** OpenFreeMap public instance (commercially permitted, keyless, $0), style URL configurable via env → escape hatch to MapTiler Flex or Google Map Tiles API without workflow changes.
- **Geocoding/autocomplete/reverse:** Spring Boot backend provider abstraction; default adapter **Google Geocoding + Places Autocomplete (India)** (70k free calls/month/SKU, best Bengaluru coverage); optional **MapTiler Search** adapter for accounts that prefer a single vendor.
- **Key management:** Google key lives in backend env config only; browser never sees geocoding secrets. MapLibre/OpenFreeMap need no key; if a keyed tile provider is enabled, its public key must be domain-restricted.

**Cost control measures:** debounced + cancelled reverse geocoding, cached formatted addresses for saved addresses, no map tiles on landing page, backend quota guard (429 + graceful "search unavailable" UI state).
