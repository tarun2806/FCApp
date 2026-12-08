import { Navigate } from 'react-router-dom';

import AppProviders, { ProtectedLayout } from './providers.jsx';
import AuditPage from '../pages/AuditPage.jsx';
import CategoriesPage from '../pages/CategoriesPage.jsx';
import CouponsPage from '../pages/CouponsPage.jsx';
import DashboardPage from '../pages/DashboardPage.jsx';
import DeliveryAreasPage from '../pages/DeliveryAreasPage.jsx';
import DeliveryPage from '../pages/DeliveryPage.jsx';
import ImportsPage from '../pages/ImportsPage.jsx';
import InventoryPage from '../pages/InventoryPage.jsx';
import AvailabilityPage from '../pages/AvailabilityPage.jsx';
import LoginPage from '../pages/LoginPage.jsx';
import NotFoundPage from '../pages/NotFoundPage.jsx';
import OrderDetailPage from '../pages/OrderDetailPage.jsx';
import OrdersPage from '../pages/OrdersPage.jsx';
import PaymentsPage from '../pages/PaymentsPage.jsx';
import ProductFormPage from '../pages/ProductFormPage.jsx';
import ProductsPage from '../pages/ProductsPage.jsx';
import ReportsPage from '../pages/ReportsPage.jsx';
import SettingsPage from '../pages/SettingsPage.jsx';
import StaffPage from '../pages/StaffPage.jsx';
import StoreDetailPage from '../pages/StoreDetailPage.jsx';
import StoresPage from '../pages/StoresPage.jsx';
import SupportPage from '../pages/SupportPage.jsx';
import SuggestionsPage from '../pages/SuggestionsPage.jsx';
import ComparePage from '../pages/ComparePage.jsx';

export const routes = [
  {
    element: <AppProviders />,
    children: [
      { path: '/login', element: <LoginPage /> },
      {
        element: <ProtectedLayout />,
        children: [
      { path: '/', element: <DashboardPage /> },
      { path: '/stores', element: <StoresPage /> },
      { path: '/stores/:id', element: <StoreDetailPage /> },
      { path: '/outlets/compare', element: <ComparePage /> },
      { path: '/products', element: <ProductsPage /> },
      { path: '/products/new', element: <ProductFormPage /> },
      { path: '/products/:id', element: <ProductFormPage /> },
      { path: '/categories', element: <CategoriesPage /> },
      { path: '/imports', element: <ImportsPage /> },
      { path: '/inventory', element: <InventoryPage /> },
      { path: '/availability', element: <AvailabilityPage /> },
      { path: '/orders', element: <OrdersPage /> },
      { path: '/orders/:orderId', element: <OrderDetailPage /> },
      { path: '/delivery', element: <DeliveryPage /> },
      { path: '/delivery-areas', element: <DeliveryAreasPage /> },
      { path: '/payments', element: <PaymentsPage /> },
      { path: '/coupons', element: <CouponsPage /> },
      { path: '/support', element: <SupportPage /> },
      { path: '/support/:id', element: <SupportPage /> },
      { path: '/suggestions', element: <SuggestionsPage /> },
      { path: '/staff', element: <StaffPage /> },
      { path: '/audit-logs', element: <AuditPage /> },
      { path: '/settings', element: <SettingsPage /> },
      { path: '/reports', element: <ReportsPage /> },
          { path: '/login-redirect', element: <Navigate to="/login" replace /> },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
