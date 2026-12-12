import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { AlertTriangle, ArrowRight, CheckCircle2, MapPin, Minus, Plus, ShoppingBag, Trash2, Truck, WifiOff, X } from 'lucide-react';

import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { outletBlockedReason, useFreeDelivery, useStoreStatus } from '../lib/storeStatus.js';
import { useToast } from '../lib/toast.jsx';
import { assetUrl, money, qty, variantLabel } from '../lib/format.js';
import CategoryFallbackIllustration from './BotanicalArt.jsx';

export { FREE_DELIVERY_THRESHOLD } from '../lib/storeStatus.js';

export default function CartDrawer() {
  const { open, closeCart } = useCartDrawer();
  const { cart, setQuantity, removeItem, refresh, itemCount, pendingSync, syncing } = useCart();
  const { location } = useAuth();
  const toast = useToast();

  useEffect(() => {
    if (open) refresh();
  }, [open]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!open) return;
    const onKey = (e) => { if (e.key === 'Escape') closeCart(); };
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
    };
  }, [open, closeCart]);

  const items = cart?.items || [];
  const subtotal = Number(cart?.totals?.itemsSubtotal || 0);
  const { remaining, progress, freeDelivery } = useFreeDelivery(cart?.storeId, subtotal);
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);

  const outletMismatch = cart?.storeId != null && location?.storeId != null
    && String(cart.storeId) !== String(location.storeId);
  const hasOutOfStock = items.some((i) => i.availabilityStatus === 'OUT_OF_STOCK');
  const checkoutDisabled = Boolean(outletBlocked || hasOutOfStock || pendingSync > 0);

  const bump = async (item, delta) => {
    const next = Math.max(0, Number(item.quantity) + delta);
    if (delta > 0 && item.availableQty != null && next > Number(item.availableQty)) {
      toast.info(`Only ${qty(item.availableQty)} available`);
      return;
    }
    try {
      await setQuantity(item.variantId, next,
        { productId: item.productId, name: item.productName, unitPrice: item.unitPrice });
    } catch (e) { toast.error(e.message || 'Could not update quantity'); }
  };

  const remove = async (item) => {
    try {
      await removeItem(item.variantId, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice });
    } catch (e) { toast.error(e.message || 'Could not remove item'); }
  };

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[90] flex items-center justify-center p-4 sm:p-6">
          <motion.div
            className="absolute inset-0 bg-ink/45 backdrop-blur-[3px]"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={closeCart}
            aria-hidden
          />
          <motion.div
            role="dialog" aria-modal="true" aria-label="Cart"
            className="relative flex max-h-[85vh] w-full max-w-lg flex-col overflow-hidden rounded-2xl border border-black/[0.08] bg-canvas shadow-pop"
            initial={{ opacity: 0, scale: 0.96, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 12 }}
            transition={{ type: 'spring', stiffness: 420, damping: 32 }}
          >
            {/* Header */}
            <header className="flex items-center justify-between border-b border-line bg-white px-5 py-4">
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-soft text-brand">
                    <ShoppingBag size={17} />
                  </span>
                  <h2 className="font-display text-lg font-bold leading-tight">Your cart</h2>
                  {itemCount > 0 && (
                    <span className="rounded-full bg-brand-soft px-2 py-0.5 font-tabular text-xs font-semibold text-brand-dark">
                      {itemCount} {itemCount === 1 ? 'item' : 'items'}
                    </span>
                  )}
                </div>
                {cart?.storeName && (
                  <p className="mt-1 flex items-center gap-1 truncate pl-10 text-xs text-muted">
                    <MapPin size={12} className="shrink-0 text-brand" />
                    <span className="truncate">{cart.storeName} outlet</span>
                  </p>
                )}
              </div>
              <button
                onClick={closeCart}
                className="rounded-full p-2 text-ink-soft transition hover:bg-neutral-soft hover:text-ink"
                aria-label="Close cart"
              >
                <X size={20} />
              </button>
            </header>

            {/* Status banners */}
            <div className="space-y-2 px-4 pt-3 empty:hidden">
              {outletBlocked && (
                <div className="flex items-start gap-2 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-xs text-danger" role="alert">
                  <AlertTriangle size={14} className="mt-0.5 shrink-0" />
                  <p>{outletBlocked} Checkout is paused until the outlet reopens.</p>
                </div>
              )}

              {outletMismatch && (
                <div className="flex items-start gap-2 rounded-lg border border-warning/40 bg-warning-soft px-3 py-2.5 text-xs text-warning" role="alert">
                  <MapPin size={14} className="mt-0.5 shrink-0" />
                  <p>
                    Your delivery location is served by a different outlet than this cart (<strong>{cart.storeName || 'another outlet'}</strong>).{' '}
                    <Link to="/location" onClick={closeCart} className="font-semibold underline">Check address</Link>
                  </p>
                </div>
              )}

              {pendingSync > 0 && (
                <div className="flex items-start gap-2 rounded-lg border border-amber-300 bg-amber-50 px-3 py-2.5 text-xs text-amber-800" role="status">
                  <WifiOff size={14} className="mt-0.5 shrink-0" />
                  <p>{syncing ? `Syncing ${pendingSync} offline change(s)…` : `${pendingSync} offline change(s) pending sync.`}</p>
                </div>
              )}

              {/* Free-delivery progress */}
              {items.length > 0 && (
                <div className={`rounded-xl border px-3.5 py-2.5 ${freeDelivery ? 'border-success/25 bg-success-soft/70' : 'border-brand-soft bg-white shadow-xs'}`}>
                  <div className={`flex items-center gap-2 text-xs font-medium ${freeDelivery ? 'text-success' : 'text-brand-dark'}`}>
                    {freeDelivery ? <CheckCircle2 size={15} className="shrink-0" /> : <Truck size={15} className="shrink-0" />}
                    {freeDelivery
                      ? <span>Free delivery unlocked on this order</span>
                      : <span>Add <strong className="font-tabular">{money(remaining)}</strong> more for <strong>FREE delivery</strong></span>}
                  </div>
                  <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-brand-soft">
                    <motion.div
                      className={`h-full rounded-full ${freeDelivery ? 'bg-success' : 'bg-brand'}`}
                      initial={false}
                      animate={{ width: `${progress * 100}%` }}
                      transition={{ type: 'spring', stiffness: 120, damping: 20 }}
                    />
                  </div>
                </div>
              )}
            </div>

            {/* Item list */}
            <div className="min-h-0 flex-1 overflow-y-auto px-4 py-3">
              {items.length === 0 ? (
                <div className="flex h-full flex-col items-center justify-center gap-3 px-6 text-center">
                  <span className="flex h-16 w-16 items-center justify-center rounded-2xl bg-brand-soft text-brand">
                    <ShoppingBag size={28} />
                  </span>
                  <p className="font-display text-base font-bold">Your cart is empty</p>
                  <p className="max-w-[250px] text-xs leading-relaxed text-muted">
                    Fresh farm produce and daily essentials are waiting — add items to get started.
                  </p>
                  <Link
                    to="/products"
                    onClick={closeCart}
                    className="mt-2 inline-flex h-10 items-center gap-1.5 rounded-lg bg-brand px-5 text-sm font-semibold text-white shadow-xs transition hover:bg-brand-dark"
                  >
                    Browse products <ArrowRight size={15} />
                  </Link>
                </div>
              ) : (
                <ul className="space-y-2.5">
                  <AnimatePresence initial={false}>
                    {items.map((item) => {
                      const atMax = item.availableQty != null && Number(item.quantity) >= Number(item.availableQty);
                      const isOos = item.availabilityStatus === 'OUT_OF_STOCK';
                      const isLow = item.availabilityStatus === 'LOW_STOCK';
                      return (
                        <motion.li
                          key={item.variantId ?? `p${item.productId}`}
                          layout
                          initial={{ opacity: 0, y: 8 }}
                          animate={{ opacity: 1, y: 0 }}
                          exit={{ opacity: 0, x: 24, transition: { duration: 0.16 } }}
                          className={`flex items-start gap-3 rounded-xl border bg-white p-3 shadow-xs ${isOos ? 'border-danger/35 bg-danger-soft/20' : 'border-black/[0.06]'}`}
                        >
                          <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-stone-100 bg-[#f8faf7] p-1">
                            {item.imageUrl ? (
                              <img src={assetUrl(item.imageUrl)} alt={item.productName} className="h-full w-full rounded-md object-contain" loading="lazy" />
                            ) : (
                              <CategoryFallbackIllustration product={{ name: item.productName, slug: item.productSlug }} className="h-full w-full" />
                            )}
                          </div>

                          <div className="min-w-0 flex-1">
                            <div className="flex items-start justify-between gap-2">
                              <p className="truncate text-sm font-semibold text-ink">
                                {item.productName}
                                {item.offlinePending && (
                                  <span className="ml-1.5 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold text-amber-800">PENDING</span>
                                )}
                              </p>
                              <button
                                onClick={() => remove(item)}
                                className="shrink-0 rounded-md p-1 text-muted transition hover:bg-danger-soft hover:text-danger"
                                aria-label={`Remove ${item.productName}`}
                              >
                                <Trash2 size={14} />
                              </button>
                            </div>

                            <p className="text-xs text-muted">
                              {variantLabel(item.variantName, item.unit)} · {money(item.unitPrice)} each
                            </p>

                            {isOos && (
                              <p className="mt-1 text-[11px] font-semibold text-danger">Out of stock — remove to continue</p>
                            )}
                            {isLow && (
                              <p className="mt-1 text-[11px] font-medium text-warning">Only {qty(item.availableQty)} left</p>
                            )}

                            <div className="mt-2 flex items-center justify-between">
                              <div className="inline-flex items-center rounded-lg border border-line bg-canvas">
                                <button
                                  onClick={() => bump(item, -1)}
                                  className="flex h-7 w-7 items-center justify-center rounded-l-lg text-ink-soft transition hover:bg-white hover:text-brand"
                                  aria-label="Decrease quantity"
                                >
                                  <Minus size={13} />
                                </button>
                                <span className="w-8 text-center font-tabular text-xs font-bold">{qty(item.quantity)}</span>
                                <button
                                  onClick={() => bump(item, 1)}
                                  disabled={atMax}
                                  className="flex h-7 w-7 items-center justify-center rounded-r-lg text-ink-soft transition hover:bg-white hover:text-brand disabled:opacity-35"
                                  aria-label="Increase quantity"
                                >
                                  <Plus size={13} />
                                </button>
                              </div>
                              <span className="font-tabular text-sm font-bold text-ink">{money(item.lineTotal)}</span>
                            </div>
                          </div>
                        </motion.li>
                      );
                    })}
                  </AnimatePresence>
                </ul>
              )}
            </div>

            {/* Footer */}
            {items.length > 0 && (
              <footer className="border-t border-line bg-white px-5 py-4 shadow-[0_-4px_16px_rgba(0,0,0,0.04)]">
                <div className="space-y-1.5 text-sm">
                  <div className="flex items-center justify-between text-ink-soft">
                    <span>Items subtotal ({itemCount} {itemCount === 1 ? 'item' : 'items'})</span>
                    <span className="font-tabular font-medium text-ink">{money(subtotal)}</span>
                  </div>
                  <div className="flex items-center justify-between text-xs text-muted">
                    <span>Delivery</span>
                    <span className={freeDelivery ? 'font-semibold text-success' : ''}>
                      {freeDelivery ? 'FREE' : 'Calculated at checkout'}
                    </span>
                  </div>
                </div>

                {hasOutOfStock && (
                  <p className="mt-2 text-xs font-medium text-danger">Remove out-of-stock items before checking out.</p>
                )}

                <div className="mt-3.5 flex gap-2.5">
                  <Link
                    to="/cart"
                    onClick={closeCart}
                    className="inline-flex h-11 items-center justify-center rounded-lg border border-line px-4 text-sm font-semibold text-ink-soft transition hover:bg-neutral-soft hover:text-ink"
                  >
                    View cart
                  </Link>
                  {checkoutDisabled ? (
                    <button
                      disabled
                      className="inline-flex h-11 flex-1 cursor-not-allowed items-center justify-center gap-1.5 rounded-lg bg-brand/50 text-sm font-semibold text-white"
                    >
                      {outletBlocked ? 'Outlet unavailable' : 'Checkout unavailable'}
                    </button>
                  ) : (
                    <Link
                      to="/checkout"
                      onClick={closeCart}
                      className="inline-flex h-11 flex-1 items-center justify-center gap-1.5 rounded-lg bg-brand text-sm font-semibold text-white shadow-xs transition hover:bg-brand-dark"
                    >
                      Checkout · {money(subtotal)} <ArrowRight size={15} />
                    </Link>
                  )}
                </div>
              </footer>
            )}
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
