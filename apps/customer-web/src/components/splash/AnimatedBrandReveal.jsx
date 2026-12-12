import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Scene 3 — Wordmark ("Farmers2Customers" with orange arc & leaf over 2),
 * tapered green twin-leaf divider, and italic Tagline reveal.
 */
export default function AnimatedBrandReveal({
  brandName = 'Farmers2Customers',
  tagline = 'From Farmers to Your Doorstep',
  onRevealComplete,
}) {
  const reduce = useReducedMotion();
  const isDefault = brandName === 'Farmers2Customers';

  return (
    <div className="flex flex-col items-center pt-2 text-center">
      <motion.h2
        initial={reduce ? false : { opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.65, delay: 1.9, ease: EASE }}
        className="relative inline-flex items-baseline font-display text-2xl font-extrabold tracking-tight text-[#104D2C] sm:text-3xl"
      >
        {isDefault ? (
          <>
            <span>Farmers</span>
            <span className="relative inline-block text-[#FF8500]">
              <motion.svg
                initial={reduce ? false : { opacity: 0, scale: 0.7 }}
                animate={{ opacity: 1, scale: 1 }}
                transition={{ duration: 0.55, delay: 2.25, ease: EASE }}
                className="pointer-events-none absolute -top-[14px] left-1/2 h-[15px] w-[36px] -translate-x-1/2 sm:-top-[16px] sm:h-[17px] sm:w-[40px]"
                viewBox="0 0 36 16"
                fill="none"
                aria-hidden="true"
              >
                <path d="M2 14 C6 5, 16 4, 21 9 C15 7, 8 8, 2 14 Z" fill="#FF8C00" />
                <path d="M20 12 C20 5, 25 1, 34 0 C32 7, 27 11, 21 11 Z" fill="#4EA818" />
                <path d="M20 13 C23 9, 27 5, 32 2" stroke="#D9F99D" strokeWidth="1" strokeLinecap="round" />
              </motion.svg>
              2
            </span>
            <span>Customers</span>
          </>
        ) : (
          brandName
        )}
      </motion.h2>

      {/* Tapered green divider with twin leaves */}
      <motion.div
        initial={reduce ? false : { opacity: 0, scaleX: 0.25 }}
        animate={{ opacity: 1, scaleX: 1 }}
        transition={{ duration: 0.6, delay: 2.35, ease: EASE }}
        className="my-1.5 flex w-60 items-center gap-2 sm:w-72"
        aria-hidden="true"
      >
        <svg className="h-[3px] flex-1" viewBox="0 0 100 3" preserveAspectRatio="none">
          <path d="M0 1.5 L100 0 L100 3 Z" fill="#4EA818" />
        </svg>
        <svg className="h-3.5 w-5 shrink-0" viewBox="0 0 24 16" fill="none">
          <path d="M12 14 C12 7 7 3 2 3 C2 9 6 14 12 14 Z" fill="#4EA818" />
          <path d="M12 14 C12 6 17 2 22 2 C22 9 18 14 12 14 Z" fill="#228B55" />
        </svg>
        <svg className="h-[3px] flex-1" viewBox="0 0 100 3" preserveAspectRatio="none">
          <path d="M0 0 L100 1.5 L0 3 Z" fill="#4EA818" />
        </svg>
      </motion.div>

      <motion.p
        initial={reduce ? false : { opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.55, delay: 2.65, ease: EASE }}
        onAnimationComplete={onRevealComplete}
        className="italic text-xs font-medium tracking-wide text-[#104D2C] sm:text-sm"
      >
        {tagline}
      </motion.p>
    </div>
  );
}
