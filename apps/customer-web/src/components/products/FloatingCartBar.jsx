import { useNavigate } from 'react-router-dom';
import { ShoppingBag, ArrowRight } from 'lucide-react';
import { useCart } from '../../lib/cart.jsx';
import { useOptionalCartDrawer } from '../../lib/cartDrawer.jsx';
import { money } from '../../lib/format.js';

export default function FloatingCartBar() {
  const navigate = useNavigate();
  const { cart, itemCount } = useCart();
  const drawer = useOptionalCartDrawer();
  const openCart = drawer?.openCart || (() => navigate('/cart'));

  if (!itemCount || itemCount <= 0) return null;

  const subtotal = cart?.subtotal ?? cart?.items?.reduce((sum, i) => sum + Number(i.lineTotal || (i.unitPrice * i.quantity) || 0), 0);

  return (
    <div className="fixed inset-x-3 bottom-[calc(0.75rem+env(safe-area-inset-bottom))] z-30 md:hidden">
      <button
        type="button"
        onClick={openCart}
        className="flex w-full items-center justify-between rounded-2xl bg-brand px-4 py-3 text-white shadow-pop transition hover:bg-brand-dark"
        aria-label={`View cart with ${itemCount} items`}
      >
        <div className="flex items-center gap-2.5 text-left">
          <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-white/15">
            <ShoppingBag size={16} />
          </span>
          <div>
            <p className="font-tabular text-xs font-bold">
              {itemCount} {itemCount === 1 ? 'item' : 'items'} {subtotal > 0 ? `· ${money(subtotal)}` : ''}
            </p>
            <p className="text-[11px] text-white/85">Tap to review your basket</p>
          </div>
        </div>
        <span className="inline-flex items-center gap-1 rounded-xl bg-white px-3 py-1.5 text-xs font-bold text-brand-dark">
          View Cart <ArrowRight size={13} />
        </span>
      </button>
    </div>
  );
}
