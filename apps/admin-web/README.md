# Farmers2Customers — Admin Portal (`apps/admin-web`)

React + Vite operations portal for Farmers2Customers staff (`SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `INVENTORY_STAFF`, `ORDER_STAFF`, `SUPPORT_STAFF`, `FINANCE_STAFF`).

## Folder Structure

```
src/
  app/          # App root, ErrorBoundary, AppProviders, React Router routes
  components/   # Shared UI primitives (ui.jsx), Layout + Notification Bell, charts, maps, splash
  constants/    # Environment config (VITE_API_BASE_URL, VITE_APP_NAME, timeouts)
  hooks/        # Reusable hooks (useDebounce, useAsyncAction)
  lib/          # HTTP client + offline GET cache, AuthProvider + outlet scope, roles, toast, formatters
  pages/        # Route-level admin modules (Dashboard, Orders, Products, Inventory, Customers, Reports, etc.)
  services/     # Domain-organized API modules (adminAnalyticsApi, adminOrdersApi, adminCatalogApi, etc.)
  styles/       # Tailwind v4 theme tokens and global styles
```

## State Management & API Layer

- **Auth & Outlet Scope (`lib/auth.jsx`, `lib/roles.js`)**: Staff-only session restoration, active outlet selector (`f2c.admin.storeId`), and role-based sidebar filtering.
- **API Client (`lib/api.js`, `services/index.js`)**: Automatic JWT refresh, targeted mutation cache invalidation, authenticated CSV downloads (`downloadAdminCsv`), and plain-language HTTP error mapping.

## Commands

```bash
npm run dev --workspace apps/admin-web
npm test --workspace apps/admin-web -- --run
npm run build --workspace apps/admin-web
```
