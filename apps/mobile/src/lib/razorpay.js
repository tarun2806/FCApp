import { NativeModules, Platform, TurboModuleRegistry } from 'react-native';

/**
 * Razorpay checkout wrapper.
 * react-native-razorpay is a native module — it requires an Expo development
 * build (expo-dev-client + prebuild). Under Expo Go the JS bundle may still
 * import, but the native module (RNRazorpayCheckout, old bridge or TurboModule)
 * is absent, so availability must be proven against the native registry —
 * not just the JS import.
 */
let RazorpayCheckout = null;
try {
  // eslint-disable-next-line global-require
  RazorpayCheckout = require('react-native-razorpay').default;
} catch {
  RazorpayCheckout = null;
}

/** True when the native Razorpay module is actually registered on this build. */
function nativeModulePresent() {
  try {
    if (NativeModules && NativeModules.RNRazorpayCheckout) return true;
    const registry = global.TurboModuleRegistry || TurboModuleRegistry;
    return !!(registry && typeof registry.get === 'function'
      && registry.get('RNRazorpayCheckout'));
  } catch {
    return false;
  }
}

export function isRazorpayAvailable() {
  return !!RazorpayCheckout && typeof RazorpayCheckout.open === 'function'
    && nativeModulePresent();
}

/**
 * Opens Razorpay checkout.
 * payment: { razorpayOrderId, amount (major units), currency, keyId }
 * customer: { name, email, contact }
 * Resolves with the raw SDK response on success:
 *   { razorpay_payment_id, razorpay_order_id, razorpay_signature }
 * Rejects with Error carrying .code: 'PAYMENT_CANCELLED' | 'PAYMENT_FAILED' | 'UNAVAILABLE'.
 */
export function openRazorpayCheckout(payment, customer = {}) {
  if (!isRazorpayAvailable()) {
    return Promise.reject(Object.assign(new Error('Online payments require a development/production build of the app (Expo Go is not supported).'), { code: 'UNAVAILABLE' }));
  }
  const amountMinor = Math.round(Number(payment.amount) * 100);
  const options = {
    key: payment.keyId,
    amount: amountMinor,
    currency: payment.currency || 'INR',
    order_id: payment.razorpayOrderId,
    name: 'Farmers2Customers',
    description: 'Grocery order',
    prefill: {
      name: customer.name || undefined,
      email: customer.email || undefined,
      contact: customer.phone || customer.contact || undefined,
    },
    theme: { color: '#1a7f37' },
  };
  return RazorpayCheckout.open(options).then(
    (data) => data,
    (err) => {
      const code = (err?.code === 0 || /cancel/i.test(err?.description || err?.message || ''))
        ? 'PAYMENT_CANCELLED'
        : 'PAYMENT_FAILED';
      const e = new Error(err?.description || err?.message || 'Payment failed');
      e.code = code;
      e.raw = err;
      throw e;
    },
  );
}
