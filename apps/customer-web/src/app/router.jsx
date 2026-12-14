import { lazy, Suspense } from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { WifiOff } from 'lucide-react';

import AppProviders from './providers.jsx';
import LoginPage from '../pages/LoginPage.jsx';
import { useAuth } from '../lib/auth.jsx';
import { ProductGridSkeleton } from '../components/ui.jsx';

const HomePage = lazy(() => import('../pages/HomePage.jsx'));
const LocationPage = lazy(() => import('../pages/LocationPage.jsx'));
const CategoryPage = lazy(() => import('../pages/CategoryPage.jsx'));
const CategoriesPage = lazy(() => import('../pages/CategoriesPage.jsx'));
const ProductsPage = lazy(() => import('../pages/ProductsPage.jsx'));
const ProductDetailPage = lazy(() => import('../pages/ProductDetailPage.jsx'));
const CartPage = lazy(() => import('../pages/CartPage.jsx'));
const MigrationPage = lazy(() => import('../pages/MigrationPage.jsx'));
const CheckoutPage = lazy(() => import('../pages/CheckoutPage.jsx'));
const OrderConfirmedPage = lazy(() => import('../pages/OrderConfirmedPage.jsx'));
const OrderDetailPage = lazy(() => import('../pages/OrderDetailPage.jsx'));
const OrdersPage = lazy(() => import('../pages/OrdersPage.jsx'));
const AccountPage = lazy(() => import('../pages/AccountPage.jsx'));
const ProfilePage = lazy(() => import('../pages/ProfilePage.jsx'));
const DeleteAccountPage = lazy(() => import('../pages/DeleteAccountPage.jsx'));
const SuggestPage = lazy(() => import('../pages/SuggestPage.jsx'));
const NotificationPrefsPage = lazy(() => import('../pages/NotificationPrefsPage.jsx'));
const LegalPage = lazy(() => import('../pages/LegalPage.jsx'));
const FaqPage = lazy(() => import('../pages/FaqPage.jsx'));
const AddressesPage = lazy(() => import('../pages/AddressesPage.jsx'));
const WishlistPage = lazy(() => import('../pages/WishlistPage.jsx'));
const SupportPage = lazy(() => import('../pages/SupportPage.jsx'));
const NotificationsPage = lazy(() => import('../pages/NotificationsPage.jsx'));
const VerifyEmailPage = lazy(() => import('../pages/VerifyEmailPage.jsx'));
const FeedbackPage = lazy(() => import('../pages/FeedbackPage.jsx'));

function SessionRecovery({ onRetry, retrying }) {
  return (
    <div className="flex min-h-[55vh] flex-col items-center justify-center gap-4 px-6 text-center">
      <div className="flex h-14 w-14 items-center justify-center rounded-full bg-brand-soft">
        <WifiOff size={26} className="text-brand" aria-hidden />
      </div>
      <h1 className="font-display text-xl font-semibold">Can’t reach Farmers2Customers</h1>
      <p className="max-w-sm text-sm text-muted">
        The server is temporarily unavailable. Your sign-in is safe — this is a
        connection problem, not a session problem.
      </p>
      <button type="button" onClick={onRetry} disabled={retrying}
        className="h-11 rounded-md bg-brand px-6 text-sm font-semibold text-white disabled:opacity-50">
        {retrying ? 'Reconnecting…' : 'Retry'}
      </button>
      <Link to="/login" className="text-xs text-muted underline hover:text-ink">Sign in instead</Link>
    </div>
  );
}

function RequireAuth({ children }) {
  const { isAuthed, ready, unavailable, retrying, retrySession } = useAuth();
  const location = useLocation();
  if (!ready) return <div className="py-20 text-center text-sm text-muted">Loading…</div>;
  // Backend unreachable but session cookie may still be valid — offer retry
  // instead of bouncing the customer to a misleading sign-in page.
  if (unavailable && !isAuthed) return <SessionRecovery onRetry={retrySession} retrying={retrying} />;
  if (!isAuthed) return <Navigate to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  return children;
}

function RouteFallback() {
  return <div className="mx-auto max-w-[1280px] px-4 py-8"><ProductGridSkeleton count={8} /></div>;
}

const wrap = (element, authed = false) => ({
  element: (
    <Suspense fallback={<RouteFallback />}>
      {authed ? <RequireAuth>{element}</RequireAuth> : element}
    </Suspense>
  ),
});

export const routes = [
  {
    element: <AppProviders />,
    children: [
      { path: '/', ...wrap(<HomePage />) },
      { path: '/location', ...wrap(<LocationPage />) },
      { path: '/categories', ...wrap(<CategoriesPage />) },
      { path: '/c/:slug', ...wrap(<CategoryPage />) },
      { path: '/products', ...wrap(<ProductsPage />) },
      { path: '/p/:slug', ...wrap(<ProductDetailPage />) },
      { path: '/cart', ...wrap(<CartPage />) },
      { path: '/cart/migration', ...wrap(<MigrationPage />, true) },
      { path: '/checkout', ...wrap(<CheckoutPage />, true) },
      { path: '/order/:orderNumber/confirmed', ...wrap(<OrderConfirmedPage />) },
      { path: '/orders/:orderNumber', ...wrap(<OrderDetailPage />, true) },
      { path: '/orders', ...wrap(<OrdersPage />, true) },
      { path: '/account', ...wrap(<AccountPage />, true) },
      { path: '/profile', ...wrap(<ProfilePage />, true) },
      { path: '/profile/orders', ...wrap(<OrdersPage />, true) },
      { path: '/profile/wishlist', ...wrap(<WishlistPage />, true) },
      { path: '/profile/addresses', ...wrap(<AddressesPage />, true) },
      { path: '/profile/support', ...wrap(<SupportPage />, true) },
      { path: '/profile/notifications', ...wrap(<NotificationsPage />, true) },
      { path: '/profile/edit', ...wrap(<AccountPage />, true) },
      { path: '/profile/delete-account', ...wrap(<DeleteAccountPage />) },
      { path: '/delete-account', ...wrap(<DeleteAccountPage />) },
      { path: '/profile/suggest-products', ...wrap(<SuggestPage />, true) },
      { path: '/profile/notification-preferences', ...wrap(<NotificationPrefsPage />, true) },
      { path: '/verify-email', ...wrap(<VerifyEmailPage />, true) },
      { path: '/feedback/:token', ...wrap(<FeedbackPage />) },
      { path: '/account/addresses', ...wrap(<AddressesPage />, true) },
      { path: '/wishlist', ...wrap(<WishlistPage />, true) },
      { path: '/support', ...wrap(<SupportPage />, true) },
      { path: '/notifications', ...wrap(<NotificationsPage />, true) },
      { path: '/about', ...wrap(<LegalPage kind="about" />) },
      { path: '/contact', ...wrap(<LegalPage kind="contact" />) },
      { path: '/privacy-policy', ...wrap(<LegalPage kind="privacy" />) },
      { path: '/privacy', element: <Navigate to="/privacy-policy" replace /> },
      { path: '/terms', ...wrap(<LegalPage kind="terms" />) },
      { path: '/delivery-policy', ...wrap(<LegalPage kind="delivery" />) },
      { path: '/cancellation-policy', ...wrap(<LegalPage kind="cancellation" />) },
      { path: '/refund-policy', ...wrap(<LegalPage kind="refund" />) },
      { path: '/faq', ...wrap(<FaqPage />) },
      { path: '/login', element: <LoginPage /> },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
];
