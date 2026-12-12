import { useCallback, useEffect, useRef, useState } from 'react';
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
 * - Waits for the full animation sequence to complete (`onRevealComplete` + hold)
 *   before dismissing so animations are never cut off mid-flight.
 * - Supports `?splash=1` query param to replay on demand.
 */
export default function SplashScreen() {
  const { ready, unavailable, retrying, retrySession } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const forcePreview = searchParams.get('splash') === '1';
  const reduce = useReducedMotion();
  const isTestEnv = import.meta.env.MODE === 'test';
  const searchParamsRef = useRef(searchParams);
  searchParamsRef.current = searchParams;

  const [minElapsed, setMinElapsed] = useState(() => {
    if (isTestEnv) return true;
    if (forcePreview) return false;
    try {
      return sessionStorage.getItem(SEEN_KEY) === '1';
    } catch {
      return true;
    }
  });

  const holdTimerRef = useRef(null);

  const finishSplash = useCallback(() => {
    if (holdTimerRef.current) {
      clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    setMinElapsed(true);
    if (searchParamsRef.current.get('splash') === '1') {
      const next = new URLSearchParams(searchParamsRef.current);
      next.delete('splash');
      setSearchParams(next, { replace: true });
    }
    try {
      sessionStorage.setItem(SEEN_KEY, '1');
    } catch { /* ignore storage errors */ }
  }, [setSearchParams]);

  useEffect(() => {
    if (forcePreview) {
      setMinElapsed(false);
    }
  }, [forcePreview]);

  // Safety fallback only (in case reduced-motion or tab backgrounding skips onAnimationComplete)
  useEffect(() => {
    if (minElapsed) return;
    const fallbackMs = reduce ? 450 : 7500;
    const timer = setTimeout(finishSplash, fallbackMs);
    return () => clearTimeout(timer);
  }, [minElapsed, reduce, finishSplash]);

  useEffect(() => () => {
    if (holdTimerRef.current) clearTimeout(holdTimerRef.current);
  }, []);

  const handleRevealComplete = useCallback(() => {
    if (minElapsed || holdTimerRef.current) return;
    // Hold briefly after all scenes finish so the completed brand lockup is clearly visible
    holdTimerRef.current = setTimeout(finishSplash, reduce ? 150 : 950);
  }, [minElapsed, reduce, finishSplash]);

  const show = !isTestEnv && (!ready || !minElapsed || unavailable);

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          key="f2c-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: reduce ? 0.05 : 0.6, ease: [0.22, 1, 0.36, 1] }}
          className="fixed inset-0 z-[120] flex flex-col items-center justify-center overflow-hidden bg-[radial-gradient(circle_at_50%_40%,#FFFFFF_0%,#FAF8F0_58%,#EEF5EA_100%)] px-6 py-8"
          aria-label="Farmers2Customers loading"
        >
          {ready && !unavailable && (
            <button
              type="button"
              onClick={finishSplash}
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
            <AnimatedBrandReveal onRevealComplete={handleRevealComplete} />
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
