# Responsive Audit

Method: live DOM measurement (`scrollWidth − clientWidth`) on the running dev
servers plus source-level breakpoint review. Pixel screenshots were captured
but could not be visually inspected by the agent — overflow metrics are the
primary evidence; manual visual pass still recommended (see visual-qa-report).

## Customer web (Tailwind breakpoints: mobile-first, `md:` 768 px, `lg:` 1024 px)

| Viewport | Route checked | overflowX | Notes |
| --- | --- | --- | --- |
| Desktop (~1280 px) | `/`, `/products`, `/products?q=tomato`, `/cart` | 0 px | Header max-w-[1280px]; product grid responsive |
| Mobile widths | Source review | — | Header collapses to hamburger + `MobileChrome` bottom bar + `MobileSearchBar`; `MobileChrome.jsx` handles ≤`md` chrome; cart drawer is overlay |

Source-level controls verified:
- Sticky header `h-14`, safe padding `px-2 sm:px-4`.
- Search bar hidden on mobile (`hidden md:block`), replaced by `MobileSearchBar`.
- Product cards grid `ProductGrid` uses responsive columns.
- `Modal`/`CartDrawer` are fixed overlays — no page-width dependency.
- Map picker `h-72 sm:h-96` scales.

UNVERIFIED: exact 360/390/430 px rendering — no viewport-resize tool was
available in the browser session; overflow was 0 at desktop width and mobile
layout is a separate component tree (`MobileChrome`), so risk is low but a
manual device pass is recommended before release.

## Admin web

| Viewport | Route checked | overflowX | Notes |
| --- | --- | --- | --- |
| Desktop | `/login` | 0 px | Ops shell: sidebar + topbar |

Source-level: sidebar collapses to drawer on mobile (Layout); tables are the
risk area — admin tables should be checked at 360–768 px for horizontal
overflow. No programmatic mobile-viewport check was run; flagged PARTIAL.

## Mobile app

Native layout — no CSS breakpoints. Verified in source:
- `useSafeAreaInsets` applied to tab bar (bottom inset) — fixes home-indicator overlap.
- `KeyboardAvoidingView` on CheckoutScreen; `keyboardShouldPersistTaps` on long forms.
- Product cards use `flexWrap` grids; images `aspectRatio: 1`.
- Small/large iPhone + Android sizes: RN flex layout is size-agnostic; landscape not specifically tested — UNVERIFIED.

## Findings applied this pass

- Customer-web route-level `Suspense` fallback uses `ProductGridSkeleton` — no layout jump.
- `MapPicker` lazy chunk loads only when map opens; its `h-72 sm:h-96` box reserves space via shimmer fallback of the same height — no CLS.
