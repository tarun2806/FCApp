import { useCallback, useEffect, useRef, useState } from 'react';
import { AppState } from 'react-native';

import { api } from './api';

const PROBE_INTERVAL_MS = 30_000;

async function probeApi() {
  try {
    await api('/categories', { params: { size: 1 }, auth: false, noCache: true });
    return true;
  } catch {
    return false;
  }
}

/** useConnectivity() -> { online, checking, lastOk, recheck } — AppState-aware. */
export function useConnectivity() {
  const [state, setState] = useState({ online: true, checking: false, lastOk: null });
  const mounted = useRef(true);

  const recheck = useCallback(async () => {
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
    const iv = setInterval(recheck, PROBE_INTERVAL_MS);
    const sub = AppState.addEventListener('change', (s) => { if (s === 'active') recheck(); });
    return () => {
      mounted.current = false;
      clearTimeout(kick);
      clearInterval(iv);
      sub.remove();
    };
  }, [recheck]);

  return { ...state, recheck };
}
