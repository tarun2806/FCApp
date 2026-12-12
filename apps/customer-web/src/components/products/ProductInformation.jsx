import { useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';

export default function ProductInformation({ product }) {
  const [open, setOpen] = useState(false);
  if (!product) return null;

  const sections = [
    { label: 'About the Product', value: product.description },
    { label: 'Ingredients', value: product.ingredients },
    { label: 'Nutritional Information', value: product.nutritionalInfo },
    { label: 'Health Benefits', value: product.healthBenefits },
    { label: 'How to Use (General Guidance)', value: product.usageInstructions },
    { label: 'Storage Instructions (General Guidance)', value: product.storageInstructions },
    { label: 'Shelf Life', value: product.shelfLife },
    { label: 'Country of Origin', value: product.originCountry },
    { label: 'Seller', value: product.sellerName },
  ].filter((s) => s.value != null && String(s.value).trim() !== '');

  return (
    <section aria-labelledby="info-heading" className="rounded-2xl border border-stone-200/80 bg-white shadow-xs">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        className="flex w-full items-center justify-between p-4 text-left sm:p-5"
      >
        <h2 id="info-heading" className="font-display text-base font-bold text-ink">
          Information
        </h2>
        <span className="flex h-7 w-7 items-center justify-center rounded-full bg-stone-100 text-ink-soft">
          {open ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
        </span>
      </button>

      {open && (
        <div className="border-t border-stone-100 px-4 pb-4 pt-3 sm:px-5 sm:pb-5">
          {sections.length > 0 && (
            <dl className="divide-y divide-stone-100">
              {sections.map((s) => (
                <div key={s.label} className="grid gap-1.5 py-2.5 text-sm sm:grid-cols-3 sm:gap-3">
                  <dt className="font-medium text-muted">{s.label}</dt>
                  <dd className="whitespace-pre-line text-ink sm:col-span-2">{s.value}</dd>
                </div>
              ))}
            </dl>
          )}
          <div className="mt-3 rounded-xl bg-stone-50 p-3 text-xs leading-relaxed text-muted">
            <p className="font-semibold text-ink-soft">Disclaimer</p>
            <p className="mt-1">
              Product images are for representation purposes. Fresh produce weight and appearance may vary slightly by harvest batch. Please check packaging or outlet details for batch-specific information where applicable.
            </p>
          </div>
        </div>
      )}
    </section>
  );
}
