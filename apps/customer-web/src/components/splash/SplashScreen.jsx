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
 * - Separates public browsing readiness from auth restoration: a transient
 *   auth outage (`unavailable`) never blocks public storefront browsing.
 * - Never blocks tests (`MODE === 'test'`) or subsequent route navigations.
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

  // Safety fallback paused while tab is hidden so backgrounding never cuts off mid-animation
  useEffect(() => {
    if (minElapsed) return;
    let timer = null;
    const schedule = () => {
      if (document.visibilityState === 'hidden') return;
      timer = setTimeout(finishSplash, reduce ? 450 : 7500);
    };
    const onVisibility = () => {
      if (document.visibilityState === 'hidden' && timer) {
        clearTimeout(timer);
        timer = null;
      } else if (document.visibilityState === 'visible' && !timer) {
        schedule();
      }
    };
    schedule();
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      if (timer) clearTimeout(timer);
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [minElapsed, reduce, finishSplash]);

  useEffect(() => () => {
    if (holdTimerRef.current) clearTimeout(holdTimerRef.current);
  }, []);

  const handleRevealComplete = useCallback(() => {
    if (minElapsed || holdTimerRef.current) return;
    holdTimerRef.current = setTimeout(finishSplash, reduce ? 150 : 900);
  }, [minElapsed, reduce, finishSplash]);

  // Never block public browsing indefinitely on auth refresh `unavailable`
  const show = !isTestEnv && (!ready || !minElapsed);

  return (
    <>
      <AnimatePresence>
        {show && (
          <motion.div
            key="f2c-splash"
            initial={{ opacity: 1 }}
            exit={{ opacity: 0, scale: reduce ? 1 : 1.015 }}
            transition={{ duration: reduce ? 0.05 : 0.6, ease: [0.22, 1, 0.36, 1] }}
            className="fixed inset-0 z-[120] flex flex-col items-center justify-center overflow-hidden bg-[radial-gradient(circle_at_50%_40%,#FFFFFF_0%,#FAF8F0_58%,#EEF5EA_100%)] px-6 py-8"
            aria-label="Farmers2Customers loading"
          >
            {ready && (
              <button
                type="button"
                onClick={finishSplash}
                className="absolute right-4 top-4 z-20 rounded-full border border-[#E4E9E3] bg-white/80 px-3.5 py-1.5 text-xs font-semibold text-[#176B3A] shadow-xs backdrop-blur-sm transition hover:bg-white"
              >
                {unavailable ? 'Browse as guest' : 'Skip'}
              </button>
            )}

            {/* Ambient organic leaf accents */}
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

            {/* Coordinated 9-scene Farm-to-Home reveal */}
            <div className="relative z-10 flex w-full max-w-sm flex-col items-center gap-3">
              <F2CLogo />
              <FarmToHomeIllustration />
              <AnimatedBrandReveal onRevealComplete={handleRevealComplete} />
              <SplashLoader
                errorMessage={unavailable ? 'Session restore failed — you can retry or browse as guest.' : ''}
                retrying={retrying}
                onRetry={retrySession}
              />
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Non-blocking auth recovery pill when splash has dismissed into public browsing */}
      {!show && !isTestEnv && unavailable && (
        <div
          role="status"
          className="fixed bottom-4 right-4 z-[90] flex items-center gap-3 rounded-full border border-[#E4E9E3] bg-white/95 px-4 py-2 text-xs font-medium text-[#104D2C] shadow-md backdrop-blur-md"
        >
          <span>Could not restore your session.</span>
          <button
            type="button"
            onClick={retrySession}
            disabled={retrying}
            className="rounded-full bg-[#176B3A] px-3 py-1 font-semibold text-white transition hover:bg-[#104D2C] disabled:opacity-60"
          >
            {retrying ? 'Retrying…' : 'Retry'}
          </button>
        </div>
      )}
    </>
  );
}
