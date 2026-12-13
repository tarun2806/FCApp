import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Star } from 'lucide-react';

import { api, ApiError } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { motion } from 'motion/react';

const STARS = [1, 2, 3, 4, 5];

/** Public post-delivery feedback page reached via the secure expiring link
 *  in the delivery email. No sign-in required — the token authorizes access. */
export default function FeedbackPage() {
  const { token } = useParams();
  const toast = useToast();
  const [view, setView] = useState(null); // OrderFeedbackView
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [rating, setRating] = useState(0);
  const [hover, setHover] = useState(0);
  const [comment, setComment] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api(`/feedback/${encodeURIComponent(token)}`, { auth: false, noCache: true })
      .then((data) => {
        if (cancelled) return;
        setView(data);
        if (data.submitted) { setDone(true); setRating(data.rating || 0); setComment(data.comment || ''); }
      })
      .catch((err) => { if (!cancelled) setError(err instanceof ApiError ? err.message : 'This feedback link is invalid or has expired.'); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [token]);

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await api(`/feedback/${encodeURIComponent(token)}`, {
        method: 'POST', auth: false,
        body: { rating, comment: comment.trim() || undefined },
      });
      setDone(true);
      toast.toast('Thanks for your feedback!');
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not submit feedback. Try again.');
    } finally { setBusy(false); }
  };

  if (loading) return <div className="py-20 text-center text-sm text-muted">Loading…</div>;

  if (error || !view) {
    return (
      <div className="mx-auto flex max-w-sm flex-col items-center gap-3 py-16 text-center">
        <h1 className="text-xl font-bold">Feedback unavailable</h1>
        <p className="text-sm text-muted">{error || 'This link is invalid or has expired.'}</p>
        <Link to="/" className="text-sm font-medium text-brand hover:underline">Back to home</Link>
      </div>
    );
  }

  return (
    <div className="mx-auto flex max-w-lg flex-col gap-5 py-10">
      <div className="text-center">
        <h1 className="text-2xl font-bold">How was your order?</h1>
        <p className="mt-1 text-sm text-muted">
          Order {view.orderNumber}{view.storeName ? ` · ${view.storeName}` : ''}
          {view.deliveredAt ? ` · delivered ${new Date(view.deliveredAt).toLocaleDateString('en-IN')}` : ''}
        </p>
      </div>

      {view.items?.length > 0 && (
        <ul className="rounded-md border border-line bg-white p-4 text-sm shadow-card">
          {view.items.map((i, idx) => (
            <li key={idx} className="flex justify-between py-1">
              <span>{i.productName}{i.variantName ? ` — ${i.variantName}` : ''}</span>
              <span className="text-muted">× {i.quantity}</span>
            </li>
          ))}
        </ul>
      )}

      {done ? (
        <div className="rounded-md border border-line bg-white p-6 text-center shadow-card">
          <div className="flex justify-center gap-1" aria-label={view.rating ? `${view.rating} out of 5 stars` : 'Rated'}>
            {STARS.map((n) => (
              <Star
                key={n}
                className={`h-7 w-7 ${(!view.rating || n <= view.rating) ? 'fill-amber-400 text-amber-400' : 'text-line'}`}
                aria-hidden
              />
            ))}
          </div>
          <p className="mt-3 font-semibold">Thank you for your feedback!</p>
          <p className="mt-1 text-sm text-muted">Your rating helps us serve you better.</p>
          <Link to="/" className="mt-4 inline-block rounded-md bg-brand px-5 py-2.5 text-sm font-semibold text-white">Continue shopping</Link>
        </div>
      ) : (
        <form onSubmit={submit} className="flex flex-col gap-4 rounded-md border border-line bg-white p-6 shadow-card">
          <div>
            <p className="mb-2 text-sm font-medium">Overall rating</p>
            <div className="flex gap-1" role="radiogroup" aria-label="Rating">
              {STARS.map((n) => (
                <motion.button key={n} type="button" aria-label={`${n} star${n > 1 ? 's' : ''}`}
                  whileTap={{ scale: 1.25 }} transition={{ type: 'spring', stiffness: 500, damping: 18 }}
                  onClick={() => setRating(n)}
                  onMouseEnter={() => setHover(n)} onMouseLeave={() => setHover(0)}
                  className={`p-1 transition ${(hover || rating) >= n ? 'text-amber-400' : 'text-line'}`}>
                  <Star className={`h-7 w-7 ${(hover || rating) >= n ? 'fill-amber-400' : ''}`} aria-hidden />
                </motion.button>
              ))}
            </div>
          </div>
          <label className="flex flex-col gap-1 text-sm">
            <span className="font-medium">Comments <span className="font-normal text-muted">(optional)</span></span>
            <textarea className="min-h-24 rounded-md border border-line p-3 text-sm focus:border-brand focus:outline-none"
              maxLength={2000} value={comment} onChange={(e) => setComment(e.target.value)}
              placeholder="Tell us what went well or what we can improve…" />
          </label>
          <button disabled={busy || rating === 0}
            className="h-11 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Submitting…' : 'Submit feedback'}
          </button>
        </form>
      )}
    </div>
  );
}
