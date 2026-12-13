import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';

import { api, apiUpload } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, EmptyState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';
import { assetUrl, money, qty } from '../lib/format.js';

const BASE_UNITS = ['KG', 'G', 'L', 'ML', 'PIECE', 'BUNCH', 'PACKET', 'CUSTOM'];
const TRACKING = [
  { value: 'PER_VARIANT', label: 'Per variant', hint: 'Each variant (e.g. 250g / 500g) has its own stock count.' },
  { value: 'SHARED', label: 'Shared pool', hint: 'One stock pool in the base unit; variants draw from it (e.g. loose produce sold by weight).' },
];

const HIGHLIGHT_KEYS = [
  { key: 'goodFor', label: 'Good for', placeholder: 'Daily salads, curries & sauces' },
  { key: 'topNutrients', label: 'Top nutrients', placeholder: 'Vitamin C, Lycopene, Potassium' },
  { key: 'freshness', label: 'Freshness', placeholder: 'Harvested within 24 hours' },
  { key: 'variety', label: 'Variety', placeholder: 'Nati / Hybrid' },
  { key: 'seasonality', label: 'Seasonality', placeholder: 'Year-round' },
  { key: 'packagingType', label: 'Packaging', placeholder: 'Breathable kraft punnet' },
];

const EMPTY = {
  categoryId: '', sku: '', name: '', nameKn: '', description: '', baseUnit: 'PIECE',
  customUnitLabel: '', stockTracking: 'PER_VARIANT', active: true,
  brand: '', productType: '', originCountry: '', dietaryPreference: '',
  shelfLife: '', storageType: '', storageInstructions: '', usageInstructions: '',
  ingredients: '', nutritionalInfo: '', healthBenefits: '', badgeText: '',
  highlights: { goodFor: '', topNutrients: '', freshness: '', variety: '', seasonality: '', packagingType: '' },
};

function parseHighlights(p) {
  let obj = {};
  if (p?.highlights && typeof p.highlights === 'object') {
    obj = p.highlights;
  } else if (p?.highlightsJson) {
    try { obj = JSON.parse(p.highlightsJson) || {}; } catch { obj = {}; }
  }
  return {
    goodFor: obj.goodFor || '',
    topNutrients: obj.topNutrients || '',
    freshness: obj.freshness || '',
    variety: obj.variety || '',
    seasonality: obj.seasonality || '',
    packagingType: obj.packagingType || '',
  };
}

export default function ProductFormPage() {
  const { id } = useParams();
  const isNew = !id;
  const navigate = useNavigate();
  const { toast, error: toastError } = useToast();

  const [categories, setCategories] = useState([]);
  const [form, setForm] = useState(EMPTY);
  const [variants, setVariants] = useState(null);
  const [images, setImages] = useState([]);
  const [loading, setLoading] = useState(!isNew);
  const [busy, setBusy] = useState(false);
  const [variantForm, setVariantForm] = useState({ sku: '', name: '', unit: '', unitQuantity: '1', baseUnitQuantity: '1', sortOrder: '' });
  const [priceCompare, setPriceCompare] = useState(null);
  const [pricing, setPricing] = useState(null);
  const [priceForm, setPriceForm] = useState({ sellingPrice: '', mrp: '', costPrice: '', competitorPrice: '', provisional: false });
  const [priceBusy, setPriceBusy] = useState(false);
  const fileRef = useRef(null);

  useEffect(() => {
    api('/admin/categories', { params: { all: 'true' } }).then(flatten).then(setCategories).catch(() => setCategories([]));
    if (!isNew) {
      api(`/admin/products/${id}`).then((d) => {
        const p = d.product;
        setForm({
          categoryId: p.categoryId, sku: p.sku, name: p.name, nameKn: p.nameKn || '', description: p.description || '',
          baseUnit: p.baseUnit, customUnitLabel: p.customUnitLabel || '',
          stockTracking: p.trackByVariant ? 'PER_VARIANT' : 'SHARED', active: p.active,
          brand: p.brand || '', productType: p.productType || '', originCountry: p.originCountry || '',
          dietaryPreference: p.dietaryPreference || '', shelfLife: p.shelfLife || '',
          storageType: p.storageType || '', storageInstructions: p.storageInstructions || '',
          usageInstructions: p.usageInstructions || '', ingredients: p.ingredients || '',
          nutritionalInfo: p.nutritionalInfo || '', healthBenefits: p.healthBenefits || '',
          badgeText: p.badgeText || '', highlights: parseHighlights(p),
        });
        setVariants(d.variants || []);
        setImages(d.images || []);
        api(`/admin/products/${id}/price-comparison`)
          .then(setPriceCompare)
          .catch(() => setPriceCompare([])); // outlet-scoped roles get 403 → hide section
      }).catch((e) => toastError(e.message)).finally(() => setLoading(false));
    }
  }, [id, isNew]); // eslint-disable-line react-hooks/exhaustive-deps

  function flatten(tree, depth = 0, out = []) {
    (tree || []).forEach((c) => {
      out.push({ ...c, depth });
      flatten(c.children, depth + 1, out);
    });
    return out;
  }

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    const cleanHighlights = Object.fromEntries(
      Object.entries(form.highlights || {}).filter(([, v]) => v && String(v).trim() !== '').map(([k, v]) => [k, String(v).trim()]),
    );
    const body = {
      categoryId: Number(form.categoryId),
      sku: form.sku.trim() || null,
      name: form.name.trim(),
      nameKn: form.nameKn.trim() || null,
      description: form.description || null,
      baseUnit: form.baseUnit,
      customUnitLabel: form.customUnitLabel || null,
      stockTracking: form.stockTracking,
      active: form.active,
      brand: form.brand.trim() || null,
      productType: form.productType.trim() || null,
      originCountry: form.originCountry.trim() || null,
      dietaryPreference: form.dietaryPreference.trim() || null,
      shelfLife: form.shelfLife.trim() || null,
      storageType: form.storageType.trim() || null,
      storageInstructions: form.storageInstructions.trim() || null,
      usageInstructions: form.usageInstructions.trim() || null,
      ingredients: form.ingredients.trim() || null,
      nutritionalInfo: form.nutritionalInfo.trim() || null,
      healthBenefits: form.healthBenefits.trim() || null,
      badgeText: form.badgeText.trim() || null,
      highlightsJson: Object.keys(cleanHighlights).length > 0 ? JSON.stringify(cleanHighlights) : '',
    };
    try {
      if (isNew) {
        const created = await api('/admin/products', { method: 'POST', body });
        toast('Product created');
        navigate(`/products/${created.id}`, { replace: true });
      } else {
        await api(`/admin/products/${id}`, { method: 'PUT', body });
        toast('Product saved');
      }
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  async function addVariant(e) {
    e.preventDefault();
    try {
      const v = await api(`/admin/products/${id}/variants`, {
        method: 'POST',
        body: {
          sku: variantForm.sku.trim() || null, name: variantForm.name.trim(),
          unit: variantForm.unit || null,
          unitQuantity: Number(variantForm.unitQuantity),
          baseUnitQuantity: Number(variantForm.baseUnitQuantity),
          sortOrder: variantForm.sortOrder === '' ? null : Number(variantForm.sortOrder),
        },
      });
      setVariants((vs) => [...(vs || []), v]);
      setVariantForm({ sku: '', name: '', unit: '', unitQuantity: '1', baseUnitQuantity: '1', sortOrder: '' });
      toast('Variant added');
    } catch (err) { toastError(err.message); }
  }

  async function toggleVariant(v) {
    try {
      await api(`/admin/products/${id}/variants/${v.id}`, {
        method: 'PUT',
        body: {
          sku: v.sku, name: v.name, unit: v.unit, unitQuantity: Number(v.unitQuantity),
          baseUnitQuantity: Number(v.baseUnitQuantity), sortOrder: v.sortOrder, active: !v.active,
        },
      });
      setVariants((vs) => vs.map((x) => x.id === v.id ? { ...x, active: !x.active } : x));
    } catch (err) { toastError(err.message); }
  }

  async function uploadImage(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    const fd = new FormData();
    fd.append('file', file);
    try {
      const img = await apiUpload(`/admin/products/${id}/images`, fd);
      setImages((imgs) => [...imgs, img]);
      toast('Image uploaded');
    } catch (err) { toastError(err.message); }
    e.target.value = '';
  }

  async function removeImage(img) {
    try {
      await api(`/admin/products/${id}/images/${img.id}`, { method: 'DELETE' });
      setImages((imgs) => imgs.filter((x) => x.id !== img.id));
    } catch (err) { toastError(err.message); }
  }

  if (loading) return <Skeleton className="h-96" />;

  function openPrice(row) {
    setPricing(row);
    setPriceForm({
      sellingPrice: row.sellingPrice ?? '',
      mrp: row.mrp ?? '',
      costPrice: row.costPrice ?? '',
      competitorPrice: row.competitorPrice ?? '',
      provisional: !!row.provisional,
    });
  }

  async function savePrice(e) {
    e.preventDefault();
    if (!pricing) return;
    setPriceBusy(true);
    const variantId = pricing.variantId ?? 0;
    try {
      await api(`/admin/stores/${pricing.storeId}/variants/${variantId}/price`, {
        method: 'PUT',
        params: variantId === 0 ? { productId: Number(id) } : {},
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
      const updated = await api(`/admin/products/${id}/price-comparison`).catch(() => priceCompare);
      setPriceCompare(updated);
    } catch (err) { toastError(err.message); }
    finally { setPriceBusy(false); }
  }

  return (
    <div>
      <PageHeader
        title={isNew ? 'New product' : form.name || 'Product'}
        subtitle={isNew ? 'Add a product to the central catalogue' : `SKU ${form.sku}`}
        actions={<Link to="/products" className="btn-secondary">Back to products</Link>}
      />
      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="p-5 lg:col-span-2">
          <form onSubmit={save} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Name" className="col-span-full"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
            <Field label="ಕನ್ನಡ ಹೆಸರು" hint="Optional — shown to customers alongside the English name"><input className={inputCls()} value={form.nameKn} onChange={(e) => setForm({ ...form, nameKn: e.target.value })} /></Field>
            <Field label="SKU" hint="Optional — auto-generated if left blank"><input className={inputCls()} value={form.sku} onChange={(e) => setForm({ ...form, sku: e.target.value.toUpperCase() })} /></Field>
            <Field label="Category">
              <select required className={inputCls()} value={form.categoryId} onChange={(e) => setForm({ ...form, categoryId: e.target.value })}>
                <option value="">Select…</option>
                {categories.map((c) => <option key={c.id} value={c.id}>{'— '.repeat(c.depth)}{c.name}</option>)}
              </select>
            </Field>
            <Field label="Base unit">
              <select className={inputCls()} value={form.baseUnit} onChange={(e) => setForm({ ...form, baseUnit: e.target.value })}>
                {BASE_UNITS.map((u) => <option key={u} value={u}>{u}</option>)}
              </select>
            </Field>
            <Field label="Custom unit label" hint="e.g. 'bunch' when base unit is CUSTOM"><input className={inputCls()} value={form.customUnitLabel} onChange={(e) => setForm({ ...form, customUnitLabel: e.target.value })} /></Field>
            <Field label="Stock tracking" className="col-span-full">
              <div className="grid gap-2 sm:grid-cols-2">
                {TRACKING.map((t) => (
                  <label key={t.value} className={`cursor-pointer rounded-md border p-3 text-sm ${form.stockTracking === t.value ? 'border-brand bg-brand-soft' : 'border-line'}`}>
                    <input type="radio" className="mr-2" checked={form.stockTracking === t.value} onChange={() => setForm({ ...form, stockTracking: t.value })} />
                    <span className="font-medium">{t.label}</span>
                    <span className="mt-1 block text-xs text-muted">{t.hint}</span>
                  </label>
                ))}
              </div>
            </Field>
            <Field label="Description" className="col-span-full"><textarea rows={3} className={inputCls()} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></Field>

            <div className="col-span-full mt-2 border-t border-line pt-4">
              <h2 className="text-sm font-semibold text-ink">Rich Product Information &amp; Merchandising</h2>
              <p className="mt-0.5 text-xs text-muted">Shown in Customer Web &amp; Mobile product detail pages.</p>
            </div>
            <Field label="Brand"><input className={inputCls()} placeholder="Farmers2Customers" value={form.brand} onChange={(e) => setForm({ ...form, brand: e.target.value })} /></Field>
            <Field label="Product type"><input className={inputCls()} placeholder="Organic Vegetable / Cold-Pressed Oil" value={form.productType} onChange={(e) => setForm({ ...form, productType: e.target.value })} /></Field>
            <Field label="Badge text"><input className={inputCls()} placeholder="Farm Fresh / Seasonal" value={form.badgeText} onChange={(e) => setForm({ ...form, badgeText: e.target.value })} /></Field>
            <Field label="Dietary preference"><input className={inputCls()} placeholder="100% Vegetarian / Vegan" value={form.dietaryPreference} onChange={(e) => setForm({ ...form, dietaryPreference: e.target.value })} /></Field>
            <Field label="Country / Region of origin"><input className={inputCls()} placeholder="India (Karnataka)" value={form.originCountry} onChange={(e) => setForm({ ...form, originCountry: e.target.value })} /></Field>
            <Field label="Shelf life"><input className={inputCls()} placeholder="4–5 days" value={form.shelfLife} onChange={(e) => setForm({ ...form, shelfLife: e.target.value })} /></Field>
            <Field label="Storage type" className="col-span-full"><input className={inputCls()} placeholder="Refrigerated / Cool & dry place" value={form.storageType} onChange={(e) => setForm({ ...form, storageType: e.target.value })} /></Field>
            <Field label="Ingredients" className="col-span-full"><textarea rows={2} className={inputCls()} value={form.ingredients} onChange={(e) => setForm({ ...form, ingredients: e.target.value })} /></Field>
            <Field label="Nutritional information" className="col-span-full"><textarea rows={2} className={inputCls()} placeholder="Per 100g: Energy 18 kcal, Vitamin C 14 mg..." value={form.nutritionalInfo} onChange={(e) => setForm({ ...form, nutritionalInfo: e.target.value })} /></Field>
            <Field label="Health benefits" className="col-span-full"><textarea rows={2} className={inputCls()} value={form.healthBenefits} onChange={(e) => setForm({ ...form, healthBenefits: e.target.value })} /></Field>
            <Field label="How to use" className="col-span-full"><textarea rows={2} className={inputCls()} value={form.usageInstructions} onChange={(e) => setForm({ ...form, usageInstructions: e.target.value })} /></Field>
            <Field label="Storage instructions" className="col-span-full"><textarea rows={2} className={inputCls()} value={form.storageInstructions} onChange={(e) => setForm({ ...form, storageInstructions: e.target.value })} /></Field>
            <div className="col-span-full mt-1 grid grid-cols-1 gap-3 rounded-lg bg-canvas p-3 sm:grid-cols-2">
              <p className="col-span-full text-xs font-semibold text-ink-soft">Highlights</p>
              {HIGHLIGHT_KEYS.map((h) => (
                <Field key={h.key} label={h.label}>
                  <input
                    className={inputCls()}
                    placeholder={h.placeholder}
                    value={form.highlights?.[h.key] ?? ''}
                    onChange={(e) => setForm((prev) => ({
                      ...prev,
                      highlights: { ...(prev.highlights || {}), [h.key]: e.target.value },
                    }))}
                  />
                </Field>
              ))}
            </div>

            <label className="col-span-full flex items-center gap-2 text-sm">
              <input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} />
              Active (visible to outlets)
            </label>
            <div className="col-span-full flex justify-end">
              <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : isNew ? 'Create product' : 'Save changes'}</button>
            </div>
          </form>
        </Card>

        <div className="space-y-4">
          <Card className="p-4">
            <h2 className="mb-2 text-sm font-semibold">Images</h2>
            {images.length > 0 && (
              <div className="mb-3 grid grid-cols-3 gap-2">
                {images.map((img) => (
                  <div key={img.id} className="group relative aspect-square overflow-hidden rounded-md border border-line">
                    <img src={assetUrl(img.imageUrl)} alt={img.altText || ''} className="h-full w-full object-cover" />
                    <button type="button" onClick={() => removeImage(img)} className="absolute right-1 top-1 hidden rounded bg-ink/70 px-1.5 text-xs text-white group-hover:block">✕</button>
                  </div>
                ))}
              </div>
            )}
            {!isNew && (
              <>
                <input ref={fileRef} type="file" accept="image/*" className="hidden" onChange={uploadImage} />
                <button type="button" className="btn-secondary w-full" onClick={() => fileRef.current?.click()}>Upload image</button>
              </>
            )}
            {isNew && <p className="text-xs text-muted">Save the product first to add images.</p>}
          </Card>

          {!isNew && (
            <Card className="p-4">
              <div className="mb-2 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Variants</h2>
                <span className="text-[11px] text-muted">Max 1 kg · qty ×2/×3 in cart</span>
              </div>
              {variants === null ? <Skeleton className="h-20" /> : variants.length === 0 ? (
                <p className="mb-3 text-xs text-muted">No variants — sold as a single unit ({form.customUnitLabel || form.baseUnit}).</p>
              ) : (
                <ul className="mb-3 space-y-1.5 text-sm">
                  {variants.map((v) => (
                    <li key={v.id} className="flex items-center justify-between rounded border border-line px-2.5 py-1.5">
                      <span>
                        <span className="font-medium">{v.name}</span>
                        <span className="ml-1 text-xs text-muted">{v.sku} · {qty(v.unitQuantity)} {v.unit || ''} = {qty(v.baseUnitQuantity)} {form.baseUnit}</span>
                      </span>
                      <button type="button" className="text-xs text-muted hover:text-danger" onClick={() => toggleVariant(v)}>
                        {v.active ? 'Deactivate' : 'Activate'}
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              <div className="mb-3 flex flex-wrap gap-1.5">
                {form.baseUnit === 'KG' && (
                  <button
                    type="button"
                    className="rounded-md border border-brand/30 bg-brand-soft px-2 py-1 text-xs font-medium text-brand-dark hover:bg-brand/15"
                    onClick={async () => {
                      const existing = new Set((variants || []).map((v) => v.name.toLowerCase()));
                      const presets = [
                        { name: '250 g', unit: 'g', unitQuantity: 250, baseUnitQuantity: 0.25, sortOrder: 1 },
                        { name: '500 g', unit: 'g', unitQuantity: 500, baseUnitQuantity: 0.5, sortOrder: 2 },
                        { name: '1 kg', unit: 'kg', unitQuantity: 1, baseUnitQuantity: 1, sortOrder: 3 },
                      ];
                      for (const p of presets) {
                        if (existing.has(p.name.toLowerCase())) continue;
                        try {
                          const created = await api(`/admin/products/${id}/variants`, { method: 'POST', body: p });
                          setVariants((vs) => [...(vs || []), created]);
                        } catch (err) { toastError(err.message); break; }
                      }
                      toast('Standard 250g / 500g / 1kg packs ready');
                    }}
                  >
                    + 250g / 500g / 1kg set
                  </button>
                )}
                {form.baseUnit === 'PIECE' && (
                  <button
                    type="button"
                    className="rounded-md border border-brand/30 bg-brand-soft px-2 py-1 text-xs font-medium text-brand-dark hover:bg-brand/15"
                    onClick={() => setVariantForm({ sku: '', name: '1 piece', unit: 'pc', unitQuantity: '1', baseUnitQuantity: '1', sortOrder: '1' })}
                  >
                    Preset: 1 piece
                  </button>
                )}
                {form.baseUnit === 'BUNCH' && (
                  <button
                    type="button"
                    className="rounded-md border border-brand/30 bg-brand-soft px-2 py-1 text-xs font-medium text-brand-dark hover:bg-brand/15"
                    onClick={() => setVariantForm({ sku: '', name: '1 bunch', unit: 'bunch', unitQuantity: '1', baseUnitQuantity: '1', sortOrder: '1' })}
                  >
                    Preset: 1 bunch
                  </button>
                )}
              </div>
              <form onSubmit={addVariant} className="grid grid-cols-2 gap-2">
                <Field label="Pack name">
                  <input required placeholder="e.g. 250 g, 500 g, 1 kg" className={inputCls()} value={variantForm.name} onChange={(e) => setVariantForm({ ...variantForm, name: e.target.value })} />
                </Field>
                <Field label="SKU (optional)">
                  <input placeholder="Auto if blank" className={inputCls()} value={variantForm.sku} onChange={(e) => setVariantForm({ ...variantForm, sku: e.target.value })} />
                </Field>
                <Field label="Display unit">
                  <input placeholder="g, kg, pc, bunch" className={inputCls()} value={variantForm.unit} onChange={(e) => setVariantForm({ ...variantForm, unit: e.target.value })} />
                </Field>
                <Field label="Display qty">
                  <input type="number" step="any" min="0.001" required placeholder="e.g. 250 or 1" className={inputCls()} value={variantForm.unitQuantity} onChange={(e) => setVariantForm({ ...variantForm, unitQuantity: e.target.value })} />
                </Field>
                <Field label={`Base qty (${form.baseUnit})`} className="col-span-2" hint="How much base stock 1 pack deducts (e.g. 250 g = 0.25 KG, 500 g = 0.5 KG)">
                  <input type="number" step="any" min="0.001" required className={inputCls()} value={variantForm.baseUnitQuantity} onChange={(e) => setVariantForm({ ...variantForm, baseUnitQuantity: e.target.value })} />
                </Field>
                <button className="btn-secondary col-span-2" type="submit">Add variant</button>
              </form>
            </Card>
          )}
        </div>
      </div>

      {!isNew && priceCompare && priceCompare.length > 0 && (
        <Card className="p-4">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-semibold">Outlet pricing — all outlets</h2>
              <p className="text-xs text-muted">Each outlet can set its own selling price. Edit any row below or use Outlet pricing &amp; menu for bulk updates.</p>
            </div>
            <Link to="/availability" className="text-xs font-semibold text-brand hover:underline">Open Outlet pricing &amp; menu →</Link>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead>
                <tr className="border-b border-line text-left text-muted">
                  <th className="py-1.5 pr-3 font-medium">Outlet</th>
                  <th className="py-1.5 pr-3 font-medium">Variant</th>
                  <th className="py-1.5 pr-3 font-medium text-right">Cost</th>
                  <th className="py-1.5 pr-3 font-medium text-right">MRP</th>
                  <th className="py-1.5 pr-3 font-medium text-right">Price</th>
                  <th className="py-1.5 pr-3 font-medium text-right">Margin</th>
                  <th className="py-1.5 pr-3 font-medium text-right">Updated</th>
                  <th className="py-1.5 font-medium text-right">Action</th>
                </tr>
              </thead>
              <tbody>
                {priceCompare.map((r, i) => (
                  <tr key={i} className="border-b border-line last:border-0">
                    <td className="py-2 pr-3 font-medium">{r.storeName}</td>
                    <td className="py-2 pr-3">{r.variantName || 'Base item'}</td>
                    <td className="py-2 pr-3 text-right font-tabular">{r.costPrice != null ? money(r.costPrice) : '—'}</td>
                    <td className="py-2 pr-3 text-right font-tabular text-muted">{r.mrp != null ? money(r.mrp) : '—'}</td>
                    <td className="py-2 pr-3 text-right font-tabular font-semibold">{r.sellingPrice != null ? money(r.sellingPrice) : '—'}</td>
                    <td className="py-2 pr-3 text-right font-tabular">
                      {r.grossMarginPercent != null ? `${Number(r.grossMarginPercent).toFixed(1)}%` : '—'}
                    </td>
                    <td className="py-2 pr-3 text-right text-muted">{r.priceUpdatedAt ? new Date(r.priceUpdatedAt).toLocaleDateString() : '—'}</td>
                    <td className="py-2 text-right">
                      <button type="button" onClick={() => openPrice(r)} className="font-semibold text-brand hover:underline">
                        Edit price
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      <Modal open={!!pricing} onClose={() => setPricing(null)} title={pricing ? `Set price · ${pricing.storeName} (${pricing.variantName || 'Base item'})` : ''}>
        <form onSubmit={savePrice} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Selling price (₹)" required>
            <input type="number" step="0.01" min="0.01" required className={inputCls()} value={priceForm.sellingPrice}
              onChange={(e) => setPriceForm({ ...priceForm, sellingPrice: e.target.value })} />
          </Field>
          <Field label="MRP (₹)">
            <input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.mrp}
              onChange={(e) => setPriceForm({ ...priceForm, mrp: e.target.value })} />
          </Field>
          <Field label="Cost price (₹)">
            <input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.costPrice}
              onChange={(e) => setPriceForm({ ...priceForm, costPrice: e.target.value })} />
          </Field>
          <Field label="Competitor price (₹)">
            <input type="number" step="0.01" min="0" className={inputCls()} value={priceForm.competitorPrice}
              onChange={(e) => setPriceForm({ ...priceForm, competitorPrice: e.target.value })} />
          </Field>
          {Number(priceForm.sellingPrice) > 0 && priceForm.costPrice !== '' && Number(priceForm.costPrice) >= 0 && (
            <p className="col-span-full text-xs font-medium text-ink-soft">
              Estimated margin:{' '}
              <span className="font-tabular font-semibold text-brand">
                {(((Number(priceForm.sellingPrice) - Number(priceForm.costPrice)) / Number(priceForm.sellingPrice)) * 100).toFixed(1)}%
              </span>
            </p>
          )}
          <label className="col-span-full flex items-center gap-2 text-xs text-ink-soft">
            <input type="checkbox" checked={priceForm.provisional}
              onChange={(e) => setPriceForm({ ...priceForm, provisional: e.target.checked })} />
            Provisional price (pending final verification)
          </label>
          <div className="col-span-full flex justify-end gap-2 pt-2">
            <button type="button" className="btn-secondary" onClick={() => setPricing(null)} disabled={priceBusy}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={priceBusy}>{priceBusy ? 'Saving…' : 'Save price'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}


