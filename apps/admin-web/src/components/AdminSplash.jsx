import { useCallback, useEffect, useRef, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { useSearchParams } from 'react-router-dom';

import { useAuth } from '../lib/auth.jsx';

const EASE = [0.22, 1, 0.36, 1];

const FLOATING_LEAVES = [
  { cls: '-left-4 top-20 h-14 w-14 rotate-[28deg] opacity-70 blur-[0.5px]', color: '#5BB324', dur: 5.5, x: 6, y: -12 },
  { cls: 'right-12 top-12 h-9 w-9 -rotate-[35deg] opacity-50 blur-[1.5px]', color: '#75B843', dur: 6.2, x: -5, y: 9 },
  { cls: 'left-12 bottom-28 h-10 w-10 rotate-[50deg] opacity-55 blur-[1px]', color: '#65A30D', dur: 5.8, x: 5, y: -9 },
  { cls: 'right-6 bottom-20 h-14 w-14 -rotate-[22deg] opacity-65 blur-[0.5px]', color: '#4EA818', dur: 6.5, x: -6, y: 11 },
];

/**
 * Premium F2C orbital splash for Farmers2Customers Admin.
 */
export default function AdminSplash({ onSkip, onRevealComplete }) {
  const reduce = useReducedMotion();
  const tr = (delay, duration = 0.6) =>
    reduce ? { duration: 0 } : { duration, delay, ease: EASE };

  return (
    <div
      className="relative flex min-h-screen flex-col items-center justify-center overflow-hidden bg-[radial-gradient(circle_at_50%_45%,#FFFFFF_0%,#FAF9F0_52%,#EBF5E5_100%)] px-4 text-center"
      role="status"
      aria-live="polite"
      aria-label="Loading Farmers2Customers Admin"
    >
      {onSkip && (
        <button
          type="button"
          onClick={onSkip}
          className="absolute right-4 top-4 z-20 rounded-full border border-[#E4E9E3] bg-white/85 px-3.5 py-1.5 text-xs font-semibold text-[#176B3A] shadow-xs transition hover:bg-white"
        >
          Skip
        </button>
      )}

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

      <div className="relative z-10 flex flex-col items-center">
        <div className="relative flex h-52 w-52 items-center justify-center sm:h-60 sm:w-60">
          <motion.div
            aria-hidden="true"
            className="pointer-events-none absolute inset-5 rounded-full bg-[radial-gradient(circle,rgba(163,214,51,0.22)_0%,rgba(245,158,11,0.10)_48%,transparent_74%)] blur-xl"
            initial={reduce ? false : { opacity: 0, scale: 0.7 }}
            animate={reduce ? { opacity: 1, scale: 1 } : { opacity: [0.65, 1, 0.65], scale: [0.94, 1.06, 0.94] }}
            transition={
              reduce
                ? { duration: 0 }
                : {
                    opacity: { duration: 3.4, repeat: Infinity, ease: 'easeInOut' },
                    scale: { duration: 3.4, repeat: Infinity, ease: 'easeInOut' },
                  }
            }
          />
          <motion.svg
            className="pointer-events-none absolute inset-0 h-full w-full"
            viewBox="0 0 240 240"
            fill="none"
            aria-hidden="true"
            initial={reduce ? false : { opacity: 0, scale: 0.88, rotate: -65 }}
            animate={reduce ? { opacity: 1, scale: 1, rotate: 0 } : { opacity: 1, scale: 1, rotate: [0, 360] }}
            transition={
              reduce
                ? { duration: 0 }
                : {
                    opacity: { duration: 0.65, delay: 0.05, ease: EASE },
                    scale: { duration: 0.85, delay: 0.05, ease: EASE },
                    rotate: { duration: 16, repeat: Infinity, ease: 'linear' },
                  }
            }
          >
            <defs>
              <linearGradient id="admin-ring-grad" x1="20" y1="40" x2="220" y2="200" gradientUnits="userSpaceOnUse">
                <stop offset="0%" stopColor="#4EA818" stopOpacity="0.92" />
                <stop offset="48%" stopColor="#F59E0B" stopOpacity="0.58" />
                <stop offset="100%" stopColor="#65A30D" stopOpacity="0.85" />
              </linearGradient>
            </defs>
            <motion.circle
              cx="120"
              cy="120"
              r="88"
              stroke="#84CC16"
              strokeOpacity="0.24"
              strokeWidth="1.1"
              initial={reduce ? false : { pathLength: 0, opacity: 0 }}
              animate={{ pathLength: 1, opacity: 1 }}
              transition={tr(0.15, 0.85)}
            />
            <motion.path
              d="M 42 74 A 96 96 0 0 1 212 108"
              stroke="url(#admin-ring-grad)"
              strokeWidth="2.4"
              strokeLinecap="round"
              initial={reduce ? false : { pathLength: 0 }}
              animate={{ pathLength: 1 }}
              transition={tr(0.1, 0.8)}
            />
            <motion.path
              d="M 207 103 L 213 111 L 217 101"
              stroke="#4EA818"
              strokeWidth="2.4"
              strokeLinecap="round"
              strokeLinejoin="round"
              initial={reduce ? false : { opacity: 0, scale: 0.6 }}
              animate={{ opacity: 1, scale: 1 }}
              transition={tr(0.7, 0.3)}
            />
            <motion.path
              d="M 198 176 A 96 96 0 0 1 32 146"
              stroke="url(#admin-ring-grad)"
              strokeWidth="1.7"
              strokeLinecap="round"
              strokeOpacity="0.7"
              initial={reduce ? false : { pathLength: 0 }}
              animate={{ pathLength: 1 }}
              transition={tr(0.22, 0.8)}
            />
          </motion.svg>

          <svg className="relative z-10 h-38 w-46 drop-shadow-[0_6px_16px_rgba(16,77,44,0.10)]" viewBox="0 0 220 170" fill="none" role="img" aria-label="F2C Admin">
            <defs>
              <linearGradient id="admin-green-grad" x1="20" y1="45" x2="195" y2="125" gradientUnits="userSpaceOnUse">
                <stop offset="0%" stopColor="#43B020" />
                <stop offset="55%" stopColor="#1E7B28" />
                <stop offset="100%" stopColor="#0D5220" />
              </linearGradient>
              <linearGradient id="admin-orange-grad" x1="90" y1="45" x2="135" y2="125" gradientUnits="userSpaceOnUse">
                <stop offset="0%" stopColor="#FFB02E" />
                <stop offset="55%" stopColor="#F5820D" />
                <stop offset="100%" stopColor="#E65C00" />
              </linearGradient>
              <linearGradient id="admin-swoosh-grad" x1="54" y1="130" x2="174" y2="134" gradientUnits="userSpaceOnUse">
                <stop offset="0%" stopColor="#FFA726" />
                <stop offset="50%" stopColor="#F5820D" />
                <stop offset="100%" stopColor="#E65C00" />
              </linearGradient>
              <clipPath id="admin-swoosh-clip">
                <motion.rect
                  x="50"
                  y="120"
                  height="22"
                  initial={reduce ? { width: 130 } : { width: 0 }}
                  animate={{ width: 130 }}
                  transition={tr(1.1, 0.6)}
                />
              </clipPath>
            </defs>
            <motion.g
              animate={reduce ? undefined : { rotate: [0, 2.2, 0, -1.5, 0] }}
              transition={reduce ? undefined : { duration: 4.5, repeat: Infinity, delay: 1.6, ease: 'easeInOut' }}
              style={{ originX: '116px', originY: '51px' }}
            >
              <motion.g
                style={{ originX: '115px', originY: '51px' }}
                initial={reduce ? false : { scale: 0, opacity: 0, rotate: -28 }}
                animate={{ scale: 1, opacity: 1, rotate: 0 }}
                transition={reduce ? { duration: 0 } : { type: 'spring', stiffness: 220, damping: 15, delay: 0.9 }}
              >
                <path d="M115 51 C106 32 88 22 76 26 C78 42 96 52 115 51 Z" fill="#4EA818" />
                <path d="M113 50 C103 40 92 33 81 28" stroke="#ECFDF5" strokeWidth="1.8" strokeLinecap="round" />
              </motion.g>
              <motion.g
                style={{ originX: '117px', originY: '51px' }}
                initial={reduce ? false : { scale: 0, opacity: 0, rotate: 24 }}
                animate={{ scale: 1, opacity: 1, rotate: 0 }}
                transition={reduce ? { duration: 0 } : { type: 'spring', stiffness: 230, damping: 16, delay: 1.05 }}
              >
                <path d="M117 51 C122 36 135 28 145 31 C143 43 130 51 117 51 Z" fill="#228B55" />
                <path d="M118 50 C125 42 133 36 141 33" stroke="#ECFDF5" strokeWidth="1.5" strokeLinecap="round" />
              </motion.g>
            </motion.g>
            <g transform="skewX(-10)">
              <motion.g initial={reduce ? false : { x: -32, opacity: 0 }} animate={{ x: 0, opacity: 1 }} transition={tr(0.28, 0.6)}>
                <path d="M36 52 H84 V67 H54 V79 H77 V93 H54 V120 H36 Z" fill="url(#admin-green-grad)" />
              </motion.g>
              <motion.g
                style={{ originX: '115px', originY: '86px' }}
                initial={reduce ? false : { y: 22, scale: 0.72, opacity: 0 }}
                animate={{ y: 0, scale: 1, opacity: 1 }}
                transition={reduce ? { duration: 0 } : { type: 'spring', stiffness: 210, damping: 18, delay: 0.48 }}
              >
                <path d="M91 69 C91 56 101 50 116 50 C131 50 140 58 140 70 C140 81 131 89 113 104 H140 V120 H89 V107 C109 91 122 83 122 72 C122 67 119 64 114 64 C109 64 106 67 106 71 Z" fill="url(#admin-orange-grad)" />
              </motion.g>
              <motion.g initial={reduce ? false : { x: 32, opacity: 0 }} animate={{ x: 0, opacity: 1 }} transition={tr(0.66, 0.6)}>
                <path d="M204 71 C198 58 188 50 175 50 C156 50 145 64 145 85 C145 106 156 120 175 120 C188 120 198 113 204 100 L188 92 C185 99 180 103 175 103 C166 103 163 96 163 85 C163 74 166 67 175 67 C180 67 185 71 188 78 Z" fill="url(#admin-green-grad)" />
              </motion.g>
            </g>
            <path
              d="M54 136 C96 125 142 125 174 134 C142 132 96 132 54 136 Z"
              fill="url(#admin-swoosh-grad)"
              clipPath="url(#admin-swoosh-clip)"
            />
          </svg>
        </div>

        <motion.p
          initial={reduce ? false : { opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={tr(1.3, 0.55)}
          className="mt-1 font-display text-xl font-extrabold tracking-tight text-[#104D2C]"
        >
          Farmers<span className="text-[#F5820D]">2</span>Customers Admin
        </motion.p>
        <motion.p
          initial={reduce ? false : { opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          transition={tr(1.5, 0.5)}
          onAnimationComplete={onRevealComplete}
          className="mt-1 text-xs font-medium italic tracking-wide text-[#176B3A]"
        >
          Operations Portal
        </motion.p>

        <div className="mt-6 flex items-center gap-2">
          {[
            { color: '#2E8B22', delay: 0 },
            { color: '#A3D633', delay: 0.16 },
            { color: '#D8E88C', delay: 0.32 },
          ].map((dot, idx) => (
            <motion.span
              key={idx}
              className="h-2.5 w-2.5 rounded-full"
              style={{ backgroundColor: dot.color }}
              animate={reduce ? undefined : { opacity: [0.4, 1, 0.4], scale: [0.85, 1.25, 0.85] }}
              transition={reduce ? undefined : { duration: 1.05, repeat: Infinity, delay: dot.delay, ease: 'easeInOut' }}
            />
          ))}
        </div>
      </div>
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
  const searchParamsRef = useRef(searchParams);
  searchParamsRef.current = searchParams;

  const [done, setDone] = useState(() => isTestEnv);

  const holdTimerRef = useRef(null);

  const dismiss = useCallback(() => {
    if (holdTimerRef.current) {
      clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    setDone(true);
    if (searchParamsRef.current.get('splash') === '1') {
      const next = new URLSearchParams(searchParamsRef.current);
      next.delete('splash');
      setSearchParams(next, { replace: true });
    }
  }, [setSearchParams]);

  useEffect(() => {
    if (forceSplash) setDone(false);
  }, [forceSplash]);

  useEffect(() => {
    if (done) return;
    const fallbackMs = reduce ? 450 : 8500;
    const timer = setTimeout(dismiss, fallbackMs);
    return () => clearTimeout(timer);
  }, [done, reduce, dismiss]);

  useEffect(() => () => {
    if (holdTimerRef.current) clearTimeout(holdTimerRef.current);
  }, []);

  const handleRevealComplete = useCallback(() => {
    if (done || holdTimerRef.current) return;
    holdTimerRef.current = setTimeout(dismiss, reduce ? 250 : 3000);
  }, [done, reduce, dismiss]);

  const show = !isTestEnv && (!ready || !done);

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          key="f2c-admin-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: reduce ? 0.05 : 0.5, ease: EASE }}
          className="fixed inset-0 z-[120]"
        >
          <AdminSplash onSkip={ready ? dismiss : undefined} onRevealComplete={handleRevealComplete} />
        </motion.div>
      )}
    </AnimatePresence>
  );
}
