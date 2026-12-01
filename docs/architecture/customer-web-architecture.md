# Customer Web Architecture

`apps/customer-web` — React 19 + Vite + React Router 7 + Tailwind CSS 4 storefront.

Structure:
- `src/app/` — `App.jsx`, `router.jsx`, `providers.jsx`
- `src/pages/` — route components only
- `src/lib/` — shared infrastructure/hooks: `api.js`, `auth.jsx`, `cart.jsx`, `toast.jsx`, `connectivity.js`, `offlineCart.js`, `products.js`, `storeStatus.js`, `browseOutlet.js`, `format.js`, `pendingPayment.js`
- `src/components/` — shared UI/layout (`ui.jsx`, `Layout.jsx`, `RazorpayCheckout.jsx`, etc.)
- `src/constants/config.js`, `src/styles/index.css`, `src/content/legal.js`
- `tests/unit`, `e2e`

Conventions:
- API base via `VITE_API_BASE_URL`; errors use `ApiError{status,code,message,details}`; network failures → `ApiError(0,'OFFLINE')`.
- Cart mutations are set-quantity; offline changes queue in `lib/offlineCart.js`.
- Pending Razorpay payment storage is centralized in `lib/pendingPayment.js`; `RazorpayCheckout` is the single payment component.
- Feature-folder reorganization was evaluated and deferred; current `pages`/`lib`/`components` split already matches conventions.
