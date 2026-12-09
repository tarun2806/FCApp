# FCApp Animation System

Motion v12 (`motion/react`) in both apps. Intensity: RICH but performant.

## Architecture

- `MotionConfig reducedMotion="user"` wraps both apps — transform/layout
  animations are disabled automatically when the OS asks for reduced
  motion; opacity fades still allowed.
- `useReduced()` / `useReducedMotion()` guard every custom primitive;
  reduced-motion users get final state instantly.
- Global CSS kill-switch: `prefers-reduced-motion` collapses all
  animation/transition durations (incl. shimmer).
- Scroll-triggered primitives (`FadeIn`, `Stagger`) use
  `whileInView` + `viewport={{ once: true }}` so data refetches and
  polling never replay animations; without `IntersectionObserver` they
  fall back to mount animation.

## Presets (`components/animate.jsx`)

- `SPRINGS.gentle` 260/30 — cards, panels
- `SPRINGS.snappy` 420/34 — drawers, toasts
- `SPRINGS.morph` 500/32 — stepper/button morphs
- `EASE_OUT = [0.22, 1, 0.36, 1]` — entrances

## Applied surfaces

| Surface | Treatment |
|---|---|
| Route transitions | `PageTransition` keyed on pathname (opacity+rise 8px) |
| Lists/grids | `Stagger`/`StaggerItem` — orders, wishlist, addresses, notifications, categories, suggestions, KPIs, related products |
| Modals/drawers | `AnimatePresence` overlay fade + panel scale/slide; admin mobile nav spring slide; customer cart drawer spring slide |
| Toasts | entrance spring + exit fade, timers cleaned on unmount |
| Product cards | `layout` Add→stepper morph, wishlist heart `whileTap` spring, image scale-in |
| Cart | item rows `layout` + exit slide; free-delivery progress bar width tween |
| Charts | area `pathLength` draw, segment `scaleX` grow, bar fills — real data only |
| Order timeline | connector `scaleX` draw + dot spring pop in status order |
| Order confirmed | check-circle spring pop, card reveals |
| Support chat | message bubbles fade/rise on append (polling merges don't replay existing) |
| Header | mobile menu height animation, category dropdown fade/slide, cart badge pop keyed on count |
| Feedback stars | `whileTap` spring scale |

## Performance rules honored

- No row-by-row animation on large admin tables.
- Polling-driven updates (support queue, ticket messages, connectivity)
  do not re-trigger entrance animations — only newly mounted nodes animate.
- Animations use transform/opacity only (GPU-composited); no layout
  thrash; `layout` prop only on small cart lists.
