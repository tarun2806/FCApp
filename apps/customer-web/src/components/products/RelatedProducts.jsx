import { ProductCard } from '../ui.jsx';

export default function RelatedProducts({
  products = [],
  storeId,
  onAdd,
  addingId,
}) {
  if (!products || products.length === 0) return null;

  return (
    <section aria-labelledby="related-heading" className="mt-10">
      <h2 id="related-heading" className="mb-3 font-display text-lg font-bold tracking-tight text-ink">
        You Might Also Like
      </h2>
      <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6">
        {products.map((p) => (
          <div key={p.productId} className="min-w-0">
            <ProductCard
              product={{ ...p, storeId }}
              onAdd={onAdd}
              adding={addingId === p.variants?.[0]?.variantId}
            />
          </div>
        ))}
      </div>
    </section>
  );
}
