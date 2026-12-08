// Guest cart token — an unguessable UUID persisted in AsyncStorage so a
// guest's cart survives restarts and is merged into their account at sign-in.
// The backend treats it as a capability: it only ever exposes its own cart.

import AsyncStorage from '@react-native-async-storage/async-storage';

const K = 'f2c.guestCartToken.v1';

function uuid() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

/** Read the stored token without creating one (null if absent). */
export async function readGuestToken() {
  try { return await AsyncStorage.getItem(K); } catch { return null; }
}

/** Get the guest token, creating and persisting one on first use. */
export async function getGuestToken() {
  let t = await readGuestToken();
  if (!t) {
    t = uuid();
    try { await AsyncStorage.setItem(K, t); } catch { /* keep in-memory value */ }
  }
  return t;
}

/** Drop the token after the guest cart has been merged into an account. */
export async function clearGuestToken() {
  try { await AsyncStorage.removeItem(K); } catch { /* ignore */ }
}
