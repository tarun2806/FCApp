import { useMemo, useState } from 'react';
import { ChevronDown, ChevronUp, Clock, HeartPulse, Info, Leaf, MapPin, PackageCheck, Utensils } from 'lucide-react';

const TAB_DEFS = [
  { id: 'overview', label: 'Overview & Care', icon: Info },
  { id: 'nutrition', label: 'Nutrition & Benefits', icon: HeartPulse },
  { id: 'sourcing', label: 'Sourcing & Storage', icon: MapPin },
];

export default function ProductInformation({ product, defaultOpen = false }) {
  const [open, setOpen] = useState(defaultOpen);
  const [activeTab, setActiveTab] = useState('overview');

  const groups = useMemo(() => {
    if (!product) return { overview: [], nutrition: [], sourcing: [] };
    const clean = (arr) => arr.filter((s) => s.value != null && String(s.value).trim() !== '');
    return {
      overview: clean([
        { label: 'About the Product', value: product.description, icon: Leaf },
        { label: 'How to Use', value: product.usageInstructions, icon: Utensils },
        { label: 'Dietary Preference', value: product.dietaryPreference, icon: Leaf },
      ]),
      nutrition: clean([
        { label: 'Ingredients', value: product.ingredients, icon: PackageCheck },
        { label: 'Nutritional Information', value: product.nutritionalInfo, icon: HeartPulse },
        { label: 'Health Benefits', value: product.healthBenefits, icon: Leaf },
      ]),
      sourcing: clean([
        { label: 'Shelf Life', value: product.shelfLife, icon: Clock },
        { label: 'Storage Type', value: product.storageType, icon: PackageCheck },
        { label: 'Storage Instructions', value: product.storageInstructions, icon: PackageCheck },
        { label: 'Country of Origin', value: product.originCountry, icon: MapPin },
        { label: 'Seller / Outlet', value: product.sellerName, icon: MapPin },
      ]),
    };
  }, [product]);

  if (!product) return null;

  const availableTabs = TAB_DEFS.filter((t) => groups[t.id].length > 0);
  const effectiveTab = availableTabs.some((t) => t.id === activeTab)
    ? activeTab
    : (availableTabs[0]?.id || 'overview');
  const rows = groups[effectiveTab] || [];

  return (
    <section aria-labelledby="info-heading" className="rounded-2xl border border-line bg-surface shadow-xs">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        className="flex w-full items-center justify-between p-4 text-left sm:p-5"
      >
        <div>
          <h2 id="info-heading" className="font-display text-base font-bold text-ink">
            Product Information
          </h2>
          <p className="mt-0.5 text-xs text-muted">
            Description, nutrition, storage &amp; sourcing details
          </p>
        </div>
        <span className="flex h-7 w-7 items-center justify-center rounded-full bg-stone-100 text-ink-soft">
          {open ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
        </span>
      </button>

      {open && (
        <div className="border-t border-line/70 px-4 pb-5 pt-3.5 sm:px-5">
          {availableTabs.length > 1 && (
            <div role="tablist" aria-label="Product information sections" className="mb-4 flex flex-wrap gap-1.5 rounded-xl bg-stone-100/80 p-1">
              {availableTabs.map((t) => {
                const Icon = t.icon;
                const selected = t.id === effectiveTab;
                return (
                  <button
                    key={t.id}
                    type="button"
                    role="tab"
                    aria-selected={selected}
                    onClick={() => setActiveTab(t.id)}
                    className={`inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-semibold transition ${
                      selected
                        ? 'bg-white text-brand-dark shadow-xs'
                        : 'text-ink-soft hover:text-ink'
                    }`}
                  >
                    <Icon size={14} />
                    <span className="truncate">{t.label}</span>
                  </button>
                );
              })}
            </div>
          )}

          {rows.length > 0 ? (
            <dl className="divide-y divide-stone-100">
              {rows.map((s) => {
                const RowIcon = s.icon;
                return (
                  <div key={s.label} className="grid gap-1.5 py-3 text-sm sm:grid-cols-3 sm:gap-4">
                    <dt className="flex items-center gap-1.5 font-medium text-muted">
                      <RowIcon size={14} className="shrink-0 text-brand" />
                      <span>{s.label}</span>
                    </dt>
                    <dd className="whitespace-pre-line leading-relaxed text-ink sm:col-span-2">{s.value}</dd>
                  </div>
                );
              })}
            </dl>
          ) : (
            <p className="py-2 text-sm text-muted">
              Fresh farm-to-doorstep produce sourced directly for your selected outlet.
            </p>
          )}

          <div className="mt-4 rounded-xl bg-stone-50 p-3 text-xs leading-relaxed text-muted">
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
