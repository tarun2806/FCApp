import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { ErrorCard } from '../components/ui.jsx';
import { FadeIn } from '../components/animate.jsx';

const GROUPS = [
  { title: 'Order & delivery', note: 'Essential service messages — recommended on', keys: [
    ['orderUpdates', 'Order updates'], ['deliveryUpdates', 'Delivery updates'],
  ]},
  { title: 'Payments & refunds', keys: [
    ['paymentUpdates', 'Payment updates'], ['refundUpdates', 'Refund updates'],
  ]},
  { title: 'Offers & news (optional)', note: 'Marketing messages — off by default', keys: [
    ['promotions', 'Promotions & offers'], ['newProducts', 'New products'],
    ['announcements', 'General announcements'],
  ]},
];

const LABEL = Object.fromEntries(GROUPS.flatMap((g) => g.keys));

export default function NotificationPrefsPage() {
  const { isAuthed } = useAuth();
  const toast = useToast();
  const [prefs, setPrefs] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    if (!isAuthed) return;
    setError(null);
    api('/users/me/notification-preferences').then(setPrefs).catch((e) => setError(e));
  }, [isAuthed]);

  useEffect(() => {
    load();
  }, [load]);

  const save = async () => {
    setBusy(true);
    try {
      const res = await api('/users/me/notification-preferences', { method: 'PATCH', body: prefs });
      setPrefs(res);
      toast.toast('Notification preferences saved');
    } catch (e) { toast.error(e.message); }
    finally { setBusy(false); }
  };

  if (!isAuthed) {
    return <div className="mx-auto max-w-sm py-16 text-center">
      <h1 className="text-xl font-bold">Notification preferences</h1>
      <Link to="/login?next=/profile/notifications" className="mt-4 inline-block rounded-md bg-brand px-5 py-2.5 font-semibold text-white">Sign in</Link>
    </div>;
  }
  if (error) return <div className="mx-auto max-w-2xl"><ErrorCard error={error} onRetry={load} /></div>;
  if (!prefs) return <div className="mx-auto max-w-2xl animate-pulse space-y-3"><div className="h-8 w-48 rounded bg-line" /><div className="h-40 rounded bg-line" /></div>;

  const toggle = (k) => setPrefs({ ...prefs, [k]: !prefs[k] });

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-xl font-bold">Notification preferences</h1>
      <p className="mt-1 text-sm text-muted">Choose what we send you. Essential order and security messages can't be switched off.</p>

      <div className="mt-5 space-y-5">
        {GROUPS.map((g) => (
          <FadeIn key={g.title} className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
            <section>
            <h2 className="text-sm font-semibold">{g.title}</h2>
            {g.note && <p className="mt-0.5 text-xs text-muted">{g.note}</p>}
            <div className="mt-3 space-y-3">
              {g.keys.map(([k, label]) => (
                <label key={k} className="flex cursor-pointer items-center justify-between">
                  <span className="text-sm">{label}</span>
                  <input type="checkbox" checked={!!prefs[k]} onChange={() => toggle(k)}
                    className="h-5 w-5 accent-[#1b7a43]" />
                </label>
              ))}
            </div>
            </section>
          </FadeIn>
        ))}
      </div>

      <button onClick={save} disabled={busy}
        className="mt-6 rounded-md bg-brand px-6 py-2.5 font-semibold text-white disabled:opacity-50">
        {busy ? 'Saving…' : 'Save preferences'}
      </button>
    </div>
  );
}
