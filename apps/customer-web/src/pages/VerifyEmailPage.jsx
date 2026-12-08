import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';

import { api, ApiError } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';

/** Landing page for the email-verification link sent to the profile email.
 *  Requires sign-in: verification proves ownership for the logged-in account. */
export default function VerifyEmailPage() {
  const [params] = useSearchParams();
  const token = params.get('token') || '';
  const { refreshUser } = useAuth();
  const [state, setState] = useState(token ? 'working' : 'missing'); // working | done | error | missing
  const [error, setError] = useState('');

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api('/users/me/email/verification/confirm', {
      method: 'POST',
      body: { token },
    })
      .then(() => refreshUser())
      .then(() => { if (!cancelled) setState('done'); })
      .catch((err) => {
        if (cancelled) return;
        setError(err instanceof ApiError ? err.message : 'Verification failed. Try again.');
        setState('error');
      });
    return () => { cancelled = true; };
  }, [token, refreshUser]);

  return (
    <div className="mx-auto flex max-w-sm flex-col items-center gap-4 py-16 text-center">
      {state === 'working' && <p className="text-sm text-muted">Verifying your email…</p>}
      {state === 'missing' && (
        <>
          <h1 className="text-xl font-bold">Invalid link</h1>
          <p className="text-sm text-muted">This verification link is missing its token. Request a new one from your account page.</p>
        </>
      )}
      {state === 'done' && (
        <>
          <h1 className="text-xl font-bold">Email verified</h1>
          <p className="text-sm text-muted">Your email address is now verified. You'll receive order and delivery updates at this address.</p>
          <Link to="/account" className="rounded-md bg-brand px-5 py-2.5 text-sm font-semibold text-white">Back to account</Link>
        </>
      )}
      {state === 'error' && (
        <>
          <h1 className="text-xl font-bold">Verification failed</h1>
          <p className="text-sm text-danger">{error}</p>
          <p className="text-sm text-muted">The link may have expired — request a fresh verification email from your account page.</p>
          <Link to="/account" className="rounded-md bg-brand px-5 py-2.5 text-sm font-semibold text-white">Go to account</Link>
        </>
      )}
    </div>
  );
}
