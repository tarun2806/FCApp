import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';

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

  if (state === 'loading') return <div className="mx-auto max-w-lg space-y-3"><Skeleton className="h-10 w-48" /><Skeleton className="h-40 w-full" /></div>;
  if (state === 'error') return <ErrorCard error={error} />;

  return (
    <div className="mx-auto max-w-lg">
      <div className="rounded-lg border border-success/30 bg-success-soft p-6 text-center">
        <div className="text-4xl">✓</div>
        <h1 className="mt-2 text-2xl font-bold text-success">Order placed!</h1>
        <p className="mt-1 text-sm text-ink-soft">
          Order <strong className="font-tabular">{order.orderNumber}</strong> · {order.store?.name || 'outlet'}
        </p>
        {pendingPayment && (
          <p className="mt-3 rounded-md bg-warning-soft px-3 py-2 text-sm text-warning">
            Online payment is being confirmed. You can also pay on delivery if eligible.
          </p>
        )}
        {pendingPayment && (
          <RazorpayCheckout orderNumber={orderNumber}
            onVerified={() => { setState('loading'); api(`/orders/${orderNumber}`).then((o) => { setOrder(o); setState('ready'); }).catch(() => {}); }}
            onCancel={() => {}} />
        )}
        <p className="mt-1 text-sm text-ink-soft">
          {order.paymentMethod === 'COD' ? 'Pay on delivery' : `Payment: ${order.paymentStatus}`}
        </p>
      </div>

      {order.items?.length > 0 && (
        <div className="mt-4 rounded-md border border-line bg-white p-4">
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
            <span>Total</span><span className="font-tabular">{money(order.totals?.grandTotal)}</span>
          </div>
        </div>
      )}

      <div className="mt-5 flex gap-3">
        <Link to={`/orders/${orderNumber}`} className="flex-1 rounded-md bg-brand px-4 py-2.5 text-center font-semibold text-white">Track order</Link>
        <Link to="/" className="flex-1 rounded-md border border-line px-4 py-2.5 text-center font-semibold">Back to home</Link>
      </div>
    </div>
  );
}
