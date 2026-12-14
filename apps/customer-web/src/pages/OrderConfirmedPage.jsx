import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { motion } from 'motion/react';

import { api } from '../lib/api.js';
import RazorpayCheckout from '../components/RazorpayCheckout.jsx';
import { ErrorCard, Skeleton } from '../components/ui.jsx';
import { money } from '../lib/format.js';

export default function OrderConfirmedPage() {
  const { orderNumber } = useParams();
  const [params] = useSearchParams();
  const [order, setOrder] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const pendingPayment = params.get('payment') === 'pending';

  useEffect(() => {
    api(`/orders/${orderNumber}`)
      .then((o) => { setOrder(o); setState('ready'); })
      .catch((e) => { setError(e); setState('error'); });
  }, [orderNumber]);

  const showPendingPayment = pendingPayment && order?.paymentStatus !== 'CAPTURED' && order?.status !== 'CANCELLED';

  if (state === 'loading') return <div className="mx-auto max-w-lg space-y-3"><Skeleton className="h-10 w-48" /><Skeleton className="h-40 w-full" /></div>;
  if (state === 'error') return <ErrorCard error={error} />;

  return (
    <div className="mx-auto max-w-lg">
      <motion.div
        initial={{ opacity: 0, y: 16, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.45, ease: [0.22, 1, 0.36, 1] }}
        className="rounded-2xl border border-success/30 bg-success-soft p-6 text-center shadow-xs"
      >
        <motion.div
          initial={{ scale: 0 }} animate={{ scale: 1 }}
          transition={{ type: 'spring', stiffness: 380, damping: 18, delay: 0.15 }}
          className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-success text-2xl text-white"
        >✓</motion.div>
        <h1 className="mt-3 text-2xl font-bold tracking-tight text-success">Order placed!</h1>
        <p className="mt-1 text-sm text-ink-soft">
          Order <strong className="font-tabular">{order.orderNumber}</strong> · {order.store?.name || 'outlet'}
        </p>
        {showPendingPayment && (
          <p className="mt-3 rounded-md bg-warning-soft px-3 py-2 text-sm text-warning">
            Online payment is being confirmed. You can also pay on delivery if eligible.
          </p>
        )}
        {showPendingPayment && (
          <RazorpayCheckout orderNumber={orderNumber}
            onVerified={() => { setState('loading'); api(`/orders/${orderNumber}`).then((o) => { setOrder(o); setState('ready'); }).catch(() => {}); }}
            onCancel={() => {}} />
        )}
        <p className="mt-1 text-sm text-ink-soft">
          {order.paymentMethod === 'COD' ? 'Pay on delivery' : `Payment: ${order.paymentStatus}`}
        </p>
      </motion.div>

      {order.items?.length > 0 && (
        <motion.div
          initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.15, duration: 0.4 }}
          className="mt-4 rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs"
        >
          <h2 className="font-semibold">Items</h2>
          <ul className="mt-2 divide-y divide-line text-sm">
            {order.items.map((i) => (
              <li key={i.id} className="flex justify-between py-2">
                <span>{i.productName} <span className="text-muted">× {i.quantity}</span></span>
                <span className="font-tabular">{money(i.lineTotal)}</span>
              </li>
            ))}
          </ul>
          <div className="mt-2 flex justify-between border-t border-line pt-2 font-semibold">
            <span>Total</span><span className="font-tabular">{money(order.totals?.totalAmount ?? order.totals?.grandTotal)}</span>
          </div>
        </motion.div>
      )}

      <div className="mt-5 flex gap-3">
        <Link to={`/orders/${orderNumber}`} className="flex-1 rounded-md bg-brand px-4 py-2.5 text-center font-semibold text-white">Track order</Link>
        <Link to="/" className="flex-1 rounded-md border border-line px-4 py-2.5 text-center font-semibold">Back to home</Link>
      </div>
    </div>
  );
}
