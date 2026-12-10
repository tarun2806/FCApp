# Accessibility Audit

Static source review + DOM checks. No screen-reader or axe-core run was
performed — items marked UNVERIFIED need a manual/assistive-tech pass.

## Verified in source

| Control | Evidence |
| --- | --- |
| Focus-visible ring | Global `:focus-visible` ring in both web apps' `index.css` |
| Reduced motion | `prefers-reduced-motion` collapses animations (customer `index.css`); admin wraps tree in `MotionConfig reducedMotion="user"` |
| aria-labels on icon buttons | Header menu `aria-label="Menu" aria-expanded`, search `aria-label="Search products"` (`Layout.jsx`) |
| Semantic headings | Pages use `h1`/`h2` (verified live: "All products", cart empty state) |
| Modal focus management | Shared `Modal` traps focus + Esc (fixed earlier in WIP) |
| Form labels | `Field` component pairs label/error/hint (`ui.jsx`); inputs use `inputCls` with visible focus ring |
| Status not color-only | `AvailabilityBadge`/`OrderStatusBadge` render text labels alongside tone colors |
| Touch targets | Buttons `h-11` (44 px) minimum in shared `Button`/`inputCls`; mobile stepper targets adequate |

## Gaps / recommendations

- UNVERIFIED: full keyboard-traversal of cart drawer, location sheet, and
  admin tables; focus-return after modal close on all paths.
- UNVERIFIED: color-contrast ratios for `text-muted` on `bg-canvas` and
  badge tones — recommend an axe/Lighthouse pass.
- Product images: `alt` text coverage not exhaustively verified —
  `ProductCard`/`ProductImage` should expose product name as alt; spot-check
  recommended.
- Live regions: toast provider should use `aria-live="polite"` — verify in
  `lib/toast.jsx`/`ToastProvider` (PARTIAL).
- Mobile: RN `accessibilityLabel`/`accessibilityRole` coverage not audited
  per-screen — spot-check product cards, steppers, tab bar.
- Admin tables: row actions should be reachable by keyboard; verify
  `DeliveryPage`/`OrdersPage` action menus.

No a11y regressions were introduced by this pass; lazy-loading added
`Suspense` boundaries with skeleton fallbacks (announced as loading, not
interactive).
