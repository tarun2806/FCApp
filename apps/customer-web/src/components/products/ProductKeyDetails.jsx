import { ShieldCheck, Truck } from 'lucide-react';
import { variantLabel } from '../../lib/format.js';

export default function ProductKeyDetails({ product, variant }) {
  if (!product) return null;

  const netQty = variant ? variantLabel(variant.name, variant.unit) : null;
  const items = [
    { label: 'Brand', value: product.brand },
    { label: 'Country of Origin', value: product.originCountry },
    { label: 'Product Type', value: product.productType || product.category?.name },
    { label: 'Net Quantity', value: netQty },
    { label: 'Dietary Preference', value: product.dietaryPreference },
    { label: 'Shelf Life', value: product.shelfLife },
    { label: 'Storage Type', value: product.storageType },
    { label: 'Seller', value: product.sellerName },
  ].filter((x) => x.value != null && String(x.value).trim() !== '');

  return (
    <section aria-labelledby="key-details-heading" className="rounded-2xl border border-stone-200/80 bg-white p-4 shadow-xs sm:p-5">
      <h2 id="key-details-heading" className="font-display text-base font-bold text-ink">
        Key details
      </h2>

      {items.length > 0 && (
        <dl className="mt-3 grid grid-cols-2 gap-2.5">
          {items.map((item) => (
            <div key={item.label} className="rounded-xl bg-stone-50/90 px-3 py-2.5">
              <dt className="text-[10px] font-semibold uppercase tracking-wide text-muted">{item.label}</dt>
              <dd className="mt-0.5 text-sm font-semibold text-ink">{item.value}</dd>
            </div>
          ))}
        </dl>
      )}

      <div className="mt-3 grid grid-cols-2 gap-2.5">
        <div className="flex items-center gap-2.5 rounded-xl border border-stone-100 bg-brand-soft/30 px-3 py-2.5">
          <ShieldCheck size={18} className="shrink-0 text-brand" />
          <span className="text-xs font-medium text-ink">Outlet-verified fresh produce</span>
        </div>
        <div className="flex items-center gap-2.5 rounded-xl border border-stone-100 bg-brand-soft/30 px-3 py-2.5">
          <Truck size={18} className="shrink-0 text-brand" />
          <span className="text-xs font-medium text-ink">Fast local outlet delivery</span>
        </div>
      </div>
    </section>
  );
}
