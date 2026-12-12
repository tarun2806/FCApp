import { useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';

const HIGHLIGHT_LABELS = {
  productType: 'Product Type',
  variety: 'Variety',
  dietaryPreference: 'Dietary Preference',
  originCountry: 'Country of Origin',
  seasonality: 'Seasonality',
  goodFor: 'Good For',
  topNutrients: 'Top Nutrients',
  keyFeatures: 'Key Features',
  packagingType: 'Packaging',
  storageType: 'Storage',
  freshness: 'Freshness',
  usage: 'Usage',
};

export default function ProductHighlights({ product }) {
  const [expanded, setExpanded] = useState(false);

  if (!product) return null;

  const rows = [];
  const push = (label, value) => {
    if (value != null && String(value).trim() !== '') {
      rows.push({ label, value: String(value).trim() });
    }
  };

  push('Product Type', product.productType || product.category?.name);
  push('Dietary Preference', product.dietaryPreference);
  push('Origin', product.originCountry);
  push('Storage', product.storageType);

  if (product.highlights && typeof product.highlights === 'object') {
    for (const [k, v] of Object.entries(product.highlights)) {
      const label = HIGHLIGHT_LABELS[k] || k.replace(/([A-Z])/g, ' $1').replace(/^./, (c) => c.toUpperCase());
      if (!rows.some((r) => r.label.toLowerCase() === label.toLowerCase())) {
        push(label, v);
      }
    }
  }

  if (rows.length === 0) return null;

  const visible = expanded || rows.length <= 4 ? rows : rows.slice(0, 4);

  return (
    <section aria-labelledby="highlights-heading" className="rounded-2xl border border-stone-200/80 bg-white p-4 shadow-xs sm:p-5">
      <div className="flex items-center justify-between">
        <h2 id="highlights-heading" className="font-display text-base font-bold text-ink">
          Highlights
        </h2>
      </div>
      <dl className="mt-3 divide-y divide-stone-100">
        {visible.map((row) => (
          <div key={row.label} className="grid grid-cols-3 gap-3 py-2.5 text-sm">
            <dt className="text-muted">{row.label}</dt>
            <dd className="col-span-2 font-medium text-ink">{row.value}</dd>
          </div>
        ))}
      </dl>
      {rows.length > 4 && (
        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          className="mt-2 inline-flex w-full items-center justify-center gap-1 rounded-xl border border-stone-200 bg-stone-50 py-2 text-xs font-semibold text-brand hover:bg-brand-soft/40"
        >
          {expanded ? (
            <>View less <ChevronUp size={14} /></>
          ) : (
            <>View more ({rows.length - 4}) <ChevronDown size={14} /></>
          )}
        </button>
      )}
    </section>
  );
}
