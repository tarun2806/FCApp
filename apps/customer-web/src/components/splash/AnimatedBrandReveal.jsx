import { motion, useReducedMotion } from 'motion/react';

const EASE = [0.22, 1, 0.36, 1];

/**
 * Scene 4 & 5 — Wordmark ("Farmers2Customers" with orange 2) and Tagline reveal.
 */
export default function AnimatedBrandReveal({
  brandName = 'Farmers2Customers',
  tagline = 'From Farmers to Your Doorstep',
}) {
  const reduce = useReducedMotion();
  const isDefault = brandName === 'Farmers2Customers';

  return (
    <div className="text-center">
      <motion.h2
        initial={reduce ? false : { opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.42, delay: 0.55, ease: EASE }}
        className="font-display text-2xl font-extrabold tracking-tight text-[#104D2C] sm:text-3xl"
      >
        {isDefault ? (
          <>
            Farmers<span className="text-[#F59A23]">2</span>Customers
          </>
        ) : (
          brandName
        )}
      </motion.h2>
      <motion.p
        initial={reduce ? false : { opacity: 0, y: 6 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.4, delay: 0.72, ease: EASE }}
        className="mt-1.5 text-xs font-medium tracking-wide text-[#176B3A] sm:text-sm"
      >
        {tagline}
      </motion.p>
    </div>
  );
}
