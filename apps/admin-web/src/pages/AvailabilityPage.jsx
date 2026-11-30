import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

export default function AvailabilityPage() {
  const { storeId, stores } = useAuth();
  const { toast, error: toastError } = useToast();
  const [q, setQ] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [pricing, setPricing] = useState(null); // { product, variant }
  const [priceForm, setPriceForm] = useState({ sellingPrice: '', mrp: '' });
  const [busy, setBusy] = useState(false);

  function load(p = page.number) {
    if (!storeId) return;
    setErr(null);
    api(`/admin/stores/${storeId}/products`, { params: { page: p, size: 20 } })
      .then((res) => {
        setData(res.content || []);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { setData(null); load(0); }, [storeId]);

  const filtered = (data || []).filter((p) =>
    !q || p.name?.toLowerCase().includes(q.toLowerCase()) || p.sku?.toLowerCase().includes(q.toLowerCase()));

  async function toggle(p) {
    try {
      await api(`/admin/stores/${storeId}/products/${p.productId}/availability`, {
        method: 'PUT', body: { available: !p.offered },
      });
      toast(p.offered ? 'Product hidden at outlet' : 'Product offered at outlet');
      load();
    } catch (e) { toastError(e.message); }
  }

  function openPrice(p, v) {
    setPricing({ product: p, variant: v });
    setPriceForm({ sellingPrice: v.unitPrice ?? '', mrp: v.mrp ?? '' });
  }

  async function savePrice(e) {
    e.preventDefault();
    setBusy(true);
    const { product, variant } = pricing;
    const variantId = variant.variantId ?? 0;
    try {
      await api(`/admin/stores/${storeId}/variants/${variantId}/price`, {
        method: 'PUT',
        params: variantId === 0 ? { productId: product.productId } : {},
        body: {
          sellingPrice: Number(priceForm.sellingPrice),
          mrp: priceForm.mrp === '' ? null : Number(priceForm.mrp),
        },
      });
      toast('Price updated');
      setPricing(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  if (!storeId) {
    return <EmptyState title="Select an outlet" hint="Choose an outlet from the switcher above to manage its catalogue." />;
  }

  return (
    <div>
      <PageHeader
        title="Outlet availability"
        subtitle={stores.find((s) => s.id === storeId)?.name || `Outlet ${storeId}`}
        actions={<input className={inputCls('!w-full sm:!w-56')} placeholder="Filter by name or SKU" value={q} onChange={(e) => setQ(e.target.value)} />}
      />
      {err ? <ErrorState message={err} onRetry={() => load()} /> : !data ? <Skeleton className="h-96" /> : filtered.length === 0 ? (
        <EmptyState title="No products offered" hint="Enable products from the catalogue to sell them at this outlet." />
      ) : (
        <div className="space-y-3">
          {filtered.map((p) => (
            <Card key={p.productId} className="p-4">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <Link to={`/products/${p.productId}`} className="font-medium text-brand hover:underline">{p.name}</Link>
                    <Badge tone={statusTone(p.availabilityStatus)}>{(p.availabilityStatus || '').replace(/_/g, ' ') || '—'}</Badge>
                    {!p.active && <Badge tone="red">inactive</Badge>}
                  </div>
                  <div className="mt-0.5 font-mono text-xs text-muted">{p.sku}</div>
                </div>
                <label className="flex items-center gap-2 text-sm">
                  <span className="text-xs text-muted">{p.offered ? 'Offered' : 'Not offered'}</span>
                  <input type="checkbox" checked={!!p.offered} onChange={() => toggle(p)} className="h-4 w-4 accent-[#1b7a43]" />
                </label>
              </div>
              {p.variants?.length > 0 && (
                <div className="overflow-x-auto">
                <table className="mt-3 w-full min-w-[560px] text-sm">
                  <thead>
                    <tr className="border-b border-line text-left text-xs text-muted">
                      <th className="py-1.5 pr-3 font-medium">Variant</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Price</th>
                      <th className="py-1.5 pr-3 font-medium text-right">MRP</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Available</th>
                      <th className="py-1.5 font-medium text-right">Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {p.variants.map((v, i) => (
                      <tr key={v.variantId ?? `pv-${i}`} className="border-b border-line last:border-0">
                        <td className="py-1.5 pr-3">
                          {v.variantName || v.variantSku}
                          <span className="ml-1 text-xs text-muted">{v.unit}</span>
                        </td>
                        <td className="py-1.5 pr-3 text-right font-tabular">
                          {v.unitPrice != null ? money(v.unitPrice) : '—'}
                          <button className="btn-ghost !px-1.5 !py-0.5 ml-1 text-xs" onClick={() => openPrice(p, v)}>edit</button>
                        </td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{v.mrp != null ? money(v.mrp) : '—'}</td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{v.availableQty != null ? qty(v.availableQty) : '—'}</td>
                        <td className="py-1.5 text-right"><Badge tone={statusTone(v.availabilityStatus)}>{(v.availabilityStatus || '').replace(/_/g, ' ')}</Badge></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                </div>
              )}
            </Card>
          ))}
          <Pagination page={page.number} totalPages={page.totalPages} onPage={load} />
        </div>
      )}

      <Modal open={!!pricing} onClose={() => setPricing(null)} title={`Price — ${pricing?.product?.name || ''} ${pricing?.variant?.variantName || ''}`}>
        <form onSubmit={savePrice} className="space-y-3">
          <Field label="Selling price (₹)"><input type="number" step="0.01" min="0" required className={inputCls()} value={priceForm.sellingPrice} onChange={(e) => setPriceForm({ ...priceForm, sellingPrice: e.target.value })} /></Field>
          <Field label="MRP (₹, optional)"><input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.mrp} onChange={(e) => setPriceForm({ ...priceForm, mrp: e.target.value })} /></Field>
          <p className="text-xs text-muted">Effective immediately; previous price rows are kept as history.</p>
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-secondary" onClick={() => setPricing(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save price'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
