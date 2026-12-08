import { Navigate, useLocation } from 'react-router-dom';

import AppProviders from './providers.jsx';
import HomePage from '../pages/HomePage.jsx';
import LocationPage from '../pages/LocationPage.jsx';
import CategoryPage from '../pages/CategoryPage.jsx';
import CategoriesPage from '../pages/CategoriesPage.jsx';
import ProductsPage from '../pages/ProductsPage.jsx';
import ProductDetailPage from '../pages/ProductDetailPage.jsx';
import CartPage from '../pages/CartPage.jsx';
import MigrationPage from '../pages/MigrationPage.jsx';
import CheckoutPage from '../pages/CheckoutPage.jsx';
import OrderConfirmedPage from '../pages/OrderConfirmedPage.jsx';
import OrderDetailPage from '../pages/OrderDetailPage.jsx';
import OrdersPage from '../pages/OrdersPage.jsx';
import AccountPage from '../pages/AccountPage.jsx';
import ProfilePage from '../pages/ProfilePage.jsx';
import DeleteAccountPage from '../pages/DeleteAccountPage.jsx';
import SuggestPage from '../pages/SuggestPage.jsx';
import NotificationPrefsPage from '../pages/NotificationPrefsPage.jsx';
import LegalPage from '../pages/LegalPage.jsx';
import AddressesPage from '../pages/AddressesPage.jsx';
import WishlistPage from '../pages/WishlistPage.jsx';
import SupportPage from '../pages/SupportPage.jsx';
import NotificationsPage from '../pages/NotificationsPage.jsx';
import LoginPage from '../pages/LoginPage.jsx';
import VerifyEmailPage from '../pages/VerifyEmailPage.jsx';
import FeedbackPage from '../pages/FeedbackPage.jsx';
import { useAuth } from '../lib/auth.jsx';

function RequireAuth({ children }) {
  const { isAuthed, ready } = useAuth();
  const location = useLocation();
  if (!ready) return <div className="py-20 text-center text-sm text-muted">Loading…</div>;
  if (!isAuthed) return <Navigate to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  return children;
}

const wrap = (element, authed = false) => ({
  element: authed
    ? <RequireAuth>{element}</RequireAuth>
    : element,
});

export const routes = [
  {
    element: <AppProviders />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/location', element: <LocationPage /> },
      { path: '/categories', element: <CategoriesPage /> },
      { path: '/c/:slug', element: <CategoryPage /> },
      { path: '/products', element: <ProductsPage /> },
      { path: '/p/:slug', element: <ProductDetailPage /> },
      { path: '/cart', element: <RequireAuth><CartPage /></RequireAuth> },
      { path: '/cart/migration', element: <RequireAuth><MigrationPage /></RequireAuth> },
      { path: '/checkout', element: <RequireAuth><CheckoutPage /></RequireAuth> },
      { path: '/order/:orderNumber/confirmed', element: <OrderConfirmedPage /> },
      { path: '/orders/:orderNumber', element: <RequireAuth><OrderDetailPage /></RequireAuth> },
      { path: '/orders', element: <RequireAuth><OrdersPage /></RequireAuth> },
      { path: '/account', element: <RequireAuth><AccountPage /></RequireAuth> },
      { path: '/profile', element: <RequireAuth><ProfilePage /></RequireAuth> },
      { path: '/profile/orders', element: <RequireAuth><OrdersPage /></RequireAuth> },
      { path: '/profile/wishlist', element: <RequireAuth><WishlistPage /></RequireAuth> },
      { path: '/profile/addresses', element: <RequireAuth><AddressesPage /></RequireAuth> },
      { path: '/profile/support', element: <RequireAuth><SupportPage /></RequireAuth> },
      { path: '/profile/notifications', element: <RequireAuth><NotificationsPage /></RequireAuth> },
      { path: '/profile/edit', element: <RequireAuth><AccountPage /></RequireAuth> },
      { path: '/profile/delete-account', element: <RequireAuth><DeleteAccountPage /></RequireAuth> },
      { path: '/profile/suggest-products', element: <RequireAuth><SuggestPage /></RequireAuth> },
      { path: '/profile/notification-preferences', element: <RequireAuth><NotificationPrefsPage /></RequireAuth> },
      { path: '/verify-email', element: <RequireAuth><VerifyEmailPage /></RequireAuth> },
      { path: '/feedback/:token', element: <FeedbackPage /> },
      { path: '/account/addresses', element: <RequireAuth><AddressesPage /></RequireAuth> },
      { path: '/wishlist', element: <RequireAuth><WishlistPage /></RequireAuth> },
      { path: '/support', element: <RequireAuth><SupportPage /></RequireAuth> },
      { path: '/notifications', element: <RequireAuth><NotificationsPage /></RequireAuth> },
      { path: '/about', element: <LegalPage kind="about" /> },
      { path: '/contact', element: <LegalPage kind="contact" /> },
      { path: '/privacy-policy', element: <LegalPage kind="privacy" /> },
      { path: '/terms', element: <LegalPage kind="terms" /> },
      { path: '/delivery-policy', element: <LegalPage kind="delivery" /> },
      { path: '/cancellation-policy', element: <LegalPage kind="cancellation" /> },
      { path: '/refund-policy', element: <LegalPage kind="refund" /> },
      { path: '/faq', element: <LegalPage kind="faq" /> },
      { path: '/login', element: <LoginPage /> },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
];
