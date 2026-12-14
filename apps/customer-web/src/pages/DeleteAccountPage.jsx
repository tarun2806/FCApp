import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';

export default function DeleteAccountPage() {
  const { isAuthed, requestOtp, verifyOtp, logout } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();

  const [phone, setPhone] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [otpCode, setOtpCode] = useState('');
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);
  const [deleted, setDeleted] = useState(false);

  const sendOtp = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await requestOtp(phone.trim());
      setOtpSent(true);
      toast.toast('Verification OTP sent to your mobile number');
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusy(false);
    }
  };

  const verifyAndDelete = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      if (!isAuthed) {
        await verifyOtp(phone.trim(), otpCode.trim());
      }
      await api('/users/me', { method: 'DELETE' });
      await logout();
      setDeleted(true);
      toast.toast('Your account has been deleted');
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusy(false);
    }
  };

  const delAuthed = async () => {
    setBusy(true);
    try {
      await api('/users/me', { method: 'DELETE' });
      await logout();
      setDeleted(true);
      toast.toast('Your account has been deleted');
      navigate('/', { replace: true });
    } catch (e) {
      toast.error(e.message);
      setBusy(false);
    }
  };

  if (deleted) {
    return (
      <div className="mx-auto max-w-lg px-4 py-8">
        <h1 className="text-xl font-bold text-ink">Account deletion complete</h1>
        <p className="mt-3 text-sm text-ink-soft">
          Your Farmers2Customers profile, saved addresses, wishlist, notification preferences, active sessions, and push
          tokens have been permanently removed or anonymised.
        </p>
        <p className="mt-2 text-sm text-ink-soft">
          Order, tax, payment, and refund records are retained as required by applicable financial and legal regulations.
        </p>
        <Link to="/" className="mt-5 inline-block rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">
          Return to homepage
        </Link>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-lg px-4 py-8">
      <h1 className="text-xl font-bold">Delete Farmers2Customers account</h1>
      <div className="mt-4 rounded-md border border-danger/30 bg-danger-soft p-4 text-sm">
        <p className="font-semibold text-danger">This action is permanent and cannot be undone.</p>
        <ul className="mt-2 list-inside list-disc space-y-1 text-ink-soft">
          <li>Your profile (name, phone number, email), saved addresses, wishlist, cart, device push tokens, and notification preferences will be removed or anonymised immediately.</li>
          <li>All active mobile and web sessions (refresh tokens) will be revoked immediately.</li>
          <li>Order, payment, invoice, and refund records are retained as required for legal, tax, fraud-prevention, and accounting compliance.</li>
        </ul>
      </div>

      {isAuthed ? (
        <>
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
            onClick={delAuthed}
            disabled={busy || confirm !== 'DELETE'}
            className="mt-4 rounded-md bg-danger px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-40"
          >
            {busy ? 'Deleting…' : 'Permanently delete my account'}
          </button>
        </>
      ) : (
        <div className="mt-6 rounded-md border border-line bg-white p-5 shadow-card">
          <h2 className="text-base font-semibold">Verify your mobile number to delete your account</h2>
          <p className="mt-1 text-xs text-muted">
            You do not need the mobile app installed. Enter your registered mobile number to verify ownership via OTP.
          </p>
          {!otpSent ? (
            <form onSubmit={sendOtp} className="mt-4 space-y-3">
              <div>
                <label className="block text-sm font-medium" htmlFor="del-phone">Mobile number</label>
                <input
                  id="del-phone"
                  type="tel"
                  required
                  placeholder="+91 9876543210"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  className="mt-1 h-10 w-full rounded-md border border-line px-3"
                />
              </div>
              <button
                type="submit"
                disabled={busy || !phone.trim()}
                className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white disabled:opacity-40"
              >
                {busy ? 'Sending OTP…' : 'Send verification OTP'}
              </button>
            </form>
          ) : (
            <form onSubmit={verifyAndDelete} className="mt-4 space-y-3">
              <div>
                <label className="block text-sm font-medium" htmlFor="del-otp">OTP code</label>
                <input
                  id="del-otp"
                  required
                  inputMode="numeric"
                  placeholder="6-digit OTP"
                  value={otpCode}
                  onChange={(e) => setOtpCode(e.target.value)}
                  className="mt-1 h-10 w-full rounded-md border border-line px-3"
                />
              </div>
              <div>
                <label className="block text-sm font-medium" htmlFor="del-confirm-public">
                  Type <span className="font-mono font-bold">DELETE</span> to confirm
                </label>
                <input
                  id="del-confirm-public"
                  required
                  value={confirm}
                  onChange={(e) => setConfirm(e.target.value)}
                  className="mt-1 h-10 w-full rounded-md border border-line px-3"
                  autoComplete="off"
                />
              </div>
              <div className="flex items-center gap-3">
                <button
                  type="submit"
                  disabled={busy || confirm !== 'DELETE' || !otpCode.trim()}
                  className="rounded-md bg-danger px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-40"
                >
                  {busy ? 'Deleting…' : 'Verify OTP & delete account'}
                </button>
                <button
                  type="button"
                  onClick={() => setOtpSent(false)}
                  className="text-sm text-brand hover:underline"
                >
                  Change number
                </button>
              </div>
            </form>
          )}
        </div>
      )}

      <p className="mt-6 text-xs text-muted">
        Need help? Visit <Link to="/contact" className="text-brand hover:underline">Contact</Link> or review our{' '}
        <Link to="/privacy-policy" className="text-brand hover:underline">Privacy Policy</Link>.
      </p>
    </div>
  );
}
