# Final Code Remediation Report

## 1. Critical & High-Priority Bugs Fixed

### Splash Screen & Auth Readiness
1. **Customer Web Public Browsing Blocked on Auth Outage (`apps/customer-web/src/components/splash/SplashScreen.jsx`)**:
   - **Issue**: `show = !isTestEnv && (!ready || !minElapsed || unavailable)` kept the full-viewport splash overlay open indefinitely whenever `AuthProvider` exhausted transient/429 refresh retries (`unavailable = true`), hiding `Skip` and blocking all public routes (`/`, `/products`, `/p/:slug`, `/categories`, `/faq`).
   - **Fix**: Separated public browsing readiness (`!isTestEnv && (!ready || !minElapsed)`) from auth restoration; added a `Browse as guest` action on the splash and a non-blocking session-recovery pill after splash dismissal.
2. **Customer Splash 9-Scene Farm-to-Home Redesign & Choreography**:
   - Updated [FarmToHomeIllustration.jsx](file:///Users/pc/Documents/Famers2Customers/F2C%20App/apps/customer-web/src/components/splash/FarmToHomeIllustration.jsx), [F2CLogo.jsx](file:///Users/pc/Documents/Famers2Customers/F2C%20App/apps/customer-web/src/components/splash/F2CLogo.jsx), [AnimatedBrandReveal.jsx](file:///Users/pc/Documents/Famers2Customers/F2C%20App/apps/customer-web/src/components/splash/AnimatedBrandReveal.jsx), and [SplashScreen.jsx](file:///Users/pc/Documents/Famers2Customers/F2C%20App/apps/customer-web/src/components/splash/SplashScreen.jsx) with a coordinated 9-scene story (sunrise, growing fields/sprouts, vector produce, basket forming, delivery path + gliding basket to home, F2C emblem, wordmark/tagline, loader, smooth exit), `onRevealComplete` callback + `900ms` hold, and `visibilitychange` timer pausing.
3. **Admin Splash (`apps/admin-web/src/components/AdminSplash.jsx`)**:
   - Removed `searchParams` / `setSearchParams` from `useEffect` dependencies so URL updates do not reset the timer; extended reveal to `3200ms` (`4200ms` on `?splash=1`).
4. **Mobile Splash & Auth Restoration (`apps/mobile/`)**:
   - Aligned `app.json` native `splash.backgroundColor` (`#FAF8F0`) with `AnimatedSplashScreen.js` and added `android.softwareKeyboardLayoutMode: "resize"`.
   - Added `onComplete` callback to `AnimatedSplashScreen.js` and coordinated `RootNavigator.js` (`!ready || !splashDone`) so the splash does not unmount mid-animation; fixed `AppState` listener to restart `dotLoop` when returning to `'active'`.
   - Guarded `JSON.parse(loc)` in `apps/mobile/src/lib/auth.jsx` so corrupt persisted JSON cannot abort `setOnboarded` / `refreshSession`, and `await`ed `applySession(data)`.

### Admin Web E2E & Responsive Fixes
5. **Admin Login Heading Assertion Mismatch (`apps/admin-web/src/pages/LoginPage.jsx`)**:
   - `e2e/admin.spec.js:38` asserts `getByRole('heading', { name: /Admin/i })`. Updated `<h1 className="m-0"><BrandWordmark subtitle="Admin operations sign in" /></h1>` so the accessible `<h1>` includes `Admin` while preserving `BrandWordmark`.
6. **Small-Mobile Horizontal Overflow (`apps/admin-web/src/components/Layout.jsx`, `DashboardPage.jsx`)**:
   - Hid `BrandWordmark` text below `sm:` in the `< lg` mobile topbar (`BrandMark` remains visible) and added `min-w-0` to the outlet `<select>` so the header fits 320–390px viewports.
   - Added `grid-cols-1` to `grid gap-4 lg:grid-cols-2` containers and `className="min-w-0"` to `<FadeIn>` wrappers in `DashboardPage.jsx`.

### Mobile Navigation & Safe Areas
7. **Login Modal Stuck After OTP Verify (`apps/mobile/src/screens/LoginScreen.js`)**:
   - Added `navigation.canGoBack() ? navigation.goBack() : navigation.navigate('Main')` after `verifyOtp(phone, code)` succeeds.
8. **Safe Areas (`apps/mobile/src/components/ConnectivityBanner.js`, `RootNavigator.js`)**:
   - Added `useSafeAreaInsets().top` padding to `ConnectivityBanner` and wrapped `OnboardingScreen` in `SafeAreaView`.

### Backend Transaction Fix
9. **Delivery Webhook Failure Persistence (`backend/src/main/java/com/farmers2customers/delivery/service/DeliveryService.java`)**:
   - Updated `DeliveryService.handleWebhook` catch block to call `webhookDedup.markProcessingFailed(we.getId(), e.getMessage())` (`REQUIRES_NEW`) instead of saving `we.markFailed` inside the rolling-back transaction.
