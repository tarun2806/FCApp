import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, ChevronDown, HelpCircle, MessageSquarePlus, Search, X } from 'lucide-react';

import { FAQ_CATEGORIES, FAQ_ITEMS } from '../content/faq.js';
import { FadeIn } from '../components/animate.jsx';

export default function FaqPage() {
  const [category, setCategory] = useState('all');
  const [query, setQuery] = useState('');

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return FAQ_ITEMS.filter((item) => {
      if (category !== 'all' && item.category !== category) return false;
      if (!q) return true;
      return item.q.toLowerCase().includes(q) || item.a.toLowerCase().includes(q);
    });
  }, [category, query]);

  return (
    <div className="mx-auto max-w-3xl">
      <FadeIn>
        <div className="rounded-2xl border border-brand-soft bg-gradient-to-br from-brand-soft/70 via-white to-canvas p-6 shadow-xs sm:p-8">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-brand">
            <HelpCircle size={15} /> Help Center
          </div>
          <h1 className="mt-2 font-display text-2xl font-bold text-ink sm:text-3xl">
            Frequently Asked Questions
          </h1>
          <p className="mt-1.5 text-sm text-ink-soft">
            Everything you need to know about ordering, delivery zones, pricing, payments, and support on Farmers2Customers.
          </p>

          <div className="relative mt-5">
            <Search size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-muted" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search questions (e.g. refund, delivery, coupon, OTP)…"
              aria-label="Search FAQs"
              className="h-11 w-full rounded-xl border border-line bg-white pl-10 pr-9 text-sm outline-none transition focus:border-brand focus:ring-2 focus:ring-brand-soft"
            />
            {query && (
              <button
                type="button"
                onClick={() => setQuery('')}
                aria-label="Clear search"
                className="absolute right-3 top-1/2 -translate-y-1/2 text-muted hover:text-ink"
              >
                <X size={15} />
              </button>
            )}
          </div>
        </div>
      </FadeIn>

      <div className="mt-5 flex gap-1.5 overflow-x-auto pb-1">
        {FAQ_CATEGORIES.map((c) => (
          <button
            key={c.id}
            type="button"
            onClick={() => setCategory(c.id)}
            className={`shrink-0 rounded-full px-3.5 py-1.5 text-xs font-semibold transition ${
              category === c.id
                ? 'bg-brand text-white shadow-xs'
                : 'border border-line bg-white text-ink-soft hover:border-brand/40 hover:text-ink'
            }`}
          >
            {c.label}
          </button>
        ))}
      </div>

      <p className="mt-4 text-xs text-muted">
        Showing {filtered.length} {filtered.length === 1 ? 'question' : 'questions'}
      </p>

      {filtered.length === 0 ? (
        <div className="mt-4 rounded-xl border border-line bg-white p-8 text-center">
          <p className="text-sm font-semibold text-ink">No matching questions found</p>
          <p className="mt-1 text-xs text-muted">Try a different keyword or reach out directly via Help & Support.</p>
          <div className="mt-4 flex justify-center gap-2">
            <button
              type="button"
              onClick={() => { setQuery(''); setCategory('all'); }}
              className="rounded-lg border border-line px-4 py-2 text-xs font-semibold text-ink-soft hover:bg-neutral-soft"
            >
              Reset filters
            </button>
            <Link
              to="/support"
              className="inline-flex items-center gap-1.5 rounded-lg bg-brand px-4 py-2 text-xs font-semibold text-white hover:bg-brand-dark"
            >
              Ask support <ArrowRight size={13} />
            </Link>
          </div>
        </div>
      ) : (
        <div className="mt-3 space-y-2.5">
          {filtered.map((item, i) => (
            <details
              key={item.q}
              open={i === 0 && (query.trim().length > 0 || category !== 'all')}
              className="group rounded-xl border border-black/[0.06] bg-white shadow-xs transition open:border-brand/35"
            >
              <summary className="flex cursor-pointer list-none items-center justify-between gap-3 p-4 text-sm font-semibold text-ink">
                <span>{item.q}</span>
                <ChevronDown size={16} className="shrink-0 text-muted transition-transform group-open:rotate-180 group-open:text-brand" />
              </summary>
              <div className="border-t border-line/60 px-4 pb-4 pt-3 text-sm leading-relaxed text-ink-soft">
                <p>{item.a}</p>
                {item.link && (
                  <Link
                    to={item.link.to}
                    className="mt-2.5 inline-flex items-center gap-1 text-xs font-semibold text-brand hover:underline"
                  >
                    {item.link.label} <ArrowRight size={12} />
                  </Link>
                )}
              </div>
            </details>
          ))}
        </div>
      )}

      <div className="mt-8 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
        <div>
          <h2 className="font-display text-base font-bold text-ink">Still have questions?</h2>
          <p className="mt-0.5 text-xs text-muted">Start a live support conversation or check our contact details.</p>
        </div>
        <div className="flex gap-2">
          <Link
            to="/contact"
            className="inline-flex h-10 items-center rounded-lg border border-line px-4 text-xs font-semibold text-ink-soft hover:bg-neutral-soft"
          >
            Contact us
          </Link>
          <Link
            to="/support"
            className="inline-flex h-10 items-center gap-1.5 rounded-lg bg-brand px-4 text-xs font-semibold text-white hover:bg-brand-dark"
          >
            <MessageSquarePlus size={14} /> Help & Support
          </Link>
        </div>
      </div>
    </div>
  );
}
