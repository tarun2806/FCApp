import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Scene 2 — Unhurried Farm-to-Customer vector story (1.1s -> 2.7s):
 * Farm rows on the left, dashed delivery path drawing across,
 * customer home appearing on the right, and a produce basket gliding across.
 */
export default function FarmToHomeIllustration({ className = 'h-22 w-72 sm:h-24 sm:w-80' }) {
  const reduce = useReducedMotion();

  return (
    <svg
      className={className}
      viewBox="0 0 320 84"
      fill="none"
      role="img"
      aria-label="Fresh produce traveling from local farms to your doorstep"
    >
      {/* Farm field & sprout (left) */}
      <motion.g
        initial={reduce ? false : { opacity: 0, x: -12 }}
        animate={{ opacity: 1, x: 0 }}
        transition={{ duration: 0.6, delay: 0.95, ease: EASE }}
      >
        <path d="M12 66 C26 52 52 52 72 66 Z" fill="#176B3A" />
        <path d="M22 66 C34 57 50 57 62 66 Z" fill="#75B843" />
        <path d="M38 54 V42" stroke="#104D2C" strokeWidth="2.5" strokeLinecap="round" />
        <path d="M38 45 C32 42 29 37 32 33 C37 34 39 39 38 45 Z" fill="#75B843" />
        <path d="M38 44 C44 41 47 36 44 32 C39 33 37 38 38 44 Z" fill="#176B3A" />
      </motion.g>

      {/* Delivery path */}
      <motion.path
        d="M78 58 C132 36 188 36 240 58"
        stroke="#176B3A"
        strokeOpacity="0.3"
        strokeWidth="2.5"
        strokeDasharray="5 5"
        strokeLinecap="round"
        initial={reduce ? false : { pathLength: 0 }}
        animate={{ pathLength: 1 }}
        transition={{ duration: 1.05, delay: 1.15, ease: EASE }}
      />

      {/* Animated produce basket gliding along path */}
      <motion.g
        initial={reduce ? { x: 86, y: 2 } : { x: -16, y: 8, opacity: 0 }}
        animate={reduce ? { x: 86, y: 2, opacity: 1 } : { x: [-16, 42, 88], y: [8, -8, 4], opacity: [0, 1, 1] }}
        transition={{ duration: 1.45, delay: 1.25, ease: EASE }}
      >
        <circle cx="106" cy="40" r="4.5" fill="#EF4444" />
        <circle cx="113" cy="38" r="4.5" fill="#F59A23" />
        <circle cx="119" cy="40" r="4" fill="#75B843" />
        <path d="M100 43 H124 L120 55 H104 Z" fill="#104D2C" />
        <path d="M103 43 C106 34 118 34 121 43" stroke="#176B3A" strokeWidth="2" fill="none" />
      </motion.g>

      {/* Customer home (right) */}
      <motion.g
        style={{ originX: '270px', originY: '54px' }}
        initial={reduce ? false : { scale: 0.82, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        transition={{ duration: 0.65, delay: 1.35, ease: EASE }}
      >
        <path d="M248 44 L270 26 L292 44 V66 H248 Z" fill="#104D2C" />
        <path d="M244 45 L270 23 L296 45" stroke="#176B3A" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" />
        <rect x="263" y="47" width="14" height="19" rx="2" fill="#FAF8F0" />
        <circle cx="274" cy="57" r="1.5" fill="#F59A23" />
      </motion.g>
    </svg>
  );
}
