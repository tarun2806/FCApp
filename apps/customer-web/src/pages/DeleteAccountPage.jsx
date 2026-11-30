import { useState } from 'react';
import { useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';

export default function DeleteAccountPage() {
  const { logout } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);

  const del = async () => {
    setBusy(true);
    try {
      await api('/users/me', { method: 'DELETE' });
      await logout();
      toast.toast('Your account has been deleted');
      navigate('/', { replace: true });
    } catch (e) {
      toast.error(e.message);
      setBusy(false);
    }
  };

  return (
    <div className="mx-auto max-w-lg">
      <h1 className="text-xl font-bold">Delete account</h1>
      <div className="mt-4 rounded-md border border-danger/30 bg-danger-soft p-4 text-sm">
        <p className="font-semibold text-danger">This cannot be undone.</p>
        <ul className="mt-2 list-inside list-disc text-ink-soft">
          <li>Your profile, addresses, wishlist and notification preferences will be removed.</li>
          <li>Order, payment and refund records are retained as required for legal and financial compliance.</li>
          <li>All active sessions will be signed out immediately.</li>
        </ul>
      </div>
      <label className="mt-5 block text-sm font-medium" htmlFor="del-confirm">
        Type <span className="font-mono font-bold">DELETE</span> to confirm
      </label>
      <input
        id="del-confirm"
        value={confirm}
        onChange={(e) => setConfirm(e.target.value)}
        className="mt-1 h-10 w-full rounded-md border border-line px-3"
        autoComplete="off"
      />
      <button
        onClick={del}
        disabled={busy || confirm !== 'DELETE'}
        className="mt-4 rounded-md bg-danger px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-40"
      >
        {busy ? 'Deleting…' : 'Permanently delete my account'}
      </button>
    </div>
  );
}
