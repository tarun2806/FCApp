# Mobile API integration — 2026-12-02

- Client: `apps/mobile/src/lib/api.js` — Bearer + SecureStore refresh,
  single-flight refresh, `ApiError` contract identical to web.
- 38 unique `api()` paths — all map to existing backend endpoints
  (catalogue, categories, products/{slug}, stores/{id}/products,
  store-discovery, cart, checkout, orders, addresses, wishlist,
  notifications, support, suggestions, profile).
- No hardcoded catalogue or parallel pricing logic — `lib/products.js` hooks
  call the same public catalogue endpoints.
- Offline: 24h AsyncStorage read-cache for public GETs; offline cart queue
  replays on reconnect; **checkout/payments require connectivity** — cached
  data cannot authorize purchase. PASS.
- **P2 — `resolveStoreId` fallback** uses empty-body `POST /store-discovery`
  which can throw/behave unexpectedly for location-less users; customer-web
  was fixed to probe catalogues, mobile was not aligned (flagged earlier).
- **P2 — `EXPO_PUBLIC_API_BASE_URL` default (:8080) ≠ dev backend (:8082)** —
  mobile silently targets wrong host unless env set.
- Razorpay unavailable in Expo Go (documented; needs dev build) — NOT a bug.
