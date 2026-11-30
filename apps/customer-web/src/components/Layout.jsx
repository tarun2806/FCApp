import { useEffect, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { ConnectivityBanner } from './ConnectivityBanner.jsx';
import { MobileHeader, MobileBottomNav, MobileNavSpacer } from './MobileChrome.jsx';
import ProfileMenu from './ProfileMenu.jsx';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { APP_NAME } from '../constants/config.js';

export function useBrand() {
  const [brand, setBrand] = useState(null);
  useEffect(() => {
    api('/brand', { auth: false }).then(setBrand).catch(() => {});
  }, []);
  return brand;
}

export function Header() {
  const { user, isAuthed, location, logout } = useAuth();
  const { itemCount, cart } = useCart();
  const brand = useBrand();
  const navigate = useNavigate();
  const loc = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [search, setSearch] = useState('');

  useEffect(() => setMenuOpen(false), [loc.pathname]);

  const outletName = cart?.storeName || location?.outletName;

  const submitSearch = (e) => {
    e.preventDefault();
    const q = search.trim();
    navigate(q ? `/products?q=${encodeURIComponent(q)}` : '/products');
  };

  return (
    <header className="sticky top-0 z-50 border-b border-line bg-white">
      <div className="mx-auto flex h-14 max-w-[1280px] items-center gap-1.5 px-2 sm:gap-3 sm:px-4">
        <button className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10 lg:hidden" onClick={() => setMenuOpen(!menuOpen)} aria-label="Menu" aria-expanded={menuOpen}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M4 6h16M4 12h16M4 18h16"/></svg>
        </button>
        <Link to="/" className="flex min-w-0 items-center gap-1.5 overflow-hidden">
          <span className="hidden shrink-0 text-xl min-[400px]:inline" aria-hidden>🌿</span>
          <span className="min-w-0 truncate text-sm font-bold tracking-tight text-brand min-[400px]:text-base sm:text-lg">{brand?.brandName || APP_NAME}</span>
        </Link>

        <Link to="/location" className="ml-2 hidden items-center gap-1.5 rounded-full border border-line px-3 py-1.5 text-xs font-medium hover:border-brand sm:flex">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
          <span className="max-w-[140px] truncate">{outletName || location?.label || 'Set location'}</span>
        </Link>

        <form onSubmit={submitSearch} className="mx-auto hidden w-full max-w-md md:block">
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search vegetables, fruits…"
            className="h-10 w-full rounded-full border border-line bg-canvas px-4 text-sm outline-none focus:border-brand focus:bg-white"
            aria-label="Search products"
          />
        </form>

        <nav className="ml-auto flex shrink-0 items-center gap-0.5 sm:gap-1">
          <Link to="/wishlist" className="flex h-9 w-9 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10" aria-label="Wishlist">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75"><path d="M12 21s-7.5-4.7-9.5-9A5.5 5.5 0 0 1 12 6.5 5.5 5.5 0 0 1 21.5 12c-2 4.3-9.5 9-9.5 9z"/></svg>
          </Link>
          <Link to="/cart" className="relative flex h-9 w-9 items-center justify-center rounded-md hover:bg-brand-soft sm:h-10 sm:w-10" aria-label={`Cart, ${itemCount} items`}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75"><path d="M6 7h15l-1.5 9h-12z"/><path d="M6 7L5 3H2"/><circle cx="9" cy="20" r="1.5"/><circle cx="17" cy="20" r="1.5"/></svg>
            {itemCount > 0 && (
              <span className="absolute right-0.5 top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-accent px-1 text-[10px] font-bold text-white">{itemCount}</span>
            )}
          </Link>
          <ProfileMenu />
        </nav>
      </div>

      {menuOpen && (
        <nav className="border-t border-line bg-white px-4 py-3 lg:hidden">
          <form onSubmit={submitSearch} className="mb-3">
            <input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search products" className="h-10 w-full rounded-md border border-line px-3 text-base" />
          </form>
          <div className="flex flex-col gap-1 text-sm font-medium">
            <Link to="/" className="rounded-md px-2 py-2 hover:bg-brand-soft">Home</Link>
            <Link to="/products" className="rounded-md px-2 py-2 hover:bg-brand-soft">All products</Link>
            <Link to="/location" className="rounded-md px-2 py-2 hover:bg-brand-soft">
              {outletName || location?.label ? `Delivering to ${outletName || location?.label}` : 'Set delivery location'}
            </Link>
            <Link to="/wishlist" className="rounded-md px-2 py-2 hover:bg-brand-soft">Wishlist</Link>
            <Link to="/orders" className="rounded-md px-2 py-2 hover:bg-brand-soft">Orders</Link>
            <Link to="/support" className="rounded-md px-2 py-2 hover:bg-brand-soft">Support</Link>
            {!isAuthed && <Link to="/login" className="rounded-md px-2 py-2 hover:bg-brand-soft">Sign in</Link>}
            {isAuthed && <button onClick={logout} className="rounded-md px-2 py-2 text-left text-danger hover:bg-danger-soft">Sign out</button>}
          </div>
        </nav>
      )}

      {outletName && (
        <div className="border-t border-brand-soft bg-brand-soft/60">
          <div className="mx-auto flex max-w-[1280px] items-center justify-between px-4 py-1.5 text-xs text-brand-dark">
            <span>Delivering from <strong>{outletName}</strong> outlet</span>
            <Link to="/location" className="font-semibold underline">Change</Link>
          </div>
        </div>
      )}
    </header>
  );
}

export function Footer() {
  const brand = useBrand();
  return (
    <footer className="mt-16 border-t border-line bg-white">
      <div className="mx-auto grid max-w-[1280px] gap-8 px-4 py-10 sm:grid-cols-3">
        <div>
          <p className="text-lg font-bold text-brand">{brand?.brandName || APP_NAME}</p>
          <p className="mt-1 text-sm text-ink-soft">{brand?.tagline || 'Fresh from Farmers to Your Home.'}</p>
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
  return (
    <div className="flex min-h-screen flex-col">
      <div className="hidden md:block"><Header /></div>
      <div className="md:hidden"><MobileHeader /></div>
      <ConnectivityBanner />
      <main className="mx-auto w-full max-w-[1280px] flex-1 px-4 py-6 md:px-4">{children}</main>
      <Footer />
      <MobileBottomNav />
      <MobileNavSpacer />
    </div>
  );
}

export function OutletBanner() {
  const { cart } = useCart();
  if (!cart?.storeName) return null;
  return (
    <div className="rounded-md border border-brand-soft bg-brand-soft px-3 py-2 text-xs text-brand-dark">
      Items from <strong>{cart.storeName}</strong> outlet · <Link to="/location" className="font-semibold underline">Change</Link>
    </div>
  );
}
