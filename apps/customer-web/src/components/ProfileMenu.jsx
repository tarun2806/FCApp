import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';

const LINKS = [
  ['/orders', 'My orders'],
  ['/wishlist', 'Wishlist'],
  ['/account/addresses', 'Saved addresses'],
  ['/notifications', 'Notifications'],
  ['/support', 'Help & support'],
];

export default function ProfileMenu({ onDark = false }) {
  const { user, isAuthed, logout } = useAuth();
  const { openLogin } = useLoginModal();
  const [open, setOpen] = useState(false);
  const ref = useRef(null);
  const navigate = useNavigate();

  useEffect(() => {
    if (!open) return;
    const onDown = (e) => { if (ref.current && !ref.current.contains(e.target)) setOpen(false); };
    const onKey = (e) => { if (e.key === 'Escape') setOpen(false); };
    document.addEventListener('mousedown', onDown);
    document.addEventListener('keydown', onKey);
    return () => { document.removeEventListener('mousedown', onDown); document.removeEventListener('keydown', onKey); };
  }, [open]);

  if (!isAuthed) {
    return (
      <button type="button" onClick={openLogin}
        className={`rounded-full px-4 py-2 text-sm font-semibold shadow-sm transition ${
          onDark
            ? 'bg-purple text-white hover:bg-purple-hover'
            : 'bg-brand text-white hover:bg-brand-dark'
        }`}>
        Sign in
      </button>
    );
  }

  const name = user?.fullName || 'Account';
  const initial = (name.trim()[0] || 'A').toUpperCase();

  return (
    <div className="relative" ref={ref}>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label="Account menu"
        className={`flex h-9 w-9 items-center justify-center rounded-full text-sm font-bold transition ${
          onDark
            ? 'bg-sand text-brand hover:bg-white'
            : 'bg-brand-soft text-brand-dark hover:bg-brand hover:text-white'
        }`}
      >
        {initial}
      </button>
      {open && (
        <div role="menu" className="absolute right-0 top-11 z-50 w-60 overflow-hidden rounded-md border border-line bg-white shadow-lg">
          <div className="border-b border-line px-4 py-3">
            <p className="truncate text-sm font-semibold">{name}</p>
            {(user?.email || user?.phone) && (
              <p className="mt-0.5 truncate text-xs text-muted">{user.email || user.phone}</p>
            )}
          </div>
          <div className="py-1">
            <Link to="/profile" role="menuitem" onClick={() => setOpen(false)}
              className="block px-4 py-2 text-sm font-medium text-brand hover:bg-brand-soft">
              View profile
            </Link>
            {LINKS.map(([to, label]) => (
              <Link key={to} to={to} role="menuitem" onClick={() => setOpen(false)}
                className="block px-4 py-2 text-sm hover:bg-brand-soft">
                {label}
              </Link>
            ))}
          </div>
          <div className="border-t border-line py-1">
            <button
              role="menuitem"
              onClick={async () => { setOpen(false); await logout(); navigate('/'); }}
              className="block w-full px-4 py-2 text-left text-sm text-danger hover:bg-danger-soft"
            >
              Sign out
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
