import { useEffect, useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { APP_NAME } from '../constants/config.js';
import BrandMark from '../components/BrandMark.jsx';
import BrandWordmark from '../components/BrandWordmark.jsx';
import { FadeIn } from '../components/animate.jsx';

export default function LoginPage() {
  const { staffLogin, verifyStaffMfa, completeMfaSession, isAuthed, ready } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  // Post-login destination — only same-app paths are honored.
  const nextParam = searchParams.get('next');
  let storedLast = null;
  try { storedLast = sessionStorage.getItem('f2c.admin.lastRoute'); } catch { /* ignore */ }
  const candidate = nextParam || storedLast;
  const next = candidate && candidate.startsWith('/') && !candidate.startsWith('//') && !candidate.startsWith('/login')
    ? candidate : '/';
  const { error } = useToast();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [challengeToken, setChallengeToken] = useState(null);
  const [enrollToken, setEnrollToken] = useState(null);
  const [enrollData, setEnrollData] = useState(null);
  const [recoveryCodes, setRecoveryCodes] = useState(null);
  const [pendingSession, setPendingSession] = useState(null);
  const [mfaCode, setMfaCode] = useState('');
  const [useRecovery, setUseRecovery] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [copied, setCopied] = useState(null);

  async function copyText(key, text) {
    try {
      await navigator.clipboard?.writeText(text);
      setCopied(key);
      setTimeout(() => setCopied((cur) => (cur === key ? null : cur)), 2000);
    } catch { /* clipboard unavailable */ }
  }

  // One-shot "session expired" notice set by the API client when the server
  // definitively rejected the session. Cleared on read so it never repeats.
  useEffect(() => {
    try {
      if (sessionStorage.getItem('f2c.admin.sessionExpired')) {
        sessionStorage.removeItem('f2c.admin.sessionExpired');
        setNotice('Your session expired. Please sign in again.');
      }
    } catch { /* storage unavailable */ }
  }, []);

  if (ready && isAuthed) {
    return <Navigate to={next} replace />;
  }

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      if (pendingSession) {
        completeMfaSession(pendingSession);
        navigate(next, { replace: true });
        return;
      }
      if (enrollToken) {
        const res = await api('/auth/staff/mfa/confirm', {
          method: 'POST',
          auth: false,
          headers: { Authorization: `Bearer ${enrollToken}` },
          body: { code: mfaCode.trim() },
        });
        setRecoveryCodes(res.recoveryCodes || []);
        setPendingSession(res);
        setMfaCode('');
        return;
      }
      if (challengeToken) {
        await verifyStaffMfa(challengeToken, useRecovery ? { recoveryCode: mfaCode.trim() } : { code: mfaCode.trim() });
        navigate(next, { replace: true });
        return;
      }
      const res = await staffLogin(email.trim(), password);
      if (res?.mfaRequired && res?.challengeToken) {
        setChallengeToken(res.challengeToken);
        setMfaCode('');
        return;
      }
      if (res?.mfaEnrollmentRequired && res?.mfaEnrollmentToken) {
        const enrolled = await api('/auth/staff/mfa/enroll', {
          method: 'POST',
          auth: false,
          headers: { Authorization: `Bearer ${res.mfaEnrollmentToken}` },
        });
        setEnrollToken(res.mfaEnrollmentToken);
        setEnrollData(enrolled);
        setMfaCode('');
        return;
      }
      navigate(next, { replace: true });
    } catch (err) {
      error(err.message || 'Sign-in failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-canvas p-4">
      <div className="pointer-events-none absolute -left-24 top-8 h-72 w-72 rounded-full bg-brand/15 blur-3xl" aria-hidden />
      <div className="pointer-events-none absolute -right-16 bottom-0 h-64 w-64 rounded-full bg-accent/20 blur-3xl" aria-hidden />
      <FadeIn className="relative w-full max-w-sm"><form onSubmit={submit} className="w-full rounded-2xl border border-black/[0.05] bg-white p-7 shadow-md">
        <div className="mb-6 flex flex-col items-center text-center">
          <BrandMark className="mx-auto mb-3 h-12 w-14 shadow-sm" />
          <h1 className="m-0"><BrandWordmark subtitle="Admin operations sign in" /></h1>
        </div>
        {notice && (
          <p className="mb-4 rounded-md bg-accent-soft px-3 py-2 text-sm text-warning">{notice}</p>
        )}
        {recoveryCodes ? (
          <div className="mb-4 space-y-3">
            <p className="rounded-md bg-brand-soft px-3 py-2 text-xs font-medium text-brand-dark">
              MFA enabled. Save these 8 single-use recovery codes before continuing — they will not be shown again.
            </p>
            <div className="grid grid-cols-2 gap-1.5">
              {recoveryCodes.map((c) => (
                <code key={c} className="rounded bg-canvas px-2 py-1 text-center font-mono text-[11px] font-semibold text-ink ring-1 ring-line">
                  {c}
                </code>
              ))}
            </div>
            <button
              type="button"
              onClick={() => copyText('recovery', recoveryCodes.join('\n'))}
              className="w-full rounded-md border border-line bg-canvas px-3 py-1.5 text-xs font-semibold text-brand transition hover:bg-brand-soft"
            >
              {copied === 'recovery' ? 'Copied all codes ✓' : 'Copy all recovery codes'}
            </button>
          </div>
        ) : enrollToken && enrollData ? (
          <div className="mb-4 space-y-3">
            <p className="rounded-md bg-accent-soft px-3 py-2 text-xs text-warning">
              Two-factor authentication is required for your role. Add this secret to your authenticator app and enter the 6-digit code.
            </p>
            <div className="rounded-md bg-canvas p-2.5 text-xs">
              <div className="flex items-center justify-between gap-2">
                <p className="font-medium text-muted">Base32 Secret</p>
                <button
                  type="button"
                  onClick={() => copyText('secret', enrollData.secret || '')}
                  className="rounded border border-line bg-white px-2 py-0.5 text-[11px] font-semibold text-brand transition hover:bg-brand-soft"
                >
                  {copied === 'secret' ? 'Copied ✓' : 'Copy'}
                </button>
              </div>
              <p className="mt-1 select-all break-all font-mono text-xs font-bold text-ink">{enrollData.secret}</p>
            </div>
            <label className="block">
              <span className="mb-1 block text-xs font-medium text-ink-soft">Authenticator code</span>
              <input type="text" required autoFocus autoComplete="one-time-code" placeholder="000000"
                className="w-full rounded-md border border-line px-3 py-2 font-mono text-sm tracking-wider focus:border-brand focus:outline-none"
                value={mfaCode} onChange={(e) => setMfaCode(e.target.value)} />
            </label>
          </div>
        ) : !challengeToken ? (
          <>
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
          </>
        ) : (
          <div className="mb-4 space-y-3">
            <p className="rounded-md bg-brand-soft px-3 py-2 text-xs text-brand-dark">
              Enter the {useRecovery ? 'single-use recovery code' : '6-digit code from your authenticator app'}.
            </p>
            <label className="block">
              <span className="mb-1 block text-xs font-medium text-ink-soft">
                {useRecovery ? 'Recovery code' : 'Authenticator code'}
              </span>
              <input
                type="text"
                required
                autoFocus
                autoComplete="one-time-code"
                placeholder={useRecovery ? 'XXXXX-XXXXX' : '000000'}
                className="w-full rounded-md border border-line px-3 py-2 font-mono text-sm tracking-wider focus:border-brand focus:outline-none"
                value={mfaCode}
                onChange={(e) => setMfaCode(e.target.value)}
              />
            </label>
            <div className="flex items-center justify-between text-xs">
              <button type="button" className="font-medium text-brand hover:underline"
                onClick={() => { setUseRecovery((v) => !v); setMfaCode(''); }}>
                {useRecovery ? 'Use authenticator code' : 'Use a recovery code'}
              </button>
              <button type="button" className="text-muted hover:text-ink"
                onClick={() => { setChallengeToken(null); setMfaCode(''); setUseRecovery(false); }}>
                Back
              </button>
            </div>
          </div>
        )}
        <button type="submit" disabled={busy} className="btn-primary w-full">
          {busy ? 'Verifying…'
            : recoveryCodes ? 'I saved my codes — Continue'
              : enrollToken ? 'Confirm & enable MFA'
                : challengeToken ? 'Verify & sign in'
                  : 'Sign in'}
        </button>
      </form></FadeIn>
    </div>
  );
}
