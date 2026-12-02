# Cache & state synchronization — 2026-12-02

## Actual caches that exist (verified, no assumptions)

| Layer | Scope | TTL/storage | Invalidated on admin mutation? |
|---|---|---|---|
| customer-web `lib/api.js` | public GETs | **24h** in-memory/module cache | No — by design; `noCache:true` opt-out per call |
| customer-web cart | `/cart*` | not cached (mutations live) | n/a |
| customer-web offlineCart | localStorage queue | until reconnect sync | replays ops, server-authoritative |
| admin-web `lib/api.js` | GETs | **10min** sessionStorage | No — same-origin admin only, low risk |
| mobile `lib/api.js` | public GETs | **24h** AsyncStorage | No |
| Spring Cache | — | none configured for catalogue | n/a |
| Redis | rate-limit buckets only | — | n/a |
| Service worker / CDN | none in dev | — | n/a |
| Browser HTTP cache | vite dev `no-cache` headers typical | — | n/a |

## Stale-data risk matrix

- Product/price/inventory/category edits → customer sees stale up to **24h**
  (P2). Server data itself is always correct; checkout quote is computed
  live server-side so **no oversell/price-error at purchase** — the risk is
  display-only staleness.
- Cart/checkout/orders/payments: never cached → always authoritative. PASS.
- Outlet discovery probes use `noCache:true` → fresh. PASS.
- Offline cart replay → server validates at sync; checkout still requires
  connectivity. PASS.

## Recommended targeted fixes (P2 — approval needed)

1. Lower catalogue GET TTL to ~15min OR switch product detail/list to
   `noCache` with skeleton loading (cheap: pages already handle loading).
2. After admin mutations, admin-web already refetches its own 10min cache
   implicitly on next mount — acceptable.
3. Keep 24h for truly static reads (`/brand`, `/banners`) if desired.
