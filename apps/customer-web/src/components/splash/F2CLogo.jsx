import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Reusable vector F2C logo with unhurried Scene 1 reveal:
 * - Soft emerald halo expands behind mark
 * - Golden sun arc draws (0.15s -> 1.05s)
 * - F & C slide in from left/right (0.3s -> 1.05s)
 * - Orange 2 scales in with spring (0.45s -> 1.1s)
 * - Leaf sprouts around F (0.65s -> 1.3s)
 * - Double field underline draws beneath (0.8s -> 1.5s)
 */
export default function F2CLogo({ animated = true, className = 'h-28 w-40 sm:h-32 sm:w-48' }) {
  const reduce = useReducedMotion() || !animated;

  return (
    <div className="relative flex items-center justify-center">
      <motion.div
        aria-hidden="true"
        className="pointer-events-none absolute h-28 w-28 rounded-full bg-[#75B843]/15 blur-xl sm:h-36 sm:w-36"
        initial={reduce ? false : { scale: 0.5, opacity: 0 }}
        animate={{ scale: [0.7, 1.08, 1], opacity: [0, 0.9, 0.65] }}
        transition={{ duration: 1.4, delay: 0.1, ease: EASE }}
      />
      <svg
        className={`relative ${className}`}
        viewBox="0 0 180 120"
        fill="none"
        role="img"
        aria-label="F2C logo"
      >
        {/* Golden sun arc */}
        <motion.path
          d="M36 46 A54 54 0 0 1 144 46"
          stroke="#F59A23"
          strokeWidth="5.5"
          strokeLinecap="round"
          initial={reduce ? false : { pathLength: 0, opacity: 0 }}
          animate={{ pathLength: 1, opacity: 1 }}
          transition={{ duration: 0.9, delay: 0.15, ease: EASE }}
        />

        {/* Leaf element growing around F */}
        <motion.g
          style={{ originX: '44px', originY: '48px' }}
          initial={reduce ? false : { scale: 0, opacity: 0, rotate: -22 }}
          animate={{ scale: 1, opacity: 1, rotate: 0 }}
          transition={{ duration: 0.65, delay: 0.65, ease: EASE }}
        >
          <path d="M24 44 C24 26 40 16 56 18 C54 34 40 44 24 44 Z" fill="#75B843" />
          <path d="M28 41 C37 34 45 27 52 20" stroke="#FAF8F0" strokeWidth="2.2" strokeLinecap="round" />
        </motion.g>

        {/* F entering with slide + fade */}
        <motion.path
          d="M28 48 H60 V58 H40 V66 H56 V76 H40 V92 H28 Z"
          fill="#104D2C"
          initial={reduce ? false : { x: -28, opacity: 0 }}
          animate={{ x: 0, opacity: 1 }}
          transition={{ duration: 0.75, delay: 0.3, ease: EASE }}
        />

        {/* Orange 2 appearing with subtle scale */}
        <motion.path
          d="M68 57 C68 49 75 45 85 45 C95 45 102 50 102 58 C102 66 95 72 82 82 H102 V92 H66 V83 C80 72 89 67 89 60 C89 56 86 54 83 54 C79 54 77 56 77 59 Z"
          fill="#F59A23"
          style={{ originX: '84px', originY: '68px' }}
          initial={reduce ? false : { scale: 0.45, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ duration: 0.65, delay: 0.45, ease: EASE }}
        />

        {/* C entering from the opposite direction */}
        <motion.path
          d="M148 59 C144 52 137 48 129 48 C117 48 110 57 110 70 C110 83 117 92 129 92 C137 92 144 88 148 81 L138 75 C136 79 133 81 129 81 C124 81 122 77 122 70 C122 63 124 59 129 59 C133 59 136 61 138 65 Z"
          fill="#104D2C"
          initial={reduce ? false : { x: 28, opacity: 0 }}
          animate={{ x: 0, opacity: 1 }}
          transition={{ duration: 0.75, delay: 0.35, ease: EASE }}
        />

        {/* Field-inspired underline drawing itself beneath the logo */}
        <motion.path
          d="M24 104 C62 96 118 96 156 103"
          stroke="#176B3A"
          strokeWidth="4.5"
          strokeLinecap="round"
          initial={reduce ? false : { pathLength: 0, opacity: 0 }}
          animate={{ pathLength: 1, opacity: 1 }}
          transition={{ duration: 0.7, delay: 0.8, ease: EASE }}
        />
        <motion.path
          d="M44 112 C74 107 108 107 136 111"
          stroke="#75B843"
          strokeWidth="3"
          strokeLinecap="round"
          initial={reduce ? false : { pathLength: 0, opacity: 0 }}
          animate={{ pathLength: 1, opacity: 1 }}
          transition={{ duration: 0.65, delay: 0.95, ease: EASE }}
        />
      </svg>
    </div>
  );
}
