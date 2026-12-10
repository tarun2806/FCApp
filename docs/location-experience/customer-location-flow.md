# Customer location flow (redesign)

> Part of `docs/location-experience/` — see [README](./README.md) for the index.

This document describes the redesigned Zepto-style location experience as
implemented across Phases 1–4 and 8 of the location-experience project.

## Design principles

1. **Address first, outlet second.** Customers identify with their address,
   not the warehouse fulfilling the order. The header says
   *"Delivering to <address>"*; the outlet appears as secondary context.
2. **Search first, map second.** Typing an area/street/landmark/PIN is the
   fastest path; GPS, saved addresses, manual entry and the map picker are
   always one tap away.
3. **Never fabricate coordinates.** Every coordinate source is a real
   provider result (backend geocode, device GPS, customer-placed pin) or
   `null` (pincode-only fallback). No silent Bengaluru/default fallback.
4. **Degrade honestly.** Provider outage → explicit "search unavailable"
   message + manual-entry path; unresolved reverse geocode → the exact
   coordinates stay confirmable.

## Screens and entry points

### 1. Header selector (Phase 2 — gap G1)

- **Desktop** (`src/components/Layout.jsx` → `Header`): pill button with pin
  icon, two lines — tiny `DELIVERING TO` label above the address text —
  plus chevron. Opens the location sheet.
- **Mobile** (`src/components/MobileChrome.jsx` → `MobileHeader`): same
  two-line pill, right-aligned before the cart button.
- Display priority: `location.label` (address summary) → `cart.storeName` /
  `location.outletName` → *"Set location"*.
- The desktop "Delivering from &lt;outlet&gt; outlet · Change" banner below
  the header keeps the fulfillment context visible without competing with
  the address.
- Both carry `aria-label="Delivery location: <text>. Change"`.

### 2. Location sheet (bottom-sheet/modal — `LocationSheet.jsx`)

Unchanged in structure, now backed by the new picker:

- **Use my Current Location** — permission-aware GPS (pre-checks a denied
  grant, never re-prompts).
- **Request address from a friend** — Web Share API / clipboard link to
  `/location`.
- **Saved addresses** — top 3 for signed-in customers, "See all" →
  `/account/addresses`.
- **Select on map** — expands the (now MapLibre) `MapPicker` inline.
- **Search your Location** — navigates to the full select-location screen.

### 3. Select-location screen (`pages/LocationPage.jsx`, Phase 3)

Search-first layout replacing the old three-tab screen:

1. **Autocomplete search box** (backend `/geo/search`, 350 ms debounce,
   stale-guarded, min 3 chars) — picking a suggestion runs
   `POST /store-discovery` with `{latitude, longitude}` exactly once.
2. **Use my current location** — `requestCurrentPosition()` from
   `lib/geo.js` (permission-aware) → discovery with device coordinates.
3. **Enter address manually / Pick on map** toggle panel:
   - *Map*: `MapPicker` (search + GPS + draggable pin + reverse geocode);
     confirm → discovery with `{latitude, longitude}`.
   - *Manual*: address form (contact name/phone for signed-in users,
     address line, landmark, area, state, PIN). Signed-in → address is
     saved (with geocoded coordinates when found) and discovery runs with
     `{addressId}`; guests → geocoded coordinates, else bare `{pincode}`.
4. **Saved addresses** (signed-in) — tap → discovery with `{addressId}`.
5. **Discovery result card** — recommended outlet highlighted with
   distance/ETA/fee, alternates selectable, "outlets serving you but
   closed" list, and the not-serviceable state with a notify-me form.

### 4. Address form (`pages/AddressesPage.jsx`, Phase 4 — gaps G4/G10)

- **Save as** type chips: `Home · Work · Hotel · Other` (free-text label
  column on the API — no schema change; see [database-changes](./database-changes.md)).
- **Recipient flow**: *For myself* (prefilled, locked to the signed-in
  user's name/phone) vs *Someone else* (editable recipient name/phone).
- **Exact pin on map** (G4): collapsible `MapPicker` inside the form;
  picked `{latitude, longitude, address}` is stored on the form, shown as
  `📍 lat, lng`, and trusted over re-geocoding at save time.
- Saved-address cards show a **"Exact pin set · lat, lng"** line only when
  the row really has coordinates.
- Save order of trust for coordinates: **explicit map pin → best-effort
  geocode of the typed address → existing coordinates (edit) → none**.

### 5. Checkout integration (`pages/CheckoutPage.jsx`, gap G5)

- The **globally selected address** (`f2c.addressId`, set by the header
  selector / location sheet) is preselected, falling back to the server
  default, then the first address.
- The **inline "Add new address"** form now geocodes before saving, so the
  created address carries coordinates usable by polygon delivery zones.
- Address type select: `Home / Work / Hotel / Other`.

### 6. Map picker (`components/MapPicker.jsx`, Phase 5)

- **MapLibre GL JS** + configurable vector style (default OpenFreeMap
  `liberty` — keyless, $0, commercial use permitted; swap via
  `VITE_MAP_STYLE_URL`). Attribution renders from the style.
- Contract (asserted by `tests/unit/MapPicker.test.jsx`):
  `onConfirm({ latitude, longitude, address })` — the single-source payload
  for `/store-discovery`; `lat`/`lng` keys are never emitted.
- Features: click/drag pin, debounced + stale-guarded reverse geocode
  (400 ms), address search dropdown with distinct *offline* vs
  *unavailable* error states, "Use my current location", reduced-motion
  aware fly animation, unresolved-address state that still allows
  confirming the exact coordinates.

## State persistence

| Key | Owner | Meaning |
|---|---|---|
| `f2c.location` | `lib/auth.jsx` (`setLocation`) | `{storeId, outletName, label, addressId, latitude, longitude, pincode}` — last resolved location |
| `f2c.addressId` | `lib/auth.jsx` (`setAddressId`) | globally selected saved-address id; honored by checkout preselection and `PUT /cart/context` |

## Failure/degradation matrix

| Failure | Behaviour |
|---|---|
| Geo provider down (503) | "Address search is unavailable right now…" + GPS/manual/map paths still work |
| Geo provider busy (429) | same message; retry later |
| Offline (ApiError `OFFLINE`) | "You appear to be offline — check your connection." |
| Reverse geocode inconclusive | pin still confirmable; helper text "We couldn't read an exact address here…" |
| GPS denied | permission-aware message with search/manual alternatives — no re-prompt loop |
| Not serviceable | explicit "We don't deliver to this address yet" + notify-me form |
| Outlets closed | named outlets + reasons, never a silent empty state |
