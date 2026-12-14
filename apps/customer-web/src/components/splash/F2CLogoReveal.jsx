import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Premium F2C Splash Reveal:
 * - Soft breathing radial glow behind the emblem
 * - Concentric green-gold orbital arcs that draw in and continuously orbit
 * - Bold italicized F (green), 2 (orange), C (green) with subtle specular sheen
 * - Twin staggered sprouting leaves rising from the top of the 2 with gentle sway
 * - Left-to-right curved orange brush swoosh beneath F2C
 * - Farmers2Customers wordmark & tagline
 */
export default function F2CLogoReveal({
  brandName = 'Farmers2Customers',
  tagline = 'Fresh from Local Farmers',
  onRevealComplete,
}) {
  const reduce = useReducedMotion();

  const tr = (delay, duration = 0.7) =>
    reduce ? { duration: 0 } : { duration, delay, ease: EASE };

  const isDefault = !brandName || brandName === 'Farmers2Customers';

  return (
    <div className="relative flex flex-col items-center justify-center">
      {/* Orbital ring + F2C centerpiece */}
      <div className="relative flex h-60 w-60 items-center justify-center sm:h-68 sm:w-68">
        {/* Soft Forest Green & Electric Purple radial halo behind the emblem */}
        <motion.div
          aria-hidden="true"
          className="pointer-events-none absolute inset-5 rounded-full bg-[radial-gradient(circle,rgba(139,92,246,0.14)_0%,rgba(31,61,43,0.10)_52%,transparent_76%)] blur-xl"
          initial={reduce ? false : { opacity: 0, scale: 0.7 }}
          animate={
            reduce
              ? { opacity: 1, scale: 1 }
              : { opacity: [0.65, 1, 0.65], scale: [0.94, 1.06, 0.94] }
          }
          transition={
            reduce
              ? { duration: 0 }
              : {
                  opacity: { duration: 3.4, repeat: Infinity, ease: 'easeInOut' },
                  scale: { duration: 3.4, repeat: Infinity, ease: 'easeInOut' },
                }
          }
        />

        {/* Outer rotating orbital arrow ring with path draw-in */}
        <motion.svg
          className="pointer-events-none absolute inset-0 h-full w-full"
          viewBox="0 0 240 240"
          fill="none"
          aria-hidden="true"
          initial={reduce ? false : { opacity: 0, scale: 0.88, rotate: -65 }}
          animate={
            reduce
              ? { opacity: 1, scale: 1, rotate: 0 }
              : { opacity: 1, scale: 1, rotate: [0, 360] }
          }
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
            <linearGradient id="f2c-ring-grad" x1="20" y1="40" x2="220" y2="200" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#1F3D2B" stopOpacity="0.9" />
              <stop offset="50%" stopColor="#8B5CF6" stopOpacity="0.85" />
              <stop offset="100%" stopColor="#284F38" stopOpacity="0.9" />
            </linearGradient>
          </defs>

          {/* Thin inner faint circle */}
          <motion.circle
            cx="120"
            cy="120"
            r="88"
            stroke="#1F3D2B"
            strokeOpacity="0.16"
            strokeWidth="1.1"
            initial={reduce ? false : { pathLength: 0, opacity: 0 }}
            animate={{ pathLength: 1, opacity: 1 }}
            transition={tr(0.15, 0.9)}
          />

          {/* Outer broken orbital arc with arrowhead */}
          <motion.path
            d="M 42 74 A 96 96 0 0 1 212 108"
            stroke="url(#f2c-ring-grad)"
            strokeWidth="2.4"
            strokeLinecap="round"
            initial={reduce ? false : { pathLength: 0 }}
            animate={{ pathLength: 1 }}
            transition={tr(0.1, 0.85)}
          />
          <motion.path
            d="M 207 103 L 213 111 L 217 101"
            stroke="#8B5CF6"
            strokeWidth="2.4"
            strokeLinecap="round"
            strokeLinejoin="round"
            initial={reduce ? false : { opacity: 0, scale: 0.6 }}
            animate={{ opacity: 1, scale: 1 }}
            transition={tr(0.75, 0.3)}
          />
          <motion.path
            d="M 198 176 A 96 96 0 0 1 32 146"
            stroke="url(#f2c-ring-grad)"
            strokeWidth="1.7"
            strokeLinecap="round"
            strokeOpacity="0.7"
            initial={reduce ? false : { pathLength: 0 }}
            animate={{ pathLength: 1 }}
            transition={tr(0.25, 0.85)}
          />
        </motion.svg>

        {/* Center F2C vector mark + twin sprouting leaves + orange swoosh */}
        <svg
          className="relative z-10 h-42 w-52 drop-shadow-[0_6px_16px_rgba(16,77,44,0.10)] sm:h-46 sm:w-56"
          viewBox="0 0 220 170"
          fill="none"
          role="img"
          aria-label="F2C"
        >
          <defs>
            <linearGradient id="f2c-green-grad" x1="20" y1="45" x2="195" y2="125" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#43B020" />
              <stop offset="55%" stopColor="#1E7B28" />
              <stop offset="100%" stopColor="#0D5220" />
            </linearGradient>
            <linearGradient id="f2c-orange-grad" x1="90" y1="45" x2="135" y2="125" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFB02E" />
              <stop offset="55%" stopColor="#F5820D" />
              <stop offset="100%" stopColor="#E65C00" />
            </linearGradient>
            <linearGradient id="f2c-swoosh-grad" x1="54" y1="130" x2="174" y2="134" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#FFA726" />
              <stop offset="50%" stopColor="#F5820D" />
              <stop offset="100%" stopColor="#E65C00" />
            </linearGradient>
            <clipPath id="f2c-swoosh-clip">
              <motion.rect
                x="50"
                y="120"
                height="22"
                initial={reduce ? { width: 130 } : { width: 0 }}
                animate={{ width: 130 }}
                transition={tr(1.2, 0.65)}
              />
            </clipPath>
          </defs>

          {/* Twin sprouting leaves rising from top of the 2 (staggered unfurl + gentle sway) */}
          <motion.g
            animate={reduce ? undefined : { rotate: [0, 2.2, 0, -1.5, 0] }}
            transition={reduce ? undefined : { duration: 4.5, repeat: Infinity, delay: 1.8, ease: 'easeInOut' }}
            style={{ originX: '116px', originY: '51px' }}
          >
            {/* Left larger leaf */}
            <motion.g
              style={{ originX: '115px', originY: '51px' }}
              initial={reduce ? false : { scale: 0, opacity: 0, rotate: -28 }}
              animate={{ scale: 1, opacity: 1, rotate: 0 }}
              transition={
                reduce
                  ? { duration: 0 }
                  : { type: 'spring', stiffness: 220, damping: 15, delay: 0.95 }
              }
            >
              <path d="M115 51 C106 32 88 22 76 26 C78 42 96 52 115 51 Z" fill="#4EA818" />
              <path d="M113 50 C103 40 92 33 81 28" stroke="#ECFDF5" strokeWidth="1.8" strokeLinecap="round" />
            </motion.g>
            {/* Right smaller leaf */}
            <motion.g
              style={{ originX: '117px', originY: '51px' }}
              initial={reduce ? false : { scale: 0, opacity: 0, rotate: 24 }}
              animate={{ scale: 1, opacity: 1, rotate: 0 }}
              transition={
                reduce
                  ? { duration: 0 }
                  : { type: 'spring', stiffness: 230, damping: 16, delay: 1.1 }
              }
            >
              <path d="M117 51 C122 36 135 28 145 31 C143 43 130 51 117 51 Z" fill="#228B55" />
              <path d="M118 50 C125 42 133 36 141 33" stroke="#ECFDF5" strokeWidth="1.5" strokeLinecap="round" />
            </motion.g>
          </motion.g>

          {/* Non-animated outer skewX(-10) so Motion's x/y/scale transforms never override the italic slant */}
          <g transform="skewX(-10)">
            {/* Italicized bold F */}
            <motion.g
              initial={reduce ? false : { x: -34, opacity: 0 }}
              animate={{ x: 0, opacity: 1 }}
              transition={tr(0.32, 0.65)}
            >
              <path
                d="M36 52 H84 V67 H54 V79 H77 V93 H54 V120 H36 Z"
                fill="url(#f2c-green-grad)"
              />
            </motion.g>

            {/* Italicized bold orange 2 */}
            <motion.g
              style={{ originX: '115px', originY: '86px' }}
              initial={reduce ? false : { y: 24, scale: 0.72, opacity: 0 }}
              animate={{ y: 0, scale: 1, opacity: 1 }}
              transition={
                reduce
                  ? { duration: 0 }
                  : { type: 'spring', stiffness: 210, damping: 18, delay: 0.52 }
              }
            >
              <path
                d="M91 69 C91 56 101 50 116 50 C131 50 140 58 140 70 C140 81 131 89 113 104 H140 V120 H89 V107 C109 91 122 83 122 72 C122 67 119 64 114 64 C109 64 106 67 106 71 Z"
                fill="url(#f2c-orange-grad)"
              />
            </motion.g>

            {/* Italicized bold green C */}
            <motion.g
              initial={reduce ? false : { x: 34, opacity: 0 }}
              animate={{ x: 0, opacity: 1 }}
              transition={tr(0.7, 0.65)}
            >
              <path
                d="M204 71 C198 58 188 50 175 50 C156 50 145 64 145 85 C145 106 156 120 175 120 C188 120 198 113 204 100 L188 92 C185 99 180 103 175 103 C166 103 163 96 163 85 C163 74 166 67 175 67 C180 67 185 71 188 78 Z"
                fill="url(#f2c-green-grad)"
              />
            </motion.g>
          </g>

          {/* Curved orange brush swoosh sweeping left-to-right underneath F2C */}
          <path
            d="M54 136 C96 125 142 125 174 134 C142 132 96 132 54 136 Z"
            fill="url(#f2c-swoosh-grad)"
            clipPath="url(#f2c-swoosh-clip)"
          />
        </svg>
      </div>

      {/* Brand wordmark & tagline */}
      <motion.h2
        initial={reduce ? false : { opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={tr(1.45, 0.65)}
        className="mt-1 font-display text-2xl font-extrabold tracking-tight text-[#1F3D2B] sm:text-3xl"
      >
        {isDefault ? (
          <>
            Farmers<span className="text-[#F5820D]">2</span>Customers
          </>
        ) : (
          brandName
        )}
      </motion.h2>

      <motion.p
        initial={reduce ? false : { opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={tr(1.75, 0.6)}
        onAnimationComplete={onRevealComplete}
        className="mt-1.5 text-xs font-medium italic tracking-wide text-[#4B5B51] sm:text-sm"
      >
        {tagline}
      </motion.p>
    </div>
  );
}
