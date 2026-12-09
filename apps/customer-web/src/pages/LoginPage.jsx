import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls } from '../components/ui.jsx';
import { ApiError } from '../lib/api.js';
import { FadeIn } from '../components/animate.jsx';

const INDIAN_MOBILE = /^[6-9]\d{9}$/;

export default function LoginPage() {
  const { requestOtp, loginWithOtp, isAuthed } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [step, setStep] = useState('phone'); // phone | otp
  const [phone, setPhone] = useState('');
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [expiresIn, setExpiresIn] = useState(null);

  const redirect = params.get('next') || '/';
  const phoneE164 = `+91${phone}`;
  const phoneValid = INDIAN_MOBILE.test(phone);

  // Already signed in — leave via effect, not during render (navigate()
  // in render triggers a React "Cannot update while rendering" warning).
  useEffect(() => {
    if (isAuthed) navigate(redirect, { replace: true });
  }, [isAuthed, navigate, redirect]);

  if (isAuthed) return null;

  const sendOtp = async (e) => {
    e.preventDefault();
    setError(''); setBusy(true);
    try {
      const res = await requestOtp(phoneE164, 'SMS');
      setExpiresIn(res?.expiresInSeconds);
      setStep('otp');
      toast.info(`OTP sent to +91 ${phone}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not send OTP. Try again.');
    } finally { setBusy(false); }
  };

  const resend = async () => {
    setError(''); setBusy(true);
    try {
      const res = await requestOtp(phoneE164, 'SMS');
      setExpiresIn(res?.expiresInSeconds);
      setCode('');
      toast.info('A new OTP was sent');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not resend OTP. Try again.');
    } finally { setBusy(false); }
  };

  const verify = async (e) => {
    e.preventDefault();
    setError(''); setBusy(true);
    try {
      await loginWithOtp(phoneE164, code.trim(), 'SMS');
      toast.toast('Signed in');
      navigate(redirect, { replace: true });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Invalid or expired OTP.');
    } finally { setBusy(false); }
  };

  return (
    <div className="mx-auto flex max-w-sm flex-col gap-6 py-10">
      <div className="text-center">
        <h1 className="text-2xl font-bold">{step === 'phone' ? 'Sign in to Farmers2Customers' : 'Enter OTP'}</h1>
        <p className="mt-1 text-sm text-ink-soft">
          {step === 'phone'
            ? "We'll send a one-time password to your mobile."
            : `Sent to +91 ${phone}`}
        </p>
      </div>

      {step === 'phone' ? (
        <FadeIn key="phone"><form onSubmit={sendOtp} className="flex flex-col gap-4 rounded-2xl border border-black/[0.06] bg-white p-6 shadow-xs" noValidate>
          <Field label="Mobile number" required error={error}>
            <div className="flex gap-2">
              <span className="flex h-11 w-[7.5rem] shrink-0 items-center justify-center rounded-sm border border-line bg-canvas px-3 text-sm font-medium text-ink-soft">
                +91
              </span>
              <input className={`${inputCls} rounded-lg`} inputMode="tel" autoComplete="tel-national"
                placeholder="9876543210" value={phone}
                onChange={(e) => { setPhone(e.target.value.replace(/\D/g, '').slice(0, 10)); setError(''); }}
                required />
            </div>
          </Field>
          {!phoneValid && phone.length > 0 && (
            <p className="-mt-2 text-xs text-danger">Enter a valid 10-digit Indian mobile number.</p>
          )}
          <button disabled={busy || !phoneValid}
            className="h-11 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Sending…' : 'Send OTP'}
          </button>
        </form></FadeIn>
      ) : (
        <FadeIn key="otp"><form onSubmit={verify} className="flex flex-col gap-4 rounded-2xl border border-black/[0.06] bg-white p-6 shadow-xs">
          <Field label="6-digit OTP" required hint={expiresIn ? `Valid for ${Math.floor(expiresIn / 60)} minutes` : undefined}>
            <input className={`${inputCls} rounded-lg text-center text-2xl tracking-[0.5em]`} inputMode="numeric"
              placeholder="••••••" value={code} maxLength={6}
              onChange={(e) => { setCode(e.target.value.replace(/\D/g, '')); setError(''); }} required autoFocus />
          </Field>
          {error && <p className="-mt-2 text-xs text-danger">{error}</p>}
          <button disabled={busy || code.length !== 6} className="h-11 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Verifying…' : 'Verify & sign in'}
          </button>
          <div className="flex items-center justify-between">
            <button type="button" onClick={resend} disabled={busy}
              className="text-sm font-medium text-brand hover:underline disabled:opacity-50">
              Resend OTP
            </button>
            <button type="button" onClick={() => { setStep('phone'); setError(''); setCode(''); }} className="text-sm text-brand hover:underline">
              Change number
            </button>
          </div>
        </form></FadeIn>
      )}

      <p className="text-center text-xs text-muted">
        By continuing you agree to our <Link to="/terms" className="text-brand">terms</Link>. <Link to="/support" className="text-brand">Need help?</Link>
      </p>
    </div>
  );
}
