import { Suspense, useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import {
  BarChart3, Boxes, ChevronRight, ClipboardList, Columns3, GitCompareArrows, IndianRupee,
  LayoutDashboard, LayoutGrid, LifeBuoy, Lightbulb, MapPinned, Menu, Package,
  ScanBarcode, Settings, Store, TicketPercent, Truck, Upload, Users, X,
} from 'lucide-react';
import { Navigate, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet, navFor, roleLabel } from '../lib/roles.js';
import { APP_NAME } from '../constants/config.js';
import { ConnectivityBanner } from './ConnectivityBanner.jsx';
import { Skeleton } from './ui.jsx';
import { PageTransition } from './animate.jsx';

/** Route-level fallback shown inside <main> while a lazy page chunk loads —
 *  sidebar and topbar stay mounted because they live outside this boundary. */
export function RouteFallback() {
  return (
    <div className="space-y-4">
      <Skeleton className="h-8 w-56" />
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-24" />)}
      </div>
      <Skeleton className="h-72 w-full" />
    </div>
  );
}

export function AdminShell() {
  const { user, ready, isAuthed, bootFailed, recovering, retryBoot, stores, storeId, setStoreId, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [navOpen, setNavOpen] = useState(false);

  // Close the mobile drawer whenever the route changes.
  useEffect(() => { setNavOpen(false); }, [location.pathname]);

  // Lock background scrolling while the drawer is open; Escape dismisses it.
  useEffect(() => {
    if (!navOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (e) => { if (e.key === 'Escape') setNavOpen(false); };
    window.addEventListener('keydown', onKey);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener('keydown', onKey);
    };
  }, [navOpen]);

  if (!ready) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-canvas">
        <div className="h-8 w-8 animate-spin rounded-full border-2 border-line border-t-brand" />
      </div>
    );
  }

  if (!isAuthed) {
    if (bootFailed) {
      return (
        <div className="flex min-h-screen items-center justify-center bg-canvas p-4">
          <div className="w-full max-w-sm rounded-md border border-line bg-white p-6 text-center shadow-card">
            <h1 className="text-lg font-semibold">{APP_NAME} Admin</h1>
            <p className="mt-2 text-sm text-muted">
              Your session could not be restored — the server may be restarting or unreachable.
              Your sign-in is usually still valid; try again in a moment.
            </p>
            <button onClick={retryBoot} disabled={recovering}
              className="btn-primary mt-4 flex w-full items-center justify-center gap-2 disabled:cursor-not-allowed disabled:opacity-60">
              {recovering && <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/40 border-t-white" />}
              {recovering ? 'Restoring session…' : 'Retry'}
            </button>
            <button onClick={() => navigate(`/login?next=${encodeURIComponent(location.pathname + location.search)}`)}
              className="mt-2 w-full text-sm text-muted hover:text-ink">
              Sign in with a different account
            </button>
          </div>
        </div>
      );
    }
    const dest = location.pathname + location.search;
    return <Navigate to={`/login?next=${encodeURIComponent(dest)}`} replace />;
  }

  const roles = user.roles || [];
  const allOutlets = isAllOutlet(roles);
  const nav = navFor(roles);
  const selectedStore = stores.find((s) => s.id === storeId) || null;

  const needsOutlet = ['/inventory', '/availability', '/orders', '/reports', '/settings', '/delivery-areas'].some(
    (p) => location.pathname.startsWith(p),
  );

  async function onLogout() {
    await logout();
    navigate('/login');
  }

  return (
    <div className="flex min-h-screen bg-canvas">
      {/* Desktop sidebar */}
      <aside className={`hidden flex-col border-r border-white/10 bg-[#102018] text-white transition-all lg:sticky lg:top-0 lg:flex lg:h-screen lg:shrink-0 ${collapsed ? 'w-16' : 'w-60'}`}>
        <div className="flex h-14 items-center gap-2.5 border-b border-white/10 px-4">
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand text-sm font-bold text-white">F</div>
          {!collapsed && (
            <span className="min-w-0">
              <span className="block truncate font-display text-sm font-bold leading-tight">{APP_NAME}</span>
              <span className="block text-[10px] font-medium uppercase tracking-wide text-white/45">Operations</span>
            </span>
          )}
        </div>
        <NavItems nav={nav} collapsed={collapsed} dark />
        <button
          className="border-t border-white/10 px-4 py-3 text-left text-xs text-white/50 hover:text-white"
          onClick={() => setCollapsed((c) => !c)}
        >
          {collapsed ? '»' : '«'} {collapsed ? '' : 'Collapse'}
        </button>
      </aside>

      {/* Mobile navigation drawer */}
      <AnimatePresence>
        {navOpen && (
          <div className="fixed inset-0 z-40 lg:hidden">
            <motion.div
              initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
              transition={{ duration: 0.2 }}
              className="absolute inset-0 bg-ink/40" onClick={() => setNavOpen(false)} aria-hidden />
            <motion.aside
              initial={{ x: '-100%' }} animate={{ x: 0 }} exit={{ x: '-100%' }}
              transition={{ type: 'spring', stiffness: 380, damping: 36 }}
              className="absolute inset-y-0 left-0 flex w-72 max-w-[85vw] flex-col bg-[#102018] text-white shadow-pop"
              role="dialog" aria-modal="true" aria-label="Navigation"
            >
            <div className="flex h-14 items-center justify-between border-b border-white/10 px-4">
              <div className="flex items-center gap-2">
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand text-sm font-bold text-white">F</div>
                <span className="truncate font-display text-sm font-bold">{APP_NAME}</span>
              </div>
            <button className="rounded-md px-2 py-1 text-white/70 hover:bg-white/10 hover:text-white" onClick={() => setNavOpen(false)} aria-label="Close menu"><X size={18} /></button>
            </div>
            <NavItems nav={nav} collapsed={false} dark onNavigate={() => setNavOpen(false)} />
              <div className="border-t border-white/10 p-3">
                <div className="truncate text-xs text-white/50">{user.email}</div>
                <button className="mt-2 w-full rounded-md border border-white/15 px-3 py-1.5 text-xs font-semibold text-white hover:bg-white/10" onClick={onLogout}>Sign out</button>
              </div>
            </motion.aside>
          </div>
        )}
      </AnimatePresence>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-14 items-center gap-2 border-b border-line bg-white px-3 sm:gap-3 sm:px-5">
          <button
            className="btn-ghost !px-2 lg:hidden"
            onClick={() => { setMenuOpen(false); setNavOpen(true); }}
            aria-label="Open menu"
            aria-expanded={navOpen}
          >
            <Menu size={18} />
          </button>
          <div className="flex items-center gap-2 lg:hidden">
            <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md bg-brand text-xs font-bold text-white">F</div>
            <span className="text-sm font-semibold">Admin</span>
          </div>
          <div className="min-w-0 flex-1">
            {allOutlets || stores.length > 1 ? (
              <select
                className="w-full max-w-full rounded-md border border-line bg-white px-2 py-1.5 text-sm sm:w-auto"
                value={storeId ?? ''}
                onChange={(e) => setStoreId(e.target.value ? Number(e.target.value) : null)}
                aria-label="Outlet"
              >
                <option value="">{allOutlets ? 'All outlets' : 'Select outlet'}</option>
                {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            ) : selectedStore ? (
              <span className="inline-flex max-w-full items-center truncate rounded-full bg-brand-soft px-2.5 py-1 text-xs font-medium text-brand">{selectedStore.name}</span>
            ) : null}
          </div>
          {needsOutlet && !storeId && stores.length > 0 && (
            <span className="hidden text-xs text-warning sm:inline">Select an outlet to continue</span>
          )}
          <div className="relative shrink-0">
            <button
              className="flex items-center gap-2 rounded-md px-2 py-1.5 hover:bg-neutral-soft"
              onClick={() => setMenuOpen((o) => !o)}
              aria-label="Account menu"
              aria-expanded={menuOpen}
            >
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-brand-soft text-xs font-semibold text-brand">
                {(user.fullName || user.email || '?').slice(0, 1).toUpperCase()}
              </span>
              <span className="hidden text-left sm:block">
                <span className="block text-xs font-medium leading-tight">{user.fullName || user.email}</span>
                <span className="block text-[11px] leading-tight text-muted">{roles.map(roleLabel).join(', ')}</span>
              </span>
            </button>
            <AnimatePresence>
              {menuOpen && (
                <>
                  <motion.div
                    initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
                    className="fixed inset-0 z-10" onClick={() => setMenuOpen(false)} />
                  <motion.div
                    initial={{ opacity: 0, y: -4, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: -4, scale: 0.98 }}
                    transition={{ duration: 0.15 }}
                    className="absolute right-0 z-20 mt-1 w-48 rounded-md border border-line bg-white py-1 shadow-pop">
                    <div className="border-b border-line px-3 py-2 text-xs text-muted">{user.email}</div>
                    <button className="block w-full px-3 py-2 text-left text-sm hover:bg-neutral-soft" onClick={onLogout}>Sign out</button>
                  </motion.div>
                </>
              )}
            </AnimatePresence>
          </div>
        </header>
        <ConnectivityBanner />
        <Breadcrumbs pathname={location.pathname} />
        <main className="mx-auto w-full max-w-[1440px] flex-1 p-4 sm:p-6">
          {needsOutlet && !storeId && stores.length === 0 ? (
            <div className="rounded-md border border-line bg-white p-8 text-center text-sm text-muted">
              You don't have access to any outlets.
            </div>
          ) : (
            <Suspense fallback={<RouteFallback />}>
              <PageTransition key={location.pathname}><Outlet /></PageTransition>
            </Suspense>
          )}
        </main>
      </div>
    </div>
  );
}

// Backwards-compatible alias — the shell component is AdminShell.
export const Layout = AdminShell;

function NavItems({ nav, collapsed, onNavigate, dark = false }) {
  return (
    <nav className="flex-1 overflow-y-auto py-2">
      {nav.map((g) => (
        <div key={g.group} className="mb-3">
          {!collapsed && <div className={`px-4 pb-1 pt-2 text-[11px] font-semibold uppercase tracking-wide ${dark ? 'text-white/40' : 'text-muted'}`}>{g.group}</div>}
          {g.items.map((item) => {
            const Icon = iconFor(item.to);
            return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={onNavigate}
              title={collapsed ? item.label : undefined}
              className={({ isActive }) =>
                `mx-2 flex items-center gap-2.5 rounded-lg px-2.5 py-2 text-sm transition-colors ${
                  dark
                    ? (isActive ? 'bg-brand font-medium text-white' : 'text-white/70 hover:bg-white/10 hover:text-white')
                    : (isActive ? 'bg-brand-soft font-medium text-brand' : 'text-ink-soft hover:bg-neutral-soft')
                }`
              }
            >
              {Icon && <Icon size={16} strokeWidth={1.8} className="shrink-0" />}
              {!collapsed && <span className="truncate">{item.label}</span>}
            </NavLink>
            );
          })}
        </div>
      ))}
    </nav>
  );
}

function iconFor(to) {
  // Order matters: more specific prefixes first.
  if (to === '/') return LayoutDashboard;
  if (to.startsWith('/outlets/compare')) return GitCompareArrows;
  if (to.startsWith('/orders')) return ClipboardList;
  if (to.startsWith('/payments')) return IndianRupee;
  if (to.startsWith('/reports')) return BarChart3;
  if (to.startsWith('/products')) return Package;
  if (to.startsWith('/categories')) return LayoutGrid;
  if (to.startsWith('/imports')) return Upload;
  if (to.startsWith('/inventory')) return Boxes;
  if (to.startsWith('/availability')) return ScanBarcode;
  if (to.startsWith('/delivery-areas')) return MapPinned;
  if (to.startsWith('/delivery')) return Truck;
  if (to.startsWith('/support')) return LifeBuoy;
  if (to.startsWith('/suggestions')) return Lightbulb;
  if (to.startsWith('/coupons')) return TicketPercent;
  if (to.startsWith('/stores')) return Store;
  if (to.startsWith('/staff')) return Users;
  if (to.startsWith('/audit')) return Columns3;
  if (to.startsWith('/settings')) return Settings;
  return null;
}

const CRUMB_LABELS = {
  '/': 'Dashboard',
  '/stores': 'Outlets',
  '/outlets/compare': 'Compare outlets',
  '/products': 'Products',
  '/categories': 'Categories',
  '/imports': 'Imports',
  '/inventory': 'Inventory',
  '/availability': 'Outlet pricing & menu',
  '/orders': 'Orders',
  '/delivery': 'Delivery',
  '/delivery-areas': 'Delivery areas',
  '/payments': 'Payments',
  '/coupons': 'Coupons',
  '/support': 'Support',
  '/suggestions': 'Suggestions',
  '/staff': 'Staff',
  '/audit-logs': 'Audit logs',
  '/settings': 'Settings',
  '/reports': 'Reports',
};

function Breadcrumbs({ pathname }) {
  const segments = pathname.split('/').filter(Boolean);
  // Build a trail of { label, to } from the static prefix map; dynamic
  // segments (ids) fall back to a humanized label and aren't linked.
  const trail = [];
  let acc = '';
  for (const seg of segments) {
    acc += '/' + seg;
    const label = CRUMB_LABELS[acc];
    if (label) {
      trail.push({ label, to: acc, dynamic: false });
    } else {
      const prev = trail[trail.length - 1];
      trail.push({
        label: seg.replace(/[-_]/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase()),
        to: acc,
        dynamic: true,
        // keep the parent's known label context if the segment is an id
        parent: prev?.label,
      });
    }
  }
  if (trail.length === 0) return null;
  return (
    <nav aria-label="Breadcrumb" className="border-b border-line bg-white/60 px-4 py-2 sm:px-6">
      <ol className="flex flex-wrap items-center gap-1 text-xs text-muted">
        <li>
          <NavLink to="/" className="hover:text-ink">Dashboard</NavLink>
        </li>
        {trail.map((c, i) => (
          <li key={c.to} className="flex items-center gap-1">
            <ChevronRight size={12} className="text-line" />
            {c.dynamic || i === trail.length - 1 ? (
              <span className="text-ink-soft">{c.label}</span>
            ) : (
              <NavLink to={c.to} className="hover:text-ink">{c.label}</NavLink>
            )}
          </li>
        ))}
      </ol>
    </nav>
  );
}
