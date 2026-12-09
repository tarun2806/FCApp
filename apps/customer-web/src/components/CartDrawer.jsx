import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { ArrowRight, MapPin, ShoppingBag, Trash2, Truck, X } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { useToast } from '../lib/toast.jsx';
import { money, qty, variantLabel } from '../lib/format.js';

/** Fallback free-delivery threshold when the outlet config is unavailable. */
export const FREE_DELIVERY_THRESHOLD = 499;

export default function CartDrawer() {
  const { open, closeCart } = useCartDrawer();
  const { cart, setQuantity, removeItem, refresh, itemCount } = useCart();
  const { isAuthed, location } = useAuth();
  const toast = useToast();
  const [storeConfig, setStoreConfig] = useState(null);

  useEffect(() => {
    if (open) refresh();
  }, [open]); // eslint-disable-line react-hooks/exhaustive-deps

  // Fetch the outlet's public commerce config once the cart is bound to a
  // store — lets each outlet set its own free-delivery threshold.
  useEffect(() => {
    const storeId = cart?.storeId;
    if (!storeId) { setStoreConfig(null); return; }
    let cancelled = false;
    api(`/stores/${storeId}/config`, { auth: false })
      .then((cfg) => { if (!cancelled) setStoreConfig(cfg); })
      .catch(() => { if (!cancelled) setStoreConfig(null); });
    return () => { cancelled = true; };
  }, [cart?.storeId]);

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
  const threshold = Number(storeConfig?.freeDeliveryThreshold) > 0
    ? Number(storeConfig.freeDeliveryThreshold) : FREE_DELIVERY_THRESHOLD;
  const remaining = Math.max(0, threshold - subtotal);
  const progress = Math.min(1, subtotal / threshold);
  const freeDelivery = remaining <= 0;

  // The cart is bound to the outlet resolved from the selected delivery
  // address; if the shopper changed location afterwards the two can diverge.
  const outletMismatch = cart?.storeId != null && location?.storeId != null
    && String(cart.storeId) !== String(location.storeId);

  const bump = async (item, delta) => {
    try {
      await setQuantity(item.variantId, Math.max(0, Number(item.quantity) + delta),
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
        <div className="fixed inset-0 z-[90]">
          <motion.div
            className="absolute inset-0 bg-ink/40 backdrop-blur-[2px]"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={closeCart}
            aria-hidden
          />
          <motion.aside
            role="dialog" aria-modal="true" aria-label="Cart"
            className="absolute inset-y-0 right-0 flex w-full max-w-md flex-col bg-white shadow-pop"
            initial={{ x: '100%' }} animate={{ x: 0 }} exit={{ x: '100%' }}
            transition={{ type: 'spring', stiffness: 380, damping: 38 }}
          >
            <header className="flex items-center justify-between border-b border-line px-5 py-4">
              <div>
                <h2 className="flex items-center gap-2 font-display text-lg font-bold">
                  <ShoppingBag size={20} className="text-brand" /> Your cart
                </h2>
                {cart?.storeName && (
                  <p className="mt-0.5 flex items-center gap-1 text-xs text-muted">
                    <MapPin size={12} /> {cart.storeName} outlet
                  </p>
                )}
              </div>
              <button onClick={closeCart} className="rounded-full p-2 text-ink-soft hover:bg-neutral-soft" aria-label="Close cart">
                <X size={20} />
              </button>
            </header>

            {outletMismatch && (
              <div className="mx-4 mt-3 flex items-start gap-2 rounded-md border border-warning/40 bg-warning-soft px-3 py-2.5 text-xs text-warning" role="alert">
                <MapPin size={14} className="mt-0.5 shrink-0" />
                <p>
                  Your delivery location is served by a different outlet than this cart.
                  Items belong to <strong>{cart.storeName || 'another outlet'}</strong> —{' '}
                  <Link to="/location" onClick={closeCart} className="font-semibold underline">check your address</Link> before checkout.
                </p>
              </div>
            )}

            {/* Free-delivery progress */}
            {items.length > 0 && (
              <div className="mx-4 mt-3 rounded-md border border-brand-soft bg-brand-soft/60 px-3 py-2.5">
                <div className="flex items-center gap-2 text-xs font-medium text-brand-dark">
                  <Truck size={14} />
                  {freeDelivery
                    ? 'Free delivery unlocked'
                    : <>Add <span className="font-tabular font-bold">{money(remaining)}</span> more for FREE delivery</>}
                </div>
                <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-white/80">
                  <motion.div
                    className={`h-full rounded-full ${freeDelivery ? 'bg-success' : 'bg-brand'}`}
                    initial={false}
                    animate={{ width: `${progress * 100}%` }}
                    transition={{ type: 'spring', stiffness: 120, damping: 20 }}
                  />
                </div>
              </div>
            )}

            <div className="min-h-0 flex-1 overflow-y-auto px-4 py-3">
              {items.length === 0 ? (
                <div className="flex h-full flex-col items-center justify-center gap-3 text-center">
                  <span className="flex h-14 w-14 items-center justify-center rounded-full bg-brand-soft text-brand">
                    <ShoppingBag size={24} />
                  </span>
                  <p className="text-sm font-semibold">Your cart is empty</p>
                  <p className="max-w-[240px] text-xs text-muted">Fresh produce is waiting — add something delicious.</p>
                  <Link to="/products" onClick={closeCart}
                    className="mt-1 inline-flex h-10 items-center gap-1.5 rounded-md bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-dark">
                    Start shopping <ArrowRight size={15} />
                  </Link>
                </div>
              ) : (
                <ul className="flex flex-col divide-y divide-line">
                  {items.map((item) => (
                    <li key={item.variantId ?? `p${item.productId}`} className="flex items-center gap-3 py-3">
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-semibold">{item.productName}</p>
                        <p className="text-xs text-muted">{variantLabel(item.variantName, item.unit)} · {money(item.unitPrice)} each</p>
                        <div className="mt-1.5 inline-flex items-center rounded-full border border-line bg-white">
                          <button onClick={() => bump(item, -1)} className="flex h-7 w-7 items-center justify-center text-sm font-bold text-ink-soft hover:text-brand" aria-label="Decrease quantity">−</button>
                          <span className="w-8 text-center font-tabular text-xs font-bold">{qty(item.quantity)}</span>
                          <button onClick={() => bump(item, 1)} className="flex h-7 w-7 items-center justify-center text-sm font-bold text-ink-soft hover:text-brand" aria-label="Increase quantity">+</button>
                        </div>
                      </div>
                      <div className="flex flex-col items-end gap-1">
                        <span className="font-tabular text-sm font-bold">{money(item.lineTotal)}</span>
                        <button onClick={() => remove(item)} className="text-muted hover:text-danger" aria-label={`Remove ${item.productName}`}>
                          <Trash2 size={15} />
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {items.length > 0 && (
              <footer className="border-t border-line bg-white px-5 py-4">
                <div className="flex items-center justify-between text-sm">
                  <span className="text-ink-soft">Subtotal ({itemCount} {itemCount === 1 ? 'item' : 'items'})</span>
                  <span className="font-tabular text-base font-bold">{money(subtotal)}</span>
                </div>
                <p className="mt-1 text-xs text-muted">Delivery fee and taxes calculated at checkout.</p>
                <div className="mt-3 flex gap-2">
                  <Link to="/cart" onClick={closeCart}
                    className="inline-flex h-11 flex-1 items-center justify-center rounded-md border border-line text-sm font-semibold text-ink-soft hover:bg-neutral-soft">
                    View cart
                  </Link>
                  <Link to="/checkout" onClick={closeCart}
                    className="inline-flex h-11 flex-1 items-center justify-center gap-1.5 rounded-md bg-brand text-sm font-semibold text-white hover:bg-brand-dark">
                    Checkout <ArrowRight size={15} />
                  </Link>
                </div>
              </footer>
            )}
          </motion.aside>
        </div>
      )}
    </AnimatePresence>
  );
}
