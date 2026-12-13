import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Scenes 1–5 — Coordinated Farm-to-Home animated vector story:
 * 1. Sunrise behind the farm horizon
 * 2. Green farm fields & sprouts grow into view
 * 3. Vector vegetables & fruits appear
 * 4. Produce basket forms
 * 5. Delivery path draws from farm to customer home & basket glides across
 */
export default function FarmToHomeIllustration({ className = 'h-24 w-72 sm:h-28 sm:w-80' }) {
  const reduce = useReducedMotion();

  return (
    <svg
      className={className}
      viewBox="0 0 320 96"
      fill="none"
      role="img"
      aria-label="Fresh produce traveling from local farms to your doorstep"
    >
      {/* Scene 1: Animated sunrise */}
      <motion.g
        initial={reduce ? false : { y: 14, opacity: 0 }}
        animate={{ y: 0, opacity: 1 }}
        transition={{ duration: 0.7, delay: 0.05, ease: EASE }}
      >
        <circle cx="44" cy="54" r="14" fill="#F59A23" fillOpacity="0.24" />
        <circle cx="44" cy="54" r="9.5" fill="#F59A23" />
        <path d="M44 35 V39 M29 41 L32 44 M59 41 L56 44 M24 54 H28" stroke="#F59A23" strokeWidth="2" strokeLinecap="round" />
      </motion.g>

      {/* Scene 2: Green farm fields & sprouts grow into view */}
      <motion.g
        style={{ originX: '42px', originY: '78px' }}
        initial={reduce ? false : { scaleY: 0.2, opacity: 0 }}
        animate={{ scaleY: 1, opacity: 1 }}
        transition={{ duration: 0.65, delay: 0.35, ease: EASE }}
      >
        <path d="M8 78 C24 62 56 62 76 78 Z" fill="#176B3A" />
        <path d="M18 78 C32 67 52 67 66 78 Z" fill="#75B843" />
        <path d="M40 65 V51" stroke="#104D2C" strokeWidth="2.5" strokeLinecap="round" />
        <path d="M40 55 C33 52 30 46 34 42 C39 43 41 49 40 55 Z" fill="#75B843" />
        <path d="M40 53 C47 50 50 44 46 40 C41 41 39 47 40 53 Z" fill="#176B3A" />
      </motion.g>

      {/* Scene 5a: Delivery path from farm to customer home */}
      <motion.path
        d="M80 68 C134 42 188 42 242 68"
        stroke="#176B3A"
        strokeOpacity="0.32"
        strokeWidth="2.5"
        strokeDasharray="5 5"
        strokeLinecap="round"
        initial={reduce ? false : { pathLength: 0 }}
        animate={{ pathLength: 1 }}
        transition={{ duration: 0.9, delay: 1.05, ease: EASE }}
      />

      {/* Scene 3 & 4 & 5b: Vector produce + basket forming + gliding to home */}
      <motion.g
        initial={reduce ? { x: 86, y: 0 } : { x: 0, y: 6, opacity: 0 }}
        animate={reduce ? { x: 86, y: 0, opacity: 1 } : { x: [0, 44, 88], y: [6, -10, 2], opacity: [0, 1, 1] }}
        transition={{ duration: 1.35, delay: 0.85, ease: EASE }}
      >
        {/* Scene 3: Vector vegetables & fruits (tomato, orange/pepper, leafy greens) */}
        <motion.g
          initial={reduce ? false : { scale: 0, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ duration: 0.45, delay: 0.65, ease: EASE }}
        >
          <circle cx="105" cy="48" r="4.5" fill="#EF4444" />
          <path d="M105 43 L103 40 M105 43 L107 40" stroke="#176B3A" strokeWidth="1.4" strokeLinecap="round" />
          <circle cx="113" cy="46" r="4.5" fill="#F59A23" />
          <ellipse cx="120" cy="48" rx="4" ry="4.5" fill="#75B843" />
        </motion.g>
        {/* Scene 4: Produce basket forms */}
        <motion.g
          initial={reduce ? false : { scale: 0.6, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ duration: 0.45, delay: 0.78, ease: EASE }}
        >
          <path d="M99 51 H126 L122 64 H103 Z" fill="#104D2C" />
          <path d="M102 51 C106 41 119 41 123 51" stroke="#176B3A" strokeWidth="2.2" fill="none" />
        </motion.g>
      </motion.g>

      {/* Customer home (right) */}
      <motion.g
        style={{ originX: '272px', originY: '66px' }}
        initial={reduce ? false : { scale: 0.8, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        transition={{ duration: 0.55, delay: 1.1, ease: EASE }}
      >
        <path d="M250 54 L272 36 L294 54 V78 H250 Z" fill="#104D2C" />
        <path d="M246 55 L272 33 L298 55" stroke="#176B3A" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" />
        <rect x="265" y="58" width="14" height="20" rx="2" fill="#FAF8F0" />
        <circle cx="276" cy="68" r="1.6" fill="#F59A23" />
      </motion.g>
    </svg>
  );
}
