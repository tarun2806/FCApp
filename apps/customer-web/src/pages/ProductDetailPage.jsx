import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { Heart, Minus, Plus, Share2, ShoppingBag, Zap } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';
import { useToast } from '../lib/toast.jsx';
import { AvailabilityBadge, canAdd, Skeleton, Stepper, ErrorCard } from '../components/ui.jsx';
import ProductImageGallery from '../components/products/ProductImageGallery.jsx';
import ProductHighlights from '../components/products/ProductHighlights.jsx';
import ProductKeyDetails from '../components/products/ProductKeyDetails.jsx';
import ProductInformation from '../components/products/ProductInformation.jsx';
import ProductOverviewFaq from '../components/products/ProductOverviewFaq.jsx';
import RelatedProducts from '../components/products/RelatedProducts.jsx';
import { assetUrl, money, qty, variantLabel } from '../lib/format.js';
import { useAddToCart } from '../lib/products.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';

export default function ProductDetailPage() {
  const { slug } = useParams();
  const [params] = useSearchParams();
  const { location, setLocation, isAuthed } = useAuth();
  const { cart, itemCount, setQuantity: setCartQuantity } = useCart();
  const { openCart } = useCartDrawer();
  const { openLogin } = useLoginModal();
  const toast = useToast();
  const storeId = Number(params.get('storeId')) || cart?.storeId || location?.storeId || null;

  const [product, setProduct] = useState(null);
  const [resolvedStoreId, setResolvedStoreId] = useState(storeId);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [variantId, setVariantId] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [related, setRelated] = useState([]);
  const { add, adding } = useAddToCart();
  const [wishlisted, setWishlisted] = useState(false);

  const load = async () => {
    setState('loading');
    setError(null);
    try {
      let sid = Number(params.get('storeId')) || cart?.storeId || null;
      if (!sid && location) {
        const { pick, res } = await resolveBrowseOutlet(location);
        const patch = locationSyncPatch(location, res, pick);
        if (patch) setLocation({ ...location, ...patch });
        sid = pick?.storeId || null;
      }
      if (!sid) {
        sid = (await firstActiveStore())?.storeId || null;
      }
      if (!sid) {
        setState('error');
        setError(new Error('No outlet is currently available. Set your location first.'));
        return;
      }
      setResolvedStoreId(sid);
      rememberBrowseOutlet(sid);
      const p = await api(`/products/${slug}`, { auth: false, params: { storeId: sid } });
      setProduct(p);
      const first = p.variants?.[0];
      setVariantId(first?.variantId ?? null);
      setState('ready');

      if (p.category?.id) {
        api(`/stores/${sid}/products`, { auth: false, params: { categoryId: p.category.id, size: 9 } })
          .then((r) => setRelated((r.content || []).filter((x) => x.slug !== slug).slice(0, 8)))
          .catch(() => {});
      }
      if (isAuthed) {
        api('/wishlist')
          .then((list) => {
            const arr = Array.isArray(list) ? list : list?.content || [];
            setWishlisted(arr.some((i) => i.productId === p.id));
          })
          .catch(() => {});
      }
    } catch (e) {
      setError(e);
      setState('error');
    }
  };

  useEffect(() => {
    window.scrollTo(0, 0);
    setQuantity(1);
    load();
  }, [slug, storeId]); // eslint-disable-line react-hooks/exhaustive-deps

  const variant = product?.variants?.find((v) => v.variantId === variantId) || product?.variants?.[0];
  const addable = variant && canAdd(variant.availabilityStatus);
  const inCartQty = cart?.items?.find((i) => String(i.variantId) === String(variant?.variantId))?.quantity || 0;

  const handleAdd = async () => {
    if (!variant) return;
    const ok = await add(variant, quantity, product?.id);
    if (ok) toast.info('Added to cart', { label: 'View cart', onClick: openCart });
  };

  const toggleWishlist = async () => {
    if (!isAuthed) {
      openLogin();
      return;
    }
    try {
      if (wishlisted) {
        await api(`/wishlist/items/${product.id}`, { method: 'DELETE' });
        setWishlisted(false);
        toast.toast('Removed from wishlist');
      } else {
        await api('/wishlist', { method: 'POST', body: { productId: product.id } });
        setWishlisted(true);
        toast.toast('Saved to wishlist');
      }
    } catch (e) {
      toast.error(e.message);
    }
  };

  const handleShare = async () => {
    const url = window.location.href;
    try {
      if (navigator.share) {
        await navigator.share({ title: product?.name, url });
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(url);
        toast.toast('Product link copied');
      }
    } catch {
      /* user cancelled share */
    }
  };

  if (state === 'loading') {
    return (
      <div className="grid gap-8 md:grid-cols-2">
        <Skeleton className="aspect-square rounded-2xl" />
        <div className="space-y-4">
          <Skeleton className="h-7 w-2/3" />
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-11 w-40" />
        </div>
      </div>
    );
  }
  if (state === 'error' || !product) return <ErrorCard error={error} onRetry={load} />;

  const gallery = (product.images || [])
    .map((im) => ({ ...im, src: assetUrl(im.url || im.imageUrl) }))
    .filter((im) => im.src);
  const mrp = variant?.mrp;
  const price = variant?.unitPrice;
  const savings = mrp && price && Number(mrp) > Number(price) ? Math.round(Number(mrp) - Number(price)) : null;
  const discountPct = mrp && price && Number(mrp) > Number(price) ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;

  const quickBadges = [
    ['Product Type', product.productType || product.category?.name],
    ['Dietary', product.dietaryPreference],
    ['Origin', product.originCountry],
    ['Good For', product.highlights?.goodFor],
    ['Top Nutrients', product.highlights?.topNutrients],
    ['Freshness', product.highlights?.freshness],
  ].filter(([, v]) => v && String(v).trim() !== '');

  const renderCartAction = (fullWidth = false) => {
    if (!addable) {
      return (
        <button
          type="button"
          disabled
          className={`h-11 rounded-xl bg-neutral-soft px-6 text-sm font-semibold text-neutral ${fullWidth ? 'w-full' : ''}`}
        >
          {variant?.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of Stock' : 'Not available at this outlet'}
        </button>
      );
    }
    if (inCartQty > 0) {
      return (
        <div className={`flex h-11 items-center justify-between rounded-xl border border-brand bg-brand text-white shadow-xs ${fullWidth ? 'w-full px-4' : 'gap-3 px-2'}`}>
          <button
            type="button"
            onClick={() => setCartQuantity(variant.variantId, inCartQty - 1, { productId: product.id, name: product.name })}
            className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-brand-dark"
            aria-label={`Decrease ${product.name} quantity`}
          >
            <Minus size={16} />
          </button>
          <span className="font-tabular text-sm font-bold">{qty(inCartQty)} in cart</span>
          <button
            type="button"
            onClick={() => setCartQuantity(variant.variantId, inCartQty + 1, { productId: product.id, name: product.name })}
            className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-brand-dark"
            aria-label={`Increase ${product.name} quantity`}
          >
            <Plus size={16} />
          </button>
        </div>
      );
    }
    return (
      <button
        type="button"
        onClick={handleAdd}
        disabled={adding}
        className={`h-11 rounded-xl bg-brand px-6 font-display text-sm font-bold text-white shadow-xs transition hover:bg-brand-dark disabled:opacity-50 ${fullWidth ? 'w-full' : 'flex-1 sm:flex-none'}`}
      >
        {adding ? 'Adding…' : 'Add to Cart'}
      </button>
    );
  };

  return (
    <div className="pb-24 md:pb-10">
      {/* Breadcrumb */}
      <nav aria-label="Breadcrumb" className="mb-4 flex flex-wrap items-center gap-1.5 text-xs text-muted">
        <Link to="/" className="hover:text-brand">Home</Link>
        {product.category && (
          <>
            <span>/</span>
            <Link to={`/c/${product.category.slug}`} className="hover:text-brand">
              {product.category.name}
            </Link>
          </>
        )}
        <span>/</span>
        <span className="truncate font-medium text-ink">{product.name}</span>
      </nav>

      {/* Main two-column layout */}
      <div className="grid gap-6 lg:grid-cols-12 lg:gap-8">
        {/* Left column: Image Gallery + Desktop Primary CTA */}
        <div className="lg:col-span-5">
          <div className="space-y-4 lg:sticky lg:top-20">
            <ProductImageGallery key={product.id} gallery={gallery} product={product} quickBadges={quickBadges} />
            <div className="hidden lg:block">{renderCartAction(true)}</div>
          </div>
        </div>

        {/* Right column: Summary, Variants, Key Details, Highlights, Info */}
        <div className="space-y-4 lg:col-span-7">
          <div className="rounded-2xl border border-line bg-surface p-4 shadow-xs sm:p-6">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <div className="mb-1.5 flex flex-wrap items-center gap-1.5">
                  <span className="inline-flex items-center gap-1 rounded-full bg-brand-soft px-2.5 py-0.5 text-[11px] font-bold text-brand-dark">
                    <Zap size={11} /> Local outlet delivery
                  </span>
                  {product.badgeText && (
                    <span className="inline-block rounded-full bg-accent-soft px-2.5 py-0.5 text-[11px] font-bold text-warning">
                      {product.badgeText}
                    </span>
                  )}
                </div>
                {product.brand && (
                  <p className="text-xs font-bold uppercase tracking-wide text-brand">{product.brand}</p>
                )}
                <h1 className="font-display text-2xl font-bold tracking-tight text-ink sm:text-[26px]">
                  {product.name}
                </h1>
                {product.nameKn && (
                  <p className="mt-0.5 text-base text-ink-soft" lang="kn">
                    {product.nameKn}
                  </p>
                )}
              </div>

              <div className="flex shrink-0 items-center gap-2">
                <button
                  type="button"
                  onClick={toggleWishlist}
                  aria-label={wishlisted ? 'Remove from wishlist' : 'Save to wishlist'}
                  aria-pressed={wishlisted}
                  className="flex h-10 w-10 items-center justify-center rounded-full border border-line bg-surface text-ink-soft transition hover:border-brand hover:text-brand"
                >
                  <Heart size={18} className={wishlisted ? 'fill-danger text-danger' : ''} />
                </button>
                <button
                  type="button"
                  onClick={handleShare}
                  aria-label="Share product"
                  className="flex h-10 w-10 items-center justify-center rounded-full border border-line bg-surface text-ink-soft transition hover:border-brand hover:text-brand"
                >
                  <Share2 size={18} />
                </button>
              </div>
            </div>

            {variant && (
              <div className="mt-2.5 flex flex-wrap items-center gap-2">
                <span className="text-xs font-medium text-muted">
                  Net Qty: <strong className="text-ink">{variantLabel(variant.name, variant.unit)}</strong>
                </span>
                <AvailabilityBadge status={variant.availabilityStatus} availableQty={variant.availableQty} />
                {variant.availabilityStatus === 'LOW_STOCK' && variant.availableQty != null && (
                  <span className="text-xs font-medium text-warning">Only {qty(variant.availableQty)} left</span>
                )}
              </div>
            )}

            {/* Price block */}
            <div className="mt-4 flex flex-wrap items-center gap-2.5 border-y border-stone-100 py-3.5">
              <span className="inline-flex items-center rounded-lg bg-brand px-3 py-1 font-display font-tabular text-xl font-bold text-white">
                {money(price)}
              </span>
              {mrp && Number(mrp) > Number(price) && (
                <>
                  <span className="font-tabular text-sm text-muted line-through">MRP {money(mrp)}</span>
                  {savings > 0 && (
                    <span className="rounded-full bg-success-soft px-2.5 py-0.5 font-tabular text-xs font-bold text-success">
                      ₹{savings} OFF{discountPct ? ` (${discountPct}%)` : ''}
                    </span>
                  )}
                </>
              )}
              {variant?.unit && <span className="text-xs text-muted">per {variant.unit}</span>}
            </div>

            {/* Variant selector */}
            {product.variants?.length > 1 && (
              <div className="mt-4">
                <p className="mb-2 text-xs font-bold uppercase tracking-wide text-muted">Choose pack size</p>
                <div className="flex flex-wrap gap-2">
                  {product.variants.map((v) => {
                    const active = v.variantId === variant?.variantId;
                    const vAddable = canAdd(v.availabilityStatus);
                    return (
                      <button
                        key={v.variantId}
                        type="button"
                        onClick={() => setVariantId(v.variantId)}
                        className={`rounded-xl border px-3.5 py-2 text-left transition ${
                          active
                            ? 'border-brand bg-brand-soft/60 text-brand-dark ring-1 ring-brand/30'
                            : 'border-stone-200 bg-white text-ink hover:border-brand/50'
                        } ${!vAddable ? 'opacity-60' : ''}`}
                      >
                        <span className="block text-xs font-bold">{variantLabel(v.name, v.unit)}</span>
                        <span className="block font-tabular text-xs text-ink-soft">{money(v.unitPrice)}</span>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {/* Quantity & Add to Cart */}
            <div className="mt-5 flex flex-wrap items-center gap-3">
              {addable && inCartQty === 0 && <Stepper value={quantity} onChange={setQuantity} min={1} />}
              {renderCartAction(false)}
              <button
                type="button"
                onClick={toggleWishlist}
                className="inline-flex h-11 items-center gap-1.5 rounded-xl border border-line px-4 text-sm font-semibold text-ink-soft transition hover:border-brand hover:text-brand"
              >
                <Heart size={16} className={wishlisted ? 'fill-danger text-danger' : ''} />
                <span>{wishlisted ? 'Saved' : 'Wishlist'}</span>
              </button>
            </div>

            {product.description && (
              <p className="mt-4 text-sm leading-relaxed text-ink-soft">{product.description}</p>
            )}
            {(product.dietaryPreference || product.originCountry || product.shelfLife || product.storageType) && (
              <div className="mt-3 flex flex-wrap gap-1.5">
                {[product.dietaryPreference, product.originCountry, product.shelfLife && `Shelf life: ${product.shelfLife}`, product.storageType]
                  .filter(Boolean)
                  .map((chip) => (
                    <span key={chip} className="rounded-lg bg-stone-100 px-2.5 py-1 text-xs font-medium text-ink-soft">
                      {chip}
                    </span>
                  ))}
              </div>
            )}
            <p className="mt-3 text-xs text-muted">
              Available at your selected outlet. Prices and stock are outlet-specific.
            </p>
          </div>

          <ProductKeyDetails product={product} variant={variant} />
          <ProductHighlights product={product} />
          <ProductInformation product={product} defaultOpen />
        </div>
      </div>

      <RelatedProducts
        products={related}
        storeId={resolvedStoreId}
        onAdd={add}
        addingId={adding}
      />

      <ProductOverviewFaq product={product} />

      {/* Sticky mobile bottom add-to-cart bar */}
      <div className="fixed inset-x-0 bottom-0 z-40 border-t border-stone-200 bg-white/95 px-3 pt-2.5 pb-[calc(0.625rem+env(safe-area-inset-bottom))] shadow-pop backdrop-blur-md md:hidden">
        <div className="mx-auto flex max-w-md items-center gap-2.5">
          <button
            type="button"
            onClick={openCart}
            aria-label={`Open cart, ${itemCount} items`}
            className="relative flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-stone-200 bg-white text-ink"
          >
            <ShoppingBag size={18} />
            {itemCount > 0 && (
              <span className="absolute -right-1 -top-1 flex h-5 min-w-5 items-center justify-center rounded-full bg-brand px-1 font-tabular text-[10px] font-bold text-white">
                {itemCount > 99 ? '99+' : itemCount}
              </span>
            )}
          </button>
          <div className="min-w-0 flex-1">
            <p className="font-display font-tabular text-base font-bold leading-tight">{money(price)}</p>
            {variant && (
              <p className="truncate text-[11px] text-muted">{variantLabel(variant.name, variant.unit)}</p>
            )}
          </div>
          {renderCartAction(false)}
        </div>
      </div>
    </div>
  );
}
