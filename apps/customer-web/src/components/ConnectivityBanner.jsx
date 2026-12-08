import { useEffect, useState } from 'react';

import { useConnectivity } from '../lib/connectivity.js';

export function ConnectivityBanner() {
  const { online, checking, lastOk, cause, recheck } = useConnectivity();
  const [dismissed, setDismissed] = useState(false);

  useEffect(() => { if (online) setDismissed(false); }, [online]);

  if (online || dismissed) return null;

  return (
    <div className="border-b border-warning/40 bg-warning-soft px-4 py-2" role="alert">
      <div className="mx-auto flex max-w-[1280px] items-center justify-between gap-3 text-xs text-warning">
        <span>
          {checking
            ? 'Checking connection…'
            : cause === 'browser'
              ? 'You appear to be offline. Browsing may show saved data — checkout and changes need a connection.'
              : 'Can\'t reach the server right now — the site may be restarting. Browsing may show saved data; checkout needs a connection.'}
          {lastOk && !checking && (
            <span className="ml-1 text-muted">Last synced {new Date(lastOk).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}</span>
          )}
        </span>
        <span className="flex shrink-0 items-center gap-2">
          <button onClick={recheck} className="font-semibold underline">Retry</button>
          <button onClick={() => setDismissed(true)} aria-label="Dismiss" className="opacity-70 hover:opacity-100">✕</button>
        </span>
      </div>
    </div>
  );
}
