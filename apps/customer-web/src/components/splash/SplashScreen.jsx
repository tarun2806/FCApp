import { useCallback, useEffect, useRef, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { useSearchParams } from 'react-router-dom';

import { useAuth } from '../../lib/auth.jsx';
import F2CLogoReveal from './F2CLogoReveal.jsx';
import SplashLoader from './SplashLoader.jsx';

const FLOATING_LEAVES = [
  { cls: '-left-4 top-20 h-14 w-14 rotate-[28deg] opacity-75 blur-[0.5px]', color: '#5BB324', dur: 5.5, x: 6, y: -12 },
  { cls: 'right-12 top-12 h-9 w-9 -rotate-[35deg] opacity-55 blur-[1.5px]', color: '#75B843', dur: 6.2, x: -5, y: 9 },
  { cls: 'left-12 bottom-28 h-10 w-10 rotate-[50deg] opacity-60 blur-[1px]', color: '#65A30D', dur: 5.8, x: 5, y: -9 },
  { cls: 'right-6 bottom-20 h-14 w-14 -rotate-[22deg] opacity-70 blur-[0.5px]', color: '#4EA818', dur: 6.5, x: -6, y: 11 },
  { cls: 'left-1/3 top-6 h-7 w-7 rotate-[15deg] opacity-35 blur-[2px]', color: '#84CC16', dur: 7, x: 4, y: -7 },
];

/**
 * Full-viewport code-based animated splash overlay for customer-web.
 * - Separates public browsing readiness from auth restoration: a transient
 *   auth outage (`unavailable`) never blocks public storefront browsing.
 * - Plays the full F2CLogoReveal animation and holds for 3s before entering the app.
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

  const [minElapsed, setMinElapsed] = useState(() => isTestEnv);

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
      timer = setTimeout(finishSplash, reduce ? 600 : 9000);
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
    holdTimerRef.current = setTimeout(finishSplash, reduce ? 300 : 3000);
  }, [minElapsed, reduce, finishSplash]);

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
            className="fixed inset-0 z-[120] flex flex-col items-center justify-center overflow-hidden bg-[radial-gradient(circle_at_50%_45%,#FFFFFF_0%,#FAF9F0_52%,#EBF5E5_100%)] px-6 py-8"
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

            {/* Drifting soft organic leaves */}
            {FLOATING_LEAVES.map((leaf, i) => (
              <motion.svg
                key={i}
                aria-hidden="true"
                className={`pointer-events-none absolute ${leaf.cls}`}
                viewBox="0 0 60 60"
                fill={leaf.color}
                animate={reduce ? undefined : { x: [0, leaf.x, 0], y: [0, leaf.y, 0], rotate: [0, 6, 0] }}
                transition={reduce ? undefined : { duration: leaf.dur, repeat: Infinity, ease: 'easeInOut' }}
              >
                <path d="M10 48 C10 22 28 10 52 12 C48 34 32 48 10 48 Z" />
              </motion.svg>
            ))}

            {/* Center F2C orbital reveal */}
            <div className="relative z-10 flex w-full max-w-sm flex-col items-center justify-center">
              <F2CLogoReveal onRevealComplete={handleRevealComplete} />
              <div className="mt-6">
                <SplashLoader
                  errorMessage={unavailable ? 'Session restore failed — you can retry or browse as guest.' : ''}
                  retrying={retrying}
                  onRetry={retrySession}
                  label=""
                />
              </div>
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
