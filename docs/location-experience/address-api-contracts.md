# Address & geocoding API contracts

> Part of `docs/location-experience/` — see [README](./README.md) for the index.
> Base path: `/api/v1`. All responses use the standard error envelope
> `{type, title, status, detail, code, timestamp, errors}`.

## 1. Geocoding proxy (new, Phase 5/6)

Backs every customer address search; the browser never talks to a geocoding
vendor directly. Provider selection is server-side
(`F2C_GEO_PROVIDER` = `auto | google | photon | disabled`).

### `GET /api/v1/geo/search`

Forward geocode / autocomplete.

| Param | Type | Rules |
|---|---|---|
| `q` | string | required, 2–120 chars after trim/collapse |
| `limit` | int | optional, default 5, 1–10 |
| `lat`, `lng` | number | optional bias — **both or neither** |

- **Auth:** `permitAll` (guest checkout searches before login).
- **Rate limit:** 300 req / 60 s per IP (`RateLimitFilter` geo bucket).

```jsonc
// 200
{
  "query": "Hongasandra",
  "results": [
    {
      "id": "place-id-or-label",
      "label": "Hongasandra, Bengaluru, Karnataka 560114",
      "locality": "Hongasandra",
      "city": "Bengaluru",
      "state": "Karnataka",
      "pincode": "560114",
      "latitude": 12.8974892,   // lat-first (API convention)
      "longitude": 77.6250869
    }
  ]
}
```

| Status | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | missing/short `q`, `limit` out of range, half-paired bias |
| 429 | `RATE_LIMITED` | our geo bucket, or the upstream provider rate-limited |
| 503 | `SERVICE_UNAVAILABLE` | provider outage, provider `disabled`, or not configured |

Provider results explicitly tagged outside India are dropped (preserves the
old Nominatim `countrycodes=in` behavior).

### `GET /api/v1/geo/reverse`

Reverse geocode a customer-placed pin.

| Param | Type | Rules |
|---|---|---|
| `lat` | number | required, −90..90 |
| `lng` | number | required, −180..180 |

```jsonc
// 200 — resolved
{ "latitude": 12.9716, "longitude": 77.5946, "label": "…", "locality": "…",
  "city": "Bengaluru", "state": "Karnataka", "pincode": "560068", "resolved": true }

// 200 — provider had no address text: coordinates are still the requested ones
{ "latitude": 12.9716, "longitude": 77.5946, "label": null, …, "resolved": false }
```

`resolved:false` is **not** an error — the client keeps the exact pin.
Errors: 400 (range), 429, 503 as above.

### Caching & timeouts (server-side)

| Setting | Default | Env |
|---|---|---|
| Search TTL | 600 s | `F2C_GEO_SEARCH_TTL` |
| Reverse TTL | 21600 s (1 m grid key) | `F2C_GEO_REVERSE_TTL` |
| Cache entries | 500 | `F2C_GEO_CACHE_MAX` |
| Connect / read timeout | 3000 / 5000 ms | `F2C_GEO_CONNECT_TIMEOUT_MS` / `F2C_GEO_READ_TIMEOUT_MS` |

## 2. Saved addresses (existing — `UserController`)

| Method | Path | Notes |
|---|---|---|
| GET | `/addresses` | list (page or array envelope) |
| POST | `/addresses` | create; dedupe may return `matchedExisting` |
| GET/PUT/DELETE | `/addresses/{id}` | 404 on foreign ownership |
| POST | `/addresses/{id}/default` | sets default + selects globally |

`AddressInput`: `label, contactName, contactPhone, line1, line2, landmark,
area, city, state, pincode, latitude, longitude, isDefault`.

**Validation added in this project (gap G14):**

- `pincode` — if present, must match `\\d{6}` (pre-existing).
- `latitude`/`longitude` — **optional but paired**: one without the other →
  400 `VALIDATION_ERROR` "latitude and longitude required together";
  out of range (|lat|>90, |lng|>180) → 400 "Coordinate out of range".
  Pincode-only addresses keep working unchanged.
- `contactPhone` — **optional but validated when present** (added post-review):
  accepts bare 10-digit or `+91`/`91`-prefixed input, normalized to 10 digits;
  must match `^[6-9]\d{9}$` (same numbering plan as `OtpService#INDIAN_MOBILE`
  minus the country prefix) → otherwise 400 `VALIDATION_ERROR`. Blank → null.

`label` doubles as the address **type** (≤50 chars free text; UI offers
Home/Work/Hotel/Other) — no schema change, see
[database-changes](./database-changes.md).

## 3. Store discovery (unchanged contract)

`POST /store-discovery` — exactly **one** source: `{latitude, longitude}` |
`{addressId}` | `{pincode}`. Response: `{serviceable, recommendedStoreId,
outlets[{storeId, name, area, distanceKm, etaMinutes, deliveryFee,
recommended, openNow}], unavailableOutlets[{storeId, name, area, reason}],
location{latitude, longitude}}`. Serviceability precedence and ranking are
untouched — see [delivery-serviceability-integration](./delivery-serviceability-integration.md).

## 4. Cart & checkout tie-in (unchanged)

- `PUT /cart/context` `{addressId}` — pins the cart to the selected address.
- `POST /checkout/quote` / `POST /checkout/place` `{addressId, couponCode,
  paymentMethod}` — quote re-priced per address; serviceability still comes
  from the cart's resolved `storeId` (G16, see
  [known-limitations](./known-limitations.md)).

## 5. Frontend client contracts

### `src/lib/geocode.js` (customer-web)

| Function | Behavior |
|---|---|
| `searchAddresses(q, {lat, lng, limit})` | → `{query, results[]}`; **throws** `ApiError` (503/429/0) so callers render a distinct unavailable state |
| `reverseGeocode(lat, lng)` | → result or **`null`** on any failure (never throws) |
| `geocodeAddress(form)` | progressive candidate queries → `{latitude, longitude, label}` or `null`; range-checked, never fabricated |
| `addressQuery` / `candidateQueries` / `resultLabel` | pure helpers (unit-tested) |

### `src/components/MapPicker.jsx`

- `onConfirm({latitude, longitude, address})` — asserted by
  `tests/unit/MapPicker.test.jsx`; `/store-discovery` therefore always
  receives exactly one coordinate source.
- `initial {lat, lng}`, `busy`, `confirmLabel` props unchanged.

### `src/lib/mapConfig.js`

`MAP_STYLE_URL` ← `VITE_MAP_STYLE_URL` (default OpenFreeMap), plus
`DEFAULT_CENTER/ZOOM`, `PIN_ZOOM`, `prefersReducedMotion()`.

### `apps/admin-web/src/lib/geocode.js`

`searchPlaces(q, limit)` calls the same backend proxy and maps results to
the legacy `{lat, lon, display_name, address}` shape the outlet picker
consumes; failures throw typed `GeocodeError` (`rate-limit | unavailable |
network | invalid`) with user-facing `GEOCODE_MESSAGES`.
