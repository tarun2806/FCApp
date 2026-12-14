import { CheckCircle2, Leaf, ShieldCheck, Truck } from 'lucide-react';

const PILLARS = [
  {
    icon: Leaf,
    title: 'Handpicked Daily Freshness',
    desc: 'Vegetables, fruits, leafy greens, flowers, sprouts, and dairy curated fresh every morning.',
  },
  {
    icon: ShieldCheck,
    title: 'Hygienically Packed',
    desc: 'Sorted, cleaned, and packed with care so delicate greens and produce arrive intact.',
  },
  {
    icon: CheckCircle2,
    title: 'Honest Local Pricing',
    desc: 'Clear pack weights, transparent pricing, and real-time stock availability on every item.',
  },
  {
    icon: Truck,
    title: 'Reliable Doorstep Delivery',
    desc: 'Address-verified delivery within our active service area with live order tracking.',
  },
];

export default function WhyChooseF2C() {
  return (
    <section
      aria-labelledby="why-f2c-heading"
      className="overflow-hidden rounded-[22px] border border-line bg-surface shadow-card"
    >
      <div className="grid lg:grid-cols-[0.85fr_1.15fr]">
        <div className="flex flex-col justify-center bg-brand p-6 text-white sm:p-8">
          <span className="inline-flex w-fit rounded-full bg-purple px-3 py-1 text-[11px] font-bold uppercase tracking-wider text-white">
            Why Farmers2Customers
          </span>
          <h2 id="why-f2c-heading" className="mt-3 font-display text-2xl font-extrabold leading-tight tracking-tight text-white sm:text-3xl">
            Good Food Starts Close to Home
          </h2>
          <p className="mt-2.5 text-sm leading-relaxed text-sand/90">
            We focus on quality over clutter — bringing farm-fresh produce, flowers, and kitchen essentials straight to your doorstep.
          </p>
        </div>

        <div className="grid gap-3.5 p-5 sm:grid-cols-2 sm:p-7">
          {PILLARS.map(({ icon: Icon, title, desc }) => (
            <div
              key={title}
              className="flex flex-col rounded-[14px] border border-line bg-sand-light/45 p-4 transition hover:border-brand/30 hover:bg-sand-light/75"
            >
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand text-white">
                <Icon size={17} aria-hidden="true" />
              </span>
              <h3 className="mt-3 font-display text-sm font-bold text-brand">{title}</h3>
              <p className="mt-1 text-xs leading-relaxed text-ink-soft">{desc}</p>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
