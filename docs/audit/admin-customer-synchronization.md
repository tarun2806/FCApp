# Backend → customer synchronization — 2026-12-02

## Data flow (verified)

Admin mutation → controller → `@Transactional` service → MySQL commit →
customer reads `GET /api/v1/...` → app `api()` GET cache → UI.

## Per-mutation propagation

| Admin change | Customer sees it via | Staleness bound | Verdict |
|---|---|---|---|
| Product create/edit/deactivate | `/stores/{sid}/products`, `/products/{slug}` | customer-web GET cache **24h**; mobile 24h AsyncStorage; admin-web 10min sessionStorage | **P2 — up to 24h stale** for anonymous catalogue reads |
| Price update | same catalogue endpoints + `/checkout/quote` | quote is live; list price cached | **P2 — same 24h window** |
| Inventory adjust | `availability` derived per-request; cached list may lag | 24h list cache; availability badge cached with it | **P2** |
| Category edit | `/categories`, category pages | 24h | **P2** |
| Outlet status/hours/areas | `/store-discovery`, `/stores`, `/stores/{id}/hours` | `noCache` used on discovery probes? — `firstActiveStore` probes use `noCache:true` (verified browseOutlet.js); `/stores` list cached | mostly fresh |

## Root cause of "admin changes don't appear"

The pipeline itself is sound (commit → API serves fresh data — verified:
E2E cleanup changed API counts immediately). The visible lag is **client-side
read caching**: customer-web caches public GETs 24h by design (AGENTS.md).
There is **no invalidation channel** (no websocket/SSE — correctly, per
constraints). Admin mutations cannot reach other browsers' caches.

## What was fixed this cycle that affects sync

- `firstActiveStore()` now probes catalogue (`noCache`) so outlet choice
  reflects real assortment, not just first-alphabetical.
- Price sort contract fixed so sorted views aren't silently wrong.
- Image `onError` fallback so missing files degrade cleanly.

## Recommendations (P2, needs approval)

1. Reduce catalogue GET TTL (24h → e.g. 5–15min) or add `Cache-Control:
   max-age` + ETag/`noCache` on product-detail reads.
2. Optional: `ETag`/`If-None-Match` on `/stores/{sid}/products` for cheap
   freshness.
3. Do NOT add websockets — TTL reduction is sufficient at this scale.
