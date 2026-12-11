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
    <header className="sticky top-0 z-40 border-b border-stone-200/80 bg-white/95 shadow-[0_1px_12px_-4px_rgba(0,0,0,0.06)] backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-[1280px] items-center gap-2 px-3 sm:gap-4 sm:px-6">
        <button className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full hover:bg-brand-soft sm:h-10 sm:w-10 lg:hidden" onClick={() => setMenuOpen(!menuOpen)} aria-label="Menu" aria-expanded={menuOpen}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M4 6h16M4 12h16M4 18h16"/></svg>
        </button>
        <Link to="/" className="flex min-w-0 shrink-0 items-center gap-2.5 overflow-hidden">
          <BrandMark />
          <span className="min-w-0 truncate font-display text-base font-bold tracking-tight text-ink sm:text-lg">{brand?.brandName || APP_NAME}</span>
        </Link>

        <button type="button" onClick={openLocation} aria-label={`Delivery location: ${locationText}${outletName ? `, from ${outletName} outlet` : ''}. Change`}
          className="hidden max-w-[260px] shrink-0 items-center gap-2 rounded-full border border-stone-200 bg-stone-50/80 px-3.5 py-1.5 text-left transition hover:border-brand/50 hover:bg-brand-soft/40 lg:flex">
          <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-brand-soft text-brand">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2"><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
          </span>
          <span className="min-w-0">
            <span className="flex items-center gap-1 whitespace-nowrap text-[10px] font-semibold uppercase tracking-wide text-muted">
              <span>Delivering to</span>
              {outletName && (
                <span className="truncate font-semibold normal-case tracking-normal text-brand-dark">· {outletName}</span>
              )}
            </span>
            <span className="block truncate text-xs font-semibold text-ink">{locationText}</span>
          </span>
          <svg className="shrink-0 text-muted" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden><path d="m6 9 6 6 6-6"/></svg>
        </button>

        <form onSubmit={submitSearch} className="relative hidden min-w-0 flex-1 md:block">
          <svg className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-muted" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search vegetables, fruits, flowers…"
            className="h-10 w-full min-w-0 rounded-full border border-stone-200 bg-stone-50/90 pl-10 pr-4 text-sm text-ink placeholder:text-muted outline-none transition focus:border-brand focus:bg-white focus:ring-2 focus:ring-brand-soft"
            aria-label="Search products"
          />
        </form>

        <nav className="ml-auto flex shrink-0 items-center gap-1 sm:gap-2">
          <Link to="/wishlist" className="flex h-9 w-9 items-center justify-center rounded-full text-ink-soft transition hover:bg-brand-soft hover:text-brand sm:h-10 sm:w-10" aria-label="Wishlist">
            <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.85"><path d="M12 21s-7.5-4.7-9.5-9A5.5 5.5 0 0 1 12 6.5 5.5 5.5 0 0 1 21.5 12c-2 4.3-9.5 9-9.5 9z"/></svg>
          </Link>
          <button type="button" onClick={openCart} className="relative flex h-9 items-center gap-1.5 rounded-full border border-stone-200 bg-white px-3 text-sm font-medium text-ink transition hover:border-brand/50 hover:bg-brand-soft/40 sm:h-10" aria-label={`Cart, ${itemCount} items`}>
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.85"><path d="M6 7h15l-1.5 9h-12z"/><path d="M6 7L5 3H2"/><circle cx="9" cy="20" r="1.5"/><circle cx="17" cy="20" r="1.5"/></svg>
            <span className="hidden sm:inline">Cart</span>
            {itemCount > 0 && (
              <motion.span
                key={itemCount}
                initial={{ scale: 0.5, opacity: 0 }} animate={{ scale: 1, opacity: 1 }}
                transition={{ type: 'spring', stiffness: 500, damping: 20 }}
                className="flex h-5 min-w-5 items-center justify-center rounded-full bg-brand px-1.5 font-tabular text-[11px] font-bold text-white">{itemCount}</motion.span>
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

      {/* Desktop category navigation */}
      <div className="hidden border-t border-stone-100 bg-white/90 md:block">
        <div className="mx-auto flex max-w-[1280px] items-center gap-1.5 px-6 py-1.5">
          {categories.length > 0 && (
            <div className="relative" onMouseLeave={() => setCatOpen(false)}>
              <button type="button" onClick={() => setCatOpen(!catOpen)} aria-expanded={catOpen} aria-haspopup="true"
                className="flex items-center gap-1.5 rounded-full bg-brand-soft/70 px-3.5 py-1.5 text-xs font-semibold text-brand-dark transition hover:bg-brand-soft">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>
                Shop by category
                <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden><path d="m6 9 6 6 6-6"/></svg>
              </button>
              <AnimatePresence>
                {catOpen && (
                  <motion.div
                    initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
                    transition={{ duration: 0.18, ease: 'easeOut' }}
                    className="absolute left-0 top-full z-50 mt-1.5 w-[560px] rounded-xl border border-stone-200 bg-white p-5 shadow-xl"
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
          <span className="mx-1 h-4 w-px bg-stone-200" aria-hidden />
          <NavLink to="/products" className={({ isActive }) => `rounded-full px-3 py-1.5 text-xs font-medium transition ${isActive ? 'bg-stone-900 text-white' : 'text-ink-soft hover:bg-stone-100 hover:text-ink'}`}>
            All products
          </NavLink>
          {categories.slice(0, 5).map((c) => (
            <NavLink key={c.id} to={`/c/${c.slug}`} className={({ isActive }) => `hidden rounded-full px-3 py-1.5 text-xs font-medium transition lg:inline-block ${isActive ? 'bg-brand-soft font-semibold text-brand-dark' : 'text-ink-soft hover:bg-stone-100 hover:text-ink'}`}>
              {c.name}
            </NavLink>
          ))}
        </div>
      </div>
    </header>
  );
}

export function Footer() {
  const brand = useBrand();
  return (
    <footer className="mt-16 border-t border-line bg-white">
      <div className="mx-auto grid max-w-[1280px] gap-8 px-4 py-10 sm:grid-cols-2 lg:grid-cols-[1.5fr_1fr_1fr_1fr_1fr]">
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
            <Link to="/profile/suggest-products" className="hover:text-brand">Suggest a product</Link>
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


