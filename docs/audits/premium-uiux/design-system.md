# FCApp Premium Design System

Two apps, one brand. Customer = premium organic grocery commerce;
admin = sophisticated business-management SaaS. Both run Tailwind CSS v4
(`@theme` tokens in `src/styles/index.css`), React 19, Motion v12.

## Color tokens

| Token | Customer | Admin | Use |
|---|---|---|---|
| `brand` / `brand-dark` / `brand-soft` | `#1b7a43` / `#145c33` / `#e7f4ec` | same | Primary actions, links, active nav |
| `accent` / `accent-soft` | warm terracotta | — | Discounts, badges, highlights |
| `canvas` | `#FAF9F6` warm off-white | neutral canvas | Page background |
| `ink` / `ink-soft` / `muted` | near-black / soft / muted | same | Text hierarchy |
| `success` `danger` `warning` `info` (+ `-soft`) | semantic pairs | same | Status, alerts |
| `line` | `rgba(0,0,0,0.08)`-ish | same | Hairline borders |

Customer cards: `rounded-xl border border-black/[0.06] bg-white shadow-xs
hover:shadow-md`. Admin cards: `Card` primitive (`rounded-md shadow-card`).

## Typography

- Customer: `Plus Jakarta Sans` (`font-display`) for headings, `Inter` body.
- Admin: system/Inter stack; `font-tabular` (`font-variant-numeric:
  tabular-nums`) on all ₹ prices, totals, quantities — enforced everywhere
  money renders (`money()` + `font-tabular` classes).

## Primitives

### customer-web `src/components/ui.jsx`
`Button` (primary/secondary/ghost/danger × sm/md/lg), `IconButton`,
`Badge` (green/red/amber/blue/gray/brand), `OrderStatusBadge` (semantic
tones per order status), `Modal` (portal + Escape + motion), `Stepper`,
`Field`/`inputCls`, `EmptyState`, `ErrorCard`, `Skeleton`,
`ProductGridSkeleton`, `CategoryRowSkeleton`, `ProductCard` (wishlist
heart, pack pills, OOS Notify Me, Add→stepper morph), `ProductGrid`,
`AvailabilityBadge`, `OutletStatusNotice`.

### customer-web `src/components/animate.jsx`
`FadeIn`, `Fade`, `Stagger`/`StaggerItem`, `PageTransition`, `Pressable`,
`SPRINGS`, `EASE_OUT`, `overlayMotion`/`panelMotion`/`drawerMotion`.
Scroll-triggered variants degrade to mount animation when
`IntersectionObserver` is unavailable (jsdom/SSR).

### admin-web `src/components/ui.jsx`
`PageHeader`, `Card`, `Badge`+`statusTone`, `Modal`, `Drawer`, `Dropdown`/
`DropdownItem`, `Tooltip`, `IconButton`, `Field`/`Select`/`inputCls`,
`TableSkeleton`, `Pagination`, `EmptyState`, `ErrorState`, `StatCard`,
`ConfirmButton` (two-step destructive confirm).

### admin-web `src/components/charts.jsx`
`RevenueAreaChart` (7-day SVG area, real order data via `useDailyRevenue`),
`StatusBreakdown` (stacked bar), `CompareBars` — all animated on mount,
no fabricated series.

## App shell

- Customer `Layout`: sticky frosted header (`bg-white/85 backdrop-blur`),
  location pill, search, category mega-menu, cart `CartDrawer` slide-over
  with free-delivery progress (`/stores/{id}/config`), mobile bottom nav.
- Admin `AdminShell`: persistent sidebar (Lucide icons, collapsible),
  topbar with outlet selector + account menu, mobile drawer, route-level
  `Suspense` inside `<main>` so chrome never unmounts.
