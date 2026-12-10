# Performance Audit

## Bundle (measured from `vite build` output)

### Customer web — before → after this pass

| Asset | Before | After |
| --- | --- | --- |
| Main JS | 1,637.8 kB (466.9 kB gzip) | **566.6 kB (177.6 kB gzip)** |
| Main CSS | 124.4 kB | 54.5 kB |
| MapPicker JS (maplibre-gl) | inside main | **1,062.9 kB chunk, lazy** |
| MapPicker CSS | inside main | 69.9 kB chunk, lazy |
| Per-page chunks | none | 25 page chunks, 0.4–16 kB each |

Changes applied:
- `src/app/router.jsx`: all 25 non-login pages converted to `React.lazy` +
  `Suspense` (`RouteFallback` = `ProductGridSkeleton`). `LoginPage` stays eager.
- `MapPicker.jsx` lazy-loaded in its three consumers (`LocationSheet.jsx`,
  `LocationPage.jsx`, `AddressesPage.jsx`) — maplibre-gl (~1 MB) now loads only
  when a user opens the map. Shimmer fallback matches map height (no CLS).

Remaining: main bundle still 566 kB min — React 19 + react-router + motion +
shared libs. Acceptable; a `manualChunks` vendor split could improve cache
granularity — deferred (see known-limitations).

### Admin web

- Already route-split (24 lazy page chunks, largest `StoreDetailPage` ~20 kB).
- Leaflet isolated in `leaflet-*.js` chunk (148 kB) — loaded only on map pages.
- Main bundle 492 kB min — reasonable for ops console.

### Mobile

- `expo-image` adopted (`ProductImage`, `ProductScreen`): disk+memory cache,
  200 ms fade transition — replaces RN `Image` for all product imagery.
- 24 h AsyncStorage read-cache for public catalogue GETs already in place.
- Offline cart overlay unchanged.

## Loading patterns

- Customer catalogue GETs cached 24 h (`api.js`); `noCache` opt-out for probes.
- Admin GETs cached 10 min sessionStorage with `__stale` flag.
- Skeleton states present: `ProductGridSkeleton`, `CategoryRowSkeleton`,
  `Skeleton` primitives; route fallback uses grid skeleton.
- Images: `loading="lazy"` on below-fold web imagery where applicable;
  expo-image memory-disk cache on mobile.

## API behavior

- Single-flight refresh + `navigator.locks` cross-tab coordination (both web apps).
- Bounded restore backoff — no retry storms.
- Offline: customer mutations queue via `offlineCart.js`; admin mutations fail fast.

## Not measured

- Runtime metrics (LCP/INP/CLS) — no Lighthouse run; recommend before release.
- List virtualization — product grids render full pages; fine at current
  catalogue size, revisit if catalogues grow.
