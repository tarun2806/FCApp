import { useCallback, useEffect, useRef, useState } from 'react';

import { API_BASE_URL } from '../constants/config.js';

const PROBE_INTERVAL_MS = 30_000;

/** Raw reachability probe — bypasses the read cache so offline is detected. */
async function probeApi() {
  try {
    const res = await fetch(`${API_BASE_URL}/brand`, {
      headers: { Accept: 'application/json' },
      cache: 'no-store',
    });
    return res.ok;
  } catch {
    return false;
  }
}

/**
 * useConnectivity() -> { online, checking, lastOk, recheck }
 * online=false when the browser reports offline OR the API probe fails.
 */
export function useConnectivity() {
  const [state, setState] = useState({ online: navigator.onLine !== false, checking: false, lastOk: null });
  const mounted = useRef(true);

  const recheck = useCallback(async () => {
    if (navigator.onLine === false) {
      setState((s) => ({ ...s, online: false, checking: false }));
      return false;
    }
    setState((s) => ({ ...s, checking: true }));
    const ok = await probeApi();
    if (mounted.current) {
      setState((s) => ({ ...s, online: ok, checking: false, lastOk: ok ? Date.now() : s.lastOk }));
    }
    return ok;
  }, []);

  useEffect(() => {
    mounted.current = true;
    const kick = setTimeout(recheck, 1500);
    const onOnline = () => recheck();
    const onOffline = () => setState((s) => ({ ...s, online: false }));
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
