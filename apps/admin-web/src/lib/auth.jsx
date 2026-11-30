import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import { api, refreshSession, resetSessionGate, setAccessToken, setSessionExpiredHandler } from './api.js';

const AuthContext = createContext(null);

const LS_STORE = 'f2c.admin.storeId';

function loadStoreId() {
  const v = localStorage.getItem(LS_STORE);
  return v ? Number(v) : null;
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  const [stores, setStores] = useState([]);
  const [storeId, setStoreIdState] = useState(loadStoreId);

  const applySession = useCallback((data) => {
    resetSessionGate();
    setAccessToken(data.accessToken);
    setUser(data.user || null);
  }, []);

  // On mount: try silent refresh via httpOnly cookie.
  useEffect(() => {
    let cancelled = false;
    refreshSession()
      .then((data) => { if (!cancelled && data) applySession(data); })
      .catch(() => {})
      .finally(() => { if (!cancelled) setReady(true); });
    return () => { cancelled = true; };
  }, [applySession]);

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
          return arr.length === 1 ? arr[0].id : (cur ?? null);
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
    });
    return () => setSessionExpiredHandler(null);
  }, []);

  const staffLogin = useCallback(async (email, password) => {
    const data = await api('/auth/staff/login', { method: 'POST', body: { email, password }, auth: false });
    applySession(data);
    return data.user;
  }, [applySession]);

  const logout = useCallback(async () => {
    try { await api('/auth/logout', { method: 'POST', body: {}, auth: false }); } catch { /* best effort */ }
    setAccessToken(null);
    setUser(null);
    setStores([]);
  }, []);

  const setStoreId = useCallback((id) => {
    setStoreIdState(id ?? null);
    if (id) localStorage.setItem(LS_STORE, String(id));
    else localStorage.removeItem(LS_STORE);
  }, []);

  const value = useMemo(() => ({
    user, ready, isAuthed: !!user,
    stores, storeId, setStoreId,
    staffLogin, logout,
  }), [user, ready, stores, storeId, staffLogin, logout, setStoreId]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}

export const ALL_OUTLET_ROLES = new Set(['SUPER_ADMIN', 'BUSINESS_OWNER']);

export function isAllOutlet(roles) {
  return (roles || []).some((r) => ALL_OUTLET_ROLES.has(r));
}
