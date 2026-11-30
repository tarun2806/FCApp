/**
 * Checkout-attempt idempotency helpers — pure logic, no React Native imports,
 * so it runs under `node --test`.
 *
 * The backend deduplicates /checkout/place by Idempotency-Key. The client must
 * persist ONE key per checkout attempt (cart contents + address + method +
 * coupon + user) and reuse it across retries, timeouts and app restarts —
 * a fresh key per tap would create duplicate orders.
 */

/**
 * Stable fingerprint of a checkout attempt. Any change to cart, address,
 * payment method, coupon or user produces a different fingerprint, which
 * forces a NEW idempotency key — a stale key is never reused for a new cart.
 */
function fingerprintOf({ userId, addressId, paymentMethod, couponCode, items }) {
  const norm = (items || [])
    .map((i) => `${i.variantId != null ? 'v' : 'p'}${i.variantId ?? i.productId}:${i.quantity}`)
    .sort()
    .join(',');
  const raw = [userId ?? '', addressId ?? '', paymentMethod ?? '',
    (couponCode || '').trim().toUpperCase(), norm].join('|');
  // FNV-1a 32-bit — deterministic, dependency-free, collision risk is fine
  // here because the key itself is a random UUID; the fingerprint only decides
  // "same attempt? yes/no".
  let h = 0x811c9dc5;
  for (let i = 0; i < raw.length; i++) {
    h ^= raw.charCodeAt(i);
    h = Math.imul(h, 0x01000193) >>> 0;
  }
  return 'fp-' + h.toString(16);
}

/**
 * Decide which idempotency key to send.
 * @param stored   {fingerprint, key} | null — persisted attempt, if any
 * @param fingerprint  fingerprintOf(current checkout inputs)
 * @param generateKey  () => string — e.g. newIdempotencyKey from lib/api
 * @returns {{key: string, reuse: boolean, fingerprint: string}}
 */
function decideKey(stored, fingerprint, generateKey) {
  if (stored && stored.fingerprint === fingerprint && typeof stored.key === 'string' && stored.key) {
    return { key: stored.key, reuse: true, fingerprint };
  }
  return { key: generateKey(), reuse: false, fingerprint };
}

/**
 * Whether a failed place-order attempt may be retried with the SAME key.
 * True for network errors, timeouts and 5xx (outcome unknown — the order may
 * exist server-side). False for definitive 4xx rejections where the server
 * answered and no order was created.
 */
function isRetryablePlaceError(err) {
  const status = err && err.status;
  if (status == null) return true;          // network failure / fetch threw
  return status >= 500 || status === 408 || status === 429;
}

module.exports = { fingerprintOf, decideKey, isRetryablePlaceError };
