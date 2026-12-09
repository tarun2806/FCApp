import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, inputCls, Skeleton } from '../components/ui.jsx';
import { money, qty, variantLabel } from '../lib/format.js';
import { FadeIn } from '../components/animate.jsx';

const ACTION_LABEL = {
  RETAINED: 'Kept', UNAVAILABLE: 'Unavailable', QTY_REDUCED: 'Quantity reduced',
  REPRICED: 'Price changed', REMOVED: 'Removed',
};
const ACTION_TONE = {
  RETAINED: 'bg-success-soft text-success', UNAVAILABLE: 'bg-danger-soft text-danger',
  QTY_REDUCED: 'bg-warning-soft text-warning', REPRICED: 'bg-info-soft text-info',
  REMOVED: 'bg-danger-soft text-danger',
};

export default function MigrationPage() {
  const { isAuthed, ready } = useAuth();
  const { cart, refresh, removeItem } = useCart();
  const toast = useToast();
  const navigate = useNavigate();

  const [addresses, setAddresses] = useState([]);
  const [stores, setStores] = useState([]);
  const [target, setTarget] = useState({ type: 'address', id: '' });
  const [preview, setPreview] = useState(null);
  const [state, setState] = useState('idle'); // idle | loading | ready | error
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const loadOptions = useCallback(() => {
    api('/addresses').then((r) => setAddresses(r?.content || r || [])).catch(() => {});
    api('/stores', { auth: false }).then((r) => setStores(Array.isArray(r) ? r : r?.content || [])).catch(() => {});
  }, []);
  useEffect(() => { if (ready && isAuthed) loadOptions(); }, [ready, isAuthed, loadOptions]);

  const runPreview = async () => {
    if (!target.id) { toast.error('Choose a delivery address or outlet first'); return; }
    setState('loading'); setError(null); setPreview(null);
    try {
      const body = target.type === 'address' ? { addressId: Number(target.id) } : { storeId: Number(target.id) };
      const p = await api('/cart/migration/preview', { method: 'POST', body });
      setPreview(p); setState('ready');
    } catch (e) { setError(e); setState('error'); }
  };

  const removeFlagged = async () => {
    const flagged = (preview?.items || []).filter((i) => i.action === 'UNAVAILABLE' || i.action === 'REMOVED');
    for (const i of flagged) {
      if (i.variantId == null) continue;
      try { await removeItem(i.variantId, { productId: i.productId, name: i.productName }); } catch { /* item may already be gone */ }
    }
    await refresh();
  };

  const confirm = async () => {
    if (!preview?.migrationId) return;
    setBusy(true);
    try {
      if (preview.requiresItemRemoval) await removeFlagged();
      await api('/cart/migration/confirm', { method: 'POST', body: { migrationId: preview.migrationId }, idemKey: newIdempotencyKey() });
      await refresh();
      toast.toast('Cart updated for your new outlet');
      navigate('/checkout');
    } catch (e) {
      if (e.status === 409) { toast.error('This preview expired — please review again.'); setPreview(null); setState('idle'); }
      else toast.error(e.message);
    } finally { setBusy(false); }
  };

  const cancel = async () => {
    setBusy(true);
    try {
      if (preview?.migrationId) await api('/cart/migration/cancel', { method: 'POST', body: { migrationId: preview.migrationId } });
    } catch { /* best effort */ }
    finally { setBusy(false); navigate('/cart'); }
  };

  if (!ready) return null;
  if (!isAuthed) return <EmptyState title="Sign in to review cart changes" action={<Link to="/login?next=/cart/migration" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  if (!cart?.items?.length) {
    return <EmptyState title="Your cart is empty" body="Nothing needs migrating." action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Browse products</Link>} />;
  }

  const needsRemoval = preview?.requiresItemRemoval;

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-xl font-bold">Review cart changes</h1>
      <p className="mt-1 text-sm text-ink-soft">
        Your cart is priced for <strong>{cart.storeName || 'the current outlet'}</strong>. Choose a different delivery address or outlet to see what changes before anything is applied.
      </p>

      <div className="mt-4 flex flex-col gap-3 rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs sm:flex-row sm:items-end">
        <label className="flex-1 text-sm">
          <span className="mb-1 block font-medium">Migrate to</span>
          <select className={inputCls} value={`${target.type}:${target.id}`}
            onChange={(e) => {
              const [type, id] = e.target.value.split(':');
              setTarget({ type, id });
            }}>
            <option value=":">Select…</option>
            <optgroup label="Saved addresses">
              {addresses.map((a) => <option key={`a${a.id}`} value={`address:${a.id}`}>{a.label || 'Address'} — {[a.area, a.city, a.pincode].filter(Boolean).join(', ')}</option>)}
            </optgroup>
            <optgroup label="Outlets">
              {stores.filter((s) => String(s.id ?? s.storeId) !== String(cart.storeId)).map((s) => {
                const sid = s.id ?? s.storeId;
                return <option key={`s${sid}`} value={`store:${sid}`}>{s.name}{s.area ? ` (${s.area})` : ''}</option>;
              })}
            </optgroup>
          </select>
        </label>
        <button onClick={runPreview} disabled={!target.id || state === 'loading'}
          className="h-11 rounded-md bg-brand px-5 text-sm font-semibold text-white disabled:opacity-50">
          {state === 'loading' ? 'Checking…' : 'Preview changes'}
        </button>
      </div>

      {state === 'error' && <div className="mt-4"><ErrorCard error={error} onRetry={runPreview} /></div>}
      {state === 'loading' && <div className="mt-4 space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-14" />)}</div>}

      {preview && (
        <FadeIn className="mt-5 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <p className="text-sm">
            <strong>{preview.fromStore?.name || 'Current outlet'}</strong> → <strong>{preview.toStore?.name || 'new outlet'}</strong>
            {preview.expiresAt && <span className="ml-2 text-xs text-muted">preview expires {new Date(preview.expiresAt).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}</span>}
          </p>

          <ul className="mt-3 divide-y divide-line text-sm">
            {(preview.items || []).map((i) => (
              <li key={i.variantId ?? i.productName} className="flex items-center justify-between gap-3 py-2">
                <div className="min-w-0">
                  <p className="truncate font-medium">{i.productName}{i.variantName ? ` · ${variantLabel(i.variantName, i.unit)}` : ''}</p>
                  <p className="text-xs text-muted">
                    {i.action === 'REPRICED' && `₹${money(i.oldUnitPrice)} → ₹${money(i.newUnitPrice)}`}
                    {i.action === 'QTY_REDUCED' && `qty ${qty(i.oldQuantity)} → ${qty(i.newQuantity)}`}
                    {i.reason ? ` · ${String(i.reason).replace(/_/g, ' ')}` : ''}
                  </p>
                </div>
                <span className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-semibold ${ACTION_TONE[i.action] || 'bg-neutral-soft text-neutral'}`}>
                  {ACTION_LABEL[i.action] || i.action}
                </span>
              </li>
            ))}
          </ul>

          <div className="mt-3 space-y-1 border-t border-line pt-3 text-sm">
            <div className="flex justify-between"><span className="text-ink-soft">Old total</span><span className="font-tabular">{money(preview.totals?.oldGrandTotal)}</span></div>
            <div className="flex justify-between"><span className="text-ink-soft">New total</span><span className="font-tabular font-semibold">{money(preview.totals?.newGrandTotal)}</span></div>
            {preview.totals?.deliveryFee && (
              <div className="flex justify-between text-xs text-muted">
                <span>Delivery fee</span>
                <span className="font-tabular">{money(preview.totals.deliveryFee.old)} → {money(preview.totals.deliveryFee.new)}</span>
              </div>
            )}
          </div>

          {needsRemoval && (
            <p className="mt-3 rounded-md bg-warning-soft px-3 py-2 text-xs text-warning">
              Some items aren't available at the new outlet. Confirming will remove the flagged items from your cart — nothing is removed silently.
            </p>
          )}

          <div className="mt-4 flex gap-3">
            <button onClick={confirm} disabled={busy}
              className="h-11 flex-1 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
              {busy ? 'Applying…' : needsRemoval ? 'Remove unavailable & apply' : 'Apply changes'}
            </button>
            <button onClick={cancel} disabled={busy} className="h-11 rounded-md border border-line px-5 text-sm font-semibold disabled:opacity-50">
              Keep current cart
            </button>
          </div>
        </FadeIn>
      )}
    </div>
  );
}

