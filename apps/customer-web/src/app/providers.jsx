import { Outlet } from 'react-router-dom';

import { Layout } from '../components/Layout.jsx';
import { CartProvider } from '../lib/cart.jsx';
import { ToastProvider } from '../lib/toast.jsx';
import { AuthProvider } from '../lib/auth.jsx';

export default function AppProviders() {
  return (
    <ToastProvider>
      <AuthProvider>
        <CartProvider>
          <Layout><Outlet /></Layout>
        </CartProvider>
      </AuthProvider>
    </ToastProvider>
  );
}
