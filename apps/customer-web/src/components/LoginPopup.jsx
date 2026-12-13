import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';
import { useToast } from '../lib/toast.jsx';
import { api, ApiError } from '../lib/api.js';
import { Field, inputCls } from './ui.jsx';
import { APP_NAME } from '../constants/config.js';
import BrandMark from './BrandMark.jsx';
import BrandWordmark from './BrandWordmark.jsx';

const INDIAN_MOBILE = /^[6-9]\d{9}$/;

/** Original grocery-themed artwork — abstract basket/produce, brand colors only. */
function PromoArt() {
  return (
    <svg viewBox="0 0 320 200" className="w-full" role="img" aria-label="Fresh produce basket illustration">
      <rect x="0" y="0" width="320" height="200" rx="0" fill="none" />
      {/* soft blobs */}
      <circle cx="60" cy="50" r="46" fill="#e7f4ec" />
      <circle cx="270" cy="160" r="54" fill="#fdf3e3" />
      {/* basket */}
      <path d="M96 108 h128 l-14 62 a10 10 0 0 1 -10 8 h-80 a10 10 0 0 1 -10 -8 z" fill="#c98d4b" />
      <path d="M96 108 h128 l-3 14 h-122 z" fill="#a9713a" />
      {/* veggies poking out */}
      <circle cx="130" cy="98" r="20" fill="#e05252" />
      <circle cx="130" cy="98" r="7" fill="#f6b8b8" />
      <ellipse cx="180" cy="92" rx="26" ry="14" fill="#3f9d58" transform="rotate(-18 180 92)" />
      <path d="M172 84 q8 -12 20 -10" stroke="#2c7a43" strokeWidth="4" fill="none" strokeLinecap="round" />
      <circle cx="222" cy="100" r="15" fill="#f2c14e" />
      <path d="M222 85 v30 M207 100 h30" stroke="#d9a520" strokeWidth="3" />
      {/* leaves */}
      <path d="M120 60 q14 -18 30 -8 q-10 16 -30 8z" fill="#57a773" />
      <path d="M230 55 q16 -14 30 -4 q-12 14 -30 4z" fill="#7cc48f" />
    </svg>
  );
}

export default function LoginPopup() {
  const { open, closeLogin, setCompletingProfile } = useLoginModal();
  const { requestOtp, loginWithOtp, refreshUser } = useAuth();
  const toast = useToast();
  const [step, setStep] = useState('phone'); // phone | otp | profile
  const [phone, setPhone] = useState('');
  const [code, setCode] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [expiresIn, setExpiresIn] = useState(null);
  const [touched, setTouched] = useState(false);
  const panelRef = useRef(null);

  const phoneValid = INDIAN_MOBILE.test(phone);
  const phoneE164 = `+91${phone}`;

  // Lock body scroll + Escape key while open; reset state on close.
  useEffect(() => {
    if (!open) return;
    const prev = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (e) => { if (e.key === 'Escape') closeLogin(); };
    document.addEventListener('keydown', onKey);
    return () => {
      document.body.style.overflow = prev;
      document.removeEventListener('keydown', onKey);
    };
  }, [open, closeLogin]);

  useEffect(() => {
    if (!open) {
      setStep('phone'); setPhone(''); setCode(''); setFullName(''); setEmail(''); setError('');
      setBusy(false); setExpiresIn(null); setTouched(false);
    }
  }, [open]);

  if (!open) return null;

  const sendOtp = async (e) => {
    e.preventDefault();
    setTouched(true);
    if (!phoneValid) { setError('Enter a valid 10-digit Indian mobile number.'); return; }
    setError(''); setBusy(true);
    try {
      const res = await requestOtp(phoneE164, 'SMS');
      setExpiresIn(res?.expiresInSeconds ?? null);
      setStep('otp');
      toast.info(`OTP sent to +91 ${phone}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not send OTP. Check your connection and try again.');
    } finally { setBusy(false); }
  };

  const resend = async () => {
    setError(''); setBusy(true);
    try {
      const res = await requestOtp(phoneE164, 'SMS');
      setExpiresIn(res?.expiresInSeconds ?? null);
      setCode('');
      toast.info('A new OTP was sent');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not resend OTP. Try again.');
    } finally { setBusy(false); }
  };

  const verify = async (e) => {
    e.preventDefault();
    setError(''); setBusy(true);
    setCompletingProfile?.(true);
    try {
      const u = await loginWithOtp(phoneE164, code.trim(), 'SMS');
      const needsProfile = !u?.fullName?.trim() || u.fullName.trim().toLowerCase() === 'customer';
      if (needsProfile) {
        setEmail(u?.email || '');
        setStep('profile');
      } else {
        toast.toast('Signed in');
        closeLogin();
      }
    } catch (err) {
      setCompletingProfile?.(false);
      setError(err instanceof ApiError ? err.message : 'Invalid or expired OTP.');
    } finally { setBusy(false); }
  };

  const saveProfile = async (e) => {
    e.preventDefault();
    const trimmed = fullName.trim();
    if (!trimmed) { setError('Please enter your name.'); return; }
    setError(''); setBusy(true);
    try {
      await api('/users/me', {
        method: 'PATCH',
        body: {
          fullName: trimmed,
          ...(email.trim() ? { email: email.trim() } : {}),
        },
      });
      await refreshUser().catch(() => {});
      toast.toast(`Welcome, ${trimmed}!`);
      closeLogin();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not save your details. Try again.');
    } finally { setBusy(false); }
  };

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center p-3 sm:p-6" role="presentation">
      <div className="absolute inset-0 bg-ink/50 backdrop-blur-[2px]" onClick={closeLogin} aria-hidden />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-label="Sign in to Farmers2Customers"
        className="relative max-h-[90dvh] w-full max-w-[680px] overflow-y-auto rounded-2xl bg-surface shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <button
          type="button"
          onClick={closeLogin}
          aria-label="Close sign in"
          className="absolute right-3 top-3 z-10 flex h-9 w-9 items-center justify-center rounded-full bg-white/90 text-ink-soft shadow-sm hover:bg-brand-soft hover:text-brand"
        >
          <svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="M3 3l10 10M13 3L3 13"/></svg>
        </button>

        <div className="grid md:grid-cols-[5fr_6fr]">
          {/* Left promo panel — desktop only */}
          <aside className="hidden flex-col bg-gradient-to-br from-brand-soft via-white to-accent-soft p-8 md:flex">
            <div className="flex items-center gap-2.5">
              <BrandMark />
              <BrandWordmark brandName={APP_NAME} />
            </div>
            <h2 className="mt-8 font-display text-2xl font-bold leading-snug text-ink">
              Freshness Delivered to Your Doorstep
            </h2>
            <p className="mt-3 text-sm leading-relaxed text-ink-soft">
              Fresh fruits, vegetables, dairy and everyday essentials from your neighborhood stores.
            </p>
            <div className="mt-auto pt-6"><PromoArt /></div>
          </aside>

          {/* Right login panel */}
          <div className="p-6 sm:p-8">
            {/* Compact brand strip for mobile */}
            <div className="mb-5 flex items-center gap-2 md:hidden">
              <BrandMark className="h-8 w-10" />
              <BrandWordmark compact brandName={APP_NAME} />
            </div>

            {step === 'phone' ? (
              <form onSubmit={sendOtp} className="flex flex-col gap-4" noValidate>
                <div>
                  <h1 className="text-xl font-bold text-ink">Welcome to {APP_NAME}</h1>
                  <p className="mt-1 text-sm text-ink-soft">Enter your mobile number to continue.</p>
                </div>

                <Field label="Mobile number" required error={touched && !phoneValid ? 'Enter a valid 10-digit Indian mobile number' : error}>
                  <div className="flex h-11 items-center overflow-hidden rounded-lg border border-line bg-white focus-within:border-brand focus-within:ring-2 focus-within:ring-brand-soft">
                    <span
                      aria-label="India country code +91"
                      className="flex h-full shrink-0 select-none items-center border-r border-line bg-canvas px-3 text-sm font-semibold text-ink-soft"
                    >
                      +91
                    </span>
                    <input
                      className="h-full min-w-0 flex-1 bg-transparent px-3 text-base text-ink placeholder:text-muted outline-none"
                      type="tel"
                      inputMode="numeric"
                      autoComplete="tel-national"
                      placeholder="98765 43210"
                      value={phone}
                      onChange={(e) => { setPhone(e.target.value.replace(/\D/g, '').slice(0, 10)); setError(''); }}
                      onBlur={() => setTouched(true)}
                      required
                    />
                  </div>
                </Field>

                <button
                  type="submit"
                  disabled={busy || !phoneValid}
                  className="flex h-11 items-center justify-center rounded-lg bg-brand text-sm font-semibold text-white transition hover:bg-brand-dark disabled:opacity-50"
                >
                  {busy ? (
                    <span className="flex items-center gap-2">
                      <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/40 border-t-white" aria-hidden />
                      Sending OTP…
                    </span>
                  ) : 'Continue'}
                </button>

                <p className="text-center text-xs leading-relaxed text-muted">
                  By continuing, you agree to our{' '}
                  <Link to="/terms" onClick={closeLogin} className="font-medium text-brand hover:underline">Terms of Use</Link>
                  {' '}and{' '}
                  <Link to="/privacy-policy" onClick={closeLogin} className="font-medium text-brand hover:underline">Privacy Policy</Link>
                  .
                </p>
              </form>
            ) : step === 'otp' ? (
              <form onSubmit={verify} className="flex flex-col gap-4" noValidate>
                <div>
                  <h1 className="text-xl font-bold text-ink">Enter the OTP</h1>
                  <p className="mt-1 text-sm text-ink-soft">
                    Sent to <span className="font-medium text-ink">+91 {phone}</span>
                    {expiresIn ? ` · valid for ${Math.max(1, Math.round(expiresIn / 60))} min` : ''}
                  </p>
                </div>

                <Field label="6-digit OTP" required error={error}>
                  <input
                    className={`${inputCls} rounded-lg text-center text-2xl font-semibold tracking-[0.5em]`}
                    type="text"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    placeholder="••••••"
                    maxLength={6}
                    value={code}
                    onChange={(e) => { setCode(e.target.value.replace(/\D/g, '')); setError(''); }}
                    autoFocus
                    required
                  />
                </Field>

                <button
                  type="submit"
                  disabled={busy || code.length !== 6}
                  className="flex h-11 items-center justify-center rounded-lg bg-brand text-sm font-semibold text-white transition hover:bg-brand-dark disabled:opacity-50"
                >
                  {busy ? (
                    <span className="flex items-center gap-2">
                      <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/40 border-t-white" aria-hidden />
                      Verifying…
                    </span>
                  ) : 'Verify & sign in'}
                </button>

                <div className="flex items-center justify-between text-sm">
                  <button type="button" onClick={resend} disabled={busy}
                    className="font-medium text-brand hover:underline disabled:opacity-50">
                    Resend OTP
                  </button>
                  <button type="button" onClick={() => { setStep('phone'); setCode(''); setError(''); }}
                    className="text-ink-soft hover:text-brand hover:underline">
                    Change number
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={saveProfile} className="flex flex-col gap-4" noValidate>
                <div>
                  <h1 className="text-xl font-bold text-ink">Complete your profile</h1>
                  <p className="mt-1 text-sm text-ink-soft">Tell us your name so we can personalize your orders.</p>
                </div>

                <Field label="Full name" required error={error}>
                  <input
                    className={`${inputCls} rounded-lg`}
                    type="text"
                    autoComplete="name"
                    placeholder="Enter your full name"
                    value={fullName}
                    onChange={(e) => { setFullName(e.target.value); setError(''); }}
                    autoFocus
                    required
                  />
                </Field>

                <Field label="Email (optional)" hint="For order receipts & delivery updates">
                  <input
                    className={`${inputCls} rounded-lg`}
                    type="email"
                    autoComplete="email"
                    placeholder="Enter your email address"
                    value={email}
                    onChange={(e) => { setEmail(e.target.value); setError(''); }}
                  />
                </Field>

                <button
                  type="submit"
                  disabled={busy || !fullName.trim()}
                  className="flex h-11 items-center justify-center rounded-lg bg-brand text-sm font-semibold text-white transition hover:bg-brand-dark disabled:opacity-50"
                >
                  {busy ? 'Saving…' : 'Save & continue'}
                </button>

                <button
                  type="button"
                  onClick={() => { toast.toast('Signed in'); closeLogin(); }}
                  disabled={busy}
                  className="text-center text-xs font-medium text-muted hover:text-ink hover:underline"
                >
                  Skip for now
                </button>
              </form>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
