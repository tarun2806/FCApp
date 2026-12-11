import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useLocation } from 'react-router-dom';

import { useAuth } from './auth.jsx';

const LoginModalContext = createContext(null);

const LS_PROMPTED = 'f2c.loginPrompted';

/**
 * Global login-popup state. `openLogin()` is used by header Sign-in buttons;
 * the provider auto-prompts once per browser session on the homepage for
 * guests (dismissal is remembered so it is never forced again).
 */
export function LoginModalProvider({ children }) {
  const [open, setOpen] = useState(false);
  const [completingProfile, setCompletingProfile] = useState(false);
  const { ready, isAuthed } = useAuth();
  const location = useLocation();

  const openLogin = useCallback(() => setOpen(true), []);
  const closeLogin = useCallback(() => {
    setCompletingProfile(false);
    setOpen(false);
  }, []);

  // Auto-prompt: homepage only, guests only, once per session.
  useEffect(() => {
    if (!ready || isAuthed || open) return;
    if (location.pathname !== '/') return;
    if (sessionStorage.getItem(LS_PROMPTED)) return;
    sessionStorage.setItem(LS_PROMPTED, '1');
    setOpen(true);
  }, [ready, isAuthed, open, location.pathname]);

  // Never show over an authenticated session unless finishing profile onboarding.
  useEffect(() => {
    if (isAuthed && open && !completingProfile) setOpen(false);
  }, [isAuthed, open, completingProfile]);

  const value = useMemo(
    () => ({ open, openLogin, closeLogin, setCompletingProfile }),
    [open, openLogin, closeLogin],
  );
  return <LoginModalContext.Provider value={value}>{children}</LoginModalContext.Provider>;
}

export function useLoginModal() {
  const ctx = useContext(LoginModalContext);
  if (!ctx) throw new Error('useLoginModal outside LoginModalProvider');
  return ctx;
}
