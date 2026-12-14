import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import { api, isRefreshRateLimited, isRefreshTransient, refreshSession, resetSessionGate, setAccessToken, setSessionExpiredHandler } from './api.js';

const AuthContext = createContext(null);

const LS_LOCATION = 'f2c.location';
const LS_ADDRESS = 'f2c.addressId';
// Bounded backoff for boot-time session restore — enough to ride out a
// backend restart without hammering the refresh rate-limit bucket.
const RESTORE_DELAYS_MS = import.meta.env.MODE === 'test' ? [0, 100, 200, 300] : [0, 1000, 2000, 3000, 4000, 5000];

/** Backend OTP contract is E.164 (+91[6-9]XXXXXXXXX). Accept the common
 *  10-digit local input and normalize; pass anything else through so the
 *  API returns its own validation error. */
export function toE164Phone(dest) {
  const d = (dest || '').trim();
  if (/^\+91[6-9]\d{9}$/.test(d)) return d;
  if (/^[6-9]\d{9}$/.test(d)) return `+91${d}`;
  return d;
}

function loadLocation() {
  try {
    const parsed = JSON.parse(localStorage.getItem(LS_LOCATION) || 'null');
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : null;
  } catch { return null; }
}
function loadAddressId() {
  try {
    const v = localStorage.getItem(LS_ADDRESS);
    const n = v ? Number(v) : NaN;
    return Number.isInteger(n) && n > 0 ? n : null;
  } catch { return null; }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  // Third auth state alongside guest/authenticated: the refresh cookie may
  // still be valid but the backend could not be reached within the bounded
  // restore window (restart, network outage, 429 cooldown). Distinguished
  // from a definitive rejection so protected routes show a recovery screen
  // instead of a misleading "please sign in" redirect.
  const [unavailable, setUnavailable] = useState(false);
  const [retrying, setRetrying] = useState(false);
  const [location, setLocationState] = useState(loadLocation);
  const [addressId, setAddressIdState] = useState(loadAddressId);

  // Applies a token-pair response to customer state. Returns false when the
  // profile is not CUSTOMER — the f2c_refresh cookie is shared by every app
  // on this host (cookies ignore ports), so an admin-web session can rotate
  // it and hand this app a STAFF profile. That is a definitive "not a
  // customer session", never a transient failure.
  const applySession = useCallback((data) => {
    if (data?.user?.userType !== 'CUSTOMER') {
      setAccessToken(null);
      setUser(null);
      setUnavailable(false);
      return false;
    }
    resetSessionGate();
    setAccessToken(data.accessToken);
    setUser(data.user || null);
    setUnavailable(false);
    return true;
  }, []);

  // Bounded-backoff session restore shared by boot and the recovery-screen
  // Retry action. Resolves to session data, or null when every attempt
  // failed — callers classify the outcome via the refresh predicates.
  const restore = useCallback(async () => {
    let data = null;
    for (const delay of RESTORE_DELAYS_MS) {
      if (delay) await new Promise((r) => setTimeout(r, delay));
      data = await refreshSession().catch(() => null);
      if (data || !(isRefreshTransient() || isRefreshRateLimited())) break;
    }
    return data;
  }, []);

  // On mount: try silent refresh via httpOnly cookie. Transient failures
  // (backend restart, network blip, 429 cooldown) get bounded backoff
  // retries; definitive rejections resolve to a guest session — the
  // refresh cookie is left untouched either way, so a later refresh can
  // still recover the session. Exhausted transient retries surface as
  // `unavailable` rather than a false "signed out" state.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      const data = await restore();
      if (cancelled) return;
      if (data) applySession(data);
      else setUnavailable(isRefreshTransient() || isRefreshRateLimited());
      setReady(true);
    })();
    return () => { cancelled = true; };
  }, [applySession, restore]);

  // Recovery-screen retry: re-runs the same bounded restore. A definitive
  // rejection flips to guest (login is then the right screen); continued
  // transient failure keeps the recovery state.
  const retrySession = useCallback(async () => {
    setRetrying(true);
    try {
      const data = await restore();
      if (data) applySession(data);
      else if (!(isRefreshTransient() || isRefreshRateLimited())) setUnavailable(false);
    } finally {
      setRetrying(false);
    }
  }, [restore, applySession]);

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setAccessToken(null);
      setUser(null);
    });
    return () => setSessionExpiredHandler(null);
  }, []);

  // channel: 'SMS' (default, phone) or 'EMAIL' (email)
  const loginWithOtp = useCallback(async (destination, code, channel = 'SMS') => {
    const dest = channel === 'EMAIL' ? destination : toE164Phone(destination);
    const body = channel === 'EMAIL' ? { channel, email: dest, code }
                                    : { channel, phone: dest, code };
    const data = await api('/auth/otp/verify', { method: 'POST', body, auth: false });
    applySession(data);
    return data.user;
  }, [applySession]);

  const requestOtp = useCallback((destination, channel = 'SMS') => {
    const dest = channel === 'EMAIL' ? destination : toE164Phone(destination);
    const body = channel === 'EMAIL' ? { channel, email: dest }
                                     : { channel, phone: dest };
    return api('/auth/otp/request', { method: 'POST', body, auth: false });
  }, []);

  const refreshUser = useCallback(async () => {
    const data = await api('/users/me');
    setUser(data);
    return data;
  }, []);

  const logout = useCallback(async () => {
    try { await api('/auth/logout', { method: 'POST', body: {}, auth: false }); } catch { /* best effort */ }
    setAccessToken(null);
    setUser(null);
  }, []);

  const setLocation = useCallback((loc) => {
    setLocationState(loc);
    try {
      if (loc) localStorage.setItem(LS_LOCATION, JSON.stringify(loc));
      else localStorage.removeItem(LS_LOCATION);
    } catch { /* ignore storage errors */ }
  }, []);

  const setAddressId = useCallback((id) => {
    setAddressIdState(id ?? null);
    try {
      if (id) localStorage.setItem(LS_ADDRESS, String(id));
      else localStorage.removeItem(LS_ADDRESS);
    } catch { /* ignore storage errors */ }
  }, []);

  const value = useMemo(() => ({
    user, ready, isAuthed: !!user, unavailable, retrying, retrySession,
    location, setLocation, addressId, setAddressId,
    requestOtp, loginWithOtp, logout, refreshUser,
  }), [user, ready, unavailable, retrying, retrySession, location, addressId, requestOtp, loginWithOtp, logout, refreshUser, setLocation, setAddressId]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}
