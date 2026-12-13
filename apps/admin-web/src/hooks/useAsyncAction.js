import { useCallback, useRef, useState } from 'react';

/**
 * Wraps an async action with double-tap / concurrent-execution protection,
 * loading state, and captured error state.
 */
export function useAsyncAction(fn) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const inFlight = useRef(false);

  const run = useCallback(async (...args) => {
    if (inFlight.current) return undefined;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      return await fn(...args);
    } catch (e) {
      setError(e);
      throw e;
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }, [fn]);

  return { run, busy, error, clearError: () => setError(null) };
}
