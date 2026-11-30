import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { APP_NAME } from '../constants/config.js';

export default function LoginPage() {
  const { staffLogin, isAuthed, ready } = useAuth();
  const navigate = useNavigate();
  const { error } = useToast();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);

  if (ready && isAuthed) {
    return <Navigate to="/" replace />;
  }

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      await staffLogin(email.trim(), password);
      navigate('/', { replace: true });
    } catch (err) {
      error(err.message || 'Sign-in failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-canvas p-4">
      <form onSubmit={submit} className="w-full max-w-sm rounded-md border border-line bg-white p-6 shadow-card">
        <div className="mb-6 text-center">
          <div className="mx-auto mb-3 flex h-11 w-11 items-center justify-center rounded-md bg-brand text-lg font-bold text-white">F</div>
          <h1 className="text-lg font-semibold">{APP_NAME} Admin</h1>
          <p className="mt-1 text-sm text-muted">Staff sign in</p>
        </div>
        <label className="mb-3 block">
          <span className="mb-1 block text-xs font-medium text-ink-soft">Email</span>
          <input type="email" required autoComplete="email" className="w-full rounded-md border border-line px-3 py-2 text-sm focus:border-brand focus:outline-none"
            value={email} onChange={(e) => setEmail(e.target.value)} />
        </label>
        <label className="mb-4 block">
          <span className="mb-1 block text-xs font-medium text-ink-soft">Password</span>
          <input type="password" required autoComplete="current-password" className="w-full rounded-md border border-line px-3 py-2 text-sm focus:border-brand focus:outline-none"
            value={password} onChange={(e) => setPassword(e.target.value)} />
        </label>
        <button type="submit" disabled={busy} className="btn-primary w-full">
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </div>
  );
}
