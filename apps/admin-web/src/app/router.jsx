import { lazy, Suspense } from 'react';
import { Navigate } from 'react-router-dom';

import AppProviders, { ProtectedLayout } from './providers.jsx';
import LoginPage from '../pages/LoginPage.jsx';
import NotFoundPage from '../pages/NotFoundPage.jsx';
import { RouteFallback } from '../components/Layout.jsx';

const AuditPage = lazy(() => import('../pages/AuditPage.jsx'));
const CategoriesPage = lazy(() => import('../pages/CategoriesPage.jsx'));
const CouponsPage = lazy(() => import('../pages/CouponsPage.jsx'));
const DashboardPage = lazy(() => import('../pages/DashboardPage.jsx'));
const DeliveryAreasPage = lazy(() => import('../pages/DeliveryAreasPage.jsx'));
const DeliveryPage = lazy(() => import('../pages/DeliveryPage.jsx'));
const ImportsPage = lazy(() => import('../pages/ImportsPage.jsx'));
const InventoryPage = lazy(() => import('../pages/InventoryPage.jsx'));
const AvailabilityPage = lazy(() => import('../pages/AvailabilityPage.jsx'));
const OrderDetailPage = lazy(() => import('../pages/OrderDetailPage.jsx'));
const OrdersPage = lazy(() => import('../pages/OrdersPage.jsx'));
const PaymentsPage = lazy(() => import('../pages/PaymentsPage.jsx'));
const ProductFormPage = lazy(() => import('../pages/ProductFormPage.jsx'));
const ProductsPage = lazy(() => import('../pages/ProductsPage.jsx'));
const ReportsPage = lazy(() => import('../pages/ReportsPage.jsx'));
const SettingsPage = lazy(() => import('../pages/SettingsPage.jsx'));
const StaffPage = lazy(() => import('../pages/StaffPage.jsx'));
const StoreDetailPage = lazy(() => import('../pages/StoreDetailPage.jsx'));
const StoresPage = lazy(() => import('../pages/StoresPage.jsx'));
const SupportPage = lazy(() => import('../pages/SupportPage.jsx'));
const CustomersPage = lazy(() => import('../pages/CustomersPage.jsx'));
const SuggestionsPage = lazy(() => import('../pages/SuggestionsPage.jsx'));
const ComparePage = lazy(() => import('../pages/ComparePage.jsx'));

const wrap = (element) => (
  <Suspense fallback={<RouteFallback />}>{element}</Suspense>
);

export const routes = [
  {
    element: <AppProviders />,
    children: [
      { path: '/login', element: <LoginPage /> },
      {
        element: <ProtectedLayout />,
        children: [
          { path: '/', element: wrap(<DashboardPage />) },
          { path: '/stores', element: wrap(<StoresPage />) },
          { path: '/stores/:id', element: wrap(<StoreDetailPage />) },
          { path: '/outlets/compare', element: wrap(<ComparePage />) },
          { path: '/products', element: wrap(<ProductsPage />) },
          { path: '/products/new', element: wrap(<ProductFormPage />) },
          { path: '/products/:id', element: wrap(<ProductFormPage />) },
          { path: '/categories', element: wrap(<CategoriesPage />) },
          { path: '/imports', element: wrap(<ImportsPage />) },
          { path: '/inventory', element: wrap(<InventoryPage />) },
          { path: '/availability', element: wrap(<AvailabilityPage />) },
          { path: '/orders', element: wrap(<OrdersPage />) },
          { path: '/orders/:orderId', element: wrap(<OrderDetailPage />) },
          { path: '/delivery', element: wrap(<DeliveryPage />) },
          { path: '/delivery-areas', element: wrap(<DeliveryAreasPage />) },
          { path: '/payments', element: wrap(<PaymentsPage />) },
          { path: '/coupons', element: wrap(<CouponsPage />) },
          { path: '/support', element: wrap(<SupportPage />) },
          { path: '/support/:id', element: wrap(<SupportPage />) },
          { path: '/customers', element: wrap(<CustomersPage />) },
          { path: '/suggestions', element: wrap(<SuggestionsPage />) },
          { path: '/staff', element: wrap(<StaffPage />) },
          { path: '/audit-logs', element: wrap(<AuditPage />) },
          { path: '/settings', element: wrap(<SettingsPage />) },
          { path: '/reports', element: wrap(<ReportsPage />) },
          { path: '/login-redirect', element: <Navigate to="/login" replace /> },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
