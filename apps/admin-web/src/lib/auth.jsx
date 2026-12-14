import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import { api, clearAdminCache, isRefreshRateLimited, isRefreshTransient, refreshSession, resetSessionGate, setAccessToken, setSessionExpiredHandler } from './api.js';

const AuthContext = createContext(null);

const LS_STORE = 'f2c.admin.storeId';
// Bounded backoff for boot-time session restore — enough to ride out a
// backend restart without hammering the refresh rate-limit bucket.
const RESTORE_DELAYS_MS = import.meta.env.MODE === 'test' ? [0, 100, 200, 300] : [0, 1000, 2000, 3000, 4000, 5000];

function loadStoreId() {
  try {
    const v = localStorage.getItem(LS_STORE);
    const n = v ? Number(v) : NaN;
    return Number.isInteger(n) && n > 0 ? n : null;
  } catch { return null; }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  const [bootFailed, setBootFailed] = useState(false);
  const [recovering, setRecovering] = useState(false);
  const [stores, setStores] = useState([]);
  const [storeId, setStoreIdState] = useState(loadStoreId);

  // Applies a token-pair response to admin state. Returns false when the
  // profile is not STAFF — the f2c_refresh cookie is shared by every app on
  // this host (cookies ignore ports), so a customer-web session can rotate
  // it and hand this app a CUSTOMER profile. That is a definitive "not an
  // admin session", never a transient failure.
  const applySession = useCallback((data) => {
    if (data?.user?.userType !== 'STAFF') {
      setAccessToken(null);
      setUser(null);
      return false;
    }
    resetSessionGate();
    setAccessToken(data.accessToken);
    setUser(data.user || null);
    return true;
  }, []);

  // On mount / retry: try silent refresh via httpOnly cookie. Transient
  // failures (backend restart, network blip) get bounded backoff retries —
  // enough to ride out a dev-server restart — and only then a retryable
  // error screen. Definitive rejections go straight to /login.
  const restore = useCallback(async () => {
    // Rate-limit cooldown is transient too — a 429 at boot must not bounce
    // the admin to /login as if the session were dead.
    const transient = () => isRefreshTransient() || isRefreshRateLimited();
    let data = null;
    for (const delay of RESTORE_DELAYS_MS) {
      if (delay) await new Promise((r) => setTimeout(r, delay));
      data = await refreshSession().catch(() => null);
      if (data || !transient()) break;
    }
    if (data) {
      applySession(data);
      setBootFailed(false);
    } else {
      setBootFailed(transient());
    }
    setReady(true);
  }, [applySession]);

  useEffect(() => {
    restore();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const retryBoot = useCallback(() => {
    if (recovering) return;
    setRecovering(true);
    // Keep the error card visible with a busy Retry button while recovery runs.
    restore().finally(() => setRecovering(false));
  }, [restore, recovering]);

  // Re-fetch the caller's accessible outlets. Mutations invalidate the GET
  // cache but cannot refresh this in-memory list, so callers that change
  // outlet data (location confirm, create) must trigger a refresh or pages
  // like Delivery Areas keep showing stale coordinates/flags.
  const refreshStores = useCallback(() => {
    if (!user) return Promise.resolve();
    return api('/admin/stores')
      .then((list) => {
        const arr = Array.isArray(list) ? list : [];
        setStores(arr);
        setStoreIdState((cur) => {
          if (cur && arr.some((s) => s.id === cur)) return cur;
          return arr.length === 1 ? arr[0].id : null;
        });
      })
      .catch(() => {});
  }, [user]);

  // Load the caller's accessible outlets once authenticated.
  useEffect(() => {
    if (!user) { setStores([]); return; }
    let cancelled = false;
    api('/admin/stores')
      .then((list) => {
        if (cancelled) return;
        const arr = Array.isArray(list) ? list : [];
        setStores(arr);
        setStoreIdState((cur) => {
          if (cur && arr.some((s) => s.id === cur)) return cur;
          return arr.length === 1 ? arr[0].id : null;
        });
      })
      .catch(() => { if (!cancelled) setStores([]); });
    return () => { cancelled = true; };
  }, [user]);

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setAccessToken(null);
      setUser(null);
      setStores([]);
      clearAdminCache();
    });
    return () => setSessionExpiredHandler(null);
  }, []);

  const staffLogin = useCallback(async (email, password) => {
    const data = await api('/auth/staff/login', { method: 'POST', body: { email, password }, auth: false });
    if (data?.mfaRequired && data?.challengeToken) {
      return { mfaRequired: true, challengeToken: data.challengeToken, expiresIn: data.expiresIn };
    }
    if (data?.mfaEnrollmentRequired && data?.mfaEnrollmentToken) {
      return { mfaEnrollmentRequired: true, mfaEnrollmentToken: data.mfaEnrollmentToken, expiresIn: data.expiresIn };
    }
    if (!applySession(data)) {
      const e = new Error('This account does not have admin access.');
      e.code = 'NOT_STAFF';
      throw e;
    }
    return data.user;
  }, [applySession]);

  const completeMfaSession = useCallback((data) => {
    if (!applySession(data)) {
      const e = new Error('This account does not have admin access.');
      e.code = 'NOT_STAFF';
      throw e;
    }
    return data.user;
  }, [applySession]);

  const verifyStaffMfa = useCallback(async (challengeToken, { code, recoveryCode }) => {
    const data = await api('/auth/staff/mfa/verify', {
      method: 'POST',
      body: { challengeToken, code: code || null, recoveryCode: recoveryCode || null },
      auth: false,
    });
    if (!applySession(data)) {
      const e = new Error('This account does not have admin access.');
      e.code = 'NOT_STAFF';
      throw e;
    }
    return data.user;
  }, [applySession]);

  const logout = useCallback(async () => {
    try { await api('/auth/logout', { method: 'POST', body: {}, auth: false }); } catch { /* best effort */ }
    setAccessToken(null);
    setUser(null);
    setStores([]);
    setStoreIdState(null);
    clearAdminCache();
    try { localStorage.removeItem(LS_STORE); } catch { /* ignore */ }
  }, []);

  const setStoreId = useCallback((id) => {
    setStoreIdState(id ?? null);
    try {
      if (id) localStorage.setItem(LS_STORE, String(id));
      else localStorage.removeItem(LS_STORE);
    } catch { /* ignore */ }
  }, []);

  const value = useMemo(() => ({
    user, ready, isAuthed: !!user, bootFailed, recovering, retryBoot,
    stores, storeId, setStoreId, refreshStores,
    staffLogin, verifyStaffMfa, completeMfaSession, logout,
  }), [user, ready, bootFailed, recovering, retryBoot, stores, storeId, staffLogin, verifyStaffMfa, completeMfaSession, logout, setStoreId, refreshStores]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}
