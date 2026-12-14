import { Link } from 'react-router-dom';

import { ProductCard } from './ui.jsx';
import { FadeIn } from './animate.jsx';

/** Horizontal snap rail of compact product cards for home/catalogue sections. */
export default function ProductRail({ title, seeAllTo, products, onAdd, addingId, storeId }) {
  if (!products?.length) return null;
  return (
    <section>
      <div className="mb-2.5 flex items-center justify-between">
        <h2 className="font-display text-xl font-bold tracking-tight">{title}</h2>
        {seeAllTo && (
          <Link to={seeAllTo} className="inline-flex items-center py-1.5 text-sm font-medium text-brand hover:underline">See all</Link>
        )}
      </div>
      <FadeIn className="rail-scroll">
      <div className="-mx-4 flex snap-x snap-mandatory gap-2.5 overflow-x-auto scroll-smooth px-4 pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {products.map((p) => (
          <div key={p.productId} className="w-[44%] shrink-0 snap-start sm:w-[28%] md:w-[22%] lg:w-[17.5%] xl:w-[15.5%]">
            <ProductCard product={{ ...p, storeId: p.storeId ?? storeId }} onAdd={onAdd} adding={addingId === p.variants?.[0]?.variantId} />
          </div>
        ))}
      </div>
      </FadeIn>
    </section>
  );
}
