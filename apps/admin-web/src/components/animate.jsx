import { motion, useReducedMotion } from 'motion/react';

/**
 * Shared animation primitives. Everything respects prefers-reduced-motion:
 * when the user asks for reduced motion every primitive renders its final
 * state instantly (no transform/opacity animation).
 *
 * Spring presets are tuned for the premium-organic feel: quick, slightly
 * under-damped, never bouncy enough to feel toy-like.
 */

export const SPRINGS = {
  gentle: { type: 'spring', stiffness: 260, damping: 30 },
  snappy: { type: 'spring', stiffness: 420, damping: 34 },
  morph: { type: 'spring', stiffness: 500, damping: 32 },
};

export const EASE_OUT = [0.22, 1, 0.36, 1];

/** Returns true when the OS asks for reduced motion. */
export function useReduced() {
  return useReducedMotion();
}

// jsdom / SSR / very old browsers lack IntersectionObserver — fall back to
// mount animations so content still appears.
const CAN_OBSERVE = typeof IntersectionObserver !== 'undefined';

/**
 * Fade + small rise on mount (or when `inView` enters viewport).
 * Use for section/card entrances. `delay` staggers siblings cheaply.
 */
export function FadeIn({ children, delay = 0, y = 14, className = '', once = true, ...rest }) {
  const reduce = useReduced();
  const scrollTrigger = !reduce && CAN_OBSERVE;
  return (
    <motion.div
      className={className}
      initial={reduce ? false : { opacity: 0, y }}
      {...(scrollTrigger
        ? { whileInView: { opacity: 1, y: 0 }, viewport: once ? { once: true, margin: '-40px' } : undefined }
        : { animate: { opacity: 1, y: 0 } })}
      transition={{ duration: 0.45, delay, ease: EASE_OUT }}
      {...rest}
    >
      {children}
    </motion.div>
  );
}

/** Simple mount fade (no scroll trigger) — for above-the-fold content. */
export function Fade({ children, delay = 0, className = '', ...rest }) {
  const reduce = useReduced();
  return (
    <motion.div
      className={className}
      initial={reduce ? false : { opacity: 0 }}
      animate={{ opacity: 1 }}
      transition={{ duration: 0.35, delay, ease: EASE_OUT }}
      {...rest}
    >
      {children}
    </motion.div>
  );
}

/**
 * Stagger container + items. Wrap a list/grid:
 *   <Stagger>{items.map(i => <StaggerItem key={i.id}>…</StaggerItem>)}</Stagger>
 * Only animates on first mount/viewport entry — safe for data refetches.
 */
export function Stagger({ children, className = '', amount = 0.15, delayChildren = 0 }) {
  const reduce = useReduced();
  const scrollTrigger = !reduce && CAN_OBSERVE;
  return (
    <motion.div
      className={className}
      initial="hidden"
      {...(scrollTrigger ? { whileInView: 'show' } : { animate: 'show' })}
      viewport={{ once: true, margin: '-40px' }}
      variants={reduce ? undefined : {
        hidden: {},
        show: { transition: { staggerChildren: amount, delayChildren } },
      }}
    >
      {children}
    </motion.div>
  );
}

export function StaggerItem({ children, className = '', y = 16 }) {
  const reduce = useReduced();
  return (
    <motion.div
      className={className}
      variants={reduce ? undefined : {
        hidden: { opacity: 0, y },
        show: { opacity: 1, y: 0, transition: { duration: 0.45, ease: EASE_OUT } },
      }}
    >
      {children}
    </motion.div>
  );
}

/**
 * Route-level transition. Render inside the layout keyed by pathname:
 *   <PageTransition>{children}</PageTransition>
 * Cheap opacity+rise; disabled entirely under reduced motion.
 */
export function PageTransition({ children }) {
  const reduce = useReduced();
  return (
    <motion.div
      initial={reduce ? false : { opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.3, ease: EASE_OUT }}
    >
      {children}
    </motion.div>
  );
}

/** Standard overlay + panel transition presets for modals/drawers. */
export const overlayMotion = {
  initial: { opacity: 0 },
  animate: { opacity: 1 },
  exit: { opacity: 0 },
};

export const panelMotion = {
  initial: { opacity: 0, scale: 0.96, y: 12 },
  animate: { opacity: 1, scale: 1, y: 0 },
  exit: { opacity: 0, scale: 0.97, y: 8 },
  transition: { duration: 0.22, ease: EASE_OUT },
};

export const drawerMotion = {
  initial: { x: '100%' },
  animate: { x: 0 },
  exit: { x: '100%' },
  transition: SPRINGS.snappy,
};

/** Press feedback wrapper — scale on tap, subtle lift on hover. */
export function Pressable({ children, className = '', scale = 0.97, ...rest }) {
  const reduce = useReduced();
  return (
    <motion.div
      className={className}
      whileTap={reduce ? undefined : { scale }}
      {...rest}
    >
      {children}
    </motion.div>
  );
}
