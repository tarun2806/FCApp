# FCApp Shared Design Direction

One Farmers2Customers identity, three appropriate personalities:

| App | Personality | Shell |
|---|---|---|
| `apps/customer-web` | Premium fresh-grocery commerce — warm, editorial, photographic | Light canvas, brand-green CTAs, generous whitespace |
| `apps/admin-web` | Professional operations SaaS — dense, calm, trustworthy | Same tokens, tighter density, data-first tables |
| `apps/mobile` | Native-first shopping — thumb-reach, native feedback | Same palette, RN primitives, 44pt+ targets |

## Color

Already tokenized in `customer-web/src/styles/index.css` and `admin-web/src/styles/index.css` (Tailwind v4 `@theme`); mobile mirrors in `src/lib/format.js` `COLORS`. Keep these — they are the brand:

- **Brand / primary** `#1b7a43` (deep leaf green) — primary CTAs, active nav, links
- **Brand soft** `brand-soft` tint — selected/hover surfaces
- **Accent** `#b45309`-family amber — deals, highlights, secondary emphasis (use sparingly)
- **Canvas** `#faf9f6` warm off-white page background; cards pure white
- **Ink** near-black text; **muted** secondary text; **line** hairline borders
- Semantic: success / warning / danger / info tones (existing tokens)

Rules: green is the only saturated brand color; amber only for offers/alerts; never introduce new hues per-app.

## Typography

- **Display**: Plus Jakarta Sans (`font-display`) — headings, brand, prices emphasis
- **Body/UI**: Inter (`font-sans`) — everything else
- Mobile: system font stack (SF Pro / Roboto) — do not ship web fonts
- Scale (web): display 28–40, h1 24–28, h2 18–22, body 14–16, small/caption 12–13, tabular numerals via `.font-tabular` for prices/qty/dates
- Mobile unifies on: title 20/700, section 17/600, body 15/400, caption 13/500

## Spacing, radius, elevation

- 4pt base grid; common steps 8/12/16/20/24/32/40/48
- Radius: `rounded-md` (8) controls, `rounded-lg` (12) cards, `rounded-xl` (16) hero/panels, `rounded-full` pills/chips
- Shadows: existing `--shadow-*` tokens only; cards `shadow-sm`, floating UI (drawer/modal/cart) `shadow-lg`
- Borders: 1px `line` hairlines; avoid heavy borders on cards (shadow does the work)

## Components

- **Buttons**: primary = brand fill white text 46px height (mobile) / `btn-primary` (web); secondary = white + line border; ghost = text-only; danger = semantic red. One primary action per view region.
- **Cards**: white, `rounded-lg`, hairline or `shadow-sm`, 16px padding; product cards image-top with consistent aspect ratio.
- **Product card**: image (4:3 or square, `object-cover`, lazy) → name (2-line clamp) → variant/qty → price row (sale price bold + MRP struck + discount badge) → add/wishlist affordance. Identical anatomy across web rails, listing grid, mobile.
- **Forms**: 44px+ inputs, persistent labels, inline validation, disabled-until-valid submit, clear error text (not color-only).
- **Modals/drawers**: web `Modal`/`Drawer` primitives (portal, Escape, focus); mobile native-stack modals. Cart drawer right-side on ≥md, full-screen sheet on mobile.
- **Loading**: `Skeleton` primitives matching final layout (no spinners for content); `TableSkeleton` admin; pull-to-refresh native mobile.
- **Empty states**: illustration-free — icon + one-line explanation + single CTA (`EmptyState`).
- **Error states**: `ErrorCard`/`ErrorState` with retry; never dead-ends.
- **Status**: `Badge`/`OrderStatusBadge` tone system — consistent labels from `format.js` maps.

## Icons

- Web: `lucide-react` line icons, 18–20px, stroke 1.8–2.
- Mobile: `Ionicons` (already used in tab bar) + emoji only where already thematic (category art fallback); no mixed icon families on one screen.

## Motion

- Web: `motion` springs from `animate.jsx` (`SPRINGS`, `EASE_OUT`), `MotionConfig reducedMotion="user"`; page transitions ≤300ms; stagger ≤80ms/item; no parallax.
- Mobile: restrained — native stack transitions + `LayoutAnimation`-free; haptics on add-to-cart where trivial.
- Global `prefers-reduced-motion` respected (already in CSS + `useReduced`).

## Responsive

- Customer web breakpoints (Tailwind): mobile-first; key steps 360/390 base, `sm` 640, `md` 768, `lg` 1024, `xl` 1280, `2xl` 1536. No horizontal overflow at 360px.
- Admin web: sidebar collapses <lg (1024); tables scroll horizontally inside cards; forms stack <md.
- Mobile app: portrait-first; iPhone SE→Pro Max + common Android; safe-area insets everywhere; keyboard-avoiding forms.

## Accessibility floor (all apps)

- Visible `:focus-visible` ring; logical tab order; `aria-label` on icon-only controls; `role`/`aria-modal` on dialogs; contrast ≥4.5:1 body text; touch targets ≥44px; reduced-motion honored.
