# Delivery serviceability integration

> Part of `docs/location-experience/` — see [README](./README.md) for the index.

This project **did not change** serviceability logic. The redesign only
improves the *quality and trustworthiness of the coordinate/address inputs*
that feed the existing engine. This document records exactly what feeds it,
what was deliberately left alone, and how the new pieces connect.

## The engine (unchanged)

`StoreDiscoveryService` (`backend/.../serviceability/service/StoreDiscoveryService.java`):

1. **Exactly one source** per request — `{lat,lng}` XOR `{addressId}` XOR
   `{pincode}` (400 otherwise). AddressId resolves to the saved address'
   coordinates (if any) or pincode.
2. **Coverage precedence** — delivery **zones (polygons)** → **radius**
   (distance ≤ outlet delivery radius) → **pincode** list. A point inside a
   polygon wins regardless of radius.
3. **Operating filters** — outlet must be active, accepting orders and
   (where configured) location-confirmed before it can be recommended.
4. **Ranking** — distance → delivery fee → `storeId` (deterministic
   tie-break). `recommendedStoreId` + alternates are returned; unavailable
   outlets come back in `unavailableOutlets` with human reasons.
5. **Geometry** — `PolygonGeometry` ray-casting on GeoJSON `[lng, lat]`
   rings; boundary points are measure-zero (documented, not relied on).

**No change** was made to precedence, ranking, polygon math, zone tables,
or `V0035` spatial indexes. Regression evidence: `ServiceAreaDiscoveryIntegrationTest`,
`CustomerDiscoveryCatalogIntegrationTest`, `AddressDedupIntegrationTest`,
`AuthSecurityIntegrationTest` (see [testing-report](./testing-report.md)).

## New inputs feeding the engine

| Source | Path into discovery | Guarantees |
|---|---|---|
| Map pin / autocomplete pick | `POST /store-discovery {latitude, longitude}` | coordinates come from a real provider result or the customer's own pin; range-validated client- and server-side |
| Device GPS | `{latitude, longitude}` | permission-aware wrapper; on denial → no request at all |
| Saved address | `{addressId}` | coordinates (if present) resolved server-side; now more often present thanks to form geocoding + map pins |
| Manual entry (signed-in) | address saved with best-effort geocoded coords, then `{addressId}` | geocode failure → address saved without coords → honest pincode path |
| Manual entry (guest) | geocoded `{latitude, longitude}`, else `{pincode}` | pincode path only when geocoding genuinely returned nothing |

### Why coordinates matter here

Polygon zones (`store_service_areas.polygon`, V0035 — dormant write path,
see G17) can only evaluate a point. Addresses without coordinates degrade
to radius/pincode matching, which can disagree with a polygon boundary.
Every new flow therefore *tries* to attach real coordinates (map pin →
geocode) but **never invents** them: a missing coordinate is an honest
pincode fallback, not a fabricated centroid.

## Validation hardening (G14) — the only behavioral backend change

`AddressService.create/update` now reject:

- half-paired coordinates (`latitude` without `longitude` or vice versa) →
  400 `VALIDATION_ERROR`;
- out-of-range coordinates (|lat| > 90, |lng| > 180) → 400.

This prevents a nonsense point from silently breaking polygon/radius
matching later. Pincode-only addresses (coordinates both absent) remain
valid — no existing flow broken.

## Cart / checkout continuity

- Location change → `refreshContext()` re-resolves the cart's store context
  (`PUT /cart/context {addressId}` when an address is selected).
- Checkout quotes against the cart's `storeId`; changing the address after
  items are in cart triggers the existing cart-review/migration path
  (`CART_MIGRATION_REQUIRED` → `/cart/migration`).
- **G16 (unchanged, documented):** `CheckoutService` trusts the cart's
  `storeId` and does not re-run discovery at place-order time. This was
  already the case; re-validation at checkout is listed in
  [known-limitations](./known-limitations.md) as follow-up work.

## What was intentionally NOT touched

- `StoreDiscoveryService` precedence/ranking code and its tests.
- Delivery-zone admin CRUD and the V0035 spatial migration.
- `CheckoutService` place-order serviceability behavior (G16).
- Store location confirmation flow (`V0034`, admin `PUT
  /admin/stores/{id}/location`).
