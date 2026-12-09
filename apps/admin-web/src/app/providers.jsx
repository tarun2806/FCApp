import { Outlet } from 'react-router-dom';
import { MotionConfig } from 'motion/react';

import { Layout } from '../components/Layout.jsx';
import { ToastProvider } from '../lib/toast.jsx';
import { AuthProvider } from '../lib/auth.jsx';

export default function AppProviders() {
  return (
    <MotionConfig reducedMotion="user">
    <ToastProvider>
      <AuthProvider>
        <Outlet />
      </AuthProvider>
    </ToastProvider>
    </MotionConfig>
  );
}

export function ProtectedLayout() {
  return <Layout><Outlet /></Layout>;
}
