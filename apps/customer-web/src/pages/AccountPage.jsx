import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls } from '../components/ui.jsx';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

function Section({ title, children }) {
  return (
    <FadeIn className="mt-8">
      <h2 className="text-xs font-bold uppercase tracking-wider text-muted">{title}</h2>
      <Stagger className="mt-3 grid gap-3 sm:grid-cols-2">{children}</Stagger>
    </FadeIn>
  );
}

function Card({ to, title, sub }) {
  return (
    <StaggerItem>
    <Link to={to} className="block rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs transition hover:-translate-y-0.5 hover:border-brand/40 hover:shadow-md">
      <p className="font-semibold">{title}</p>
      <p className="mt-1 text-xs text-muted">{sub}</p>
    </Link>
    </StaggerItem>
  );
}

export default function AccountPage() {
  const { user, isAuthed, ready, logout, refreshUser } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: '', email: '', marketingConsent: false });
  const [busy, setBusy] = useState(false);
  const [verifyBusy, setVerifyBusy] = useState(false);
  const [verifySent, setVerifySent] = useState(false);

  useEffect(() => {
    if (user) setForm({
      fullName: user.fullName || '',
      email: user.email || '',
      marketingConsent: !!user.marketingConsent,
    });
  }, [user]);

  if (!ready) return <div className="py-20 text-center text-sm text-muted">Loading…</div>;
  if (!isAuthed) {
    return <div className="mx-auto max-w-sm py-16 text-center">
      <h1 className="text-xl font-bold">Your account</h1>
      <Link to="/login?next=/account" className="mt-4 inline-block rounded-md bg-brand px-5 py-2.5 font-semibold text-white">Sign in</Link>
    </div>;
  }

  const save = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      await api('/users/me', { method: 'PATCH', body: {
        fullName: form.fullName.trim() || undefined,
        email: form.email.trim() || null,
        marketingConsent: form.marketingConsent,
      }});
      await refreshUser();
      setVerifySent(false);
      toast.toast('Profile updated');
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  const sendVerification = async () => {
    setVerifyBusy(true);
    try {
      await api('/users/me/email/verification', { method: 'POST', body: {} });
      setVerifySent(true);
      toast.toast('Verification email sent — check your inbox');
    } catch (err) { toast.error(err.message); }
    finally { setVerifyBusy(false); }
  };

  const [signingOut, setSigningOut] = useState(false);

  const signOut = async () => {
    if (signingOut) return;
    setSigningOut(true);
    try {
      await logout();
      navigate('/', { replace: true });
    } finally {
      setSigningOut(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl">
      <h1 className="text-xl font-bold">Account</h1>

      <Section title="Your information">
        <Card to="/orders" title="My Orders" sub="Track orders, reorder, cancel" />
        <Card to="/profile/wishlist" title="My Wishlist" sub="Saved products at your outlet" />
        <Card to="/account/addresses" title="Saved Addresses" sub="Delivery addresses & defaults" />
        <Card to="/profile/support" title="Help & Support" sub="Tickets and FAQs" />
      </Section>

      <Section title="Edit profile">
        <form onSubmit={save} className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs sm:col-span-2">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Full name">
              <input className={inputCls} value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
            </Field>
            <Field label="Email (optional)">
              <input className={inputCls} type="email" value={form.email} onChange={(e) => { setForm({ ...form, email: e.target.value }); setVerifySent(false); }} />
            </Field>
          </div>
          {form.email.trim() && (
            <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
              {user?.emailVerified && form.email.trim().toLowerCase() === (user?.email || '').toLowerCase() ? (
                <span className="rounded-full bg-green-50 px-2.5 py-1 font-medium text-green-700">Verified</span>
              ) : verifySent ? (
                <span className="text-muted">Verification email sent — check your inbox and spam folder.</span>
              ) : (
                <>
                  <span className="text-muted">Unverified — needed for email order updates.</span>
                  <button type="button" onClick={sendVerification} disabled={verifyBusy}
                    className="font-medium text-brand hover:underline disabled:opacity-50">
                    {verifyBusy ? 'Sending…' : 'Verify email'}
                  </button>
                </>
              )}
            </div>
          )}
          <label className="mt-4 flex cursor-pointer items-center gap-2 text-sm">
            <input type="checkbox" checked={form.marketingConsent} onChange={(e) => setForm({ ...form, marketingConsent: e.target.checked })} className="h-4 w-4 accent-[#1b7a43]" />
            Email me offers and new-product updates
          </label>
          <button disabled={busy} className="mt-4 rounded-md bg-brand px-5 py-2.5 text-sm font-semibold text-white disabled:opacity-50">
            {busy ? 'Saving…' : 'Save profile'}
          </button>
        </form>
      </Section>

      <Section title="Other information">
        <Card to="/profile/notifications" title="Notifications" sub="Order updates and alerts" />
        <Card to="/profile/suggest-products" title="Suggest products" sub="Request items we don't stock yet" />
        <Card to="/profile/notification-preferences" title="Notification preferences" sub="Choose what we send you" />
      </Section>

      <Section title="Account actions">
        <StaggerItem>
        <button type="button" onClick={signOut} disabled={signingOut} className="block w-full rounded-xl border border-black/[0.06] bg-white p-4 text-left shadow-xs transition hover:-translate-y-0.5 hover:border-brand/40 hover:shadow-md disabled:opacity-50">
          <p className="font-semibold">{signingOut ? 'Signing out…' : 'Sign out'}</p>
          <p className="mt-1 text-xs text-muted">Sign out of this device</p>
        </button>
        </StaggerItem>
        <Card to="/profile/delete-account" title="Delete Account" sub="Permanently remove your account" />
      </Section>
    </div>
  );
}
