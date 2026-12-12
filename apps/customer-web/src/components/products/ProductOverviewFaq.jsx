import { useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';

export default function ProductOverviewFaq({ product }) {
  const [openFaq, setOpenFaq] = useState(0);
  if (!product) return null;

  const faqs = [
    {
      q: `How fresh is ${product.name} at Farmers2Customers?`,
      a: `${product.name} is sourced directly and stocked at your selected local outlet (${product.sellerName || 'Farmers2Customers'}) for same-day packing and delivery.`,
    },
    product.storageInstructions && {
      q: `How should I store ${product.name}?`,
      a: product.storageInstructions + (product.shelfLife ? ` Typical shelf life: ${product.shelfLife}.` : ''),
    },
    product.usageInstructions && {
      q: `How can I use ${product.name}?`,
      a: product.usageInstructions,
    },
    {
      q: 'Why do prices or stock vary by location?',
      a: 'Farmers2Customers operates local neighbourhood outlets with real-time outlet inventory and competitive local pricing.',
    },
  ].filter(Boolean);

  return (
    <div className="mt-10 space-y-6">
      {/* Structured product overview */}
      <section className="rounded-2xl border border-stone-200/80 bg-white p-5 shadow-xs sm:p-6">
        <h2 className="font-display text-lg font-bold text-ink">
          Buy Fresh {product.name} Online
        </h2>
        {product.description && (
          <p className="mt-2 text-sm leading-relaxed text-ink-soft">{product.description}</p>
        )}

        <div className="mt-4 grid gap-4 sm:grid-cols-2">
          {product.usageInstructions && (
            <div className="rounded-xl bg-stone-50 p-4">
              <h3 className="font-display text-sm font-bold text-ink">How to Use</h3>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{product.usageInstructions}</p>
            </div>
          )}
          {product.storageInstructions && (
            <div className="rounded-xl bg-stone-50 p-4">
              <h3 className="font-display text-sm font-bold text-ink">Storage & Shelf Life</h3>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{product.storageInstructions}</p>
              {product.shelfLife && (
                <p className="mt-1.5 text-xs font-semibold text-brand-dark">Shelf life: {product.shelfLife}</p>
              )}
            </div>
          )}
        </div>
      </section>

      {/* Product FAQs */}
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
    </div>
  );
}
