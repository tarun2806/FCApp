import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useLocation } from 'react-router-dom';

import { useAuth } from './auth.jsx';
import { useLoginModal } from './loginModal.jsx';
import LocationSheet from '../components/LocationSheet.jsx';

const LocationSheetContext = createContext(null);

const LS_PROMPTED = 'f2c.locationPrompted';

/**
 * Global delivery-location picker state. `openLocation()` is used by the
 * header location pills; the provider auto-prompts once per browser session
 * on the homepage when no delivery location is selected (dismissal is
 * remembered and browsing is never blocked). The prompt yields while the
 * login popup is open so the two never stack.
 */
export function LocationSheetProvider({ children }) {
  const [open, setOpen] = useState(false);
  const { ready, isAuthed, location } = useAuth();
  const { open: loginOpen } = useLoginModal();
  const routerLocation = useLocation();

  const openLocation = useCallback(() => setOpen(true), []);
  const closeLocation = useCallback(() => setOpen(false), []);

  useEffect(() => {
    if (!ready || open || loginOpen) return;
    if (location?.storeId) return; // already delivering somewhere
    if (routerLocation.pathname !== '/') return;
    // Let the login popup take precedence on a fresh guest session — the
    // location prompt opens once it is dismissed (loginOpen dep re-fires).
    if (!isAuthed && !sessionStorage.getItem('f2c.loginPrompted')) return;
    if (sessionStorage.getItem(LS_PROMPTED)) return;
    sessionStorage.setItem(LS_PROMPTED, '1');
    setOpen(true);
  }, [ready, open, loginOpen, isAuthed, location?.storeId, routerLocation.pathname]);

  const value = useMemo(() => ({ open, openLocation, closeLocation }), [open, openLocation, closeLocation]);
  return (
    <LocationSheetContext.Provider value={value}>
      {children}
      <LocationSheet open={open} onClose={closeLocation} />
    </LocationSheetContext.Provider>
  );
}

export function useLocationSheet() {
  const ctx = useContext(LocationSheetContext);
  if (!ctx) throw new Error('useLocationSheet outside LocationSheetProvider');
  return ctx;
}
