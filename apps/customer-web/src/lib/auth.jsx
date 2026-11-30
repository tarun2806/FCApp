import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';

import { api, refreshSession, setAccessToken, setSessionExpiredHandler } from './api.js';

const AuthContext = createContext(null);

const LS_LOCATION = 'f2c.location';
const LS_ADDRESS = 'f2c.addressId';

function loadLocation() {
  try { return JSON.parse(localStorage.getItem(LS_LOCATION) || 'null'); } catch { return null; }
}
function loadAddressId() {
  const v = localStorage.getItem(LS_ADDRESS);
  return v ? Number(v) : null;
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  const [location, setLocationState] = useState(loadLocation);
  const [addressId, setAddressIdState] = useState(loadAddressId);

  const applySession = useCallback((data) => {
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

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setAccessToken(null);
      setUser(null);
    });
    return () => setSessionExpiredHandler(null);
  }, []);

  // channel: 'SMS' (default, phone) or 'EMAIL' (email)
  const loginWithOtp = useCallback(async (destination, code, channel = 'SMS') => {
    const body = channel === 'EMAIL' ? { channel, email: destination, code }
                                    : { channel, phone: destination, code };
    const data = await api('/auth/otp/verify', { method: 'POST', body, auth: false });
    applySession(data);
    return data.user;
  }, [applySession]);

  const requestOtp = useCallback((destination, channel = 'SMS') => {
    const body = channel === 'EMAIL' ? { channel, email: destination }
                                     : { channel, phone: destination };
    return api('/auth/otp/request', { method: 'POST', body, auth: false });
  }, []);

  const logout = useCallback(async () => {
    try { await api('/auth/logout', { method: 'POST', body: {}, auth: false }); } catch { /* best effort */ }
    setAccessToken(null);
    setUser(null);
  }, []);

  const setLocation = useCallback((loc) => {
    setLocationState(loc);
    if (loc) localStorage.setItem(LS_LOCATION, JSON.stringify(loc));
    else localStorage.removeItem(LS_LOCATION);
  }, []);

  const setAddressId = useCallback((id) => {
    setAddressIdState(id ?? null);
    if (id) localStorage.setItem(LS_ADDRESS, String(id));
    else localStorage.removeItem(LS_ADDRESS);
  }, []);

  const value = useMemo(() => ({
    user, ready, isAuthed: !!user,
    location, setLocation, addressId, setAddressId,
    requestOtp, loginWithOtp, logout,
  }), [user, ready, location, addressId, requestOtp, loginWithOtp, logout, setLocation, setAddressId]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}
