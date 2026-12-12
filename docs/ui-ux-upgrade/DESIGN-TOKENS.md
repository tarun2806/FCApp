# Design Tokens — Farmers2Customers (FCApp)

**Phase:** 01 — Design System  
**Implemented in:**
- `apps/customer-web/src/styles/index.css`
- `apps/admin-web/src/styles/index.css`
- `apps/mobile/src/constants/theme.js` (re-exported via `apps/mobile/src/lib/format.js`)

---

## 1. Color System

| Semantic Token | CSS Variable (`web`) | Mobile Key (`theme.js`) | Hex Value | Usage |
| --- | --- | --- | --- | --- |
| Primary | `--color-brand` | `COLORS.brand` | `#176B3A` | Primary CTAs, active tabs, brand highlights |
| Primary Hover | `--color-brand-hover` | `COLORS.brandHover` | `#135A31` | Hover state for primary actions |
| Deep Green | `--color-brand-dark` | `COLORS.brandDark` | `#104D2C` | Active/pressed primary actions, deep accents |
| Light Green | `--color-brand-soft` | `COLORS.brandSoft` | `#EAF5ED` | Active category pill, image backing, soft badges |
| Accent | `--color-accent` | `COLORS.accent` | `#E9A23B` | Discount badges, warm highlights |
| Accent Soft | `--color-accent-soft` | `COLORS.accentSoft` | `#FDF5E6` | Warm promo callouts |
| Background (Customer/Mobile) | `--color-canvas` | `COLORS.canvas` | `#FAF8F2` | Organic warm cream page canvas |
| Background (Admin) | `--color-canvas` | — | `#F5F7F5` | Crisp operational workspace canvas |
| Surface | `--color-surface` | `COLORS.surface` | `#FFFFFF` | Cards, modals, drawers, inputs |
| Surface Sunken | `--color-surface-sunken` | `COLORS.surfaceSunken` | `#F3F0E6` (`#ECF0EC` Admin) | Table headers, secondary panels |
| Primary Text | `--color-ink` | `COLORS.ink` | `#17251D` | Headings, product titles, primary copy |
| Secondary Text | `--color-ink-soft` | `COLORS.inkSoft` | `#68756C` | Subtitles, metadata, secondary labels |
| Muted Text | `--color-muted` | `COLORS.muted` | `#849288` | Placeholders, captions, MRP strikethrough |
| Border | `--color-line` | `COLORS.line` | `#E4E9E3` | Card strokes, dividers, input borders |
| Success | `--color-success` | `COLORS.success` | `#228B55` | In-stock, delivered, paid |
| Warning | `--color-warning` | `COLORS.warning` | `#D9952E` | Low-stock, pending, in-progress |
| Error | `--color-danger` | `COLORS.danger` | `#D94B4B` | Out-of-stock, validation errors, failed |
| Focus | `--color-focus` | `COLORS.focus` | `#176B3A` | `:focus-visible` 2px outline |
| Disabled Background | `--color-disabled-bg` | `COLORS.disabledBg` | `#EEF1EE` | Disabled buttons and inputs |
| Disabled Text | `--color-disabled-fg` | `COLORS.disabledFg` | `#9AA59E` | Disabled button/input text |

---

## 2. Typography Scale

- **Web Font Families:** `--font-display` (`"Plus Jakarta Sans", "Inter", system-ui, sans-serif`) for `h1–h4`, `--font-sans` (`"Inter", system-ui, sans-serif`) for UI & body, `.font-tabular` (`font-variant-numeric: tabular-nums`) for all prices, quantities, and KPI numbers.
- **Native Font Scale (`TYPOGRAPHY` in `apps/mobile/src/constants/theme.js`):**

| Role | Size | Line Height | Weight | Tracking / Variant |
| --- | --- | --- | --- | --- |
| Display Heading | `26px` (`28–36px` web) | `32px` | `800` | `-0.4` |
| Page Heading (`H1`) | `22px` (`24px` web) | `28px` | `800` | `-0.3` |
| Section Heading (`H2`) | `17px` (`18–20px` web) | `23px` | `700` | `-0.2` |
| Card Title | `14px` | `19px` | `700` | `0` |
| Body Text | `15px` (`14–15px` web) | `22px` | `400` | `0` |
| Form Label / UI Label | `13px` | `18px` | `600` | `0` |
| Supporting / Caption | `11px` (`12px` web) | `15px` | `500` | `0` |
| Price / Numeric | `16px` (`15–22px` web) | `20px` | `800` | `tabular-nums` |

---

## 3. Spacing, Radii, Elevation & Touch Targets

- **Spacing Scale (`SPACING`):** `xs: 4`, `sm: 8`, `md: 12`, `base: 16`, `lg: 20`, `xl: 24`, `xxl: 32`.
- **Radii (`RADII`):** `sm: 6px`, `md: 10px`, `lg: 16px`, `xl: 20px`, `pill: 999px`.
- **Shadows (`--shadow-*` / `SHADOWS`):** Subtle ink-tinted (`rgba(23, 37, 29, ...)`) `xs`, `card`, `sm`, `md`, `lg`, `pop`.
- **Touch Targets (`TOUCH_TARGET`):** Minimum `44x44` dp/px for interactive buttons, steppers, and icon controls.
