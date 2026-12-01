# Admin Web Architecture

`apps/admin-web` — React 19 + Vite admin/outlet operations dashboard.

Structure:
- `src/app/` — `App.jsx`, `router.jsx`, `providers.jsx`
- `src/pages/` — admin route components
- `src/lib/` — `api.js`, `auth.jsx` (session only), `connectivity.js`, `format.js`, `roles.js`, `toast.jsx`
- `src/components/` — `ui.jsx`, `Layout.jsx`, `ServiceAreasPanel.jsx`, `ConnectivityBanner.jsx`, `ErrorBoundary.jsx`
- `tests/unit`, `e2e`

Conventions:
- `lib/roles.js` is canonical for `ASSIGNABLE_ROLES`, `ALL_OUTLET_ROLES`, `isAllOutlet`, `navFor`, `roleLabel`.
- `lib/api.js` caches GETs for offline read-only mode; mutations are never queued.
- Backend authorization is authoritative; frontend role checks are cosmetic navigation/scope hints.
- Order status constants align with backend (`PICKING`, `READY_FOR_DISPATCH`); admin `NEXT_ACTIONS`/`ACTION_LABELS` drive fulfilment transitions.
