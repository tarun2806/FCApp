import { useCallback, useEffect, useRef, useState } from 'react';

import { api } from './api.js';

const PROBE_INTERVAL_MS = 30000;

async function probeApi() {
  // Shared client with cache bypass — measures real API reachability.
  try {
    await api('/categories', { params: { size: 1 }, auth: false, noCache: true });
    return true;
  } catch {
    return false;
  }
}

/**
 * useConnectivity() -> { online, checking, lastOk, cause, recheck }
 * online=false when the browser reports offline OR the API probe fails.
 * cause distinguishes the two so the UI can say "you are offline" vs
 * "we can't reach the server" — an outlet/backend problem is NOT the
 * customer's internet connection.
 */
export function useConnectivity() {
  const [state, setState] = useState({ online: navigator.onLine !== false, checking: false, lastOk: null, cause: null });
  const mounted = useRef(true);

  const recheck = useCallback(async () => {
    if (navigator.onLine === false) {
      setState((s) => ({ ...s, online: false, checking: false, cause: 'browser' }));
      return false;
    }
    setState((s) => ({ ...s, checking: true }));
    const ok = await probeApi();
    if (mounted.current) {
      setState((s) => ({
        ...s,
        online: ok,
        checking: false,
        cause: ok ? null : 'api',
        lastOk: ok ? Date.now() : s.lastOk,
      }));
    }
    return ok;
  }, []);

  useEffect(() => {
    mounted.current = true;
    // Defer the first probe until after window load — fetches fired while the
    // document is still loading can be held by the browser and never settle.
    const kick = setTimeout(recheck, 1500);
    const onOnline = () => recheck();
    const onOffline = () => setState((s) => ({ ...s, online: false, cause: 'browser' }));
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    const iv = setInterval(recheck, PROBE_INTERVAL_MS);
    return () => {
      mounted.current = false;
      clearTimeout(kick);
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
      clearInterval(iv);
    };
  }, [recheck]);

  return { ...state, recheck };
}
