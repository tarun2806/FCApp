import { Outlet } from 'react-router-dom';
import { MotionConfig } from 'motion/react';

import { Layout } from '../components/Layout.jsx';
import LoginPopup from '../components/LoginPopup.jsx';
import SplashScreen from '../components/splash/SplashScreen.jsx';
import { CartProvider } from '../lib/cart.jsx';
import { CartDrawerProvider } from '../lib/cartDrawer.jsx';
import { LocationSheetProvider } from '../lib/locationSheet.jsx';
import { LoginModalProvider } from '../lib/loginModal.jsx';
import { ToastProvider } from '../lib/toast.jsx';
import { AuthProvider } from '../lib/auth.jsx';

export default function AppProviders() {
  return (
    <MotionConfig reducedMotion="user">
    <ToastProvider>
      <AuthProvider>
        <LoginModalProvider>
          <CartProvider>
            <LocationSheetProvider>
              <CartDrawerProvider>
                <SplashScreen />
                <Layout><Outlet /></Layout>
                <LoginPopup />
              </CartDrawerProvider>
            </LocationSheetProvider>
          </CartProvider>
        </LoginModalProvider>
      </AuthProvider>
    </ToastProvider>
    </MotionConfig>
  );
}
