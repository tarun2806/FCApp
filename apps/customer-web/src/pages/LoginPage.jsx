import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls } from '../components/ui.jsx';
import { ApiError } from '../lib/api.js';

export default function LoginPage() {
  const { requestOtp, loginWithOtp, isAuthed } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [step, setStep] = useState('phone'); // phone | otp
  const [channel, setChannel] = useState('SMS'); // SMS | EMAIL
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [expiresIn, setExpiresIn] = useState(null);

  const redirect = params.get('next') || '/';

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
      const dest = channel === 'EMAIL' ? email.trim() : phone.trim();
      const res = await requestOtp(dest, channel);
      setExpiresIn(res?.expiresInSeconds);
      setStep('otp');
      toast.info(`OTP sent to ${dest}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not send OTP. Try again.');
    } finally { setBusy(false); }
  };

  const resend = async () => {
    setError(''); setBusy(true);
    try {
      const dest = channel === 'EMAIL' ? email.trim() : phone.trim();
      const res = await requestOtp(dest, channel);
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
      const dest = channel === 'EMAIL' ? email.trim() : phone.trim();
      await loginWithOtp(dest, code.trim(), channel);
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
            ? (channel === 'EMAIL' ? 'We will email you a one-time password.' : 'We will send a one-time password to your mobile.')
            : `Sent to ${channel === 'EMAIL' ? email : phone}`}
        </p>
      </div>

      {step === 'phone' ? (
        <form onSubmit={sendOtp} className="flex flex-col gap-4 rounded-lg border border-line bg-white p-6 shadow-card">
          <div className="flex rounded-md border border-line p-1 text-sm">
            {['SMS', 'EMAIL'].map((c) => (
              <button key={c} type="button" onClick={() => { setChannel(c); setError(''); }}
                className={`flex-1 rounded px-3 py-1.5 font-medium ${channel === c ? 'bg-brand text-white' : 'text-ink-soft'}`}>
                {c === 'SMS' ? 'Mobile OTP' : 'Email OTP'}
              </button>
            ))}
          </div>
          {channel === 'SMS' ? (
            <Field label="Mobile number" required error={error}>
              <input className={inputCls} inputMode="tel" placeholder="9876543210" value={phone}
                onChange={(e) => setPhone(e.target.value.replace(/\D/g, '').slice(0, 10))} required />
            </Field>
          ) : (
            <Field label="Email address" required error={error}>
              <input className={inputCls} type="email" placeholder="you@example.com" value={email}
                onChange={(e) => setEmail(e.target.value)} required />
            </Field>
          )}
          <button disabled={busy || (channel === 'SMS' ? phone.length !== 10 : !email.includes('@'))}
            className="h-11 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Sending…' : 'Send OTP'}
          </button>
        </form>
      ) : (
        <form onSubmit={verify} className="flex flex-col gap-4 rounded-lg border border-line bg-white p-6 shadow-card">
          <Field label="6-digit OTP" required hint={expiresIn ? `Valid for ${Math.floor(expiresIn / 60)} minutes` : undefined}>
            <input className={`${inputCls} text-center text-2xl tracking-[0.5em]`} inputMode="numeric"
              placeholder="••••••" value={code} maxLength={6}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} required autoFocus />
          </Field>
          <button disabled={busy || code.length !== 6} className="h-11 rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Verifying…' : 'Verify & sign in'}
          </button>
          <div className="flex items-center justify-between">
            <button type="button" onClick={resend} disabled={busy}
              className="text-sm font-medium text-brand hover:underline disabled:opacity-50">
              Resend OTP
            </button>
            <button type="button" onClick={() => { setStep('phone'); setError(''); setCode(''); }} className="text-sm text-brand hover:underline">
              {channel === 'EMAIL' ? 'Change email' : 'Change number'}
            </button>
          </div>
        </form>
      )}

      <p className="text-center text-xs text-muted">
        By continuing you agree to our terms. <Link to="/support" className="text-brand">Need help?</Link>
      </p>
    </div>
  );
}
