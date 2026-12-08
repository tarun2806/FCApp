// Guest cart token — an unguessable UUID persisted locally so a guest's cart
// survives refreshes and is later merged into their account at sign-in.
// The backend treats it as a capability: it only ever exposes its own cart.

const K = 'f2c.guestCartToken.v1';

function uuid() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID();
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

/** Read the stored token without creating one (returns null if absent). */
export function readGuestToken() {
  try { return localStorage.getItem(K); } catch { return null; }
}

/** Get the guest token, creating and persisting one on first use. */
export function getGuestToken() {
  let t = readGuestToken();
  if (!t) {
    t = uuid();
    try { localStorage.setItem(K, t); } catch { /* storage blocked — token stays in memory via return */ }
  }
  return t;
}

/** Drop the token after the guest cart has been merged into an account. */
export function clearGuestToken() {
  try { localStorage.removeItem(K); } catch { /* ignore */ }
}
