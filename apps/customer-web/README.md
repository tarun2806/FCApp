# Farmers2Customers — Customer Web (`apps/customer-web`)

React + Vite storefront for Farmers2Customers.

## Folder Structure

```
src/
  app/          # App root, ErrorBoundary, AppProviders, React Router routes
  components/   # Reusable UI primitives (ui.jsx), splash, product, category, map components
  constants/    # Environment config (VITE_API_BASE_URL, VITE_APP_NAME, timeouts)
  content/      # Static FAQ and legal copy
  hooks/        # Reusable hooks (useDebounce, useAsyncAction)
  lib/          # Core infrastructure: HTTP client (api.js), AuthProvider, CartProvider, offlineCart, toast
  pages/        # Route-level page components
  services/     # Domain-organized API modules (authApi, catalogApi, cartApi, checkoutApi, ordersApi, etc.)
  styles/       # Tailwind v4 theme tokens and global styles
```

## State Management & API Layer

- **Auth & Location (`lib/auth.jsx`)**: Cookie-backed refresh token + in-memory JWT access token, active delivery location, and selected address ID.
- **Cart (`lib/cart.jsx`, `lib/offlineCart.js`)**: Server-synced cart with optimistic offline overlay and guest cart token support.
- **API Client (`lib/api.js`, `services/index.js`)**: Automatic token refresh on `401`, idempotency keys, offline read cache, and user-friendly error mapping.

## Commands

```bash
npm run dev --workspace apps/customer-web
npm test --workspace apps/customer-web -- --run
npm run build --workspace apps/customer-web
```
