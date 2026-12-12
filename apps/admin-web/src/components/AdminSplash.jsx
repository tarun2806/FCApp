import { useEffect, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { useSearchParams } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';
import BrandMark from './BrandMark.jsx';

const SEEN_KEY = 'f2c.admin.splash.seen';

/**
 * Shorter branded initialization splash for Farmers2Customers Admin.
 */
export default function AdminSplash({ onSkip }) {
  const reduce = useReducedMotion();

  return (
    <div
      className="relative flex min-h-screen flex-col items-center justify-center bg-[#FAF8F0] px-4 text-center"
      role="status"
      aria-live="polite"
      aria-label="Loading Farmers2Customers Admin"
    >
      {onSkip && (
        <button
          type="button"
          onClick={onSkip}
          className="absolute right-4 top-4 rounded-full border border-[#E4E9E3] bg-white/85 px-3.5 py-1.5 text-xs font-semibold text-[#176B3A] shadow-xs transition hover:bg-white"
        >
          Skip
        </button>
      )}
      <motion.div
        initial={reduce ? false : { opacity: 0, scale: 0.92 }}
        animate={{ opacity: 1, scale: 1 }}
        transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
        className="flex flex-col items-center"
      >
        <div className="relative">
          <BrandMark className="h-16 w-16 shadow-sm" />
          <motion.span
            aria-hidden="true"
            className="absolute -right-2 -top-2 h-4 w-4 rounded-full bg-[#75B843]/85"
            animate={reduce ? undefined : { scale: [0.85, 1.2, 0.85], opacity: [0.6, 1, 0.6] }}
            transition={reduce ? undefined : { duration: 1.5, repeat: Infinity, ease: 'easeInOut' }}
          />
        </div>
        <p className="mt-3 font-display text-lg font-bold tracking-tight text-[#104D2C]">
          Farmers<span className="text-[#F59A23]">2</span>Customers Admin
        </p>
        <div className="mt-3 flex items-center gap-1.5">
          {[0, 0.15, 0.3].map((delay, idx) => (
            <motion.span
              key={idx}
              className="h-2 w-2 rounded-full bg-[#176B3A]"
              animate={reduce ? undefined : { opacity: [0.35, 1, 0.35], scale: [0.85, 1.2, 0.85] }}
              transition={reduce ? undefined : { duration: 1, repeat: Infinity, delay, ease: 'easeInOut' }}
            />
          ))}
        </div>
      </motion.div>
    </div>
  );
}

/**
 * Root-level overlay mounted in AppProviders so the admin splash plays
 * on both /login and authenticated routes during initial load or ?splash=1.
 */
export function AdminSplashOverlay() {
  const { ready } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const forceSplash = searchParams.get('splash') === '1';
  const reduce = useReducedMotion();
  const isTestEnv = import.meta.env.MODE === 'test';

  const [done, setDone] = useState(() => {
    if (isTestEnv) return true;
    if (forceSplash) return false;
    try {
      return sessionStorage.getItem(SEEN_KEY) === '1';
    } catch {
      return true;
    }
  });

  useEffect(() => {
    if (forceSplash) setDone(false);
  }, [forceSplash]);

  useEffect(() => {
    if (done) return;
    const ms = reduce ? 350 : (forceSplash ? 3200 : 1800);
    const timer = setTimeout(() => {
      setDone(true);
      if (forceSplash) {
        const next = new URLSearchParams(searchParams);
        next.delete('splash');
        setSearchParams(next, { replace: true });
      }
      try { sessionStorage.setItem(SEEN_KEY, '1'); } catch {}
    }, ms);
    return () => clearTimeout(timer);
  }, [done, forceSplash, reduce, searchParams, setSearchParams]);

  const dismiss = () => {
    setDone(true);
    if (forceSplash) {
      const next = new URLSearchParams(searchParams);
      next.delete('splash');
      setSearchParams(next, { replace: true });
    }
    try { sessionStorage.setItem(SEEN_KEY, '1'); } catch {}
  };

  const show = !isTestEnv && (!ready || !done);

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          key="f2c-admin-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: reduce ? 0.05 : 0.35, ease: [0.22, 1, 0.36, 1] }}
          className="fixed inset-0 z-[120]"
        >
          <AdminSplash onSkip={ready ? dismiss : undefined} />
        </motion.div>
      )}
    </AnimatePresence>
  );
}
