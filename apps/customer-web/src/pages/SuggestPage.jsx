import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls } from '../components/ui.jsx';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

const CATEGORIES = ['VEGETABLES', 'FRUITS', 'FLOWERS', 'SPROUTS', 'MASALA_ITEMS', 'OTHER'];
const CAT_LABEL = { VEGETABLES: 'Vegetables', FRUITS: 'Fruits', FLOWERS: 'Flowers', SPROUTS: 'Sprouts', MASALA_ITEMS: 'Masala Items', OTHER: 'Other' };
const STATUS_TONE = { PENDING: 'bg-warning-soft text-warning', IN_REVIEW: 'bg-info-soft text-info', ACCEPTED: 'bg-success-soft text-success', REJECTED: 'bg-danger-soft text-danger' };

export default function SuggestPage() {
  const { isAuthed } = useAuth();
  const toast = useToast();
  const [form, setForm] = useState({ productName: '', category: 'VEGETABLES', brand: '', description: '' });
  const [items, setItems] = useState([]);
  const [busy, setBusy] = useState(false);

  const load = () => api('/product-suggestions', { params: { size: 20 } })
    .then((p) => setItems(p.content || [])).catch(() => {});
  useEffect(() => { if (isAuthed) load(); }, [isAuthed]);

  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      await api('/product-suggestions', { method: 'POST', body: form });
      toast.toast('Suggestion submitted — our team will review it');
      setForm({ productName: '', category: 'VEGETABLES', brand: '', description: '' });
      load();
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  if (!isAuthed) {
    return <div className="mx-auto max-w-sm py-16 text-center">
      <h1 className="text-xl font-bold">Suggest a product</h1>
      <Link to="/login?next=/profile/suggest-products" className="mt-4 inline-block rounded-md bg-brand px-5 py-2.5 font-semibold text-white">Sign in</Link>
    </div>;
  }

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-xl font-bold">Suggest a product</h1>
      <p className="mt-1 text-sm text-muted">Tell us what you'd like us to stock. Suggestions are reviewed by our team — nothing is added to the catalogue automatically.</p>

      <FadeIn className="mt-5 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs"><form onSubmit={submit} className="grid gap-4">
        <Field label="Product name *">
          <input required maxLength={200} className={inputCls} value={form.productName}
            onChange={(e) => setForm({ ...form, productName: e.target.value })} placeholder="e.g. Kiwi fruit" />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Category">
            <select className={inputCls} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
              {CATEGORIES.map((c) => <option key={c} value={c}>{CAT_LABEL[c]}</option>)}
            </select>
          </Field>
          <Field label="Brand (optional)">
            <input maxLength={100} className={inputCls} value={form.brand}
              onChange={(e) => setForm({ ...form, brand: e.target.value })} />
          </Field>
        </div>
        <Field label="Comments (optional)">
          <textarea rows={3} maxLength={1000} className={inputCls} value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            placeholder="Preferred variety, quantity, anything else…" />
        </Field>
        <button disabled={busy} className="rounded-md bg-brand px-5 py-2.5 font-semibold text-white disabled:opacity-50">
          {busy ? 'Submitting…' : 'Submit suggestion'}
        </button>
      </form></FadeIn>

      {items.length > 0 && (
        <div className="mt-8">
          <h2 className="text-sm font-semibold">Your suggestions</h2>
          <Stagger className="mt-3 space-y-2">
            {items.map((s) => (
              <StaggerItem key={s.id}>
              <div className="flex items-center justify-between rounded-xl border border-black/[0.06] bg-white px-4 py-3 shadow-xs">
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium">{s.productName}</p>
                  <p className="text-xs text-muted">{CAT_LABEL[s.category] || s.category}{s.brand ? ` · ${s.brand}` : ''}</p>
                </div>
                <span className={`ml-3 shrink-0 rounded-full px-2.5 py-1 text-[11px] font-semibold ${STATUS_TONE[s.status] || 'bg-neutral-soft text-neutral'}`}>
                  {s.status.replace('_', ' ')}
                </span>
              </div>
              </StaggerItem>
            ))}
          </Stagger>
        </div>
      )}
    </div>
  );
}
