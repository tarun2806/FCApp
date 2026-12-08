# Farmers2Customers — Customer Experience Redesign: Phase 0 Audit & Design Direction

**Status:** Phase 0 deliverable — awaiting design approval before implementation.
**Scope:** `apps/customer-web`, `apps/mobile` (React Native/Expo). `apps/admin-web`, `backend`, APIs and business rules are out of scope and must not change.

---

## 1. Current architecture inventory

### customer-web (`apps/customer-web`)

- React 19 + Vite + React Router 7 + Tailwind CSS 4 (CSS-first `@theme` tokens).
- Structure: `src/lib/` (api, auth, cart, offlineCart, products hooks, connectivity, format, toast, browseOutlet, storeStatus), `src/components/` (Layout, ui primitives, ProfileMenu, RazorpayCheckout, ConnectivityBanner, ErrorBoundary), `src/pages/` (25 route components), `src/content/legal.js`.
- 21 routes in `src/app/router.jsx`. Auth-gated: cart, migration, checkout, orders, account, profile/*, wishlist, support, notifications.
- Tests: vitest unit tests + Playwright e2e (`e2e/discovery.spec.js` etc.).
- No icon library — inline SVGs only. **Inter is referenced in CSS but never loaded** (no fontsource/@font-face/font link) → silently falls back to system-ui.

### mobile (`apps/mobile`)

- Expo SDK ~58 / RN 0.88, React Navigation 7 (native-stack + bottom-tabs).
- `src/lib/` mirrors web (api, auth SecureStore, cart, offlineCart, checkoutKey idempotency, razorpay, connectivity, products).
- 20 screens, 5 bottom tabs already matching target IA: Home, Categories, Cart, Orders, Profile.
- **Emoji used as UI icons** (⌂▦🛒🧾👤 tab icons, 🥬 category/product placeholders, 🔔🛒 header) — violates the project's own design doc ("no emoji in UI chrome"). `@expo/vector-icons` is available via Expo but unused.
- Only one jest test (`lib/__tests__/checkoutKey.test.js`).

### Shared backend contract (preserve)

- `GET /brand` (dynamic brand name/tagline/support contacts), `/categories` (tree), `/stores/{id}/products` (paged, sort, availability, categoryId, q), `/products/{slug}?storeId=`, `/store-discovery`, `/addresses`, `/cart/*` (validate, migration preview/confirm/cancel), `/checkout/quote` + `/checkout/place` (authoritative pricing), `/coupons/validate`, `/wishlist`, `/orders`, `/users/me`, `/support/tickets`, notifications.
- Product payload: `slug`, `name`, `description`, `category{id,slug,name}`, `variants[]` (`variantId, name, unit, unitPrice, mrp, availabilityStatus, availableQty`), `images[]`/`imageUrl`.

### Imagery pipeline

- `backend/uploads/products/{productId}/{uuid}.jpg` — 399 files present (Wikimedia Commons fetch via `scripts/fetch-product-images.py`, resumable, license caveat noted in script header).
- `original-product-catalogue/` — 500-product bilingual master, `image_prompts/` manifest, `assets/images/` (only ~20 draft AI crops, unverified), `online_image_search_url` per product.
- `assetUrl()` resolves `/uploads/...` against API origin. Lazy `loading="lazy"` on web `<img>`; RN uses plain `Image` (no expo-image caching despite dep being installed).

### Existing design docs

Earlier design specs (DESIGN_SYSTEM.md v1.0, CUSTOMER_WEB_DESIGN.md, MOBILE_APP_DESIGN.md, USER_JOURNEYS.md) were referenced during design but are not part of this repository. The codebase implements a subset of those specs. This redesign **evolves** that baseline rather than replacing it.

---

## 2. Phase 0 findings — problems by area

### Design system / foundations

| # | Finding | Severity |
|---|---------|----------|
| D1 | Inter font referenced but never loaded → typography is effectively system-ui everywhere; no deliberate type scale enforcement | High |
| D2 | Emoji used as icons/imagery across both apps (logo 🌿, fallbacks 🥬, tab icons, header icons 🔔🛒) — unprofessional, inconsistent, poor a11y | High |
| D3 | No shared icon set; web uses hand-drawn inline SVGs, mobile uses text emoji | High |
| D4 | Radius inconsistency: `inputCls` is `rounded-sm` while buttons/cards are `rounded-md`; pages mix `rounded-md/lg` ad hoc | Medium |
| D5 | DESIGN_SYSTEM.md specifies Lucide icons, 6-box OTP input, skeletons, stepper-in-card CTA — several specs unimplemented | Medium |
| D6 | Mobile `COLORS` duplicates web `@theme` tokens by hand — drift risk; no single source of truth | Medium |

### Desktop web — header & navigation

| # | Finding | Severity |
|---|---------|----------|
| W1 | Single responsive header for all widths: hamburger drawer <lg, search hidden <md, location pill hidden <sm. No category nav strip on desktop | High |
| W2 | Location pill shows outlet name but not address context; outlet strip is a separate thin bar duplicating info | Medium |
| W3 | No desktop mega/category navigation; discovery relies on homepage rail only | Medium |
| W4 | Footer is 5 columns but cramped (`sm:grid-cols-3` with 5 children → uneven wrap), no app-download/legal grouping polish, no trust/payment info | Low |

### Desktop web — pages

| # | Finding | Severity |
|---|---------|----------|
| W5 | Homepage is one hero + 6 categories + single 20-product grid + 3 trust cards. No multiple product sections, no offers, no horizontal rails on desktop — spec asks for varied section layouts | High |
| W6 | CategoryPage: page-size mismatch — grid paginates with `/20` math while ProductsPage uses `size:24`; filters limited to availability+sort (no price range, no search within category, no subcategory chips) | Medium |
| W7 | ProductsPage: no filters, no sort, no breadcrumbs, no category chips — bare grid + pagination | High |
| W8 | PDP: single static image (no gallery), no zoom, related products are links without add-to-cart/price-unit details, no delivery ETA/fee strip, no "other outlets" path | Medium |
| W9 | Cart: item rows show 🥬 emoji placeholder — **no product thumbnails at all**; missing "savings" line from spec; coupon UX ok | High |
| W10 | Checkout: functional and authoritative (quote→place, idempotency key) — good bones; but single long page with numbered sections rather than stepped flow; address form lacks validation polish | Medium |
| W11 | Profile split across `/profile` (cards), `/account` (edit+danger), `/profile/edit` duplicates `/account` — confusing IA, duplicate routes | Medium |
| W12 | Login OTP is a single text input, not the 6-box OtpInput in spec; no resend timer display beyond toast | Low |
| W13 | Wishlist cards render emoji instead of product image (hardcoded 🥬 at line 65 — ignores `imageUrl`) | High (bug) |
| W14 | No breadcrumbs on ProductsPage; CategoryPage breadcrumb is minimal text | Low |
| W15 | Empty/loading/error states exist and are consistent — keep | — |

### Mobile web

| # | Finding | Severity |
|---|---------|----------|
| M1 | **No separate mobile IA** — it is literally the desktop site shrunk: hamburger drawer, no bottom navigation, no sticky cart bar, no location bottom sheet, oversized footer | Critical |
| M2 | 2-col product grid is fine, but cards lack compact density tuning; no horizontal product rails; no search-first header | High |
| M3 | No sticky "View cart ₹X" bar; cart discovery requires menu → Cart | High |
| M4 | Location selection is a full page — should be a bottom sheet on mobile web | Medium |
| M5 | Footer renders fully on mobile (5 columns → long scroll) | Medium |

### React Native app

| # | Finding | Severity |
|---|---------|----------|
| N1 | Tab bar + stack architecture already correct (5 tabs). Tab icons are emoji; needs vector icon set (Ionicons via @expo/vector-icons) | High |
| N2 | ProductCard has **no add-to-cart affordance** — tap navigates to PDP only; no qty stepper, no heart/wishlist | High |
| N3 | PDP lacks the spec's sticky bottom CTA bar (price + Add / stepper); image is single static `Image`, no carousel/zoom; no delivery ETA strip | High |
| N4 | Cart items have **no images** (text-only cards); no swipe-to-delete/undo; summary is inline footer not sticky CTA | High |
| N5 | Home: single 20-product grid; no horizontal product rails, no offers section, categories capped at 8 with emoji icons; hero is static block not carousel | High |
| N6 | Search is a submit-only TextInput → no dedicated search screen, no recent searches, no suggestions, no live results | High |
| N7 | `Image` used instead of installed `expo-image` (no caching, no blurhash/placeholder, no memory optimization) | Medium |
| N8 | Onboarding is emoji-based; brand splash is text-only; no app icon polish beyond defaults | Medium |
| N9 | Checkout is one long ScrollView with all sections — spec wants stepped flow; Razorpay recovery logic is solid (keep) | Medium |
| N10 | No haptics on add-to-cart (spec), no skeleton matching PDP layout, some screens use `Alert.alert` for errors instead of inline states | Low |

### Cross-platform / imagery

| # | Finding | Severity |
|---|---------|----------|
| I1 | ~399 images for ~336 products; remaining catalogue products show 🥬/gradient fallback. Image correctness (right product ↔ image) needs audit per product before polish | High |
| I2 | No image pipeline metadata (dimensions, focal point, license) preserved in UI layer; `fetch-product-images.py` matches by name — mismatches possible | Medium |
| I3 | No responsive image sizing (all variants served full-size), no srcset, no WebP consideration; RN loads remote URLs uncached | Medium |
| I4 | Aspect ratio is consistently 1:1 square — good; keep, but real produce photos vary → need consistent treatment (contain vs cover decision per image audit) | Medium |

### What must be preserved (features to keep)

- Outlet discovery + explicit outlet selection, outlet strip/banner, cart migration preview/confirm/cancel flow.
- Server-authoritative pricing: `/checkout/quote` → `/checkout/place`, idempotency keys (web session ref + mobile SecureStore fingerprint).
- Offline cart overlay + replay, connectivity banner, store-status outlet blocking.
- OTP auth (SMS/EMAIL channels), Razorpay web + native with payment recovery, COD gating.
- Orders, order detail/timeline, addresses CRUD, wishlist, notifications + prefs, support tickets, product suggestions, legal pages, delete account.
- 24h catalogue read-cache, `ApiError` contract, `isNetworkError()` convention.
- `/brand`-driven naming — never hardcode brand strings.

---

## 3. Proposed design direction

### 3.1 Design system v2.0 (evolves the earlier DESIGN_SYSTEM.md v1.0, not in repo)

Keep the v1.0 palette — it is already on-brand and implemented. Changes:

- **Typography:** actually load Inter (web: `@fontsource-variable/inter` or self-hosted woff2; mobile: `expo-font` bundled). Type scale per v1.0 spec; prices always tabular-nums.
- **Icons:** adopt **Lucide** on web (`lucide-react`) and **Ionicons** on mobile (`@expo/vector-icons`, already available). Ban emoji from UI chrome; keep emoji only inside content imagery if ever needed (prefer none).
- **Color refinements:** keep `#1B7A43` primary; introduce `brand.deep #0E4A2A`-ish for premium dark sections if needed; keep amber accent for freshness/discount only. Add `surface-subtle` (#F1F4F1) for rails/inset areas.
- **Radius:** unify — cards/sheets `12px` (web `rounded-xl`), controls `10px`, pills full. Inputs move to `rounded-md` (10px) to match buttons.
- **Elevation:** keep `shadow-card`/`shadow-pop`; add sticky-bar shadow token.
- **New tokens:** `z-header`, `header-height` (64px desktop), touch target 44px, content max-width 1280/1440, rail card widths.
- **Mobile theme object** generated from the same hex values (single source: keep hex list in one doc + mirror in `mobile/src/lib/format.js` COLORS; add comment linking to DESIGN_SYSTEM).

### 3.2 Desktop web — proposed layouts

**Header (64px, two rows on desktop):**
- Row 1: logo (wordmark + leaf SVG mark) · location pill (area label + outlet name, pin icon, "Change") · prominent centered search (rounded-full, icon, ⌘K hint) · wishlist icon · cart icon w/ count badge · account avatar menu.
- Row 2 (desktop ≥1024): category nav links (from `/categories`) + "Offers" anchor when configured.
- Mobile web (<1024): condensed row — logo, location pill, search icon, cart; hamburger removed in favor of bottom nav.

**Homepage sections (desktop):**
1. Hero — keep flat brand band but refine: headline, sub-copy, location CTA, optional single promo card slot (only when backend supplies content — no fabricated offers).
2. Category tiles — icon-based (Lucide/produce SVG), 8–10 tiles, "View all" → `/products`.
3. "Popular near you" — horizontal rail of product cards (scroll-snap) + "See all".
4. "Fresh today" — product grid 5-col.
5. Category spotlights — 2–3 varied sections (e.g., Vegetables grid / Fruits rail / Flowers banner-card) driven by real category data, alternating layouts.
6. "Best sellers" rail (same outlet data, different sort if API supports; otherwise curated slice — no fabrication).
7. Trust/benefits row — 3–4 items with icons.
8. Footer — redesigned multi-column.

All sections consume real `/stores/{id}/products` + `/categories` data; skeleton per section; section hidden when empty.

**Catalogue (`/products`, `/c/:slug`):**
- Breadcrumbs + H1 + result count; toolbar: search-in-category, availability filter, sort (Popular/Price↑↓/Name), category chips.
- Grid 2→3→4→5 cols; consistent card: 1:1 image, discount badge, name 2-line, unit, price+MRP, Add button → stepper at qty>0, heart icon.
- Pagination → keep numbered/pager but fix page-size consistency (pick one size, e.g., 24, everywhere).

**PDP:** breadcrumb · gallery (main + thumbs when multiple images) · name, variant pills, availability badge, price block, qty stepper + Add to Cart (brand), wishlist heart, description, "Available at {outlet} · ETA ~X min · fee ₹Y" strip, related-products rail using ProductCard.

**Cart:** 2-col — items list (real thumbnails, stepper, line total, remove) + sticky summary card (subtotal, savings, coupon, estimated total, CTA). Outlet context card on top.

**Checkout:** keep authoritative flow; visually restructure into numbered step cards (Address → Payment → Summary) with sticky summary; mobile = sequential steps with sticky CTA.

**Profile:** consolidate IA — `/profile` dashboard with sidebar (desktop) / list (mobile): Overview, Orders, Wishlist, Addresses, Notifications, Suggestions, Support, Edit profile, Notification prefs, Delete account, Sign out. Redirect duplicate routes (`/account`, `/profile/edit`) to canonical paths.

**Footer:** 4–5 columns (Shop / Help / Company / Legal) + brand blurb + contact + copyright bar; app-download badges placeholder only if assets exist (they don't → omit or text links).

### 3.3 Mobile web — proposed IA (separate from desktop)

- **Top bar:** logo · location pill (tap → bottom sheet) · cart icon w/ badge.
- **Search-first:** persistent search bar under header → dedicated results view w/ recent searches.
- **Home:** promo carousel slot (only with real content) · horizontal category chips · horizontal product rails (Fresh today, Popular, category spotlights) · 2-col grid sections.
- **Catalogue:** 2-col grid, filter bottom sheet, sort sheet.
- **PDP:** stacked, sticky bottom bar (price + Add/stepper).
- **Cart:** items + sticky bottom summary CTA → checkout steps.
- **Bottom navigation:** Home · Categories · Orders · Cart(badge) · Profile — fixed, safe-area padded.
- **Location:** bottom sheet (not full page) with GPS/manual tabs + outlet result cards.
- Implementation approach: responsive component variants inside customer-web (`useMediaQuery`/CSS breakpoints + separate `MobileNav`, `MobileHome` compositions), NOT a separate app — same routes, different presentation per spec ("do not make mobile a compressed desktop").

### 3.4 React Native app — proposed direction

- Keep navigation skeleton (5 tabs + stacks). Replace emoji tab icons with Ionicons; add cart badge (exists).
- **Design tokens:** RN `COLORS`/`SPACING`/`RADII`/`TYPE` theme object mirroring web tokens.
- **Home:** header (location pill, search → dedicated SearchScreen, cart) · category rail · promo slot · multiple horizontal rails + 2-col grid sections · pull-to-refresh.
- **New SearchScreen:** recent searches, live results, category chips.
- **ProductCard:** image (expo-image + placeholder), name, unit, price/MRP, availability badge, qty stepper or Add button, wishlist heart.
- **PDP:** image pager, variant pills, sticky bottom CTA (price + Add → stepper when in cart), delivery strip, related rail.
- **Cart:** item images, swipe-to-delete w/ undo, sticky bottom "Proceed ₹X".
- **Checkout:** stepped screens (Address → Payment → Review) instead of one long scroll; keep idempotency/recovery logic untouched.
- **Polish:** haptics on add/confirm, skeletons, vector icons everywhere, splash/onboarding with brand mark (SVG→PNG asset), safe-area audit.

### 3.5 Imagery plan

1. Audit `backend/uploads` ↔ catalogue mapping (productId dirs vs products table) — flag mismatches/missing.
2. Standardize: square 1:1 crops, consistent background treatment, WebP/JPEG sizing; add `loading=lazy`, `decoding=async`, explicit width/height (CLS=0).
3. Fallback: branded placeholder (leaf motif on brand-soft) — never emoji.
4. Keep license/source metadata from catalogue manifest; document per-image provenance where known.

---

## 4. Phase 1+ implementation outline (post-approval)

| Phase | Scope | Primary files |
|---|---|---|
| 1 — Foundations | Load Inter; icon set; token cleanup; shared primitives (Card, Button, Badge, Stepper, Sheet, Skeleton, EmptyState) | `styles/index.css`, `components/ui.jsx`, new `components/icons.jsx`, mobile `components/ui.jsx` + theme |
| 2 — Desktop web | Header/nav, homepage sections, catalogue toolbar, PDP, cart, checkout visuals, profile IA, footer | `Layout.jsx`, `HomePage`, `ProductsPage`, `CategoryPage`, `ProductDetailPage`, `CartPage`, `CheckoutPage`, `ProfilePage`/`AccountPage`, new section components |
| 3 — Mobile web | Bottom nav, mobile header, home rails, sheets, sticky CTAs, condensed footer | new `components/mobile/*`, `Layout.jsx` breakpoints, page-level responsive variants |
| 4 — RN app | Theme, icons, Home rails, SearchScreen, ProductCard/PDP/Cart/Checkout redesign | `mobile/src/**` |
| 5 — Cart/checkout/profile UX refinement | cross-platform | as above |
| 6 — Imagery & polish | audit/fix image mapping, placeholders, lazy loading | `ui.jsx`, `ProductCard`, backend uploads audit |
| 7 — A11y & performance | contrast, focus, aria, virtualization, bundle | all |
| 8 — Regression | Playwright web e2e at required viewports, RN device checks | `e2e/`, tests |

**Verification plan:** `npm run build`, `npm test` (vitest), `npx playwright test` (needs backend :18081 + preview :5199 per AGENTS.md), mobile `npx expo-doctor` + emulator smoke tests. Viewports per spec §11.

**Risks/notes:**
- ~75 uncommitted files exist (backend + new pages) — will not touch or revert them.
- Product image correctness can't be fully verified without visual audit of all 399 images — will sample + flag.
- "Special offers" section only ships if a real backend source exists; otherwise omitted (no fabricated promos).
- Inter font adds ~100–300KB; will self-host woff2 subsets.
