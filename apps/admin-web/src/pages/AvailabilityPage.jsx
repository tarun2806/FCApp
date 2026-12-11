import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Pagination, Skeleton, TableSkeleton, statusTone } from '../components/ui.jsx';
import OutletPicker from '../components/OutletPicker.jsx';

function marginPct(price, cost) {
  const p = Number(price); const c = Number(cost);
  if (!p || p <= 0 || cost == null || isNaN(c)) return '—';
  return `${(((p - c) / p) * 100).toFixed(1)}%`;
}

export default function AvailabilityPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const { toast, error: toastError } = useToast();
  const [q, setQ] = useState('');
  const [categories, setCategories] = useState([]);
  const [categoryFilter, setCategoryFilter] = useState('all');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [pricing, setPricing] = useState(null); // { product, variant }
  const [priceForm, setPriceForm] = useState({ sellingPrice: '', mrp: '', costPrice: '', competitorPrice: '', provisional: false });
  const [busy, setBusy] = useState(false);
  const [adding, setAdding] = useState(false);
  const [catalog, setCatalog] = useState(null);
  const [catalogQ, setCatalogQ] = useState('');
  const [catalogErr, setCatalogErr] = useState(null);

  function load(p = page.number) {
    if (!storeId) return;
    setErr(null);
    Promise.all([
      api(`/admin/stores/${storeId}/products`, { params: { page: p, size: 200 } }),
      api('/admin/categories', { params: { all: 'true' } }).catch(() => []),
    ]).then(([res, catTree]) => {
      const flatCats = [];
      const catById = new Map();
      (function walk(nodes, depth = 0, topCat = null) {
        (nodes || []).forEach((c) => {
          const top = depth === 0 ? c : topCat;
          const entry = { id: c.id, name: c.name, depth, topId: top?.id ?? c.id };
          flatCats.push(entry);
          catById.set(c.id, entry);
          walk(c.children, depth + 1, top);
        });
      })(catTree);
      setCategories(flatCats);
      const list = (res.content || []).map((item) => ({
        ...item,
        topCategoryId: catById.get(item.categoryId)?.topId ?? item.categoryId ?? null,
      }));
      setData(list);
      setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
    }).catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { setData(null); load(0); }, [storeId]);

  const filtered = useMemo(() => {
    const selectedCatId = categoryFilter === 'all' ? null : Number(categoryFilter);
    const needle = q.trim().toLowerCase();
    return (data || []).filter((p) => {
      if (selectedCatId !== null && p.categoryId !== selectedCatId && p.topCategoryId !== selectedCatId) return false;
      if (!needle) return true;
      return p.name?.toLowerCase().includes(needle) || p.sku?.toLowerCase().includes(needle);
    });
  }, [data, q, categoryFilter]);

  async function toggle(p) {
    try {
      await api(`/admin/stores/${storeId}/products/${p.productId}/availability`, {
        method: 'PUT', body: { available: !p.offered },
      });
      toast(p.offered ? 'Product hidden at outlet' : 'Product offered at outlet');
      load();
    } catch (e) { toastError(e.message); }
  }

  function openAdd() {
    setAdding(true);
    setCatalogQ('');
    setCatalogErr(null);
    searchCatalog('');
  }

  function searchCatalog(query) {
    setCatalogErr(null);
    api('/admin/products', { params: { q: query || undefined, page: 0, size: 20, sort: 'name,asc' } })
      .then((res) => setCatalog(res.content || res || []))
      .catch((e) => setCatalogErr(e.message));
  }

  async function offerProduct(productId) {
    try {
      await api(`/admin/stores/${storeId}/products/${productId}/availability`, {
        method: 'PUT', body: { available: true },
      });
      toast('Product offered at outlet');
      setAdding(false);
      load();
    } catch (e) { toastError(e.message); }
  }

  function openPrice(p, v) {
    setPricing({ product: p, variant: v });
    setPriceForm({
      sellingPrice: v.unitPrice ?? '',
      mrp: v.mrp ?? '',
      costPrice: v.costPrice ?? '',
      competitorPrice: v.competitorPrice ?? '',
      provisional: !!v.priceProvisional,
    });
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
          costPrice: priceForm.costPrice === '' ? null : Number(priceForm.costPrice),
          competitorPrice: priceForm.competitorPrice === '' ? null : Number(priceForm.competitorPrice),
          provisional: !!priceForm.provisional,
        },
      });
      toast('Price updated');
      setPricing(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  if (!storeId) {
    return (
      <div>
        <PageHeader title="Outlet pricing & menu" subtitle="Scope: All outlets — pick one to manage what it sells and its prices" />
        <OutletPicker stores={stores} onPick={setStoreId}
          hint="Outlet prices and which items are offered are configured per outlet. Pick an outlet to manage its menu & pricing." />
      </div>
    );
  }

  return (
    <div>
      <PageHeader
        title="Outlet pricing & menu"
        subtitle={`${stores.find((s) => s.id === storeId)?.name || `Outlet ${storeId}`} · Turn items on/off and set outlet prices`}
        actions={(
          <div className="flex w-full flex-wrap gap-2 sm:w-auto">
            <select
              aria-label="Filter by category"
              className={inputCls('!w-full sm:!w-48')}
              value={categoryFilter}
              onChange={(e) => setCategoryFilter(e.target.value)}
            >
              <option value="all">All categories</option>
              {categories.map((c) => (
                <option key={c.id} value={String(c.id)}>
                  {c.depth > 0 ? `— ${c.name}` : c.name}
                </option>
              ))}
            </select>
            <input className={inputCls('!w-full sm:!w-48')} placeholder="Filter by name or SKU" value={q} onChange={(e) => setQ(e.target.value)} />
            <button type="button" className="btn-secondary" onClick={openAdd}>+ Assign product</button>
          </div>
        )}
      />
      {err ? <ErrorState message={err} onRetry={() => load()} /> : !data ? <TableSkeleton rows={6} cols={4} /> : filtered.length === 0 ? (
        <EmptyState
          title={data.length === 0 ? 'No products mapped to this outlet yet' : 'No products match your filter'}
          hint={data.length === 0
            ? 'Assign products from the catalogue to start selling them at this outlet — you can set prices and stock right after.'
            : 'Try a different name or SKU.'}
          action={data.length === 0 ? (
            <button type="button" className="btn-primary mt-1" onClick={openAdd}>+ Assign Products to Outlet</button>
          ) : null}
        />
      ) : (
        <div className="space-y-3">
          {filtered.map((p) => (
            <Card key={p.productId} className="p-4">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <Link to={`/products/${p.productId}`} className="font-medium text-brand hover:underline">{p.name}</Link>
                    <Badge tone={statusTone(p.availabilityStatus)}>{(p.availabilityStatus || '').replace(/_/g, ' ') || '—'}</Badge>
                    {p.productActive === false && <Badge tone="red">inactive</Badge>}
                  </div>
                  <div className="mt-0.5 font-mono text-xs text-muted">{p.sku}</div>
                </div>
                <div className="flex items-center gap-2">
                  <span className="text-xs font-medium text-ink-soft">{p.offered ? 'Offered' : 'Hidden'}</span>
                  <button
                    type="button"
                    role="switch"
                    aria-checked={!!p.offered}
                    onClick={() => toggle(p)}
                    className={`relative h-5 w-9 shrink-0 rounded-full transition-colors ${p.offered ? 'bg-brand' : 'bg-neutral-soft'}`}
                    title={p.offered ? 'Offered at this outlet — click to hide' : 'Hidden at this outlet — click to offer'}
                  >
                    <span className={`absolute top-0.5 h-4 w-4 rounded-full bg-white shadow transition-all ${p.offered ? 'left-[18px]' : 'left-0.5'}`} />
                  </button>
                </div>
              </div>
              {p.variants?.length > 0 && (
                <div className="overflow-x-auto">
                <table className="mt-3 w-full min-w-[560px] text-sm">
                  <thead>
                    <tr className="border-b border-line text-left text-xs text-muted">
                      <th className="py-1.5 pr-3 font-medium">Variant</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Price</th>
                      <th className="py-1.5 pr-3 font-medium text-right">MRP</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Cost</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Competitor</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Margin</th>
                      <th className="py-1.5 pr-3 font-medium text-right">Available</th>
                      <th className="py-1.5 font-medium text-right">Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {p.variants.map((v, i) => (
                      <tr key={v.variantId ?? `pv-${i}`} className="border-b border-line last:border-0">
                        <td className="py-1.5 pr-3">
                          {v.name || v.sku || '—'}
                          {v.unit && !(v.name || '').toLowerCase().endsWith(v.unit.toLowerCase()) && (
                            <span className="ml-1 text-xs text-muted">{v.unit}</span>
                          )}
                        </td>
                        <td className="py-2 pr-3 text-right font-tabular">
                          {v.unitPrice != null ? (
                            <span className="font-semibold text-ink">{money(v.unitPrice)}</span>
                          ) : (
                            <span className="text-muted">—</span>
                          )}
                          {v.priceProvisional && <Badge tone="amber" className="ml-1.5">provisional</Badge>}
                          <button
                            type="button"
                            onClick={() => openPrice(p, v)}
                            className="ml-2 rounded border border-line bg-white px-2 py-0.5 text-xs font-semibold text-brand transition hover:border-brand hover:bg-brand-soft/40"
                          >
                            {v.unitPrice != null ? 'Edit' : 'Set price'}
                          </button>
                        </td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{v.mrp != null ? money(v.mrp) : '—'}</td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{v.costPrice != null ? money(v.costPrice) : '—'}</td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{v.competitorPrice != null ? money(v.competitorPrice) : '—'}</td>
                        <td className="py-1.5 pr-3 text-right font-tabular">{marginPct(v.unitPrice, v.costPrice)}</td>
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

      <Modal open={adding} onClose={() => setAdding(false)} title="Add product to this outlet">
        <div className="space-y-3">
          <form onSubmit={(e) => { e.preventDefault(); searchCatalog(catalogQ.trim()); }} className="flex gap-2">
            <input className={inputCls('flex-1')} placeholder="Search catalogue by name or SKU" value={catalogQ} onChange={(e) => setCatalogQ(e.target.value)} />
            <button type="submit" className="btn-secondary">Search</button>
          </form>
          {catalogErr ? <ErrorState message={catalogErr} /> : !catalog ? <Skeleton className="h-40" /> : catalog.length === 0 ? (
            <EmptyState title="No catalogue products" hint="Create products under Products first." />
          ) : (
            <div className="max-h-80 space-y-2 overflow-y-auto">
              {catalog.map((p) => {
                const offered = (data || []).some((x) => x.productId === p.id);
                return (
                  <div key={p.id} className="flex items-center justify-between gap-3 rounded-md border border-line px-3 py-2 text-sm">
                    <div className="min-w-0">
                      <div className="truncate font-medium">{p.name}</div>
                      <div className="font-mono text-xs text-muted">{p.sku}</div>
                    </div>
                    {offered ? <Badge tone="green">Offered</Badge> : (
                      <button type="button" className="btn-secondary shrink-0" onClick={() => offerProduct(p.id)}>Offer</button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
          <p className="text-xs text-muted">Offering makes the product visible at this outlet. Set its price and stock afterwards.</p>
        </div>
      </Modal>

      <Modal open={!!pricing} onClose={() => setPricing(null)} title={`Price — ${pricing?.product?.name || ''} ${pricing?.variant?.name || pricing?.variant?.variantName || ''}`}>
        <form onSubmit={savePrice} className="space-y-3">
          <Field label="Selling price (₹)"><input type="number" step="0.01" min="0" required className={inputCls()} value={priceForm.sellingPrice} onChange={(e) => setPriceForm({ ...priceForm, sellingPrice: e.target.value })} /></Field>
          <Field label="MRP (₹, optional)"><input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.mrp} onChange={(e) => setPriceForm({ ...priceForm, mrp: e.target.value })} /></Field>
          <Field label="Purchase cost (₹, optional)"><input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.costPrice} onChange={(e) => setPriceForm({ ...priceForm, costPrice: e.target.value })} /></Field>
          {Number(priceForm.sellingPrice) > 0 && priceForm.costPrice !== '' && Number(priceForm.costPrice) >= 0 && (
            <p className="text-xs font-medium text-ink-soft">
              Estimated margin:{' '}
              <span className="font-tabular font-semibold text-brand">
                {(((Number(priceForm.sellingPrice) - Number(priceForm.costPrice)) / Number(priceForm.sellingPrice)) * 100).toFixed(1)}%
              </span>
            </p>
          )}
          <Field label="Competitor reference price (₹, optional)"><input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.competitorPrice} onChange={(e) => setPriceForm({ ...priceForm, competitorPrice: e.target.value })} /></Field>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={!!priceForm.provisional} onChange={(e) => setPriceForm({ ...priceForm, provisional: e.target.checked })} />
            Provisional price — estimate pending business verification
          </label>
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
