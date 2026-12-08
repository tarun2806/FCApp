import { beforeEach, describe, expect, it } from 'vitest';

import { clearGuestToken, getGuestToken, readGuestToken } from '../../src/lib/guestCart.js';

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe('guestCart token', () => {
  beforeEach(() => localStorage.clear());

  it('creates a UUID token on first use and persists it', () => {
    const t = getGuestToken();
    expect(t).toMatch(UUID_RE);
    expect(readGuestToken()).toBe(t);
    expect(getGuestToken()).toBe(t); // stable across calls
  });

  it('readGuestToken does not create a token', () => {
    expect(readGuestToken()).toBeNull();
  });

  it('clearGuestToken removes the stored token', () => {
    const t = getGuestToken();
    clearGuestToken();
    expect(readGuestToken()).toBeNull();
    expect(getGuestToken()).not.toBe(t);
  });
});
