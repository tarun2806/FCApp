import { useEffect, useState } from 'react';

import { useConnectivity } from '../lib/connectivity.js';

export function ConnectivityBanner() {
  const { online, checking, lastOk, recheck } = useConnectivity();
  const [dismissed, setDismissed] = useState(false);

  useEffect(() => { if (online) setDismissed(false); }, [online]);

  if (online || dismissed) return null;

  return (
    <div className="border-b border-warning/40 bg-warning-soft px-4 py-2 sm:px-6" role="alert">
      <div className="flex items-center justify-between gap-3 text-xs text-warning">
        <span>
          {checking
            ? 'Checking connection to the server…'
            : 'Offline — showing the last synced data. Changes are unavailable until you reconnect.'}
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
