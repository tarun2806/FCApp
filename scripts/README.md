# Scripts

Development, database, testing and maintenance scripts. Run from the repo root
unless noted otherwise.

| Script | Purpose |
|---|---|
| `dev-backend.sh` | Starts the Spring Boot dev backend on `:8082` using `.env` (`npm run dev:backend`) |
| `e2e.sh` | Playwright E2E against a disposable per-run stack (fresh `f2c_e2e` schema + backend :18082 + vite :5199/:5298); run via `npm run test:e2e` |
| `split-and-upload-product-images.mjs` | Splits 2×2 multi-angle product grid images into 4 angles via `ffmpeg` and uploads them to the matching product via `POST /api/v1/admin/products/{id}/images` |
| `customer-web-ux-audit.mjs` | Manual Playwright UX sweep of customer-web pages (viewport/layout metrics). Dev-only diagnostic. |
| `customer-web-detail-audit.mjs` | Manual Playwright deep-dive on a single customer-web page. Dev-only diagnostic. |

Notes:

- The audit scripts expect the dev servers running (`localhost:5173` by
  default; edit the `BASE` constant or use the `F2C_WEB_URL` env var if
  supported by the script version).
