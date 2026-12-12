# Component Specification — Farmers2Customers (FCApp)

**Phase:** 01 — Design System  
**Applies to:** `apps/customer-web`, `apps/admin-web`, `apps/mobile`

---

## 1. Core Interactive Primitives

| Component | Dimensions & Radius | Colors & Typography | Hover / Press / Disabled | Responsive Behavior |
| --- | --- | --- | --- | --- |
| **Primary Button** (`.btn-primary` / `PrimaryButton`) | `h-10` (`40px` web, `minHeight: 46` mobile), `px-4`, `rounded-lg` (`10px`) | `bg-brand`, `text-white`, `14px/15px` `font-semibold` | Hover `bg-brand-hover`; Press `bg-brand-dark` / `opacity: 0.82`; Disabled `bg-disabled-bg text-disabled-fg` | Full-width on mobile forms; intrinsic width on desktop |
| **Secondary Button** (`.btn-secondary` / `SecondaryButton`) | `h-10` (`36px` admin, `46px` mobile), `px-4`, `rounded-lg` | `bg-surface border-line text-ink`, `14px` `font-semibold` | Hover `bg-brand-soft/60` (`neutral-soft` admin); Disabled `bg-disabled-bg text-disabled-fg` | Wraps cleanly in action toolbars |
| **Ghost / Danger Button** (`.btn-ghost`, `.btn-danger`) | `h-9` / `h-10`, `rounded-lg` | Ghost: `text-ink-soft`; Danger: `bg-danger text-white` | Hover `bg-brand-soft/60` or `opacity-90`; Disabled `opacity-50` | Same across breakpoints |
| **Input** (`.input-field` / `Input`) | `h-10` (`36px` admin, `minHeight: 44` mobile), `px-3`, `rounded-lg` | `bg-surface border-line text-ink placeholder:text-muted`, `14px/15px` | Focus `border-brand`; `:focus-visible` 2px `#176B3A` ring; Disabled `bg-disabled-bg` | `w-full` inside `Field` wrapper |
| **Search Bar** | `h-11` (`44px`), `rounded-xl` (`16px`) or pill | `bg-surface border-line`, leading `Search` icon `text-muted` | Focus `border-brand shadow-xs` | Full-width row below header on mobile; centered flex-1 on desktop |

---

## 2. Storefront & Commerce Components (`customer-web` & `mobile`)

- **Product Card:** White surface (`#FFFFFF`), `1px solid #E4E9E3`, `rounded-2xl` (`16px`), `1:1` image container (`bg-brand-soft/40`, `object-contain` or clean `cover` framing), top-left discount badge (`bg-accent` or `bg-brand`), top-right wishlist heart (`min 44x44` hit target), 2-line clamped English title, optional Kannada subtitle, net quantity pill, tabular selling price + muted strikethrough MRP, and inline `ADD` / quantity stepper.
- **Category Card & Rail:** `bg-surface` / `bg-brand-soft` active indicator (`border-l-4 border-brand` on mobile vertical rail; pill highlight on desktop sidebar), `1:1` category icon/photo, 2-line centered label.
- **Promotional Banner:** Rounded `16px–20px`, clean editorial photography or soft `#EAF5ED` / `#FDF5E6` tint, max 1 primary CTA, no flashing gradients.
- **Header & Navigation Bar:** Sticky `bg-surface/95 backdrop-blur border-b border-line`, outlet selector pill (`max-w` constrained with clean ellipsis), search, wishlist, cart badge, account menu. Mobile uses fixed bottom tab bar (`Home`, `Categories`, `Orders`, `Cart`, `Profile`) respecting `safe-area-inset-bottom`.
- **Footer:** Clean multi-column desktop grid (`bg-surface border-t border-line`), collapsed stacked links on mobile (hidden behind bottom nav padding).
- **Wishlist & Cart Feedback:** Optimistic or busy-state spinner on button press; non-blocking toast confirmation.

---

## 3. Feedback, Overlay & Data Components (Web & Admin)

- **Modal & Drawer:** `bg-surface rounded-2xl shadow-lg`, backdrop `bg-ink/40`, Escape-key and backdrop-click dismissible, focus-trapped. Drawers slide from right on desktop (`max-w-md`) or bottom sheet on mobile.
- **Toast:** Bottom-right on desktop (`top-center` / above bottom bar on mobile), `bg-ink text-white` or semantic soft-tinted card with icon and dismiss button.
- **Dropdown, Tabs & Filters:** `rounded-lg border-line bg-surface shadow-md`; active tab uses `bg-brand-soft text-brand font-semibold` or bottom `2px` `border-brand` underline.
- **Badges & Status Indicators:** Pill (`rounded-full px-2.5 py-0.5 text-[11px] font-semibold`) mapped strictly to `success`, `warning`, `danger`, `info`, `brand`, or `neutral` soft/foreground pairs.
- **Pagination & Tables (Admin):** `bg-surface-sunken` sticky/tinted header row, `1px solid #E4E9E3` row dividers, `tabular-nums` for amounts/quantities/IDs, horizontal scroll wrapper + card fallback on `< 768px`.
- **KPI Cards & Charts (Admin):** `card-surface` (`p-4`), muted uppercase label (`11px`), large tabular figure (`24px font-bold`), delta pill, and restrained `#176B3A` / `#E9A23B` chart series.
- **Empty, Skeleton & Error States:** Dashed `border-line` empty card with clear next action; `.shimmer` skeletons matching final card/row geometry; `ErrorState` in `bg-danger-soft` with a `Try again` button.
