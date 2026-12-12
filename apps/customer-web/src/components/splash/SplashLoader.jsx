import { motion, useReducedMotion } from 'motion/react';

/**
 * Scene 6 — Subtle 3-dot harvest loading indicator + initialization error retry.
 */
export default function SplashLoader({
  errorMessage = '',
  retrying = false,
  onRetry,
  label = 'Preparing your local outlet…',
}) {
  const reduce = useReducedMotion();

  if (errorMessage) {
    return (
      <div className="mt-4 flex max-w-xs flex-col items-center gap-2.5 text-center" role="alert">
        <p className="text-xs font-medium text-[#D94B4B] sm:text-sm">{errorMessage}</p>
        {onRetry && (
          <button
            type="button"
            onClick={onRetry}
            disabled={retrying}
            className="inline-flex h-9 items-center justify-center rounded-full bg-[#176B3A] px-5 text-xs font-semibold text-white transition hover:bg-[#104D2C] disabled:opacity-60"
          >
            {retrying ? 'Retrying…' : 'Retry'}
          </button>
        )}
      </div>
    );
  }

  return (
    <div className="mt-4 flex flex-col items-center gap-2" role="status" aria-live="polite">
      <div className="flex items-center gap-2">
        {[
          { color: '#176B3A', delay: 0 },
          { color: '#75B843', delay: 0.16 },
          { color: '#F59A23', delay: 0.32 },
        ].map((dot, idx) => (
          <motion.span
            key={idx}
            className="h-2.5 w-2.5 rounded-full"
            style={{ backgroundColor: dot.color }}
            animate={reduce ? undefined : { scale: [0.85, 1.25, 0.85], opacity: [0.45, 1, 0.45] }}
            transition={reduce ? undefined : { duration: 1.05, repeat: Infinity, delay: dot.delay, ease: 'easeInOut' }}
          />
        ))}
      </div>
      <span className="text-[11px] font-medium text-[#68756C]">{label}</span>
    </div>
  );
}
