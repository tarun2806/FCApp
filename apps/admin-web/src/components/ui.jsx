import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { X } from 'lucide-react';

/** Shared admin UI primitives — table-heavy dashboard styling. */

export function PageHeader({ title, subtitle, actions, children }) {
  return (
    <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
      <div className="min-w-0">
        <h1 className="font-display text-2xl font-bold tracking-tight text-ink">{title}</h1>
        {subtitle && <p className="mt-0.5 text-sm text-muted">{subtitle}</p>}
        {children}
      </div>
      {actions && <div className="flex min-w-0 flex-wrap items-center justify-end gap-2 sm:shrink-0">{actions}</div>}
    </div>
  );
}

export function Card({ className = '', children, ...rest }) {
  return <div className={`rounded-xl border border-black/[0.05] bg-white shadow-sm ${className}`} {...rest}>{children}</div>;
}

const TONES = {
  green: 'bg-success-soft text-success',
  red: 'bg-danger-soft text-danger',
  amber: 'bg-warning-soft text-warning',
  blue: 'bg-info-soft text-info',
  gray: 'bg-neutral-soft text-neutral',
  brand: 'bg-brand-soft text-brand',
};

export function Badge({ tone = 'gray', children, className = '' }) {
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-semibold ${TONES[tone] || TONES.gray} ${className}`}>
      {children}
    </span>
  );
}

/** Map a backend status string to a badge tone. */
export function statusTone(status) {
  const s = String(status || '').toUpperCase();
  if (['ACTIVE', 'DELIVERED', 'CONFIRMED', 'RESOLVED', 'ACCEPTED', 'IN_STOCK', 'SUCCESS', 'PAID', 'COMPLETED', 'PROCESSING', 'READY'].includes(s)) return 'green';
  if (['INACTIVE', 'DRAFT', 'CLOSED', 'CANCELLED', 'FAILED', 'REJECTED', 'OUT_OF_STOCK', 'NOT_OFFERED', 'REFUNDED', 'EXPIRED'].includes(s)) return s === 'INACTIVE' || s === 'DRAFT' ? 'gray' : 'red';
  if (['PAUSED', 'PENDING', 'IN_REVIEW', 'WAITING_ON_CUSTOMER', 'LOW_STOCK', 'PLACED', 'PENDING_PAYMENT', 'PARTIALLY_PAID', 'BOOKED', 'PREPARING', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'OPEN', 'IN_PROGRESS'].includes(s)) return 'amber';
  if (['IN_STOCK'].includes(s)) return 'green';
  return 'gray';
}

export function EmptyState({ title, hint, body, action, children }) {
  const copy = hint ?? body;
  return (
    <div className="flex flex-col items-center gap-2 rounded-md border border-dashed border-line bg-white px-6 py-12 text-center">
      <p className="text-sm font-semibold text-ink">{title}</p>
      {copy && <p className="max-w-sm text-xs text-muted">{copy}</p>}
      {children}
      {action}
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  const safeMsg = message && !/^HTTP \d+$/.test(message) ? message : 'Please try again.';
  return (
    <div className="flex flex-col items-center gap-2 rounded-md border border-danger/30 bg-danger-soft px-6 py-10 text-center">
      <p className="text-sm font-semibold text-danger">Something went wrong</p>
      <p className="max-w-md text-xs text-ink-soft">{safeMsg}</p>
      {onRetry && <button onClick={onRetry} className="btn-secondary mt-1 !py-1.5 text-xs">Try again</button>}
    </div>
  );
}

export function Skeleton({ className = '' }) {
  return <div className={`shimmer rounded-md ${className}`} />;
}

export function TableSkeleton({ rows = 5, cols = 5 }) {
  return (
    <div className="space-y-2">
      {Array.from({ length: rows }).map((_, r) => (
        <div key={r} className="flex gap-3">
          {Array.from({ length: cols }).map((_, c) => <Skeleton key={c} className="h-9 flex-1" />)}
        </div>
      ))}
    </div>
  );
}

export function Modal({ open, onClose, title, wide, children }) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e) => { if (e.key === 'Escape') onClose?.(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  return createPortal(
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
          <motion.div
            className="absolute inset-0 bg-ink/40"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={onClose} aria-hidden
          />
          <motion.div
            role="dialog" aria-modal="true" aria-label={title}
            className={`relative max-h-[90dvh] w-full overflow-y-auto rounded-md border border-line bg-white p-5 shadow-pop ${wide ? 'max-w-3xl' : 'max-w-lg'}`}
            initial={{ opacity: 0, scale: 0.96, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.97, y: 8 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
          >
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-base font-semibold">{title}</h2>
              <IconButton label="Close" onClick={onClose} className="!px-1.5 !py-1"><X size={16} aria-hidden /></IconButton>
            </div>
            {children}
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body,
  );
}

export function Field({ label, hint, error, className = '', required, children }) {
  return (
    <label className={`block ${className}`}>
      <span className="mb-1 block text-xs font-medium text-ink-soft">
        {label}{required && <span className="text-danger"> *</span>}
      </span>
      {children}
      {error
        ? <span className="mt-1 block text-xs text-danger">{error}</span>
        : hint ? <span className="mt-1 block text-xs text-muted">{hint}</span> : null}
    </label>
  );
}

/** Shared input styling — accepts extra utility classes to override. */
export function inputCls(extra = '') {
  return `h-9 w-full rounded-md border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft ${extra}`.trim();
}

export function Select({ className = '', children, ...rest }) {
  return <select className={inputCls(className)} {...rest}>{children}</select>;
}

export function Pagination({ page, totalPages, onPage }) {
  if (!totalPages || totalPages <= 1) return null;
  return (
    <div className="flex items-center justify-between border-t border-line px-4 py-2.5 text-xs text-muted">
      <span>Page {page + 1} of {totalPages}</span>
      <div className="flex gap-2">
        <button className="btn-secondary !px-2.5 !py-1 text-xs" disabled={page <= 0} onClick={() => onPage(page - 1)}>Prev</button>
        <button className="btn-secondary !px-2.5 !py-1 text-xs" disabled={page >= totalPages - 1} onClick={() => onPage(page + 1)}>Next</button>
      </div>
    </div>
  );
}

/* ---------- Buttons, tooltips, menus ---------- */

export function IconButton({ label, className = '', children, ...rest }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={`inline-flex h-8 w-8 items-center justify-center rounded-md text-ink-soft transition-colors hover:bg-neutral-soft hover:text-ink disabled:cursor-not-allowed disabled:opacity-40 ${className}`}
      {...rest}
    >
      {children}
    </button>
  );
}

/** CSS-only tooltip — shows on hover and keyboard focus. */
export function Tooltip({ label, children, side = 'top' }) {
  const pos = {
    top: 'bottom-full left-1/2 mb-1.5 -translate-x-1/2',
    bottom: 'top-full left-1/2 mt-1.5 -translate-x-1/2',
    right: 'left-full top-1/2 ml-1.5 -translate-y-1/2',
    left: 'right-full top-1/2 mr-1.5 -translate-y-1/2',
  }[side] || 'bottom-full left-1/2 mb-1.5 -translate-x-1/2';
  return (
    <span className="group/tooltip relative inline-flex">
      {children}
      <span role="tooltip"
        className={`pointer-events-none absolute z-50 whitespace-nowrap rounded-md bg-ink px-2 py-1 text-[11px] font-medium text-white opacity-0 shadow-pop transition-opacity duration-150 group-hover/tooltip:opacity-100 group-focus-within/tooltip:opacity-100 ${pos}`}>
        {label}
      </span>
    </span>
  );
}

/**
 * Dropdown menu — uncontrolled by default; pass `open`/`onOpenChange` to
 * control it. Closes on outside click and Escape.
 */
export function Dropdown({ trigger, children, open, onOpenChange, align = 'right', className = '' }) {
  const [inner, setInner] = useState(false);
  const isOpen = open ?? inner;
  const setOpen = (v) => { setInner(v); onOpenChange?.(v); };
  const ref = useRef(null);

  useEffect(() => {
    if (!isOpen) return;
    const onDoc = (e) => { if (ref.current && !ref.current.contains(e.target)) setOpen(false); };
    const onKey = (e) => { if (e.key === 'Escape') setOpen(false); };
    document.addEventListener('mousedown', onDoc);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDoc);
      document.removeEventListener('keydown', onKey);
    };
  }, [isOpen]);

  return (
    <div ref={ref} className={`relative ${className}`}>
      <div onClick={() => setOpen(!isOpen)}>{trigger}</div>
      <AnimatePresence>
        {isOpen && (
          <motion.div
            initial={{ opacity: 0, y: -4, scale: 0.98 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -4, scale: 0.98 }}
            transition={{ duration: 0.15, ease: 'easeOut' }}
            className={`absolute ${align === 'left' ? 'left-0' : 'right-0'} z-50 mt-1 min-w-44 rounded-md border border-line bg-white py-1 shadow-lg`}
            role="menu"
          >
            {children}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

export function DropdownItem({ onClick, children, danger, disabled }) {
  return (
    <button
      type="button"
      role="menuitem"
      disabled={disabled}
      onClick={onClick}
      className={`block w-full px-3 py-2 text-left text-sm hover:bg-neutral-soft disabled:opacity-50 ${danger ? 'text-danger' : 'text-ink'}`}
    >
      {children}
    </button>
  );
}

/* ---------- Drawer ---------- */

/** Right-side slide-over panel (filters, details, quick actions). */
export function Drawer({ open, onClose, title, children, footer, width = 'max-w-md' }) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e) => { if (e.key === 'Escape') onClose?.(); };
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
    };
  }, [open, onClose]);

  return createPortal(
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[70]">
          <motion.div
            className="absolute inset-0 bg-ink/40 backdrop-blur-[2px]"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={onClose} aria-hidden
          />
          <motion.aside
            role="dialog" aria-modal="true" aria-label={title}
            className={`absolute inset-y-0 right-0 flex w-full ${width} flex-col bg-white shadow-lg`}
            initial={{ x: '100%' }} animate={{ x: 0 }} exit={{ x: '100%' }}
            transition={{ type: 'spring', stiffness: 380, damping: 38 }}
          >
            <header className="flex h-14 items-center justify-between border-b border-line px-4">
              <h2 className="font-display text-base font-semibold">{title}</h2>
              <IconButton label="Close" onClick={onClose}><X size={18} /></IconButton>
            </header>
            <div className="min-h-0 flex-1 overflow-y-auto p-4">{children}</div>
            {footer && <footer className="border-t border-line p-4">{footer}</footer>}
          </motion.aside>
        </div>
      )}
    </AnimatePresence>,
    document.body,
  );
}

/* ---------- KPI / stat card ---------- */

const ACCENT_BAR = {
  brand: 'bg-brand',
  green: 'bg-success',
  red: 'bg-danger',
  amber: 'bg-warning',
  blue: 'bg-info',
  gray: 'bg-neutral',
};

export function StatCard({ label, value, hint, icon, tone = 'brand', to }) {
  const inner = (
    <div className="flex items-start justify-between gap-2 pl-2">
      <div className="min-w-0">
        <div className="truncate text-[11px] font-semibold uppercase tracking-wide text-muted">{label}</div>
        <div className="mt-1 break-words font-display font-tabular text-2xl font-bold tracking-tight text-ink">{value}</div>
        {hint && <div className="mt-0.5 text-xs text-muted">{hint}</div>}
      </div>
      {icon && (
        <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${TONES[tone] || TONES.brand}`}>
          {icon}
        </span>
      )}
    </div>
  );
  const card = (
    <Card className="relative overflow-hidden p-4">
      <span className={`absolute inset-y-3 left-0 w-1 rounded-r-full ${ACCENT_BAR[tone] || ACCENT_BAR.brand}`} aria-hidden />
      {inner}
    </Card>
  );
  return to
    ? <Link to={to} className="block rounded-xl transition-shadow hover:shadow-md">{card}</Link>
    : card;
}

/** Two-step destructive action: first click arms, second confirms. */
export function ConfirmButton({ label, confirmLabel = 'Confirm?', onConfirm, className = '', disabled }) {
  const [armed, setArmed] = useState(false);
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    if (!armed) return;
    const t = setTimeout(() => setArmed(false), 3000);
    return () => clearTimeout(t);
  }, [armed]);
  return (
    <button
      type="button"
      disabled={disabled || busy}
      className={armed ? 'btn-danger !px-2 !py-1 text-xs' : `btn-secondary !px-2 !py-1 text-xs ${className}`}
      onClick={async () => {
        if (busy) return;
        if (!armed) { setArmed(true); return; }
        setArmed(false);
        setBusy(true);
        try {
          await onConfirm?.();
        } finally {
          setBusy(false);
        }
      }}
    >
      {busy ? '…' : (armed ? confirmLabel : label)}
    </button>
  );
}
