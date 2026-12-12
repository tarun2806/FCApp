import { useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';

export default function ProductOverviewFaq({ product }) {
  const [openFaq, setOpenFaq] = useState(0);
  if (!product) return null;

  const faqs = [
    product.storageInstructions && {
      q: `How should I store ${product.name}?`,
      a: `General storage guidance: ${product.storageInstructions}${product.shelfLife ? ` Verified shelf life: ${product.shelfLife}.` : ''}`,
    },
    product.shelfLife && {
      q: `What is the shelf life of ${product.name}?`,
      a: `Verified shelf life: ${product.shelfLife}.`,
    },
    product.originCountry && {
      q: `What is the country of origin for ${product.name}?`,
      a: `Country of origin: ${product.originCountry}.`,
    },
    product.usageInstructions && {
      q: `How can I use ${product.name}?`,
      a: `General usage guidance: ${product.usageInstructions}`,
    },
    {
      q: 'Why do prices or stock vary by location?',
      a: 'Farmers2Customers operates local neighbourhood outlets with real-time outlet inventory, local pricing, and outlet-specific operating hours.',
    },
  ].filter(Boolean);

  const hasOverview = Boolean(product.description || product.usageInstructions || product.storageInstructions);

  return (
    <div className="mt-10 space-y-6">
      {hasOverview && (
        <section className="rounded-2xl border border-stone-200/80 bg-white p-5 shadow-xs sm:p-6">
          <h2 className="font-display text-lg font-bold text-ink">
            {product.name} — Product Guide
          </h2>
          {product.description && (
            <p className="mt-2 text-sm leading-relaxed text-ink-soft">{product.description}</p>
          )}

          {(product.usageInstructions || product.storageInstructions) && (
            <div className="mt-4 grid gap-4 sm:grid-cols-2">
              {product.usageInstructions && (
                <div className="rounded-xl bg-stone-50 p-4">
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="font-display text-sm font-bold text-ink">How to Use</h3>
                    <span className="rounded-full bg-stone-200/70 px-2 py-0.5 text-[10px] font-semibold text-ink-soft">
                      General guidance
                    </span>
                  </div>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{product.usageInstructions}</p>
                </div>
              )}
              {product.storageInstructions && (
                <div className="rounded-xl bg-stone-50 p-4">
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="font-display text-sm font-bold text-ink">Storage Guidance</h3>
                    <span className="rounded-full bg-stone-200/70 px-2 py-0.5 text-[10px] font-semibold text-ink-soft">
                      General guidance
                    </span>
                  </div>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{product.storageInstructions}</p>
                  {product.shelfLife && (
                    <p className="mt-1.5 text-xs font-semibold text-brand-dark">Verified shelf life: {product.shelfLife}</p>
                  )}
                </div>
              )}
            </div>
          )}
        </section>
      )}

      {faqs.length > 0 && (
        <section aria-labelledby="product-faq-heading" className="rounded-2xl border border-stone-200/80 bg-white p-5 shadow-xs sm:p-6">
          <h2 id="product-faq-heading" className="font-display text-lg font-bold text-ink">
            Frequently Asked Questions
          </h2>
          <div className="mt-3 divide-y divide-stone-100">
            {faqs.map((item, idx) => {
              const isOpen = openFaq === idx;
              return (
                <div key={item.q} className="py-2.5">
                  <button
                    type="button"
                    onClick={() => setOpenFaq(isOpen ? -1 : idx)}
                    aria-expanded={isOpen}
                    className="flex w-full items-center justify-between gap-3 py-1 text-left text-sm font-semibold text-ink hover:text-brand"
                  >
                    <span>{item.q}</span>
                    {isOpen ? <ChevronUp size={16} className="shrink-0 text-muted" /> : <ChevronDown size={16} className="shrink-0 text-muted" />}
                  </button>
                  {isOpen && (
                    <p className="mt-1.5 pr-6 text-sm leading-relaxed text-ink-soft">{item.a}</p>
                  )}
                </div>
              );
            })}
          </div>
        </section>
      )}
    </div>
  );
}
