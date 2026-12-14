import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet, scopeStoreFor } from '../lib/roles.js';
import { useToast } from '../lib/toast.jsx';
import { Card, Field, inputCls, PageHeader, Select, Skeleton } from '../components/ui.jsx';

const GLOBAL_FIELDS = [
  { key: 'min_order_value', label: 'Minimum order value (₹)', type: 'number', placeholder: '0', hint: 'Minimum subtotal required to checkout' },
  { key: 'delivery_charge', label: 'Delivery charge (₹)', type: 'number', placeholder: '30', hint: 'Standard fee when below free-delivery threshold' },
  { key: 'free_delivery_threshold', label: 'Free delivery above (₹)', type: 'number', placeholder: '499', hint: 'Powers the free-delivery bar in customer cart' },
  { key: 'reservation_ttl_minutes', label: 'Reservation TTL (minutes)', type: 'number', placeholder: '15', hint: 'How long stock is held during checkout' },
  { key: 'cod_enabled', label: 'Cash on Delivery (COD)', type: 'boolean', hint: 'Allow customers to pay cash on delivery' },
];
const GLOBAL_LABEL = Object.fromEntries(GLOBAL_FIELDS.map((f) => [f.key, f.label]));
const GLOBAL_META = Object.fromEntries(GLOBAL_FIELDS.map((f) => [f.key, f]));

const BRAND_FIELDS = [
  { key: 'brandName', label: 'Brand name', placeholder: 'Farmers2Customers' },
  { key: 'tagline', label: 'Tagline', placeholder: 'Fresh from Farmers to Your Home.' },
  { key: 'supportPhone', label: 'Support phone', placeholder: '+91 98765 43210' },
  { key: 'supportEmail', label: 'Support email', type: 'email', placeholder: 'support@farmers2customers.co.in' },
  { key: 'websiteUrl', label: 'Website URL', placeholder: 'https://farmers2customers.co.in' },
  { key: 'logoUrl', label: 'Logo URL', placeholder: 'https://…' },
  { key: 'primaryColor', label: 'Primary colour', type: 'color', placeholder: '#1b7a43' },
  { key: 'secondaryColor', label: 'Secondary colour', type: 'color', placeholder: '#fdf3e3' },
  { key: 'invoicePrefix', label: 'Invoice prefix', placeholder: 'F2C' },
  { key: 'gstin', label: 'GSTIN', placeholder: '29XXXXX0000X1ZX' },
  { key: 'fssaiNumber', label: 'FSSAI number', placeholder: '112XXXXXXXXXXX' },
  { key: 'registeredAddress', label: 'Registered address', placeholder: 'Street, Area, Bengaluru, Karnataka', full: true },
];

function SettingInput({ field, value, inherited, onChange }) {
  if (field?.type === 'boolean') {
    const val = value ?? '';
    return (
      <Select value={String(val)} onChange={(e) => onChange(e.target.value)}>
        {inherited !== undefined && <option value="">Inherit global ({String(inherited) === 'true' ? 'Enabled' : 'Disabled'})</option>}
        {inherited === undefined && <option value="">Not set</option>}
        <option value="true">Enabled</option>
        <option value="false">Disabled</option>
      </Select>
    );
  }
  return (
    <input
      className={inputCls()}
      type={field?.type === 'number' ? 'number' : 'text'}
      min={field?.type === 'number' ? '0' : undefined}
      step={field?.type === 'number' ? 'any' : undefined}
      placeholder={inherited != null && inherited !== '' ? `Global: ${inherited}` : (field?.placeholder || '')}
      value={value ?? ''}
      onChange={(e) => onChange(e.target.value)}
    />
  );
}

export default function SettingsPage() {
  const { user, stores, storeId, setStoreId } = useAuth();
  const { toast, error: toastError } = useToast();
  const isAdmin = isAllOutlet(user?.roles || []);
  const canMfa = (user?.roles || []).some((r) => r === 'SUPER_ADMIN' || r === 'BUSINESS_OWNER');
  const [tab, setTab] = useState(isAdmin ? 'global' : 'outlet');
  const [mfaStatus, setMfaStatus] = useState(null);
  const [mfaEnroll, setMfaEnroll] = useState(null);
  const [mfaCode, setMfaCode] = useState('');
  const [recoveryCodes, setRecoveryCodes] = useState(null);
  const [disableForm, setDisableForm] = useState({ password: '', code: '', useRecovery: false });
  const [mfaBusy, setMfaBusy] = useState(false);
  const [global, setGlobal] = useState(null);
  const [outlet, setOutlet] = useState(null);
  const [brand, setBrand] = useState({});
  const scopeStore = scopeStoreFor(user?.roles || [], storeId, stores);
  const [dirty, setDirty] = useState({});
  const [saving, setSaving] = useState(false);
  // Explicit loading flags — every fetch resolves them in `finally` so a
  // failed/hung call can never leave the page on a skeleton forever.
  const [loading, setLoading] = useState({ global: isAdmin, outlet: !!scopeStore, brand: isAdmin });

  useEffect(() => { setDirty({}); }, [tab, scopeStore]);

  useEffect(() => {
    let cancelled = false;
    const patch = (k, v) => { if (!cancelled) setLoading((l) => ({ ...l, [k]: v })); };
    setLoading((l) => ({ ...l, outlet: !!scopeStore }));

    if (canMfa) {
      api('/auth/staff/mfa/status').then(setMfaStatus).catch(() => {});
    }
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
    setSaving(true);
    try {
      await api('/admin/settings', { method: 'PUT', body: dirty });
      toast('Global settings saved');
      setDirty({});
      setGlobal(await api('/admin/settings'));
    } catch (err) { toastError(err.message); }
    finally { setSaving(false); }
  }

  async function saveOutlet(e) {
    e.preventDefault();
    setSaving(true);
    try {
      await api('/admin/settings', { method: 'PUT', params: { storeId: scopeStore }, body: dirty });
      toast('Outlet settings saved');
      setDirty({});
      setOutlet(await api('/admin/settings', { params: { storeId: scopeStore } }));
    } catch (err) { toastError(err.message); }
    finally { setSaving(false); }
  }

  async function saveBrand(e) {
    e.preventDefault();
    setSaving(true);
    try {
      await api('/admin/brand', { method: 'PUT', body: brand });
      toast('Brand saved');
    } catch (err) { toastError(err.message); }
    finally { setSaving(false); }
  }

  const tabs = [
    ...(isAdmin ? ['global', 'brand'] : []),
    'outlet',
    ...(canMfa ? ['security'] : []),
  ];

  async function startMfaEnroll() {
    setMfaBusy(true);
    try {
      const res = await api('/auth/staff/mfa/enroll', { method: 'POST' });
      setMfaEnroll(res);
      setRecoveryCodes(null);
      setMfaCode('');
    } catch (err) { toastError(err.message); }
    finally { setMfaBusy(false); }
  }

  async function confirmMfa(e) {
    e.preventDefault();
    setMfaBusy(true);
    try {
      const res = await api('/auth/staff/mfa/confirm', { method: 'POST', body: { code: mfaCode.trim() } });
      setRecoveryCodes(res.recoveryCodes || []);
      setMfaEnroll(null);
      setMfaCode('');
      api('/auth/staff/mfa/status').then(setMfaStatus).catch(() => {});
      toast('Two-factor authentication enabled');
    } catch (err) { toastError(err.message); }
    finally { setMfaBusy(false); }
  }

  async function disableMfa(e) {
    e.preventDefault();
    setMfaBusy(true);
    try {
      await api('/auth/staff/mfa/disable', {
        method: 'POST',
        body: {
          password: disableForm.password,
          ...(disableForm.useRecovery
            ? { recoveryCode: disableForm.code.trim() }
            : { code: disableForm.code.trim() }),
        },
      });
      setDisableForm({ password: '', code: '', useRecovery: false });
      setRecoveryCodes(null);
      api('/auth/staff/mfa/status').then(setMfaStatus).catch(() => {});
      toast('Two-factor authentication disabled');
    } catch (err) { toastError(err.message); }
    finally { setMfaBusy(false); }
  }

  const outletKeys = [
    ...GLOBAL_FIELDS.map((f) => f.key),
    ...Object.keys(outlet || {}).filter((k) => !GLOBAL_META[k]),
  ];

  return (
    <div>
      <PageHeader title="Settings" subtitle="Business rules, outlet overrides, and storefront brand identity" />
      <div className="mb-5 flex gap-1.5">
        {tabs.map((t) => (
          <button key={t} onClick={() => setTab(t)}
            className={`rounded-full px-3.5 py-1.5 text-xs font-semibold transition ${tab === t ? 'bg-brand text-white shadow-xs' : 'bg-white text-ink-soft ring-1 ring-line hover:text-ink'}`}>
            {t === 'global' ? 'Global business' : t === 'outlet' ? 'Outlet overrides' : t === 'security' ? 'Security & MFA' : 'Brand'}
          </button>
        ))}
      </div>

      {tab === 'global' && isAdmin && (
        <Card className="max-w-3xl p-6">
          <div className="mb-4 border-b border-line pb-3">
            <h2 className="text-base font-semibold text-ink">Global business defaults</h2>
            <p className="mt-0.5 text-xs text-muted">Applied across all outlets unless overridden per outlet.</p>
          </div>
          {loading.global ? <Skeleton className="h-44" /> : (
            <form onSubmit={saveGlobal} className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              {GLOBAL_FIELDS.map((f) => (
                <Field key={f.key} label={f.label} hint={f.hint}>
                  <SettingInput
                    field={f}
                    value={f.key in dirty ? dirty[f.key] : (global?.[f.key] ?? '')}
                    onChange={(val) => setDirty((d) => ({ ...d, [f.key]: val }))}
                  />
                </Field>
              ))}
              <div className="col-span-full flex items-center gap-3 pt-2">
                <button className="btn-primary" disabled={saving || Object.keys(dirty).length === 0}>
                  {saving ? 'Saving…' : 'Save global settings'}
                </button>
                {Object.keys(dirty).length > 0 && (
                  <button type="button" className="btn-secondary" onClick={() => setDirty({})}>Discard</button>
                )}
              </div>
            </form>
          )}
        </Card>
      )}

      {tab === 'outlet' && (
        <Card className="max-w-3xl p-6">
          <div className="mb-4 border-b border-line pb-3">
            <h2 className="text-base font-semibold text-ink">Outlet overrides</h2>
            <p className="mt-0.5 text-xs text-muted">Override delivery fees, minimum order, or COD for a specific outlet.</p>
          </div>
          <div className="mb-4">
            <Field label="Outlet" hint="Follows the outlet switcher at the top of the dashboard.">
              <Select className="!w-full sm:!w-72" value={storeId ?? ''}
                onChange={(e) => setStoreId(e.target.value ? Number(e.target.value) : null)}>
                <option value="">Select outlet…</option>
                {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </Select>
            </Field>
          </div>
          {!scopeStore ? <p className="text-sm text-muted">Pick an outlet to edit its overrides.</p> : loading.outlet ? <Skeleton className="h-36" /> : (
            <form onSubmit={saveOutlet} className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              {outletKeys.map((k) => {
                const meta = GLOBAL_META[k] || { key: k, label: GLOBAL_LABEL[k] || k.replace(/_/g, ' ') };
                return (
                  <Field key={k} label={meta.label} hint={meta.hint}>
                    <SettingInput
                      field={meta}
                      value={k in dirty ? dirty[k] : (outlet?.[k] ?? '')}
                      inherited={global?.[k] ?? ''}
                      onChange={(val) => setDirty((d) => ({ ...d, [k]: val }))}
                    />
                  </Field>
                );
              })}
              {Object.keys(outlet || {}).length === 0 && (
                <p className="col-span-full text-xs text-muted">No overrides set yet — this outlet currently inherits all global values.</p>
              )}
              <div className="col-span-full flex items-center gap-3 pt-2">
                <button className="btn-primary" disabled={saving || Object.keys(dirty).length === 0}>
                  {saving ? 'Saving…' : 'Save outlet overrides'}
                </button>
                {Object.keys(dirty).length > 0 && (
                  <button type="button" className="btn-secondary" onClick={() => setDirty({})}>Discard</button>
                )}
              </div>
            </form>
          )}
        </Card>
      )}

      {tab === 'brand' && isAdmin && (
        <Card className="max-w-3xl p-6">
          <div className="mb-4 border-b border-line pb-3">
            <h2 className="text-base font-semibold text-ink">Storefront brand identity</h2>
            <p className="mt-0.5 text-xs text-muted">Shown in the customer website header, footer, and order invoices.</p>
          </div>
          {loading.brand ? <Skeleton className="h-44" /> : (
            <form onSubmit={saveBrand} className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              {BRAND_FIELDS.map((f) => (
                <Field key={f.key} label={f.label} className={f.full ? 'col-span-full' : ''}>
                  {f.type === 'color' ? (
                    <div className="flex items-center gap-2">
                      <input
                        type="color"
                        value={/^#[0-9a-fA-F]{6}$/.test(brand[f.key] || '') ? brand[f.key] : f.placeholder}
                        onChange={(e) => setBrand({ ...brand, [f.key]: e.target.value })}
                        className="h-10 w-12 shrink-0 cursor-pointer rounded-md border border-line bg-white p-1"
                        aria-label={`${f.label} picker`}
                      />
                      <input
                        className={inputCls()}
                        placeholder={f.placeholder}
                        value={brand[f.key] ?? ''}
                        onChange={(e) => setBrand({ ...brand, [f.key]: e.target.value })}
                      />
                    </div>
                  ) : (
                    <input
                      className={inputCls()}
                      type={f.type || 'text'}
                      placeholder={f.placeholder}
                      value={brand[f.key] ?? ''}
                      onChange={(e) => setBrand({ ...brand, [f.key]: e.target.value })}
                    />
                  )}
                </Field>
              ))}
              <div className="col-span-full pt-2">
                <button className="btn-primary" disabled={saving}>{saving ? 'Saving…' : 'Save brand'}</button>
                <p className="mt-2 text-xs text-muted">GSTIN and FSSAI fields are informational until business verification is complete.</p>
              </div>
            </form>
          )}
        </Card>
      )}

      {tab === 'security' && canMfa && (
        <Card className="max-w-3xl space-y-6 p-6">
          <div className="border-b border-line pb-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-semibold text-ink">Two-Factor Authentication (TOTP)</h2>
              {mfaStatus && (
                <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${mfaStatus.mfaEnabled ? 'bg-brand-soft text-brand-dark' : 'bg-accent-soft text-warning'}`}>
                  {mfaStatus.mfaEnabled ? `Enabled (${mfaStatus.remainingRecoveryCodes} recovery codes left)` : 'Not enabled'}
                </span>
              )}
            </div>
            <p className="mt-0.5 text-xs text-muted">
              Protect SUPER_ADMIN and BUSINESS_OWNER accounts with an authenticator app and single-use recovery codes.
            </p>
          </div>

          {!mfaEnroll && !recoveryCodes && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-canvas p-4">
              <div>
                <p className="text-sm font-semibold text-ink">Authenticator app setup</p>
                <p className="text-xs text-muted">Generate a TOTP secret and 8 single-use recovery codes.</p>
              </div>
              <button type="button" className="btn-primary" disabled={mfaBusy} onClick={startMfaEnroll}>
                {mfaBusy ? 'Generating…' : 'Set up / Rotate TOTP'}
              </button>
            </div>
          )}

          {mfaEnroll && (
            <form onSubmit={confirmMfa} className="space-y-4 rounded-lg border border-line p-4">
              <p className="text-sm font-semibold text-ink">1. Add secret to your authenticator app</p>
              <div className="rounded-md bg-canvas p-3 text-xs">
                <p className="font-medium text-muted">Manual Base32 Secret</p>
                <p className="mt-1 select-all font-mono text-sm font-bold text-ink">{mfaEnroll.secret}</p>
                <p className="mt-2 font-medium text-muted">Provisioning URI (otpauth)</p>
                <p className="mt-0.5 break-all select-all font-mono text-[11px] text-ink-soft">{mfaEnroll.otpauthUri}</p>
              </div>
              <Field label="2. Enter 6-digit verification code">
                <input
                  required
                  className={inputCls()}
                  placeholder="000000"
                  value={mfaCode}
                  onChange={(e) => setMfaCode(e.target.value)}
                />
              </Field>
              <div className="flex gap-2">
                <button type="submit" className="btn-primary" disabled={mfaBusy}>
                  {mfaBusy ? 'Confirming…' : 'Confirm & Enable MFA'}
                </button>
                <button type="button" className="btn-secondary" onClick={() => setMfaEnroll(null)}>Cancel</button>
              </div>
            </form>
          )}

          {recoveryCodes && (
            <div className="space-y-3 rounded-lg border border-brand/30 bg-brand-soft/40 p-4">
              <p className="text-sm font-semibold text-brand-dark">Save your single-use recovery codes</p>
              <p className="text-xs text-ink-soft">Each code can be used once if you lose access to your authenticator app. Store them safely now — they will not be shown again.</p>
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                {recoveryCodes.map((c) => (
                  <code key={c} className="rounded bg-white px-2.5 py-1.5 text-center font-mono text-xs font-semibold text-ink ring-1 ring-line">
                    {c}
                  </code>
                ))}
              </div>
            </div>
          )}

          <form onSubmit={disableMfa} className="space-y-3 border-t border-line pt-4">
            <h3 className="text-sm font-semibold text-ink">Disable Two-Factor Authentication</h3>
            <p className="text-xs text-muted">Requires your current password and a valid authenticator code.</p>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Current password">
                <input type="password" required className={inputCls()} value={disableForm.password}
                  onChange={(e) => setDisableForm({ ...disableForm, password: e.target.value })} />
              </Field>
              <Field label={disableForm.useRecovery ? 'Recovery code' : 'Authenticator code'}>
                <input type="text" required placeholder={disableForm.useRecovery ? 'XXXXX-XXXXX' : '000000'} className={inputCls()} value={disableForm.code}
                  onChange={(e) => setDisableForm({ ...disableForm, code: e.target.value })} />
              </Field>
            </div>
            <div className="flex flex-wrap items-center gap-3">
              <button type="submit" className="btn-secondary" disabled={mfaBusy}>
                {mfaBusy ? 'Disabling…' : 'Disable MFA'}
              </button>
              <button type="button" className="text-xs font-medium text-brand hover:underline"
                onClick={() => setDisableForm((f) => ({ ...f, useRecovery: !f.useRecovery, code: '' }))}>
                {disableForm.useRecovery ? 'Use authenticator code instead' : 'Use a recovery code instead'}
              </button>
            </div>
          </form>
        </Card>
      )}
    </div>
  );
}
