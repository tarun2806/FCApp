import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';

import { api } from '../lib/api.js';
import { assetUrl, money } from '../lib/format.js';
import { firstActiveStore } from '../lib/browseOutlet.js';
import { ConnectivityBanner } from './ConnectivityBanner.jsx';
import { MobileHeader } from './MobileChrome.jsx';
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
import BrandWordmark from './BrandWordmark.jsx';

export function useBrand() {
  const [brand, setBrand] = useState(null);
  useEffect(() => {
    api('/brand', { auth: false }).then(setBrand).catch(() => {});
  }, []);
  return brand;
}

export function Header() {
  const { isAuthed, location, logout } = useAuth();
  const { openLogin } = useLoginModal();
  const { openLocation } = useLocationSheet();
  const { itemCount, cart } = useCart();
  const { openCart } = useCartDrawer();
  const brand = useBrand();
  const navigate = useNavigate();
  const loc = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [suggestions, setSuggestions] = useState([]);
  const [searchOpen, setSearchOpen] = useState(false);
  const searchBoxRef = useRef(null);

  useEffect(() => {
    setMenuOpen(false);
    setSearchOpen(false);
  }, [loc.pathname]);

  useEffect(() => {
    const onDocClick = (e) => {
      if (searchBoxRef.current && !searchBoxRef.current.contains(e.target)) {
        setSearchOpen(false);
      }
    };
    const onKey = (e) => {
      if (e.key === 'Escape') setSearchOpen(false);
    };
    document.addEventListener('mousedown', onDocClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDocClick);
      document.removeEventListener('keydown', onKey);
    };
  }, []);

  const outletId = cart?.storeId || location?.storeId || null;
  const outletName = cart?.storeName || location?.outletName;
  const locationText = location?.label || outletName || 'Set location';

  useEffect(() => {
    const q = search.trim();
    if (q.length < 2) {
      setSuggestions([]);
      return;
    }
    let cancelled = false;
    const timer = setTimeout(async () => {
      try {
        const sid = outletId || (await firstActiveStore().catch(() => null))?.storeId;
        if (!sid || cancelled) {
          if (!cancelled) setSuggestions([]);
          return;
        }
        const res = await api(`/stores/${sid}/products`, { auth: false, params: { q, size: 6 } });
        if (!cancelled) setSuggestions(res?.content || []);
      } catch {
        if (!cancelled) setSuggestions([]);
      }
    }, 220);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [search, outletId]);

  const submitSearch = (e) => {
    e.preventDefault();
    const q = search.trim();
    setSearchOpen(false);
    navigate(q ? `/products?q=${encodeURIComponent(q)}` : '/products');
  };

  return (
    <header className="sticky top-0 z-40 border-b border-white/10 bg-brand text-white shadow-sm">
      <div className="mx-auto flex h-16 max-w-[1280px] items-center gap-2 px-3 sm:gap-4 sm:px-6">
        <button className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-white hover:bg-white/10 lg:hidden" onClick={() => setMenuOpen(!menuOpen)} aria-label="Menu" aria-expanded={menuOpen}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M4 6h16M4 12h16M4 18h16"/></svg>
        </button>
        <Link to="/" className="flex min-w-0 shrink-0 items-center gap-2.5 overflow-hidden">
          <BrandMark />
          <BrandWordmark light brandName={brand?.brandName || APP_NAME} tagline={brand?.tagline || 'Fresh from Local Farmers'} />
        </Link>

        <button type="button" onClick={openLocation} aria-label={`Delivery location: ${locationText}${outletName ? `, from ${outletName} outlet` : ''}. Change`}
          className="hidden max-w-[260px] shrink-0 items-center gap-2 rounded-full border border-white/20 bg-white/10 px-3.5 py-1.5 text-left text-white transition hover:border-sand/50 hover:bg-white/15 lg:flex">
          <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-sand/20 text-sand">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2"><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
          </span>
          <span className="min-w-0">
            <span className="flex items-center gap-1 whitespace-nowrap text-[10px] font-semibold uppercase tracking-wide text-sand/80">
              <span>Delivering to</span>
              {outletName && (
                <span className="truncate font-semibold normal-case tracking-normal text-sand">· {outletName}</span>
              )}
            </span>
            <span className="block truncate text-xs font-semibold text-white">{locationText}</span>
          </span>
          <svg className="shrink-0 text-sand/80" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden><path d="m6 9 6 6 6-6"/></svg>
        </button>

        <form ref={searchBoxRef} onSubmit={submitSearch} className="relative hidden min-w-0 flex-1 md:block">
          <svg className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-muted" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
          <input
            value={search}
            onFocus={() => setSearchOpen(true)}
            onChange={(e) => { setSearch(e.target.value); setSearchOpen(true); }}
            placeholder="Search vegetables, fruits, flowers…"
            className="h-10 w-full min-w-0 rounded-full border border-white/20 bg-surface pl-10 pr-9 text-sm text-ink placeholder:text-muted outline-none transition focus:border-purple focus:ring-2 focus:ring-purple/30"
            aria-label="Search products"
          />
          {search && (
            <button
              type="button"
              onClick={() => { setSearch(''); setSuggestions([]); setSearchOpen(false); }}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-full p-0.5 text-muted hover:text-ink"
              aria-label="Clear search"
            >
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2"><path d="M18 6 6 18M6 6l12 12"/></svg>
            </button>
          )}
          {searchOpen && suggestions.length > 0 && (
            <div className="absolute left-0 right-0 top-11 z-50 overflow-hidden rounded-2xl border border-line bg-surface text-ink shadow-lg">
              <div className="divide-y divide-line">
                {suggestions.map((p) => {
                  const price = p.variants?.[0]?.unitPrice;
                  return (
                    <Link
                      key={p.productId}
                      to={`/p/${p.slug}${outletId ? `?storeId=${outletId}` : ''}`}
                      onClick={() => setSearchOpen(false)}
                      className="flex items-center gap-3 px-3.5 py-2.5 text-sm transition-colors hover:bg-brand-soft/45"
                    >
                      {p.imageUrl ? (
                        <img src={assetUrl(p.imageUrl)} alt="" className="h-9 w-9 shrink-0 rounded-lg bg-brand-soft/40 object-contain p-0.5" />
                      ) : (
                        <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-brand-soft text-xs font-bold text-brand">F2C</span>
                      )}
                      <span className="min-w-0 flex-1">
                        <span className="block truncate font-medium text-ink">{p.name}</span>
                        {p.categoryName && <span className="block truncate text-[11px] text-ink-soft">{p.categoryName}</span>}
                      </span>
                      {price != null && (
                        <span className="shrink-0 font-tabular text-xs font-bold text-brand-dark">{money(price)}</span>
                      )}
                    </Link>
                  );
                })}
              </div>
              <button
                type="submit"
                className="w-full border-t border-line bg-canvas px-4 py-2 text-left text-xs font-semibold text-brand hover:bg-brand-soft/60"
              >
                See all results for “{search.trim()}” →
              </button>
            </div>
          )}
        </form>

        <nav className="ml-auto flex shrink-0 items-center gap-1.5 sm:gap-2">
          <Link to="/wishlist" className="flex h-9 w-9 items-center justify-center rounded-full text-white/90 transition hover:bg-white/10 hover:text-white" aria-label="Wishlist">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.85"><path d="M12 21s-7.5-4.7-9.5-9A5.5 5.5 0 0 1 12 6.5 5.5 5.5 0 0 1 21.5 12c-2 4.3-9.5 9-9.5 9z"/></svg>
          </Link>
          <button type="button" onClick={openCart} className="relative flex h-9 items-center gap-1.5 rounded-full border border-white/25 bg-white/10 px-3 text-sm font-semibold text-white transition hover:bg-white/20" aria-label={`Cart, ${itemCount} items`}>
            <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.85"><path d="M6 7h15l-1.5 9h-12z"/><path d="M6 7L5 3H2"/><circle cx="9" cy="20" r="1.5"/><circle cx="17" cy="20" r="1.5"/></svg>
            <span className="hidden sm:inline">Cart</span>
            {itemCount > 0 && (
              <motion.span
                key={itemCount}
                initial={{ scale: 0.5, opacity: 0 }} animate={{ scale: 1, opacity: 1 }}
                transition={{ type: 'spring', stiffness: 500, damping: 20 }}
                className="flex h-5 min-w-5 items-center justify-center rounded-full bg-purple px-1.5 font-tabular text-[11px] font-bold text-white">{itemCount}</motion.span>
            )}
          </button>
          <ProfileMenu onDark />
        </nav>
      </div>

      <AnimatePresence initial={false}>
        {menuOpen && (
          <motion.nav
            initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }}
            transition={{ duration: 0.22, ease: 'easeInOut' }}
            className="overflow-hidden border-t border-white/10 bg-brand-dark px-4 py-3 text-white lg:hidden"
          >
          <form onSubmit={submitSearch} className="mb-3">
            <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search products" className="input-field text-base" />
          </form>
          <div className="flex flex-col gap-1 text-sm font-medium">
            <Link to="/" className="rounded-md px-2 py-2 hover:bg-brand-soft">Home</Link>
            <Link to="/products" className="rounded-md px-2 py-2 hover:bg-brand-soft">All products</Link>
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
    </header>
  );
}

export function Footer() {
  const brand = useBrand();
  return (
    <>
      <footer className="mt-16 hidden bg-brand text-white md:block">
        <div className="mx-auto grid max-w-[1280px] gap-8 px-4 py-12 sm:grid-cols-2 lg:grid-cols-[1.6fr_1fr_1fr_1fr_1fr]">
          <div>
            <div className="flex items-center gap-2.5">
              <BrandMark className="h-9 w-11" />
              <BrandWordmark light brandName={brand?.brandName || APP_NAME} tagline={brand?.tagline || 'Fresh from Local Farmers'} />
            </div>
            <p className="mt-3 max-w-xs text-xs leading-relaxed text-sand/85">
              Handpicked fruits, vegetables, dairy, flowers and everyday groceries fulfilled fresh to your doorstep.
            </p>
          </div>
          <div className="text-sm">
            <p className="font-display font-semibold text-white">Shopping</p>
            <div className="mt-2.5 flex flex-col gap-1.5 text-sand/85">
              <Link to="/categories" className="transition hover:text-white">Categories</Link>
              <Link to="/c/fruits" className="transition hover:text-white">Fruits</Link>
              <Link to="/c/vegetables" className="transition hover:text-white">Vegetables</Link>
              <Link to="/products" className="transition hover:text-white">All products</Link>
            </div>
          </div>
          <div className="text-sm">
            <p className="font-display font-semibold text-white">Customer Support</p>
            <div className="mt-2.5 flex flex-col gap-1.5 text-sand/85">
              <Link to="/contact" className="transition hover:text-white">Contact us</Link>
              <Link to="/support" className="transition hover:text-white">Help centre</Link>
              <Link to="/faq" className="transition hover:text-white">FAQ</Link>
              <Link to="/orders" className="transition hover:text-white">Track order</Link>
              <Link to="/profile/suggest-products" className="transition hover:text-white">Suggest a product</Link>
              {brand?.supportPhone && <a href={`tel:${brand.supportPhone}`} className="transition hover:text-white">{brand.supportPhone}</a>}
              {brand?.supportEmail && <a href={`mailto:${brand.supportEmail}`} className="transition hover:text-white">{brand.supportEmail}</a>}
            </div>
          </div>
          <div className="text-sm">
            <p className="font-display font-semibold text-white">Account</p>
            <div className="mt-2.5 flex flex-col gap-1.5 text-sand/85">
              <Link to="/account" className="transition hover:text-white">Account</Link>
              <Link to="/orders" className="transition hover:text-white">Orders</Link>
              <Link to="/wishlist" className="transition hover:text-white">Wishlist</Link>
              <Link to="/profile/addresses" className="transition hover:text-white">Addresses</Link>
              <Link to="/about" className="transition hover:text-white">About us</Link>
            </div>
          </div>
          <div className="text-sm">
            <p className="font-display font-semibold text-white">Legal</p>
            <div className="mt-2.5 flex flex-col gap-1.5 text-sand/85">
              <Link to="/privacy-policy" className="transition hover:text-white">Privacy policy</Link>
              <Link to="/terms" className="transition hover:text-white">Terms &amp; conditions</Link>
              <Link to="/delivery-policy" className="transition hover:text-white">Delivery policy</Link>
              <Link to="/cancellation-policy" className="transition hover:text-white">Cancellation policy</Link>
              <Link to="/refund-policy" className="transition hover:text-white">Refund policy</Link>
            </div>
          </div>
        </div>
        <div className="border-t border-white/15 py-4 text-center text-xs text-sand/75">
          {brand?.legalName ? `${brand.legalName} · ` : ''}© {new Date().getFullYear()} {brand?.brandName || APP_NAME} · Fresh from Local Farmers
        </div>
      </footer>
      <div className="mt-8 border-t border-line bg-surface/70 px-4 py-4 pb-20 text-center text-[11px] text-muted md:hidden">
        © {new Date().getFullYear()} {brand?.brandName || APP_NAME} · All account &amp; policy links in Profile
      </div>
    </>
  );
}

export function Layout({ children }) {
  const loc = useLocation();
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [loc.pathname]);
  return (
    <div className="flex min-h-screen flex-col overflow-x-clip bg-canvas">
      <div className="hidden md:block"><Header /></div>
      <div className="md:hidden"><MobileHeader /></div>
      <ConnectivityBanner />
      <main className="mx-auto flex w-full max-w-[1280px] flex-1 flex-col px-4 py-6 md:px-6">
        <PageTransition key={loc.pathname}>{children}</PageTransition>
      </main>
      <Footer />
      <CartDrawer />
    </div>
  );
}


