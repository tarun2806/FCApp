# admin-web — agent notes

React 19 + Vite + React Router 7 admin/outlet-operations dashboard.
Central vs outlet scope is role/storeId based (`isAllOutlet`, outlet selector
in `components/Layout.jsx`) — there is no separate outlet app.

## Commands

- Dev: `npm run dev`
- Build: `npm run build`
- E2E: covered by customer-web Playwright suite (admin flows via API helpers)

## Conventions

- `src/lib/api.js` — fetch client; GETs cached 10 min in sessionStorage for
  offline read-only mode; non-GET throws `ApiError(0,'OFFLINE')` when the
  network is down — mutations are NEVER queued.
- `src/lib/connectivity.js` + `components/ConnectivityBanner.jsx` — API-probe
  connectivity with last-synced timestamp.
- `src/lib/roles.js` — role → nav/permission mapping (`navFor`, `roleLabel`).
- `src/components/ui.jsx` — shared primitives (PageHeader, Badge, Modal,
  ConfirmButton, TableSkeleton, Pagination…).
- API base URL: `VITE_API_BASE_URL`.
- Error contract: all API failures throw `ApiError{status, code, message,
  details}`. Network failures → `ApiError(0,'OFFLINE')`; mutations never
  cached or queued.
