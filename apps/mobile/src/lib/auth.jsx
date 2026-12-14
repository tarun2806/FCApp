import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import * as SecureStore from 'expo-secure-store';

import { api, refreshSession, setTokens, setSessionExpiredHandler, setRefreshTokenHandler } from './api';
import { unregisterStoredPushToken } from './notifications';

const AuthContext = createContext(null);
const K_REFRESH = 'f2c.refreshToken';
const K_LOCATION = 'f2c.location';
const K_ADDRESS = 'f2c.addressId';
const K_ONBOARDED = 'f2c.onboarded';

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  const [location, setLocationState] = useState(null);
  const [addressId, setAddressIdState] = useState(null);
  const [onboarded, setOnboarded] = useState(true);

  const applySession = useCallback(async (data) => {
    setTokens(data.accessToken, data.refreshToken);
    if (data.refreshToken) await SecureStore.setItemAsync(K_REFRESH, data.refreshToken).catch(() => {});
    setUser(data.user || null);
  }, []);

  // Boot: restore tokens + persisted context, then silent refresh.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [rt, loc, addr, ob] = await Promise.all([
          SecureStore.getItemAsync(K_REFRESH).catch(() => null),
          SecureStore.getItemAsync(K_LOCATION).catch(() => null),
          SecureStore.getItemAsync(K_ADDRESS).catch(() => null),
          SecureStore.getItemAsync(K_ONBOARDED).catch(() => null),
        ]);
        if (cancelled) return;
        if (rt) setTokens(null, rt);
        if (loc) {
          try {
            const parsedLoc = JSON.parse(loc);
            if (parsedLoc && typeof parsedLoc === 'object' && !Array.isArray(parsedLoc)) {
              setLocationState(parsedLoc);
            }
          } catch { /* ignore corrupt persisted location */ }
        }
        if (addr) {
          const n = Number(addr);
          if (Number.isInteger(n) && n > 0) setAddressIdState(n);
        }
        setOnboarded(ob === '1');
        if (rt) {
          const data = await refreshSession().catch(() => null);
          if (data && !cancelled) {
            await applySession(data);
          }
        }
      } finally {
        if (!cancelled) setReady(true);
      }
    })();
    return () => { cancelled = true; };
  }, [applySession]);

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setTokens(null, null);
      setUser(null);
      SecureStore.deleteItemAsync(K_REFRESH).catch(() => {});
    });
    setRefreshTokenHandler((rt) => {
      if (rt) SecureStore.setItemAsync(K_REFRESH, rt).catch(() => {});
    });
    return () => { setSessionExpiredHandler(null); setRefreshTokenHandler(null); };
  }, []);

  // channel: 'SMS' (default) or 'EMAIL'
  const requestOtp = useCallback((destination, channel = 'SMS') => {
    const body = channel === 'EMAIL' ? { channel, email: destination }
                                     : { channel, phone: destination };
    return api('/auth/otp/request', { method: 'POST', body, auth: false });
  }, []);

  const verifyOtp = useCallback(async (destination, code, channel = 'SMS') => {
    const body = channel === 'EMAIL' ? { channel, email: destination, code }
                                     : { channel, phone: destination, code };
    const data = await api('/auth/otp/verify', { method: 'POST', body, auth: false });
    await applySession(data);
    return data.user;
  }, [applySession]);

  const logout = useCallback(async () => {
    await unregisterStoredPushToken(api).catch(() => {});
    const rt = await SecureStore.getItemAsync(K_REFRESH).catch(() => null);
    try { await api('/auth/logout', { method: 'POST', body: rt ? { refreshToken: rt } : {}, auth: false }); } catch {}
    setTokens(null, null);
    setUser(null);
    await SecureStore.deleteItemAsync(K_REFRESH).catch(() => {});
  }, []);

  const setLocation = useCallback((loc) => {
    setLocationState(loc);
    if (loc) SecureStore.setItemAsync(K_LOCATION, JSON.stringify(loc)).catch(() => {});
    else SecureStore.deleteItemAsync(K_LOCATION).catch(() => {});
  }, []);

  const setAddressId = useCallback((id) => {
    setAddressIdState(id ?? null);
    if (id) SecureStore.setItemAsync(K_ADDRESS, String(id)).catch(() => {});
    else SecureStore.deleteItemAsync(K_ADDRESS).catch(() => {});
  }, []);

  const completeOnboarding = useCallback(() => {
    setOnboarded(true);
    SecureStore.setItemAsync(K_ONBOARDED, '1').catch(() => {});
  }, []);

  const value = useMemo(() => ({
    user, ready, isAuthed: !!user,
    location, setLocation, addressId, setAddressId,
    onboarded, completeOnboarding,
    requestOtp, verifyOtp, logout,
  }), [user, ready, location, addressId, onboarded, completeOnboarding, requestOtp, verifyOtp, logout, setLocation, setAddressId]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}
