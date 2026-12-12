# Animation Guidelines — Farmers2Customers (FCApp)

**Phase:** 01 — Design System  
**Web Library:** `motion/react` (`apps/customer-web/src/components/animate.jsx`, `apps/admin-web/src/components/animate.jsx`)  
**Mobile Constants:** `MOTION` in `apps/mobile/src/constants/theme.js`

---

## 1. Core Principles

1. **Purposeful & Organic:** Motion communicates spatial transitions (drawer open, modal enter, cart badge update) and never delays shopping actions.
2. **Reduced-Motion Compliance:**
   - Web CSS enforces `@media (prefers-reduced-motion: reduce)` (`0.01ms` duration) in both `customer-web` and `admin-web` `index.css`.
   - Web JS primitives (`FadeIn`, `Fade`, `Stagger`, `StaggerItem`) check `useReducedMotion()` and render final state immediately when enabled.
   - Mobile respects `AccessibilityInfo.isReduceMotionEnabled()`.

---

## 2. Timing & Spring Tokens

| Interaction | Web Token (`animate.jsx`) | Mobile Token (`theme.js`) | Guideline |
| --- | --- | --- | --- |
| Button / Card Press | `transition-colors` (`150ms`) | `MOTION.pressedOpacity` (`0.82`, `140ms`) | Immediate tactile feedback |
| Modal / Drawer Enter | `SPRINGS.snappy` (`stiffness: 420, damping: 34`) | `MOTION.durationBase` (`220ms`) | Slide/fade without overshoot |
| Section / Grid Entrance | `EASE_OUT` `[0.22, 1, 0.36, 1]`, `350–450ms` | `MOTION.durationSlow` (`320ms`) | Only on initial mount (`viewport={{ once: true }}`) |
| Shared Element / Tab Pill | `SPRINGS.morph` (`stiffness: 500, damping: 32`) | `MOTION.durationFast` (`140ms`) | Crisp indicator glide |
| Skeleton Shimmer | `.shimmer` (`1.4s linear infinite`) | Static soft pulse / `line` surface | Never block interaction |

---

## 3. Anti-Patterns (Prohibited)

- Bouncy/elastic springs on commerce cards or checkout buttons.
- Scroll-triggered animations that re-trigger on data refetches or filter changes.
- Long blocking entrance animations (`> 450ms`) on above-the-fold product grids.
