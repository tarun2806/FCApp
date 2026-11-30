const test = require('node:test');
const assert = require('node:assert/strict');

const { fingerprintOf, decideKey, isRetryablePlaceError } = require('../checkoutKey');

let seq = 0;
const genKey = () => `key-${++seq}`;

const baseAttempt = {
  userId: 7,
  addressId: 42,
  paymentMethod: 'ONLINE',
  couponCode: 'SAVE10',
  items: [{ variantId: 11, quantity: 2 }, { variantId: 12, quantity: 1 }],
};

test('same checkout inputs reuse the persisted key (timeout/retry/restart)', () => {
  const fp = fingerprintOf(baseAttempt);
  const first = decideKey(null, fp, genKey);
  assert.equal(first.reuse, false);
  // simulate persist + reload: stored attempt comes back identical
  const stored = { fingerprint: fp, key: first.key };
  const second = decideKey(stored, fp, genKey);
  assert.equal(second.key, first.key);
  assert.equal(second.reuse, true);
});

test('item order does not change the fingerprint', () => {
  const fp1 = fingerprintOf(baseAttempt);
  const fp2 = fingerprintOf({ ...baseAttempt, items: [...baseAttempt.items].reverse() });
  assert.equal(fp1, fp2);
});

test('any cart/address/method/coupon/user change forces a NEW key', () => {
  const fp = fingerprintOf(baseAttempt);
  const stored = { fingerprint: fp, key: 'old-key' };
  const cases = [
    { ...baseAttempt, items: [{ variantId: 11, quantity: 3 }, { variantId: 12, quantity: 1 }] },
    { ...baseAttempt, items: [{ variantId: 11, quantity: 2 }] },
    { ...baseAttempt, addressId: 43 },
    { ...baseAttempt, paymentMethod: 'COD' },
    { ...baseAttempt, couponCode: 'OTHER' },
    { ...baseAttempt, couponCode: undefined },
    { ...baseAttempt, userId: 8 },
  ];
  for (const c of cases) {
    const d = decideKey(stored, fingerprintOf(c), genKey);
    assert.equal(d.reuse, false, JSON.stringify(c));
    assert.notEqual(d.key, 'old-key');
  }
});

test('corrupt/mismatched stored attempt is discarded for a fresh key', () => {
  const fp = fingerprintOf(baseAttempt);
  for (const stored of [null, {}, { fingerprint: 'other', key: 'k' }, { fingerprint: fp }]) {
    const d = decideKey(stored, fp, genKey);
    assert.equal(d.reuse, false);
  }
});

test('retryable errors keep the key; definitive 4xx retires it', () => {
  assert.equal(isRetryablePlaceError(new Error('network down')), true);       // no status
  assert.equal(isRetryablePlaceError({ status: 500 }), true);
  assert.equal(isRetryablePlaceError({ status: 503 }), true);
  assert.equal(isRetryablePlaceError({ status: 429 }), true);
  assert.equal(isRetryablePlaceError({ status: 408 }), true);
  assert.equal(isRetryablePlaceError({ status: 400 }), false);
  assert.equal(isRetryablePlaceError({ status: 409 }), false);
  assert.equal(isRetryablePlaceError({ status: 422 }), false);
});
