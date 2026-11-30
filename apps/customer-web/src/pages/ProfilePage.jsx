import { Link } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';

function Section({ title, children }) {
  return (
    <section className="mt-8">
      <h2 className="text-xs font-bold uppercase tracking-wider text-muted">{title}</h2>
      <div className="mt-3 grid gap-3 sm:grid-cols-2">{children}</div>
    </section>
  );
}

function Card({ to, title, sub }) {
  return (
    <Link to={to} className="rounded-md border border-line bg-white p-4 shadow-card transition hover:border-brand">
      <p className="font-semibold">{title}</p>
      <p className="mt-1 text-xs text-muted">{sub}</p>
    </Link>
  );
}

export default function ProfilePage() {
  const { user } = useAuth();
  const name = user?.fullName || 'Customer';
  const initial = (name.trim()[0] || 'C').toUpperCase();

  return (
    <div className="mx-auto max-w-4xl">
      <div className="flex items-center gap-4 rounded-md border border-line bg-white p-5 shadow-card">
        <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-full bg-brand-soft text-2xl font-bold text-brand-dark">
          {initial}
        </div>
        <div className="min-w-0">
          <h1 className="truncate text-xl font-bold">{name}</h1>
          <p className="truncate text-sm text-muted">{user?.email || user?.phone || ''}</p>
          <Link to="/account" className="mt-1 inline-block text-sm font-medium text-brand hover:underline">
            Edit profile
          </Link>
        </div>
      </div>

      <Section title="Your information">
        <Card to="/orders" title="My Orders" sub="Track orders, reorder, cancel" />
        <Card to="/profile/wishlist" title="My Wishlist" sub="Saved products at your outlet" />
        <Card to="/profile/addresses" title="Saved Addresses" sub="Delivery addresses & defaults" />
        <Card to="/profile/support" title="Help & Support" sub="Tickets and FAQs" />
      </Section>

      <Section title="Other information">
        <Card to="/profile/notifications" title="Notifications" sub="Order updates and alerts" />
        <Card to="/profile/edit" title="Edit Profile" sub="Name, email and preferences" />
      </Section>

      <Section title="Account actions">
        <Card to="/profile/delete-account" title="Delete Account" sub="Permanently remove your account" />
      </Section>
    </div>
  );
}
