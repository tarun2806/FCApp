# F2C Code-Based Animated Splash Screen — Architecture & Verification

**Project:** Farmers2Customers (FCApp)  
**Platforms:** Customer Web (`apps/customer-web`), Admin Web (`apps/admin-web`), Mobile (`apps/mobile`)

---

## 1. Design & Color Palette

All splash animations are built strictly from code (SVG paths, `motion/react`, CSS, and React Native `Animated` + `@expo/vector-icons`) with **zero static splash images**:

- **Forest Green:** `#176B3A`
- **Deep Green:** `#104D2C`
- **Fresh Green:** `#75B843`
- **Harvest Orange:** `#F59A23`
- **Warm Cream:** `#FAF8F0`
- **White:** `#FFFFFF`

---

## 2. Animation Sequence & Timing (Customer Web & Mobile)

| Scene | Timing | Visual Behavior |
| --- | --- | --- |
| **1. Background Reveal** | `0ms+` | `#FAF8F0` canvas with gentle floating decorative leaf shapes in corners (non-blocking) |
| **2. F2C Logo Reveal** | `100ms–920ms` | Golden sun arc draws (`pathLength`), `F` slides from left, orange `2` scales in, `C` slides from right, leaf grows around `F`, field underline draws beneath |
| **3. Farm-to-Home Story** | `450ms–1550ms` | Farm field & sprout (left) → dashed delivery path → animated produce basket gliding toward customer home (right) |
| **4. Brand Name** | `550ms–970ms` | `Farmers2Customers` (with `#F59A23` `2`) rises and fades in |
| **5. Tagline** | `720ms–1120ms` | `From Farmers to Your Doorstep` fades in gently |
| **6. Loading Indicator** | Continuous until `ready` | 3-dot harvest pulse (`#176B3A`, `#75B843`, `#F59A23`), switching to error message + `Retry` button if auth initialization fails |
| **7. Transition** | On `ready` + min first-load | Smooth `350ms` opacity fade-out revealing the already-mounted homepage without layout shift or blank frame; skipped on route changes (`sessionStorage` flag) |

---

## 3. Component Architecture

### Customer Web (`apps/customer-web/src/components/splash/`)
- `F2CLogo.jsx` — Reusable animated SVG vector logo
- `FarmToHomeIllustration.jsx` — Lightweight SVG farm → path → home + gliding basket
- `AnimatedBrandReveal.jsx` — Wordmark & tagline entrance
- `SplashLoader.jsx` — 3-dot harvest indicator & error retry state
- `SplashScreen.jsx` — Full-viewport orchestrator mounted inside `apps/customer-web/src/app/providers.jsx`, tied to `useAuth()` (`ready`, `unavailable`, `retrying`, `retrySession`)

### Admin Web (`apps/admin-web/src/components/`)
- `AdminSplash.jsx` — Shorter branded initialization screen (`<BrandMark />`, `Farmers2Customers Admin`, subtle leaf pulse & 3-dot loader), rendered in `Layout.jsx` only while `!ready`

### Mobile (`apps/mobile/src/components/`)
- `AnimatedSplashScreen.js` — Native-driver `Animated` sequence (`translateX`, `translateY`, `scale`, `opacity`), safe-area aware, respects `AccessibilityInfo.isReduceMotionEnabled()`, pauses loops on `AppState` backgrounding, and renders in `RootNavigator.js` while `!ready`

---

## 4. Performance & Accessibility

- Uses GPU-composited `transform` and `opacity` + lightweight inline SVG paths (no canvas, no GIFs, no static splash images).
- Respects `prefers-reduced-motion` (`useReducedMotion()`) on web and `AccessibilityInfo.isReduceMotionEnabled()` on mobile.
- Stops all native `Animated.loop` timers on unmount and app backgrounding.
- Never delays test suites (`import.meta.env.MODE === 'test'` skips the web overlay) or subsequent in-app route navigations.
