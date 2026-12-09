import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';

const ToastContext = createContext(null);

let nextId = 1;

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const timers = useRef({});

  const dismiss = useCallback((id) => {
    setToasts((t) => t.filter((x) => x.id !== id));
    clearTimeout(timers.current[id]);
    delete timers.current[id];
  }, []);

  const push = useCallback((message, { kind = 'info', action, ttl = 5000 } = {}) => {
    const id = nextId++;
    setToasts((t) => [...t.slice(-3), { id, message, kind, action }]);
    if (ttl > 0) timers.current[id] = setTimeout(() => dismiss(id), ttl);
    return id;
  }, [dismiss]);

  // Clear pending dismiss timers on unmount so workers/tests never hang
  // on a stray 5–8s timeout during teardown.
  useEffect(() => () => {
    Object.values(timers.current).forEach(clearTimeout);
    timers.current = {};
  }, []);

  const api = useMemo(() => ({
    toast: (message, opts) => push(message, { kind: 'success', ...opts }),
    info: (message, opts) => push(message, { kind: 'info', ...opts }),
    error: (message, opts) => push(message, { kind: 'error', ttl: 8000, ...opts }),
  }), [push]);

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="pointer-events-none fixed bottom-4 left-1/2 z-[100] flex w-full max-w-sm -translate-x-1/2 flex-col gap-2 px-4" role="status" aria-live="polite">
        <AnimatePresence initial={false}>
        {toasts.map((t) => (
          <motion.div key={t.id} layout
            initial={{ opacity: 0, y: 16, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 8, scale: 0.97 }}
            transition={{ type: 'spring', stiffness: 400, damping: 32 }}
            className={`pointer-events-auto flex items-center justify-between gap-3 rounded-md px-4 py-3 text-sm font-medium shadow-pop ${
              t.kind === 'error' ? 'bg-danger text-white'
                : t.kind === 'success' ? 'bg-ink text-white'
                : 'bg-white text-ink border border-line'}`}>
            <span>{t.message}</span>
            <span className="flex shrink-0 items-center gap-3">
              {t.action && (
                <button className="font-semibold underline" onClick={() => { t.action.onClick?.(); dismiss(t.id); }}>
                  {t.action.label}
                </button>
              )}
              <button onClick={() => dismiss(t.id)} aria-label="Dismiss" className="opacity-70 hover:opacity-100">✕</button>
            </span>
          </motion.div>
        ))}
        </AnimatePresence>
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) throw new Error('useToast outside ToastProvider');
  return ctx;
}
