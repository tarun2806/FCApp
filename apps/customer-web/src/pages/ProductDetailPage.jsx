import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { motion } from 'motion/react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { AvailabilityBadge, canAdd, Skeleton, Stepper, ErrorCard } from '../components/ui.jsx';
import { assetUrl, money, qty, variantLabel } from '../lib/format.js';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { useAddToCart } from '../lib/products.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

export default function ProductDetailPage() {
  const { slug } = useParams();
  const [params] = useSearchParams();
  const { location, setLocation, isAuthed } = useAuth();
  const { cart } = useCart();
  const toast = useToast();
  const storeId = Number(params.get('storeId')) || cart?.storeId || location?.storeId || null;

  const [product, setProduct] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [variantId, setVariantId] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [related, setRelated] = useState([]);
  const { add, adding } = useAddToCart();
  const [wishlisted, setWishlisted] = useState(false);
  const [imgFailed, setImgFailed] = useState(false);

  const load = async () => {
    setState('loading'); setError(null);
    try {
      // Explicit outlet (URL param / cart) wins; the saved location's
      // storeId is only a hint and is re-resolved against live discovery.
      let sid = Number(params.get('storeId')) || cart?.storeId || null;
      if (!sid && location) {
        // Saved storeId is only a hint — re-resolve against live discovery.
        const { pick, res } = await resolveBrowseOutlet(location);
        const patch = locationSyncPatch(location, res, pick);
        if (patch) setLocation({ ...location, ...patch });
        sid = pick?.storeId || null;
      }
      if (!sid) {
        sid = (await firstActiveStore())?.storeId || null;
      }
      if (!sid) { setState('error'); setError(new Error('No outlet is currently available. Set your location first.')); return; }
      rememberBrowseOutlet(sid);
      const p = await api(`/products/${slug}`, { auth: false, params: { storeId: sid } });
      setProduct(p);
      const first = p.variants?.[0];
      setVariantId(first?.variantId ?? null);
      setState('ready');
      // related: same category products at this outlet
      if (p.category?.id) {
        api(`/stores/${sid}/products`, { auth: false, params: { categoryId: p.category.id, size: 9 } })
          .then((r) => setRelated((r.content || []).filter((x) => x.slug !== slug).slice(0, 8)))
          .catch(() => {});
      }
      // wishlist state for authed users
      if (isAuthed) {
        api('/wishlist').then((list) => {
          const arr = Array.isArray(list) ? list : list?.content || [];
          setWishlisted(arr.some((i) => i.productId === p.id));
        }).catch(() => {});
      }
    } catch (e) { setError(e); setState('error'); }
  };

  useEffect(() => { load(); }, [slug, storeId]); // eslint-disable-line react-hooks/exhaustive-deps

  const variant = product?.variants?.find((v) => v.variantId === variantId) || product?.variants?.[0];
  const addable = variant && canAdd(variant.availabilityStatus);

  const handleAdd = async () => {
    if (!variant) return;
    const ok = await add(variant, quantity, product?.id);
    if (ok) toast.info('Added to cart', { label: 'View cart', onClick: () => {} });
  };

  const toggleWishlist = async () => {
    if (!isAuthed) { toast.info('Sign in to save items to your wishlist', { label: 'Sign in' }); return; }
    try {
      if (wishlisted) {
        await api(`/wishlist/items/${product.id}`, { method: 'DELETE' });
        setWishlisted(false); toast.toast('Removed from wishlist');
      } else {
        await api('/wishlist', { method: 'POST', body: { productId: product.id } });
        setWishlisted(true); toast.toast('Saved to wishlist');
      }
    } catch (e) { toast.error(e.message); }
  };

  if (state === 'loading') {
    return (
      <div className="grid gap-8 md:grid-cols-2">
        <Skeleton className="aspect-square" />
        <div className="space-y-4">
          <Skeleton className="h-7 w-2/3" /><Skeleton className="h-4 w-1/3" /><Skeleton className="h-24 w-full" /><Skeleton className="h-11 w-40" />
        </div>
      </div>
    );
  }
  if (state === 'error' || !product) return <ErrorCard error={error} onRetry={load} />;

  const img = imgFailed ? null : assetUrl(product.images?.[0]?.url || product.images?.[0]?.imageUrl);
  const mrp = variant?.mrp;
  const price = variant?.unitPrice;
  const discount = mrp && price && Number(mrp) > Number(price) ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;

  return (
    <div className="pb-24 md:pb-0">
      <nav className="mb-4 text-xs text-muted">
        <Link to="/" className="inline-block py-1 hover:text-brand">Home</Link>
        {product.category && <> / <Link to={`/c/${product.category.slug}`} className="inline-block py-1 hover:text-brand">{product.category.name}</Link></>}
        {' / '}<span>{product.name}</span>
      </nav>

      <div className="grid gap-8 md:grid-cols-2">
        <FadeIn className="overflow-hidden rounded-xl border border-black/[0.06] bg-white shadow-xs">
          <motion.div
            initial={{ opacity: 0, scale: 1.04 }} animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
            className="aspect-square w-full"
          >
            {img ? <img src={img} alt={product.name} className="h-full w-full object-cover" onError={() => setImgFailed(true)} />
              : <CategoryFallbackIllustration product={product} categorySlug={product.category?.slug} categoryName={product.category?.name} className="h-full w-full" />}
          </motion.div>
        </FadeIn>

        <div className="flex flex-col gap-4">
          <FadeIn>
            <div>
              <h1 className="text-2xl font-bold tracking-tight">{product.name}</h1>
              {product.nameKn && <p className="mt-1 text-lg text-ink-soft" lang="kn">{product.nameKn}</p>}
              {product.description && <p className="mt-2 text-sm leading-relaxed text-ink-soft">{product.description}</p>}
            </div>
          </FadeIn>

          <FadeIn delay={0.08}>
          {product.variants?.length > 1 && (
            <div>
              <p className="mb-2 text-sm font-medium">Choose variant</p>
              <div className="flex flex-wrap gap-2">
                {product.variants.map((v) => (
                  <button key={v.variantId} onClick={() => setVariantId(v.variantId)}
                    className={`rounded-full border px-4 py-2 text-sm font-medium ${v.variantId === variant?.variantId ? 'border-brand bg-brand-soft text-brand-dark' : 'border-line bg-white hover:border-brand'}`}>
                    {variantLabel(v.name, v.unit)}
                  </button>
                ))}
              </div>
            </div>
          )}
          </FadeIn>

          {variant && (
            <div className="flex items-center gap-3">
              <AvailabilityBadge status={variant.availabilityStatus} availableQty={variant.availableQty} />
              {variant.availabilityStatus === 'LOW_STOCK' && variant.availableQty != null && (
                <span className="text-xs text-warning">Only {qty(variant.availableQty)} left</span>
              )}
            </div>
          )}

          <div className="flex items-baseline gap-2">
            <span className="font-tabular text-2xl font-bold">{money(price)}</span>
            {mrp && Number(mrp) > Number(price) && (
              <>
                <span className="font-tabular text-sm text-muted line-through">{money(mrp)}</span>
                {discount && <span className="rounded-full bg-accent-soft px-2 py-0.5 text-xs font-bold text-accent">{discount}% off</span>}
              </>
            )}
            {variant?.unit && <span className="text-xs text-muted">per {variant.unit}</span>}
          </div>

          <FadeIn delay={0.16}>
          <div className="flex flex-wrap items-center gap-3">
            {addable ? (
              <>
                <Stepper value={quantity} onChange={setQuantity} min={1} />
                <button onClick={handleAdd} disabled={adding}
                  className="h-11 rounded-md bg-brand px-6 font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
                  {adding ? 'Adding…' : 'Add to Cart'}
                </button>
              </>
            ) : (
              <button disabled className="h-11 rounded-md bg-neutral-soft px-6 font-semibold text-neutral">
                {variant?.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of Stock' : 'Not available at this outlet'}
              </button>
            )}
            <button onClick={toggleWishlist} className="h-11 rounded-md border border-line px-4 text-sm font-medium hover:border-brand" aria-label="Toggle wishlist">
              {wishlisted ? '♥ Saved' : '♡ Wishlist'}
            </button>
          </div>
          </FadeIn>

          <p className="text-xs text-muted">Available at your selected outlet. Prices and stock are outlet-specific.</p>
        </div>
      </div>

      {related.length > 0 && (
        <section className="mt-12">
          <h2 className="mb-3 text-lg font-semibold">You may also like</h2>
          <Stagger className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
            {related.map((p) => {
              const v = p.variants?.[0];
              return (
                <StaggerItem key={p.productId} className="min-w-0">
                <Link to={`/p/${p.slug}?storeId=${storeId}`}
                  className="overflow-hidden rounded-md border border-line bg-white shadow-card hover:border-brand">
                  <div className="aspect-square overflow-hidden bg-gradient-to-br from-brand-soft/70 via-[#f3efe6] to-brand-soft/50">{p.imageUrl ? <img src={assetUrl(p.imageUrl)} alt={p.name} className="h-full w-full object-cover" loading="lazy" decoding="async" /> : <CategoryFallbackIllustration product={p} className="h-full w-full" />}</div>
                  <div className="p-2.5 sm:p-3">
                    <p className="line-clamp-2 text-sm font-semibold">{p.name}</p>
                    <p className="mt-1 font-tabular text-sm font-bold">{money(v?.unitPrice)}</p>
                  </div>
                </Link>
                </StaggerItem>
              );
            })}
          </Stagger>
        </section>
      )}

      {/* Sticky mobile add-to-cart */}
      {addable && variant && (
        <motion.div
          initial={{ y: '100%' }} animate={{ y: 0 }}
          transition={{ type: 'spring', stiffness: 320, damping: 32 }}
          className="fixed inset-x-0 bottom-[calc(4rem+env(safe-area-inset-bottom))] z-40 border-t border-line bg-white px-4 py-2.5 shadow-pop md:hidden"
        >
          <div className="mx-auto flex max-w-md items-center gap-3">
            <div className="min-w-0">
              <p className="font-tabular text-base font-bold">{money(price)}</p>
              {variant?.unit && <p className="text-[11px] text-muted">per {variant.unit}</p>}
            </div>
            <div className="ml-auto flex items-center gap-2">
              <Stepper value={quantity} onChange={setQuantity} min={1} />
              <button onClick={handleAdd} disabled={adding}
                className="h-10 rounded-md bg-brand px-5 text-sm font-bold text-white hover:bg-brand-dark disabled:opacity-50">
                {adding ? '…' : 'Add'}
              </button>
            </div>
          </div>
        </motion.div>
      )}
    </div>
  );
}
