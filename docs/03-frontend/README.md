# 03 — Frontend & Mobile

## Applications
1. **Customer Web (`apps/customer-web/`)**
   - **Routes (`src/app/router.jsx`)**: Public browsing (`/`, `/products`, `/p/:slug`, `/categories`, `/c/:slug`, `/location`, `/cart`, `/faq`, `/legal/*`), Auth (`/login`), Protected (`RequireAuth`: `/checkout`, `/orders`, `/orders/:id`, `/order-confirmed`, `/profile`, `/addresses`, `/wishlist`, `/notifications`, `/account`, `/support`, `/suggest`, `/feedback`).
   - **Splash (`src/components/splash/`)**: Code-based 9-scene SVG + Motion farm-to-home reveal (`SplashScreen.jsx`, `F2CLogo.jsx`, `FarmToHomeIllustration.jsx`, `AnimatedBrandReveal.jsx`, `SplashLoader.jsx`). Public browsing is never blocked indefinitely by auth refresh `unavailable` state; a non-blocking retry pill appears if session restore fails. Replayable via `?splash=1`.
   - **Branding**: Browser favicons (`public/favicon-{16x16,32x32,64x64}.png`, `favicon.ico`, `apple-touch-icon.png`, `android-chrome-*.png`, `site.webmanifest`) + pure-code `BrandWordmark.jsx` with orange arc & leaf over `2`.

2. **Admin Web (`apps/admin-web/`)**
   - **Routes (`src/app/router.jsx`)**: `/login`, `/dashboard`, `/orders`, `/orders/:id`, `/products`, `/products/new`, `/products/:id/edit`, `/categories`, `/imports`, `/inventory`, `/availability`, `/stores`, `/stores/:id`, `/delivery`, `/delivery-areas`, `/customers`, `/staff`, `/payments`, `/coupons`, `/support`, `/suggestions`, `/audit`, `/reports`, `/settings`, `/compare`.
   - **Splash (`src/components/AdminSplash.jsx`)**: Shorter `AdminSplashOverlay` tied to auth initialization (`?splash=1` supported).
   - **Responsive & E2E Fixes**: `LoginPage.jsx` includes `Admin` in the `<h1>` accessible name; `Layout.jsx` & `DashboardPage.jsx` prevent horizontal overflow on 320–390px viewports.

3. **Mobile (`apps/mobile/`)**
   - **Navigation (`src/navigation/RootNavigator.js`)**: Bottom tabs (`Home`, `Categories`, `Cart`, `Orders`, `Profile`) + `Location` & modal `Login` stacks.
   - **Splash & Auth**: Native `#FAF8F0` launch surface (`app.json`) → `AnimatedSplashScreen.js` (with `onComplete` callback and `AppState` loop restart) → `AuthProvider` (`SecureStore` restoration with safe `JSON.parse` guard). `ConnectivityBanner.js` and `OnboardingScreen` respect `SafeAreaInsets`.
