import { Link } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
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

export default function ProfilePage() {
  const { user } = useAuth();
  const name = user?.fullName || 'Customer';
  const initial = (name.trim()[0] || 'C').toUpperCase();

  return (
    <div className="mx-auto max-w-4xl">
      <FadeIn className="flex items-center gap-4 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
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
      </FadeIn>

      <Section title="Your information">
        <Card to="/orders" title="My Orders" sub="Track orders, reorder, cancel" />
        <Card to="/profile/wishlist" title="My Wishlist" sub="Saved products at your outlet" />
        <Card to="/profile/addresses" title="Saved Addresses" sub="Delivery addresses & defaults" />
        <Card to="/profile/support" title="Help & Support" sub="Tickets and FAQs" />
        <Card to="/profile/suggest-products" title="Suggest a Product" sub="Request items we don't stock yet" />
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
