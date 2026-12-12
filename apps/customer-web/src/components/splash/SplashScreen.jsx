import { useEffect, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { useSearchParams } from 'react-router-dom';

import { useAuth } from '../../lib/auth.jsx';
import F2CLogo from './F2CLogo.jsx';
import FarmToHomeIllustration from './FarmToHomeIllustration.jsx';
import AnimatedBrandReveal from './AnimatedBrandReveal.jsx';
import SplashLoader from './SplashLoader.jsx';

const SEEN_KEY = 'f2c.splash.seen';

/**
 * Full-viewport code-based animated splash overlay for customer-web.
 * - Never blocks tests (`MODE === 'test'`) or subsequent route navigations.
 * - Supports `?splash=1` query param to replay on demand for manual review.
 * - Ties directly to AuthProvider's `ready` / `unavailable` initialization state.
 */
export default function SplashScreen() {
  const { ready, unavailable, retrying, retrySession } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const forcePreview = searchParams.get('splash') === '1';
  const reduce = useReducedMotion();
  const isTestEnv = import.meta.env.MODE === 'test';

  const [minElapsed, setMinElapsed] = useState(() => {
    if (isTestEnv) return true;
    if (forcePreview) return false;
    try {
      return sessionStorage.getItem(SEEN_KEY) === '1';
    } catch {
      return true;
    }
  });

  useEffect(() => {
    if (forcePreview) {
      setMinElapsed(false);
    }
  }, [forcePreview]);

  useEffect(() => {
    if (minElapsed) return;
    const ms = reduce ? 400 : (forcePreview ? 4200 : 2600);
    const timer = setTimeout(() => {
      setMinElapsed(true);
      if (forcePreview) {
        const next = new URLSearchParams(searchParams);
        next.delete('splash');
        setSearchParams(next, { replace: true });
      }
      try {
        sessionStorage.setItem(SEEN_KEY, '1');
      } catch { /* ignore storage errors */ }
    }, ms);
    return () => clearTimeout(timer);
  }, [minElapsed, reduce, forcePreview, searchParams, setSearchParams]);

  const dismissSplash = () => {
    setMinElapsed(true);
    if (forcePreview) {
      const next = new URLSearchParams(searchParams);
      next.delete('splash');
      setSearchParams(next, { replace: true });
    }
    try {
      sessionStorage.setItem(SEEN_KEY, '1');
    } catch { /* ignore storage errors */ }
  };

  const show = !isTestEnv && (!ready || !minElapsed || unavailable);

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          key="f2c-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: reduce ? 0.05 : 0.45, ease: [0.22, 1, 0.36, 1] }}
          className="fixed inset-0 z-[120] flex flex-col items-center justify-center overflow-hidden bg-[#FAF8F0] px-6 py-8"
          aria-label="Farmers2Customers loading"
        >
          {ready && !unavailable && (
            <button
              type="button"
              onClick={dismissSplash}
              className="absolute right-4 top-4 z-20 rounded-full border border-[#E4E9E3] bg-white/80 px-3.5 py-1.5 text-xs font-semibold text-[#176B3A] shadow-xs backdrop-blur-sm transition hover:bg-white"
            >
              Skip
            </button>
          )}
          {/* Scene 1 — Decorative organic leaves & soft shapes (non-blocking) */}
          <motion.svg
            aria-hidden="true"
            className="pointer-events-none absolute -left-10 top-10 h-32 w-32 text-[#75B843]/15 sm:h-44 sm:w-44"
            viewBox="0 0 120 120"
            fill="currentColor"
            animate={reduce ? undefined : { y: [0, -8, 0], rotate: [0, 4, 0] }}
            transition={reduce ? undefined : { duration: 4.5, repeat: Infinity, ease: 'easeInOut' }}
          >
            <path d="M18 96 C18 46 56 18 104 22 C98 68 62 96 18 96 Z" />
          </motion.svg>
          <motion.svg
            aria-hidden="true"
            className="pointer-events-none absolute -right-10 bottom-10 h-36 w-36 text-[#176B3A]/10 sm:h-48 sm:w-48"
            viewBox="0 0 120 120"
            fill="currentColor"
            animate={reduce ? undefined : { y: [0, 8, 0], rotate: [0, -4, 0] }}
            transition={reduce ? undefined : { duration: 5, repeat: Infinity, ease: 'easeInOut' }}
          >
            <path d="M102 24 C102 74 64 102 16 98 C22 52 58 24 102 24 Z" />
          </motion.svg>

          {/* Scenes 2–6 — Centered Logo, Farm-to-Home Story, Wordmark, Tagline & Loader */}
          <div className="relative z-10 flex w-full max-w-sm flex-col items-center gap-3">
            <F2CLogo />
            <FarmToHomeIllustration />
            <AnimatedBrandReveal />
            <SplashLoader
              errorMessage={unavailable ? 'Unable to reach Farmers2Customers right now.' : ''}
              retrying={retrying}
              onRetry={retrySession}
            />
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
