import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet, scopeStoreFor } from '../lib/roles.js';
import { useToast } from '../lib/toast.jsx';
import { Card, Field, inputCls, PageHeader, Skeleton } from '../components/ui.jsx';

const GLOBAL_KEYS = [
  ['min_order_value', 'Minimum order value (₹)'],
  ['delivery_charge', 'Delivery charge (₹)'],
  ['free_delivery_threshold', 'Free delivery above (₹)'],
  ['cod_enabled', 'COD enabled (true/false)'],
  ['reservation_ttl_minutes', 'Reservation TTL (minutes)'],
];

const BRAND_FIELDS = [
  ['brandName', 'Brand name'], ['tagline', 'Tagline'], ['logoUrl', 'Logo URL'],
  ['primaryColor', 'Primary colour'], ['secondaryColor', 'Secondary colour'],
  ['supportPhone', 'Support phone'], ['supportEmail', 'Support email'],
  ['websiteUrl', 'Website URL'], ['invoicePrefix', 'Invoice prefix'],
  ['gstin', 'GSTIN'], ['fssaiNumber', 'FSSAI number'], ['registeredAddress', 'Registered address'],
];

export default function SettingsPage() {
  const { user, stores, storeId, setStoreId } = useAuth();
  const { toast, error: toastError } = useToast();
  const isAdmin = isAllOutlet(user?.roles || []);
  const [tab, setTab] = useState(isAdmin ? 'global' : 'outlet');
  const [global, setGlobal] = useState(null);
  const [outlet, setOutlet] = useState(null);
  const [brand, setBrand] = useState({});
  const scopeStore = scopeStoreFor(user?.roles || [], storeId, stores);
  const [dirty, setDirty] = useState({});
  // Explicit loading flags — every fetch resolves them in `finally` so a
  // failed/hung call can never leave the page on a skeleton forever.
  const [loading, setLoading] = useState({ global: isAdmin, outlet: !!scopeStore, brand: isAdmin });

  useEffect(() => {
    let cancelled = false;
    const patch = (k, v) => { if (!cancelled) setLoading((l) => ({ ...l, [k]: v })); };
    setLoading((l) => ({ ...l, outlet: !!scopeStore }));

    if (isAdmin) {
      (async () => {
        try { setGlobal(await api('/admin/settings')); }
        catch (e) { toastError(e.message); setGlobal({}); }
        finally { patch('global', false); }
      })();
      (async () => {
        try { setBrand(await api('/admin/brand') || {}); }
        catch { setBrand({}); }
        finally { patch('brand', false); }
      })();
    }
    if (scopeStore) {
      (async () => {
        try { setOutlet(await api('/admin/settings', { params: { storeId: scopeStore } }) || {}); }
        catch { setOutlet({}); }
        finally { patch('outlet', false); }
      })();
    } else {
      patch('outlet', false);
    }
    return () => { cancelled = true; };
  }, [isAdmin, scopeStore]); // eslint-disable-line react-hooks/exhaustive-deps

  async function saveGlobal(e) {
    e.preventDefault();
    try {
      await api('/admin/settings', { method: 'PUT', body: dirty });
      toast('Settings saved');
      setDirty({});
      setGlobal(await api('/admin/settings'));
    } catch (err) { toastError(err.message); }
  }

  async function saveOutlet(e) {
    e.preventDefault();
    try {
      await api('/admin/settings', { method: 'PUT', params: { storeId: scopeStore }, body: dirty });
      toast('Outlet settings saved');
      setDirty({});
      setOutlet(await api('/admin/settings', { params: { storeId: scopeStore } }));
    } catch (err) { toastError(err.message); }
  }

  async function saveBrand(e) {
    e.preventDefault();
    try {
      await api('/admin/brand', { method: 'PUT', body: brand });
      toast('Brand saved');
    } catch (err) { toastError(err.message); }
  }

  const tabs = [
    ...(isAdmin ? ['global', 'brand'] : []),
    'outlet',
  ];

  return (
    <div>
      <PageHeader title="Settings" subtitle="Business rules and brand identity" />
      <div className="mb-4 flex gap-1.5">
        {tabs.map((t) => (
          <button key={t} onClick={() => setTab(t)}
            className={`rounded-full px-3 py-1 text-xs font-medium capitalize ${tab === t ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
            {t === 'global' ? 'Global business' : t === 'outlet' ? 'Outlet overrides' : 'Brand'}
          </button>
        ))}
      </div>

      {tab === 'global' && isAdmin && (
        <Card className="max-w-xl p-5">
          {loading.global ? <Skeleton className="h-40" /> : (
            <form onSubmit={saveGlobal} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {GLOBAL_KEYS.map(([k, label]) => (
                <Field key={k} label={label}>
                  <input className={inputCls()} defaultValue={global?.[k] ?? ''} key={k + (global?.[k] ?? '')}
                    onChange={(e) => setDirty({ ...dirty, [k]: e.target.value })} />
                </Field>
              ))}
              <div className="col-span-full">
                <button className="btn-primary" disabled={Object.keys(dirty).length === 0}>Save global settings</button>
              </div>
            </form>
          )}
        </Card>
      )}

      {tab === 'outlet' && (
        <Card className="max-w-xl p-5">
          <div className="mb-3">
            <Field label="Outlet" hint="Follows the outlet switcher at the top of the dashboard.">
              <select className={inputCls('!w-full sm:!w-64')} value={storeId ?? ''}
                onChange={(e) => setStoreId(e.target.value ? Number(e.target.value) : null)}>
                <option value="">Select outlet…</option>
                {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
          </div>
          {!scopeStore ? <p className="text-sm text-muted">Pick an outlet to edit its overrides.</p> : loading.outlet ? <Skeleton className="h-32" /> : (
            <form onSubmit={saveOutlet} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {[...GLOBAL_KEYS.map(([k]) => k), ...Object.keys(outlet || {}).filter((k) => !GLOBAL_KEYS.some(([g]) => g === k))].map((k) => (
                <Field key={k} label={k.replace(/_/g, ' ')}>
                  <input className={inputCls()} defaultValue={outlet?.[k] ?? ''} key={k + (outlet?.[k] ?? '')}
                    onChange={(e) => setDirty({ ...dirty, [k]: e.target.value })} />
                </Field>
              ))}
              {Object.keys(outlet || {}).length === 0 && <p className="col-span-full text-sm text-muted">No overrides — inherits global values.</p>}
              <div className="col-span-full">
                <button className="btn-primary" disabled={Object.keys(dirty).length === 0}>Save outlet overrides</button>
              </div>
            </form>
          )}
        </Card>
      )}

      {tab === 'brand' && isAdmin && (
        <Card className="max-w-xl p-5">
          {loading.brand ? <Skeleton className="h-40" /> : (
            <form onSubmit={saveBrand} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {BRAND_FIELDS.map(([k, label]) => (
                <Field key={k} label={label} className={k === 'registeredAddress' ? 'col-span-full' : ''}>
                  <input className={inputCls()} defaultValue={brand[k] ?? ''} key={k + (brand[k] ?? '')}
                    onChange={(e) => setBrand({ ...brand, [k]: e.target.value })} />
                </Field>
              ))}
              <div className="col-span-full">
                <button className="btn-primary">Save brand</button>
                <p className="mt-2 text-xs text-muted">GSTIN/FSSAI fields are informational until verification is complete.</p>
              </div>
            </form>
          )}
        </Card>
      )}
    </div>
  );
}
