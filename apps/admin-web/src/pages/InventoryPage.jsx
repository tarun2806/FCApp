import { Fragment, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChevronDown, ChevronRight } from 'lucide-react';

import { api, downloadAdminCsv } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';
import OutletPicker from '../components/OutletPicker.jsx';

const ADJ_TYPES = [
  { value: 'RECEIPT', label: 'Stock receipt', hint: 'Adds stock (e.g. new delivery)' },
  { value: 'WASTAGE', label: 'Wastage / spoilage', hint: 'Removes stock' },
  { value: 'RETURN', label: 'Customer return', hint: 'Adds stock back' },
  { value: 'ADJUSTMENT', label: 'Manual adjustment', hint: 'Signed correction (+/-)' },
];

export default function InventoryPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const { toast, error: toastError } = useToast();
  const [searchParams] = useSearchParams();
  // Deep-linkable stock filter: /inventory?filter=low_or_out (dashboard KPI).
  const [stockFilter, setStockFilter] = useState(() =>
    searchParams.get('filter') === 'low_or_out' ? 'low_or_out' : 'all');
  const [rows, setRows] = useState(null);
  const [categories, setCategories] = useState([]);
  const [categoryFilter, setCategoryFilter] = useState('all');
  const [collapsedCats, setCollapsedCats] = useState(() => new Set());
  const [err, setErr] = useState(null);
  const [q, setQ] = useState('');
  const [adjusting, setAdjusting] = useState(null); // inventory row
  const [adjForm, setAdjForm] = useState({ type: 'RECEIPT', quantityDelta: '', reason: '' });
  const [busy, setBusy] = useState(false);
  const [quickBusyId, setQuickBusyId] = useState(null);
  const [tab, setTab] = useState('stock');
  const [movements, setMovements] = useState(null);
  const [summary, setSummary] = useState(null);
  const [summaryErr, setSummaryErr] = useState(null);

  function load() {
    if (!storeId) return;
    setErr(null);
    Promise.all([
      api(`/admin/stores/${storeId}/inventory`, { params: { size: 200 } }),
      api(`/admin/stores/${storeId}/products`, { params: { size: 200 } }),
      api('/admin/categories', { params: { all: 'true' } }).catch(() => []),
    ]).then(([inv, prods, catTree]) => {
      // Flatten category tree into lookup + ordered dropdown list
      const flatCats = [];
      const catById = new Map();
      (function walk(nodes, depth = 0, topCat = null) {
        (nodes || []).forEach((c) => {
          const top = depth === 0 ? c : topCat;
          const entry = {
            id: c.id,
            name: c.name,
            depth,
            topId: top?.id ?? c.id,
            topName: top?.name ?? c.name,
            label: depth > 0 && top ? `${top.name} — ${c.name}` : c.name,
          };
          flatCats.push(entry);
          catById.set(c.id, entry);
          walk(c.children, depth + 1, top);
        });
      })(catTree);
      setCategories(flatCats);

      // join inventory rows to product/variant names & category
      const nameMap = new Map();
      (prods.content || []).forEach((p) => {
        const cat = catById.get(p.categoryId);
        (p.variants || []).forEach((v) => {
          nameMap.set(`${p.productId}:${v.variantId ?? 'null'}`, {
            productName: p.name,
            variantName: v.variantName || v.name,
            sku: v.variantSku || v.sku || p.sku,
            unit: v.unit,
            categoryId: p.categoryId ?? null,
            topCategoryId: cat?.topId ?? p.categoryId ?? null,
            categoryLabel: cat?.label || 'Uncategorised',
          });
        });
      });
      const invRows = (inv.content || []).map((i) => ({
        ...i,
        ...(nameMap.get(`${i.productId}:${i.variantId ?? 'null'}`) || {
          productName: `Product ${i.productId}`,
          variantName: null,
          sku: '',
          unit: '',
          categoryId: null,
          topCategoryId: null,
          categoryLabel: 'Uncategorised',
        }),
      }));
      setRows(invRows);
    }).catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { setRows(null); load(); }, [storeId]);

  useEffect(() => {
    if (tab !== 'movements' || !storeId) return;
    api(`/admin/stores/${storeId}/stock-movements`, { params: { size: 50 } })
      .then((res) => setMovements(res.content || []))
      .catch((e) => toastError(e.message));
  }, [tab, storeId]); // eslint-disable-line react-hooks/exhaustive-deps

  // "All outlets" view: consolidated per-outlet stock summary
  useEffect(() => {
    if (storeId) { setSummary(null); return; }
    setSummaryErr(null);
    api('/admin/analytics/inventory')
      .then(setSummary)
      .catch((e) => setSummaryErr(e.message));
  }, [storeId]);

  const filtered = useMemo(() => {
    if (!rows) return [];
    const needle = q.trim().toLowerCase();
    const selectedCatId = categoryFilter === 'all' ? null : Number(categoryFilter);
    return rows.filter((r) => {
      if (selectedCatId !== null && r.categoryId !== selectedCatId && r.topCategoryId !== selectedCatId) return false;
      const low = Number(r.lowStockThreshold) > 0 && Number(r.availableQty) <= Number(r.lowStockThreshold);
      const out = Number(r.availableQty) <= 0;
      if (stockFilter === 'low' && !low) return false;
      if (stockFilter === 'low_or_out' && !(low || out)) return false;
      if (!needle) return true;
      return (r.productName || '').toLowerCase().includes(needle)
        || (r.variantName || '').toLowerCase().includes(needle)
        || (r.sku || '').toLowerCase().includes(needle)
        || (r.categoryLabel || '').toLowerCase().includes(needle);
    });
  }, [rows, stockFilter, categoryFilter, q]);

  const grouped = useMemo(() => {
    const groups = new Map();
    filtered.forEach((r) => {
      const key = r.categoryLabel || 'Uncategorised';
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(r);
    });
    return Array.from(groups.entries()).map(([label, items]) => ({
      label,
      items: [...items].sort((a, b) => (a.productName || '').localeCompare(b.productName || '')),
    }));
  }, [filtered]);

  function toggleCategoryCollapse(label) {
    setCollapsedCats((prev) => {
      const next = new Set(prev);
      if (next.has(label)) next.delete(label);
      else next.add(label);
      return next;
    });
  }

  function openAdjust(r) {
    setAdjusting(r);
    setAdjForm({ type: 'RECEIPT', quantityDelta: '', reason: '' });
  }

  /** Quick inline adjustment (+10 / -1) — posts a signed ADJUSTMENT movement. */
  async function quickAdjust(r, delta) {
    if (quickBusyId === r.id) return;
    setQuickBusyId(r.id);
    try {
      await api(`/admin/stores/${storeId}/inventory/${r.id}/adjustments`, {
        method: 'POST',
        body: { type: 'ADJUSTMENT', quantityDelta: delta, reason: 'Quick stock adjustment' },
      });
      toast(`Stock ${delta > 0 ? 'increased' : 'decreased'} by ${Math.abs(delta)}`);
      load();
    } catch (e) { toastError(e.message); }
    finally { setQuickBusyId((cur) => (cur === r.id ? null : cur)); }
  }

  async function submitAdjust(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const delta = Number(adjForm.quantityDelta);
      await api(`/admin/stores/${storeId}/inventory/${adjusting.id}/adjustments`, {
        method: 'POST',
        body: { type: adjForm.type, quantityDelta: delta, reason: adjForm.reason.trim() },
      });
      toast('Stock updated');
      setAdjusting(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  if (!storeId) {
    return (
      <div>
        <PageHeader title="Inventory" subtitle="Scope: All outlets — pick one for detailed stock operations" />
        {summaryErr ? <ErrorState message={summaryErr} /> : !summary ? <Skeleton className="h-64" /> : (
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[560px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">Outlet</th>
                  <th className="px-4 py-2.5 font-medium text-right">Offered SKUs</th>
                  <th className="px-4 py-2.5 font-medium text-right">Tracked</th>
                  <th className="px-4 py-2.5 font-medium text-right">On hand</th>
                  <th className="px-4 py-2.5 font-medium text-right">Low stock</th>
                  <th className="px-4 py-2.5 font-medium text-right">Out of stock</th>
                  <th className="px-4 py-2.5" />
                </tr>
              </thead>
              <tbody>
                {(summary?.stores || []).map((r) => (
                  <tr key={r.storeId} className="border-b border-line last:border-0">
                    <td className="px-4 py-2.5 font-medium">{stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{r.offeredSkus}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{r.trackedSkus}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{qty(r.unitsOnHand)}</td>
                    <td className={`px-4 py-2.5 text-right font-tabular ${r.lowStockSkus > 0 ? 'text-warning' : ''}`}>{r.lowStockSkus}</td>
                    <td className={`px-4 py-2.5 text-right font-tabular ${r.outOfStockSkus > 0 ? 'text-danger' : ''}`}>{r.outOfStockSkus}</td>
                    <td className="px-4 py-2.5 text-right">
                      <button className="btn-secondary !px-2.5 !py-1 text-xs" onClick={() => setStoreId(r.storeId)}>
                        Manage
                      </button>
                    </td>
                  </tr>
                ))}
                {(summary?.stores || []).length === 0 && (
                  <tr><td colSpan={7} className="px-4 py-8 text-center text-sm text-muted">No inventory data yet.</td></tr>
                )}
              </tbody>
            </table>
          </Card>
        )}
        <div className="mt-4"><OutletPicker stores={stores} onPick={setStoreId} /></div>
      </div>
    );
  }

  const storeName = stores.find((s) => s.id === storeId)?.name || `Outlet ${storeId}`;

  return (
    <div>
      <PageHeader
        title="Inventory"
        subtitle={storeName}
        actions={(
          <div className="flex w-full flex-wrap items-center gap-2 sm:w-auto">
            <button
              type="button"
              className="btn-secondary !py-1.5 text-xs"
              onClick={() => downloadAdminCsv('/admin/exports/inventory.csv', `inventory-store-${storeId}.csv`, { storeId }).catch((e) => toastError(e.message))}
            >
              Export CSV
            </button>
            <div className="flex rounded-md border border-line">
              {['stock', 'movements'].map((t) => (
                <button key={t} onClick={() => setTab(t)}
                  className={`px-3 py-1.5 text-sm capitalize ${tab === t ? 'bg-brand-soft font-medium text-brand' : 'text-muted'}`}>
                  {t === 'movements' ? 'Movement ledger' : 'Stock levels'}
                </button>
              ))}
            </div>
            {tab === 'stock' && (
              <>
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
                <input className={inputCls('!w-full sm:!w-48')} placeholder="Search product or SKU" value={q} onChange={(e) => setQ(e.target.value)} />
                <button
              type="button"
              className="btn-secondary !py-1.5 text-xs"
              onClick={() => downloadAdminCsv('/admin/exports/inventory.csv', `inventory-store-${storeId}.csv`, { storeId }).catch((e) => toastError(e.message))}
            >
              Export CSV
            </button>
            <div className="flex rounded-md border border-line">
                  {[['all', 'All'], ['low', 'Low stock'], ['low_or_out', 'Low or out']].map(([v, label]) => (
                    <button key={v} onClick={() => setStockFilter(v)}
                      className={`px-2.5 py-1.5 text-xs font-medium first:rounded-l-md last:rounded-r-md ${stockFilter === v ? 'bg-brand-soft text-brand' : 'text-muted hover:bg-neutral-soft'}`}>
                      {label}
                    </button>
                  ))}
                </div>
              </>
            )}
          </div>
        )}
      />

      {tab === 'stock' && (
        err ? <ErrorState message={err} onRetry={load} /> : !rows ? <Skeleton className="h-96" /> : filtered.length === 0 ? (
          <EmptyState title="No stock rows" hint="Stock appears once products are offered at this outlet." />
        ) : (
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">Product</th>
                  <th className="px-4 py-2.5 font-medium">Variant</th>
                  <th className="px-4 py-2.5 font-medium text-right">On hand</th>
                  <th className="px-4 py-2.5 font-medium text-right">Reserved</th>
                  <th className="px-4 py-2.5 font-medium text-right">Available</th>
                  <th className="px-4 py-2.5 font-medium text-right">Threshold</th>
                  <th className="px-4 py-2.5 font-medium">Status</th>
                  <th className="px-4 py-2.5" />
                </tr>
              </thead>
              <tbody>
                {grouped.map((group) => {
                  const isCollapsed = collapsedCats.has(group.label);
                  return (
                    <Fragment key={`cat-${group.label}`}>
                      <tr
                        className="cursor-pointer border-b border-line bg-neutral-soft/70 hover:bg-neutral-soft"
                        onClick={() => toggleCategoryCollapse(group.label)}
                      >
                        <td colSpan={8} className="px-4 py-2 text-xs font-semibold uppercase tracking-wide text-ink-soft">
                          <span className="mr-2 inline-flex align-middle text-muted" aria-hidden>
                            {isCollapsed ? <ChevronRight size={14} /> : <ChevronDown size={14} />}
                          </span>
                          {group.label}
                          <span className="ml-2 font-normal text-muted">({group.items.length})</span>
                        </td>
                      </tr>
                      {!isCollapsed && group.items.map((r) => {
                        const low = Number(r.lowStockThreshold) > 0 && Number(r.availableQty) <= Number(r.lowStockThreshold);
                        const out = Number(r.availableQty) <= 0;
                        const unit = (r.unit || '').trim();
                        const thresholdLabel = Number(r.lowStockThreshold) > 0
                          ? `${Math.ceil(Number(r.lowStockThreshold))}${unit ? ` ${unit.toUpperCase()}` : ''}`
                          : '—';
                        return (
                          <tr key={r.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                            <td className="px-4 py-2.5 font-medium">{r.productName}</td>
                            <td className="px-4 py-2.5 text-ink-soft">{r.variantName || '—'} <span className="text-xs text-muted">{r.unit}</span></td>
                            <td className="px-4 py-2.5 text-right font-tabular">{qty(r.quantityOnHand)}</td>
                            <td className="px-4 py-2.5 text-right font-tabular">{qty(r.quantityReserved)}</td>
                            <td className={`px-4 py-2.5 text-right font-tabular font-semibold ${out ? 'text-danger' : low ? 'text-warning' : ''}`}>{qty(r.availableQty)}{unit ? ` ${unit}` : ''}</td>
                            <td className="px-4 py-2.5 text-right font-tabular text-muted">{thresholdLabel}</td>
                            <td className="px-4 py-2.5"><Badge tone={statusTone(out ? 'OUT_OF_STOCK' : low ? 'LOW_STOCK' : 'IN_STOCK')}>{out ? 'Out of stock' : low ? 'Low stock' : 'In stock'}</Badge></td>
                            <td className="px-4 py-2.5">
                              <div className="flex items-center justify-end gap-1.5">
                                <button type="button" disabled={quickBusyId === r.id} className="btn-secondary !px-2 !py-1 text-xs disabled:opacity-50" onClick={() => quickAdjust(r, -1)} title="Decrease stock by 1" aria-label={`Decrease ${r.productName} stock by 1`}>−1</button>
                                <button type="button" disabled={quickBusyId === r.id} className="btn-secondary !px-2 !py-1 text-xs disabled:opacity-50" onClick={() => quickAdjust(r, 10)} title="Increase stock by 10" aria-label={`Increase ${r.productName} stock by 10`}>+10</button>
                                <button type="button" className="btn-secondary !px-2.5 !py-1 text-xs" onClick={() => openAdjust(r)}>Adjust</button>
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </Card>
        )
      )}

      {tab === 'movements' && (
        !movements ? <Skeleton className="h-96" /> : movements.length === 0 ? (
          <EmptyState title="No movements" />
        ) : (
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">When</th>
                  <th className="px-4 py-2.5 font-medium">Type</th>
                  <th className="px-4 py-2.5 font-medium text-right">Qty</th>
                  <th className="px-4 py-2.5 font-medium text-right">On hand after</th>
                  <th className="px-4 py-2.5 font-medium">Reason</th>
                  <th className="px-4 py-2.5 font-medium">Ref</th>
                </tr>
              </thead>
              <tbody>
                {movements.map((m) => (
                  <tr key={m.id} className="border-b border-line last:border-0">
                    <td className="px-4 py-2.5 text-ink-soft">{m.createdAt ? new Date(m.createdAt).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' }) : '—'}</td>
                    <td className="px-4 py-2.5"><Badge tone={statusTone(m.movementType)}>{m.movementType}</Badge></td>
                    <td className="px-4 py-2.5 text-right font-tabular">{qty(m.quantity)}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{qty(m.quantityOnHandAfter)}</td>
                    <td className="px-4 py-2.5 text-ink-soft">{m.reason || '—'}</td>
                    <td className="px-4 py-2.5 text-xs text-muted">{m.referenceType ? `${m.referenceType} ${m.referenceId ?? ''}` : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        )
      )}

      <Modal open={!!adjusting} onClose={() => setAdjusting(null)} title={`Adjust — ${adjusting?.productName || ''} ${adjusting?.variantName || ''}`}>
        <form onSubmit={submitAdjust} className="space-y-3">
          <Field label="Type">
            <select className={inputCls()} value={adjForm.type} onChange={(e) => setAdjForm({ ...adjForm, type: e.target.value })}>
              {ADJ_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
            </select>
          </Field>
          <p className="-mt-1 text-xs text-muted">{ADJ_TYPES.find((t) => t.value === adjForm.type)?.hint}</p>
          <Field label={adjForm.type === 'ADJUSTMENT' ? 'Quantity delta (+/-)' : 'Quantity'}>
            <input type="number" step="any" required className={inputCls()} value={adjForm.quantityDelta}
              onChange={(e) => setAdjForm({ ...adjForm, quantityDelta: e.target.value })} />
          </Field>
          <Field label="Reason (required)"><input required className={inputCls()} value={adjForm.reason} onChange={(e) => setAdjForm({ ...adjForm, reason: e.target.value })} placeholder="e.g. weekly wastage, new stock" /></Field>
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-secondary" onClick={() => setAdjusting(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Apply'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
