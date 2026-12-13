import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { money } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

const EMPTY = {
  code: '', description: '', discountType: 'PERCENT', discountValue: '', maxDiscount: '',
  minOrderValue: '', usageLimit: '', perUserLimit: '', storeId: '', startsAt: '', endsAt: '', isActive: true,
};

export default function CouponsPage() {
  const { toast, error: toastError } = useToast();
  const { stores } = useAuth();
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  function load(p = page.number) {
    setErr(null);
    api('/admin/coupons', { params: { page: p, size: 20 } })
      .then((res) => {
        setData(res.content || []);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => { setErr(e.message); toastError(e.message); });
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => load(0), []);

  function openNew() { setEditing('new'); setForm(EMPTY); }
  function openEdit(c) {
    setEditing(c);
    setForm({
      code: c.code, description: c.description || '', discountType: c.discountType,
      discountValue: c.discountValue ?? '', maxDiscount: c.maxDiscount ?? '',
      minOrderValue: c.minOrderValue ?? '', usageLimit: c.usageLimit ?? '',
      perUserLimit: c.perUserLimit ?? '', storeId: c.storeId ?? '',
      startsAt: c.startsAt ? c.startsAt.slice(0, 16) : '', endsAt: c.endsAt ? c.endsAt.slice(0, 16) : '',
      isActive: c.active,
    });
  }

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    const num = (v) => (v === '' || v == null ? null : Number(v));
    const body = {
      code: form.code.trim().toUpperCase(),
      description: form.description || null,
      discountType: form.discountType,
      discountValue: Number(form.discountValue),
      maxDiscount: num(form.maxDiscount),
      minOrderValue: num(form.minOrderValue),
      usageLimit: num(form.usageLimit),
      perUserLimit: num(form.perUserLimit),
      storeId: num(form.storeId),
      startsAt: form.startsAt ? new Date(form.startsAt).toISOString() : null,
      endsAt: form.endsAt ? new Date(form.endsAt).toISOString() : null,
      isActive: form.isActive,
    };
    try {
      if (editing === 'new') {
        await api('/admin/coupons', { method: 'POST', body });
        toast('Coupon created');
      } else {
        await api(`/admin/coupons/${editing.id}`, { method: 'PUT', body });
        toast('Coupon updated');
      }
      setEditing(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader title="Coupons" subtitle="Discount codes for checkout" actions={<button className="btn-primary" onClick={openNew}>New coupon</button>} />
      {err ? <ErrorState message={err} onRetry={() => load(0)} /> : !data ? <Skeleton className="h-96" /> : data.length === 0 ? (
        <EmptyState title="No coupons" hint="Create a discount code to offer promotions at checkout." action={<button className="btn-primary" onClick={openNew}>New coupon</button>} />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[760px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Code</th>
                <th className="px-4 py-2.5 font-medium">Type</th>
                <th className="px-4 py-2.5 font-medium text-right">Value</th>
                <th className="px-4 py-2.5 font-medium text-right">Min order</th>
                <th className="px-4 py-2.5 font-medium">Window</th>
                <th className="px-4 py-2.5 font-medium">Applies to</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {data.map((c) => (
                <tr key={c.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5 font-mono font-medium">{c.code}</td>
                  <td className="px-4 py-2.5">{c.discountType}</td>
                  <td className="px-4 py-2.5 text-right font-tabular">
                    {c.discountType === 'PERCENT' ? `${c.discountValue}%` : c.discountType === 'FREE_DELIVERY' ? 'Free delivery' : money(c.discountValue)}
                    {c.maxDiscount ? <span className="block text-xs text-muted">max {money(c.maxDiscount)}</span> : null}
                  </td>
                  <td className="px-4 py-2.5 text-right font-tabular">{c.minOrderValue ? money(c.minOrderValue) : '—'}</td>
                  <td className="px-4 py-2.5 text-xs text-ink-soft">
                    {c.startsAt ? new Date(c.startsAt).toLocaleDateString('en-IN') : '…'} → {c.endsAt ? new Date(c.endsAt).toLocaleDateString('en-IN') : 'open'}
                  </td>
                  <td className="px-4 py-2.5 text-xs text-ink-soft">
                    {c.storeId ? (stores.find((s) => s.id === c.storeId)?.name || `Outlet ${c.storeId}`) : 'All outlets'}
                  </td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(c.active ? 'ACTIVE' : 'INACTIVE')}>{c.active ? 'Active' : 'Inactive'}</Badge></td>
                  <td className="px-4 py-2.5 text-right"><button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openEdit(c)}>Edit</button></td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page.number} totalPages={page.totalPages} onPage={load} />
        </Card>
      )}

      <Modal open={!!editing} onClose={() => setEditing(null)} title={editing === 'new' ? 'New coupon' : `Edit ${editing?.code || ''}`} wide>
        <form onSubmit={save} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Code"><input required className={inputCls()} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} /></Field>
          <Field label="Type">
            <select className={inputCls()} value={form.discountType} onChange={(e) => setForm({ ...form, discountType: e.target.value })}>
              <option value="PERCENT">Percent</option>
              <option value="FLAT">Flat amount</option>
              <option value="FREE_DELIVERY">Free delivery</option>
            </select>
          </Field>
          <Field label={form.discountType === 'PERCENT' ? 'Percent (1–100)' : 'Amount (₹)'}>
            <input type="number" step="0.01" min="0" required className={inputCls()} value={form.discountValue} onChange={(e) => setForm({ ...form, discountValue: e.target.value })} />
          </Field>
          <Field label="Max discount (₹)"><input type="number" step="0.01" min="0" className={inputCls()} value={form.maxDiscount} onChange={(e) => setForm({ ...form, maxDiscount: e.target.value })} /></Field>
          <Field label="Min order value (₹)"><input type="number" step="0.01" min="0" className={inputCls()} value={form.minOrderValue} onChange={(e) => setForm({ ...form, minOrderValue: e.target.value })} /></Field>
          <Field label="Applies to" hint="Blank = all outlets">
            <select className={inputCls()} value={form.storeId ?? ''} onChange={(e) => setForm({ ...form, storeId: e.target.value })}>
              <option value="">All outlets</option>
              {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </Field>
          <Field label="Usage limit"><input type="number" min="1" className={inputCls()} value={form.usageLimit} onChange={(e) => setForm({ ...form, usageLimit: e.target.value })} /></Field>
          <Field label="Per-user limit"><input type="number" min="1" className={inputCls()} value={form.perUserLimit} onChange={(e) => setForm({ ...form, perUserLimit: e.target.value })} /></Field>
          <Field label="Starts at"><input type="datetime-local" className={inputCls()} value={form.startsAt} onChange={(e) => setForm({ ...form, startsAt: e.target.value })} /></Field>
          <Field label="Ends at"><input type="datetime-local" className={inputCls()} value={form.endsAt} onChange={(e) => setForm({ ...form, endsAt: e.target.value })} /></Field>
          <Field label="Description" className="col-span-full"><input className={inputCls()} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></Field>
          <label className="col-span-full flex items-center gap-2 text-sm">
            <input type="checkbox" checked={form.isActive} onChange={(e) => setForm({ ...form, isActive: e.target.checked })} /> Active
          </label>
          <div className="col-span-full flex justify-end gap-2 pt-1">
            <button type="button" className="btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save coupon'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
