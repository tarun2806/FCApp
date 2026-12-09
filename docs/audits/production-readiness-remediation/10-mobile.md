# Mobile Report (Expo SDK ~58)

- Unit tests: `node --test src/lib/__tests__/*.test.js` — **11/11 pass**
  (api client, guest cart token, checkout key, connectivity, config guards).
- Android export: `npm run export:android` (`expo export --platform android`)
  — **succeeds**, 1015 modules bundled, `dist/` produced (2.7 MB hbc).
- Guest cart parity: `guestCart.js` (AsyncStorage UUID), cart.jsx guest mode,
  `useAddToCart` ungated, merge on login — mirrors customer-web.
- Native Razorpay wrapper present (`lib/razorpay.js`); ONLINE payments
  unavailable in Expo Go — requires dev build, documented in AGENTS.md.
- **Not verified:** physical device behavior (no device available). Export
  success ≠ device test — stated honestly.
