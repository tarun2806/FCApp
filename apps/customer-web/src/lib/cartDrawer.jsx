import { createContext, useCallback, useContext, useMemo, useState } from 'react';

const CartDrawerContext = createContext(null);

/** UI-only state for the slide-over cart drawer (distinct from cart data). */
export function CartDrawerProvider({ children }) {
  const [open, setOpen] = useState(false);
  const openCart = useCallback(() => setOpen(true), []);
  const closeCart = useCallback(() => setOpen(false), []);
  const value = useMemo(() => ({ open, openCart, closeCart }), [open, openCart, closeCart]);
  return <CartDrawerContext.Provider value={value}>{children}</CartDrawerContext.Provider>;
}

export function useCartDrawer() {
  const ctx = useContext(CartDrawerContext);
  if (!ctx) throw new Error('useCartDrawer outside CartDrawerProvider');
  return ctx;
}

export function useOptionalCartDrawer() {
  return useContext(CartDrawerContext);
}
