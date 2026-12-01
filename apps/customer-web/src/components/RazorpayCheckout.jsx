import { useEffect, useRef, useState } from 'react';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';

const SCRIPT_ID = 'razorpay-checkout-js';
const SCRIPT_SRC = 'https://checkout.razorpay.com/v1/checkout.js';

function loadScript() {
  return new Promise((resolve, reject) => {
    if (window.Razorpay) return resolve();
    const existing = document.getElementById(SCRIPT_ID);
    if (existing) {
      existing.addEventListener('load', resolve, { once: true });
      existing.addEventListener('error', reject, { once: true });
      return;
    }
    const s = document.createElement('script');
    s.id = SCRIPT_ID;
    s.src = SCRIPT_SRC;
    s.onload = resolve;
    s.onerror = reject;
    document.body.appendChild(s);
  });
}

/**
 * Opens the Razorpay checkout for a pending online payment.
 * The pending payment payload is stashed in sessionStorage by CheckoutPage.
 */
export default function RazorpayCheckout({ orderNumber, payment, autoOpen = true, onVerified, onCancel }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [open, setOpen] = useState(false);
  const started = useRef(false);

  const pending = payment || (() => {
    try {
      const stored = JSON.parse(sessionStorage.getItem('f2c.pendingPayment') || 'null');
      if (orderNumber && stored?.orderNumber && stored.orderNumber !== orderNumber) return null;
      return stored;
    } catch { return null; }
  })();

  const verify = async (payment) => {
    try {
      await api('/payments/razorpay/verify', {
        method: 'POST',
        body: {
          razorpayOrderId: payment.razorpay_order_id,
          razorpayPaymentId: payment.razorpay_payment_id,
          razorpaySignature: payment.razorpay_signature,
        },
        idemKey: newIdempotencyKey(),
      });
      sessionStorage.removeItem('f2c.pendingPayment');
      onVerified?.();
    } catch (e) {
      toast.error(e.message || 'Payment could not be verified. If money was deducted it will be reconciled automatically.');
    }
  };

  const openCheckout = async () => {
    if (!pending?.razorpayOrderId) { setOpen(false); return; }
    setBusy(true);
    try {
      await loadScript();
      const rzp = new window.Razorpay({
        key: pending.keyId,
        amount: Math.round(Number(pending.amount) * 100),
        currency: pending.currency || 'INR',
        name: 'Farmers2Customers',
        description: `Order ${orderNumber || pending.orderNumber || ''}`,
        order_id: pending.razorpayOrderId,
        handler: (resp) => { setBusy(false); verify(resp); },
        modal: { ondismiss: () => { setBusy(false); onCancel?.(); } },
        theme: { color: '#1b7a43' },
      });
      rzp.on('payment.failed', () => {
        setBusy(false);
        toast.error('Payment failed. You can retry or pay on delivery if eligible.');
      });
      rzp.open();
    } catch (e) {
      setBusy(false);
      toast.error('Could not load the payment window. Check your connection and try again.');
    }
  };

  useEffect(() => {
    if (!autoOpen || started.current || !pending?.razorpayOrderId) return;
    started.current = true;
    setOpen(true);
    openCheckout();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  if (!pending?.razorpayOrderId) return null;

  return (
    <div className="mt-4 rounded-md border border-line bg-white p-4 text-left">
      <p className="text-sm font-semibold">Complete your payment</p>
      <p className="mt-1 text-xs text-ink-soft">Amount due: ₹{Number(pending.amount).toFixed(2)}</p>
      {!open && (
        <button onClick={() => { setOpen(true); openCheckout(); }} disabled={busy}
          className="mt-3 h-10 w-full rounded-md bg-brand text-sm font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
          {busy ? 'Opening…' : 'Pay now'}
        </button>
      )}
    </div>
  );
}
