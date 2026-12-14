import { useEffect, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';
import { useLocationSheet } from '../lib/locationSheet.jsx';
import { useBrand } from './Layout.jsx';
import { useOutletProducts } from '../lib/products.js';
import { APP_NAME } from '../constants/config.js';
import BrandMark from './BrandMark.jsx';
import BrandWordmark from './BrandWordmark.jsx';
import CategoryFallbackIllustration from './BotanicalArt.jsx';

const NAV_ITEMS = [
  { to: '/', label: 'Home', icon: 'M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z', end: true },
  { to: '/categories', label: 'Categories', icon: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z' },
  { to: '/orders', label: 'Orders', icon: 'M6 3h12a1 1 0 0 1 1 1v16l-3-2-3 2-3-2-3 2V4a1 1 0 0 1 1-1zM9 8h6M9 12h6' },
  { to: '/cart', label: 'Cart', icon: 'M4 5h2l2 10h10l2-8H7M9 20a1 1 0 1 0 0-2 1 1 0 0 0 0 2zm10 0a1 1 0 1 0 0-2 1 1 0 0 0 0 2z', badge: true },
  { to: '/profile', label: 'Profile', icon: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm-7 9a7 7 0 0 1 14 0' },
];

// Routes where bottom nav would interfere with the task.
const NAV_HIDDEN = ['/login', '/checkout', '/order/', '/cart/migration'];

function Icon({ d, size = 22 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden>
      <path d={d} />
    </svg>
  );
}

export function MobileHeader() {
  const { location, isAuthed } = useAuth();
  const { openLogin } = useLoginModal();
  const { openLocation } = useLocationSheet();
  const { cart, itemCount } = useCart();
  const { openCart } = useCartDrawer();
  const brand = useBrand();
  const outletName = cart?.storeName || location?.outletName;
  // Address-first selector: the customer sees where they are delivering to,
  // not which warehouse is fulfilling.
  const locationText = location?.label || outletName || 'Set location';

  return (
    <div className="border-b border-line bg-brand text-white">
      <div className="flex h-13 items-center justify-between gap-2 px-3">
        <Link to="/" className="flex w-fit shrink-0 items-center gap-2">
          <BrandMark className="h-8 w-9 shrink-0" />
          <BrandWordmark compact light brandName={brand?.brandName || APP_NAME} tagline={brand?.tagline || 'Fresh from Local Farmers'} className="w-fit" />
        </Link>
        <div className="flex shrink-0 items-center gap-1.5">
          <button type="button" onClick={openCart} className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-white/12 text-white transition hover:bg-white/20" aria-label={`Cart, ${itemCount} items`}>
            <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden><path d="M4 5h2l2 10h10l2-8H7M9 20a1 1 0 1 0 0-2 1 1 0 0 0 0 2zm10 0a1 1 0 1 0 0-2 1 1 0 0 0 0 2z"/></svg>
            {itemCount > 0 && (
              <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-purple px-1 font-tabular text-[9px] font-bold text-white">{itemCount > 99 ? '99+' : itemCount}</span>
            )}
          </button>
          {isAuthed ? (
            <Link to="/profile" className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-sand text-brand" aria-label="Profile">
              <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden><circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5"/></svg>
            </Link>
          ) : (
            <button type="button" onClick={openLogin} className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-purple text-white" aria-label="Sign in">
              <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden><circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5"/></svg>
            </button>
          )}
        </div>
      </div>
      <div className="flex items-center gap-2 bg-surface px-3 py-2 text-ink">
        <div className="min-w-0 flex-1">
          <MobileSearchBar inline />
        </div>
        <button type="button" onClick={openLocation} aria-label={`Delivery location: ${locationText}. Change`}
          className="flex h-9 max-w-[104px] shrink-0 items-center gap-1 rounded-full border border-line bg-sand-light/70 px-2.5 text-[11px] font-semibold text-brand sm:max-w-[125px]">
          <svg className="shrink-0 text-brand" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
          <span className="truncate">{locationText}</span>
        </button>
      </div>
    </div>
  );
}

const RECENT_KEY = 'f2c.recentSearches';

function getRecent() {
  try {
    const parsed = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]');
    return Array.isArray(parsed) ? parsed.filter((x) => typeof x === 'string') : [];
  } catch { return []; }
}
function pushRecent(q) {
  if (!q) return;
  const list = [q, ...getRecent().filter((x) => x !== q)].slice(0, 6);
  try { localStorage.setItem(RECENT_KEY, JSON.stringify(list)); } catch {}
}

export function MobileSearchBar({ inline = false }) {
  const navigate = useNavigate();
  const [search, setSearch] = useState('');
  const [focused, setFocused] = useState(false);
  const [recent, setRecent] = useState([]);
  const q = search.trim();
  const { products, state } = useOutletProducts(
    { q: q.length >= 2 ? q : undefined, size: 5, sort: 'name', availability: 'IN_STOCK' },
    q.length >= 2 && focused,
  );

  useEffect(() => { if (focused) setRecent(getRecent()); }, [focused]);

  const go = (term) => {
    const t = (term ?? search).trim();
    if (t) pushRecent(t);
    setSearch(''); setFocused(false);
    navigate(t ? `/products?q=${encodeURIComponent(t)}` : '/products');
  };
  const submit = (e) => { e.preventDefault(); go(); };

  const showPanel = focused && (q.length >= 2 ? state === 'ready' && products.length > 0 : recent.length > 0);

  return (
    <form onSubmit={submit} className={`relative ${inline ? '' : 'px-3 pb-2.5'}`}>
      <div className="relative">
        <svg className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
        <input
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          onFocus={() => setFocused(true)}
          onBlur={() => setTimeout(() => setFocused(false), 150)}
          placeholder="Search groceries…"
          className={`${inline ? 'h-9' : 'h-10'} w-full min-w-0 rounded-full border border-line bg-canvas pl-9 pr-8 text-sm outline-none focus:border-brand focus:bg-white`}
          aria-label="Search products"
          role="combobox" aria-expanded={showPanel} aria-controls="search-suggest"
        />
        {search && (
          <button type="button" onClick={() => setSearch('')} className="absolute right-2 top-1/2 flex h-6 w-6 -translate-y-1/2 items-center justify-center rounded-full text-muted hover:bg-line" aria-label="Clear search">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5"><path d="M6 6l12 12M18 6 6 18"/></svg>
          </button>
        )}
      </div>
      {showPanel && (
        <div id="search-suggest" className="absolute inset-x-3 top-full z-50 mt-1 overflow-hidden rounded-md border border-line bg-white shadow-pop">
          {q.length >= 2 ? (
            products.map((p) => (
              <button key={p.productId} type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => go(p.name)}
                className="flex w-full items-center gap-3 px-3 py-2.5 text-left hover:bg-brand-soft">
                <span className="flex h-9 w-9 shrink-0 items-center justify-center overflow-hidden rounded-md bg-brand-soft/60">
                  {p.imageUrl
                    ? <img src={p.imageUrl} alt="" className="h-full w-full object-cover" loading="lazy" />
                    : <CategoryFallbackIllustration product={p} className="h-full w-full" />}
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-medium">{p.name}</span>
                  <span className="block truncate text-xs text-muted">{p.categoryName || p.unitLabel || ''}</span>
                </span>
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="text-muted" aria-hidden><path d="m9 6 6 6-6 6"/></svg>
              </button>
            ))
          ) : (
            <>
              <p className="px-3 pb-1 pt-2.5 text-[10px] font-semibold uppercase tracking-wide text-muted">Recent searches</p>
              {recent.map((r) => (
                <button key={r} type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => go(r)}
                  className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-sm hover:bg-brand-soft">
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="text-muted" aria-hidden><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>
                  <span className="truncate">{r}</span>
                </button>
              ))}
            </>
          )}
        </div>
      )}
    </form>
  );
}

export function MobileBottomNav() {
  const { itemCount } = useCart();
  const { isAuthed } = useAuth();
  const { openLogin } = useLoginModal();
  const loc = useLocation();
  if (NAV_HIDDEN.some((p) => loc.pathname.startsWith(p))) return null;
  return (
    <nav className="fixed inset-x-0 bottom-0 z-50 border-t border-black/[0.06] bg-white/95 pb-[env(safe-area-inset-bottom)] shadow-[0_-8px_24px_rgba(20,32,26,0.06)] backdrop-blur-md md:hidden" aria-label="Main">
      <div className="mx-auto flex max-w-md">
        {NAV_ITEMS.map((item) => {
          const active = item.end ? loc.pathname === item.to : loc.pathname.startsWith(item.to);
          const badge = item.badge ? itemCount : 0;
          const className = `relative flex flex-1 flex-col items-center gap-0.5 py-1.5 text-[10px] font-semibold ${active ? 'text-brand' : 'text-muted'}`;
          const inner = (
            <>
              <span className={`relative flex h-8 w-12 items-center justify-center rounded-full ${active ? 'bg-brand-soft' : ''}`}>
                <Icon d={item.icon} />
                {badge > 0 && (
                  <span className="absolute -right-1 -top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-accent px-1 text-[9px] font-bold text-white">{badge > 99 ? '99+' : badge}</span>
                )}
              </span>
              {item.label}
            </>
          );
          // Logged-out Profile opens the login popup instead of bouncing to /login.
          if (item.to === '/profile' && !isAuthed) {
            return (
              <button key={item.to} type="button" onClick={openLogin} className={className}>
                {inner}
              </button>
            );
          }
          return (
            <NavLink key={item.to} to={item.to} end={item.end}
              className={className}
              aria-current={active ? 'page' : undefined}>
              {inner}
            </NavLink>
          );
        })}
      </div>
    </nav>
  );
}

/** Bottom padding so fixed nav never overlaps content. */
export function MobileNavSpacer() {
  return <div className="h-16 md:hidden" aria-hidden />;
}
