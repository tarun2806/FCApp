import { useEffect, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';

import { api } from '../lib/api.js';
import { ConnectivityBanner } from './ConnectivityBanner.jsx';
import { MobileHeader, MobileBottomNav, MobileNavSpacer } from './MobileChrome.jsx';
import ProfileMenu from './ProfileMenu.jsx';
import CartDrawer from './CartDrawer.jsx';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';
import { useLocationSheet } from '../lib/locationSheet.jsx';
import { APP_NAME } from '../constants/config.js';
import { PageTransition } from './animate.jsx';
import BrandMark from './BrandMark.jsx';

export function useBrand() {
  const [brand, setBrand] = useState(null);
  useEffect(() => {
    api('/brand', { auth: false }).then(setBrand).catch(() => {});
  }, []);
  return brand;
}

export function Header() {
  const { user, isAuthed, location, logout } = useAuth();
  const { openLogin } = useLoginModal();
  const { openLocation } = useLocationSheet();
  const { itemCount, cart } = useCart();
  const { openCart } = useCartDrawer();
  const brand = useBrand();
  const navigate = useNavigate();
  const loc = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [categories, setCategories] = useState([]);
  const [catOpen, setCatOpen] = useState(false);
  const [catMenuOpen, setCatMenuOpen] = useState(false);

  useEffect(() => { setMenuOpen(false); setCatOpen(false); setCatMenuOpen(false); }, [loc.pathname]);

  useEffect(() => {
    let cancelled = false;
    api('/categories', { auth: false })
      .then((r) => { if (!cancelled) setCategories(Array.isArray(r) ? r : (r.content || [])); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    if (!catOpen) return;
    const onKey = (e) => { if (e.key === 'Escape') setCatOpen(false); };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [catOpen]);

  const outletName = cart?.storeName || location?.outletName;
  // Zepto-style header selector: the delivery address leads; the outlet is
  // secondary context shown in the banner below the header.
  const locationText = location?.label || outletName || 'Set location';

  const submitSearch = (e) => {
    e.preventDefault();
    const q = search.trim();
    navigate(q ? `/products?q=${encodeURIComponent(q)}` : '/products');
  };

  return (
    <header className="sticky top-0 z-40 border-b border-stone-200/70 bg-white/85 backdrop-blur-md">
      <div className="mx-auto flex h-14 max-w-[1280px] items-center gap-1.5 px-2 sm:gap-3 sm:px-4">
        <button className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10 lg:hidden" onClick={() => setMenuOpen(!menuOpen)} aria-label="Menu" aria-expanded={menuOpen}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M4 6h16M4 12h16M4 18h16"/></svg>
        </button>
        <Link to="/" className="flex min-w-0 items-center gap-2 overflow-hidden">
          <BrandMark />
          <span className="min-w-0 truncate font-display text-sm font-bold tracking-tight text-ink min-[400px]:text-base sm:text-lg">{brand?.brandName || APP_NAME}</span>
        </Link>

        <button type="button" onClick={openLocation} aria-label={`Delivery location: ${locationText}. Change`}
          className="ml-1 hidden max-w-[150px] shrink-0 items-center gap-1.5 rounded-full border border-line px-3 py-1 text-left hover:border-brand lg:ml-2 lg:flex lg:max-w-[220px]">
          <svg className="shrink-0" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
          <span className="min-w-0">
            <span className="block text-[9px] font-medium uppercase tracking-wide text-muted">Delivering to</span>
            <span className="block truncate text-xs font-semibold">{locationText}</span>
          </span>
          <svg className="shrink-0" width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden><path d="m6 9 6 6 6-6"/></svg>
        </button>

        <form onSubmit={submitSearch} className="relative mx-2 hidden min-w-0 flex-1 md:block lg:mx-4">
          <svg className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-muted" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search vegetables, fruits, flowers…"
            className="h-11 w-full min-w-0 rounded-full border border-line bg-canvas pl-10 pr-4 text-sm outline-none focus:border-brand focus:bg-white"
            aria-label="Search products"
          />
        </form>

        <nav className="ml-auto flex shrink-0 items-center gap-0.5 sm:gap-1">
          <Link to="/wishlist" className="flex h-9 w-9 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10" aria-label="Wishlist">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75"><path d="M12 21s-7.5-4.7-9.5-9A5.5 5.5 0 0 1 12 6.5 5.5 5.5 0 0 1 21.5 12c-2 4.3-9.5 9-9.5 9z"/></svg>
          </Link>
          <button type="button" onClick={openCart} className="relative flex h-9 w-9 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10" aria-label={`Cart, ${itemCount} items`}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75"><path d="M6 7h15l-1.5 9h-12z"/><path d="M6 7L5 3H2"/><circle cx="9" cy="20" r="1.5"/><circle cx="17" cy="20" r="1.5"/></svg>
            {itemCount > 0 && (
              <motion.span
                key={itemCount}
                initial={{ scale: 0.5, opacity: 0 }} animate={{ scale: 1, opacity: 1 }}
                transition={{ type: 'spring', stiffness: 500, damping: 20 }}
                className="absolute right-0.5 top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-accent px-1 font-tabular text-[10px] font-bold text-white">{itemCount}</motion.span>
            )}
          </button>
          <ProfileMenu />
        </nav>
      </div>

      <AnimatePresence initial={false}>
        {menuOpen && (
          <motion.nav
            initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }}
            transition={{ duration: 0.22, ease: 'easeInOut' }}
            className="overflow-hidden border-t border-line bg-white px-4 py-3 lg:hidden"
          >
          <form onSubmit={submitSearch} className="mb-3">
            <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search products" className="h-10 w-full rounded-md border border-line px-3 text-base" />
          </form>
          <div className="flex flex-col gap-1 text-sm font-medium">
            <Link to="/" className="rounded-md px-2 py-2 hover:bg-brand-soft">Home</Link>
            <Link to="/products" className="rounded-md px-2 py-2 hover:bg-brand-soft">All products</Link>
            {categories.length > 0 && (
              <div>
                <button type="button" onClick={() => setCatMenuOpen(!catMenuOpen)}
                  className="flex w-full items-center justify-between rounded-md px-2 py-2 hover:bg-brand-soft" aria-expanded={catMenuOpen}>
                  Shop by category
                  <span aria-hidden>{catMenuOpen ? '−' : '+'}</span>
                </button>
                {catMenuOpen && (
                  <div className="ml-3 flex flex-col gap-0.5 border-l border-line pl-2">
                    {categories.map((c) => (
                      <div key={c.id}>
                        <Link to={`/c/${c.slug}`} className="block rounded-md px-2 py-1.5 text-sm font-medium hover:bg-brand-soft">{c.name}</Link>
                        {c.children?.map((s) => (
                          <Link key={s.id} to={`/c/${s.slug}`} className="block rounded-md px-2 py-1.5 text-sm text-ink-soft hover:bg-brand-soft">{s.name}</Link>
                        ))}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
            <button type="button" onClick={() => { setMenuOpen(false); openLocation(); }} className="rounded-md px-2 py-2 text-left hover:bg-brand-soft">
              {location?.label || outletName ? `Delivering to ${location?.label || outletName}` : 'Set delivery location'}
            </button>
            <Link to="/wishlist" className="rounded-md px-2 py-2 hover:bg-brand-soft">Wishlist</Link>
            <Link to="/orders" className="rounded-md px-2 py-2 hover:bg-brand-soft">Orders</Link>
            <Link to="/support" className="rounded-md px-2 py-2 hover:bg-brand-soft">Support</Link>
            {!isAuthed && <button onClick={() => { setMenuOpen(false); openLogin(); }} className="rounded-md px-2 py-2 text-left hover:bg-brand-soft">Sign in</button>}
            {isAuthed && <button onClick={logout} className="rounded-md px-2 py-2 text-left text-danger hover:bg-danger-soft">Sign out</button>}
          </div>
          </motion.nav>
        )}
      </AnimatePresence>

      {outletName && (
        <div className="border-t border-brand-soft bg-brand-soft/60">
          <div className="mx-auto flex max-w-[1280px] items-center justify-between px-4 py-1.5 text-xs text-brand-dark">
            <span>Delivering from <strong>{outletName}</strong> outlet</span>
            <button type="button" onClick={openLocation} className="font-semibold underline">Change</button>
          </div>
        </div>
      )}

      {/* Desktop category navigation */}
      <div className="hidden border-t border-line bg-white md:block">
        <div className="mx-auto flex max-w-[1280px] items-center gap-1 px-4">
          {categories.length > 0 && (
            <div className="relative" onMouseLeave={() => setCatOpen(false)}>
              <button type="button" onClick={() => setCatOpen(!catOpen)} aria-expanded={catOpen} aria-haspopup="true"
                className="flex items-center gap-1 px-3 py-2 text-sm font-medium text-ink-soft hover:text-brand">
                Shop by category
                <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden><path d="m6 9 6 6 6-6"/></svg>
              </button>
              <AnimatePresence>
                {catOpen && (
                  <motion.div
                    initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
                    transition={{ duration: 0.18, ease: 'easeOut' }}
                    className="absolute left-0 top-full z-50 mt-0 w-[560px] rounded-b-md border border-line bg-white p-4 shadow-lg"
                  >
                  <div className="grid grid-cols-2 gap-x-6 gap-y-4 sm:grid-cols-3">
                    {categories.map((c) => (
                      <div key={c.id}>
                        <Link to={`/c/${c.slug}`} className="text-sm font-semibold text-brand hover:underline">{c.name}</Link>
                        {c.children?.length > 0 && (
                          <ul className="mt-1.5 flex flex-col gap-1">
                            {c.children.map((s) => (
                              <li key={s.id}>
                                <Link to={`/c/${s.slug}`} className="text-xs text-ink-soft hover:text-brand">{s.name}</Link>
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>
                    ))}
                  </div>
                  <Link to="/categories" className="mt-3 inline-block border-t border-line pt-3 text-xs font-semibold text-brand hover:underline">View all categories</Link>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          )}
          <Link to="/products" className="px-3 py-2 text-sm font-medium text-ink-soft hover:text-brand">All products</Link>
        </div>
      </div>
    </header>
  );
}

export function Footer() {
  const brand = useBrand();
  return (
    <footer className="mt-16 border-t border-line bg-white">
      <div className="mx-auto grid max-w-[1280px] gap-8 px-4 py-10 sm:grid-cols-3">
        <div>
          <div className="flex items-center gap-2">
            <BrandMark className="h-7 w-7" />
            <p className="font-display text-lg font-bold text-ink">{brand?.brandName || APP_NAME}</p>
          </div>
          <p className="mt-2 text-sm text-ink-soft">{brand?.tagline || 'Fresh from Farmers to Your Home.'}</p>
        </div>
        <div className="text-sm">
          <p className="font-semibold">Shop</p>
          <div className="mt-2 flex flex-col gap-1 text-ink-soft">
            <Link to="/products" className="hover:text-brand">All products</Link>
            <Link to="/wishlist" className="hover:text-brand">Wishlist</Link>
            <Link to="/orders" className="hover:text-brand">Orders</Link>
          </div>
        </div>
        <div className="text-sm">
          <p className="font-semibold">Support</p>
          <div className="mt-2 flex flex-col gap-1 text-ink-soft">
            <Link to="/support" className="hover:text-brand">Help centre</Link>
            {brand?.supportPhone && <a href={`tel:${brand.supportPhone}`} className="hover:text-brand">{brand.supportPhone}</a>}
            {brand?.supportEmail && <a href={`mailto:${brand.supportEmail}`} className="hover:text-brand">{brand.supportEmail}</a>}
          </div>
        </div>
        <div className="text-sm">
          <p className="font-semibold">Company</p>
          <div className="mt-2 flex flex-col gap-1 text-ink-soft">
            <Link to="/about" className="hover:text-brand">About us</Link>
            <Link to="/contact" className="hover:text-brand">Contact us</Link>
            <Link to="/faq" className="hover:text-brand">FAQ</Link>
          </div>
        </div>
        <div className="text-sm">
          <p className="font-semibold">Legal</p>
          <div className="mt-2 flex flex-col gap-1 text-ink-soft">
            <Link to="/privacy-policy" className="hover:text-brand">Privacy policy</Link>
            <Link to="/terms" className="hover:text-brand">Terms & conditions</Link>
            <Link to="/delivery-policy" className="hover:text-brand">Delivery policy</Link>
            <Link to="/cancellation-policy" className="hover:text-brand">Cancellation policy</Link>
            <Link to="/refund-policy" className="hover:text-brand">Refund policy</Link>
          </div>
        </div>
      </div>
      <div className="border-t border-line py-4 text-center text-xs text-muted">
        {brand?.legalName ? `${brand.legalName} · ` : ''}© {new Date().getFullYear()} {brand?.brandName || APP_NAME}
      </div>
    </footer>
  );
}

export function Layout({ children }) {
  const loc = useLocation();
  return (
    <div className="flex min-h-screen flex-col">
      <div className="hidden md:block"><Header /></div>
      <div className="md:hidden"><MobileHeader /></div>
      <ConnectivityBanner />
      <main className="mx-auto flex w-full max-w-[1280px] flex-1 flex-col px-4 py-6 md:px-4">
        <PageTransition key={loc.pathname}>{children}</PageTransition>
      </main>
      <Footer />
      <CartDrawer />
      <MobileBottomNav />
      <MobileNavSpacer />
    </div>
  );
}


