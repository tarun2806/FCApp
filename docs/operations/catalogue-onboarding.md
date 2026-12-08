# Manual Product Onboarding Guide

How the business lists products in the Farmers2Customers admin dashboard.
Nothing is pre-loaded: every product, price and stock figure is entered by an operator.

## 1. Categories (already set up)

The catalogue hierarchy is live — do not create these again:

- **Fruits** → Citrus Fruits, Seasonal Fruits, Regular Fruits, Exotic Fruits
- **Vegetables** → Root Vegetables, Gourds, Green Vegetables, Beans and Legumes, Corn and Maize, Mushrooms, Ready-to-use Vegetables
- **Leafy Vegetables**, **Flowers**, **Sprouts**, **Dairy Products**, **Masala and Spices** (flat)

Extra subcategories can be added under Categories if needed.

## 2. Add a product

Admin web → **Products → New product**:

| Field | Notes |
|---|---|
| Name | English name customers see |
| ಕನ್ನಡ ಹೆಸರು | Optional — only enter verified Kannada names |
| SKU | Optional — leave blank to auto-generate (`PRD-…`) |
| Category | Pick the most specific (sub)category |
| Base unit | KG, G, L, ML, PIECE, BUNCH, PACKET, or CUSTOM (+ custom label) |
| Stock tracking | *Per variant* = each pack size has own stock; *Shared pool* = one stock count in base unit |
| Description / Active | as needed |

Save, then on the product page add **variants** (e.g. Tomato: `250 g`, `500 g`, `1 kg` — each with its own unit and quantity). Variant SKUs also auto-generate. Upload a real photo under **Images** — until then customers see a neutral produce icon, never a fake photo.

## 3. Offer it at an outlet

**Availability** page → select the outlet → toggle the product **Offered**. Nothing is offered automatically.

## 4. Set price, cost and stock per outlet

Still on **Availability**, click **edit** next to a variant:

- **Selling price** — required before the item can be bought at that outlet
- **MRP** — optional compare-at price
- **Purchase cost** — optional; powers the margin column
- **Competitor reference price** — optional

Each outlet keeps its own price row; changing HSR's tomato price never touches Devarachikkanahalli's. Re-pricing keeps the old row as history (effective-dated).

**Inventory** page → stock receipts/adjustments/wastage go through the movement ledger — quantities are never overwritten directly.

## 5. Price comparison (all outlets)

Open the product in **Products** → the *Price comparison — all outlets* card shows cost, selling price, MRP, competitor price, gross margin % and last-updated per outlet (visible to SUPER_ADMIN / BUSINESS_OWNER / ADMIN only).

## 6. Rules of thumb

- Do **not** create the suggested Masala and Spices items until the business confirms stock.
- Keep peeled garlic and regular garlic as **separate products**; fresh green peas ≠ pea sprouts ≠ whole green gram.
- Coconut stays under **Vegetables**, not Fruits.
- Duplicate names are allowed only when they are genuinely different products (e.g. different varieties) — use descriptive names and distinct SKUs.
