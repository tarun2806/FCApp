# Visual QA Report

## Method and limitation

The agent inspected rendered pages via DOM metrics (element counts, headings,
overflow, broken images) in a real browser against the live dev stack. Pixel
screenshots were captured but the agent's model could not visually interpret
them, and the browser session ended before a full screenshot pass. Treat this
as **programmatic verification, not a design review** — a human visual pass
against `visual-qa-report` checklist remains required (see release-readiness).

## Verified live (customer :5173)

| Route | Result |
| --- | --- |
| `/` | Title "Farmers2Customers — Fresh from Farmers to Your Home"; 133 links / 117 buttons rendered; overflowX = 0 |
| `/products` | H1 "All products"; product grid rendered; overflowX = 0; 0 broken/0 incomplete images at check time (5 images still loading — lazy) |
| `/products?q=tomato` | Search results rendered (2 product links); overflowX = 0 |
| `/cart` | Empty state "Your cart is empty / Fresh produce is waiting / Start shopping"; overflowX = 0 |
| `/search?q=tomato` | Redirects to `/` (no such route) — search lives at `/products?q=`; not a defect, header search confirmed working |

## Verified live (admin :5174)

| Route | Result |
| --- | --- |
| `/login` | "Farmers2Customers Admin" heading; overflowX = 0 |

Authenticated admin pages (dashboard, orders, inventory…) were not re-rendered
in this pass — staff session had expired and re-login was not performed;
covered by 77/77 unit tests + prior session's live verification.

## Mobile

No device/simulator run in this pass. expo-image migration and safe-area fix
are source-verified + babel-parse-verified; on-device visual check pending.

## Checklist for the human pass

- [ ] Customer: home hero/banner, category rails, product card image ratios,
      price/MRP hierarchy, cart drawer, checkout summary, addresses modal.
- [ ] Admin: sidebar active states, breadcrumbs, dashboard charts, tables at
      360–1024 px, delivery-zone map.
- [ ] Mobile: tab bar above home indicator, keyboard avoiding on checkout,
      product image fade-in, address form fields.
