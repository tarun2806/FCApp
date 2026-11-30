import { Outlet } from 'react-router-dom';

import { Layout } from '../components/Layout.jsx';
import { ToastProvider } from '../lib/toast.jsx';
import { AuthProvider } from '../lib/auth.jsx';

export default function AppProviders() {
  return (
    <ToastProvider>
      <AuthProvider>
        <Outlet />
      </AuthProvider>
    </ToastProvider>
  );
}

export function ProtectedLayout() {
  return <Layout><Outlet /></Layout>;
}
