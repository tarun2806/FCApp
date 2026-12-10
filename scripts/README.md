# Scripts

Development, database, testing and maintenance scripts. Run from the repo root
unless noted otherwise.

| Script | Purpose |
|---|---|
| `dev-backend.sh` | Starts the Spring Boot dev backend on `:8082` using `.env` (`npm run dev:backend`) |
| `e2e.sh` | Playwright E2E against a disposable per-run stack (fresh `f2c_e2e` schema + backend :18082 + vite :5199/:5298); run via `npm run test:e2e` |
| `fetch-product-images.py` | One-off dev tool: fetches Wikimedia Commons images for catalogue products and attaches them via the admin API. Requires a staff token (`F2C_TOKEN` or `/tmp/f2c-dev-token.txt`) and the `original-product-catalogue/` dataset. Resumable via `/tmp/f2c-image-state.json`. |
| `customer-web-ux-audit.mjs` | Manual Playwright UX sweep of customer-web pages (viewport/layout metrics). Dev-only diagnostic. |
| `customer-web-detail-audit.mjs` | Manual Playwright deep-dive on a single customer-web page. Dev-only diagnostic. |

Notes:

- The audit scripts expect the dev servers running (`localhost:5173` by
  default; edit the `BASE` constant or use the `F2C_WEB_URL` env var if
  supported by the script version).
- `fetch-product-images.py` is a Python dev utility kept for catalogue
  onboarding; it is not part of the application runtime.
