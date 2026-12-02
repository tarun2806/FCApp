# customer-web — agent notes

React 19 + Vite + React Router 7 + Tailwind 4 storefront for Farmers2Customers.

## Commands

- Dev: `npm run dev` (port 5173)
- Build: `npm run build`
- Unit tests: `npm test` (vitest + jsdom, `tests/unit/`)
- E2E: `npm run test:e2e` from repo root — `scripts/e2e.sh` spins up a
  disposable MySQL container + backend (:18082) + vite (:5199), runs
  Playwright, tears down. See `docs/development/e2e-testing-guide.md`.

## Conventions

- `src/lib/` — infrastructure only: `api.js` (fetch client + 401 refresh +
  catalogue read-cache), `auth.jsx`/`cart.jsx`/`toast.jsx` (context providers),
  `connectivity.js`, `offlineCart.js`, `products.js` (data hooks), `format.js`.
- `src/pages/` — route components only; do NOT export hooks from pages
  (shared hooks live in `lib/`).
- `src/components/ui.jsx` — shared primitives (ProductCard, Stepper, Field…).
- `src/components/Layout.jsx` — header/footer shell + ConnectivityBanner.
- API base URL: `VITE_API_BASE_URL` (see `.env.example`).
- Cart mutations are set-quantity (`PUT /cart/items/{variantId}`); offline
  changes queue in `lib/offlineCart.js` (localStorage) and replay on reconnect.
- Public catalogue GETs are cached 24h (`api.js`); pass `noCache: true` for
  probes/freshness-critical reads.
- Error contract: API failures throw `ApiError{status, code, message,
  details}`; network failures → `ApiError(0,'OFFLINE')`. Detect via
  `isNetworkError()` in `lib/offlineCart.js`, never `instanceof TypeError`.
