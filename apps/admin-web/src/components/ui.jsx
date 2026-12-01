import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';

/** Shared admin UI primitives — table-heavy dashboard styling. */

export function PageHeader({ title, subtitle, actions, children }) {
  return (
    <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-xl font-bold text-ink">{title}</h1>
        {subtitle && <p className="mt-0.5 text-sm text-muted">{subtitle}</p>}
        {children}
      </div>
      {actions && <div className="flex min-w-0 flex-wrap items-center justify-end gap-2 sm:shrink-0">{actions}</div>}
    </div>
  );
}

export function Card({ className = '', children, ...rest }) {
  return <div className={`rounded-md border border-line bg-white shadow-card ${className}`} {...rest}>{children}</div>;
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

export function EmptyState({ title, hint, action, children }) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-md border border-dashed border-line bg-white px-6 py-12 text-center">
      <p className="text-sm font-semibold text-ink">{title}</p>
      {hint && <p className="max-w-sm text-xs text-muted">{hint}</p>}
      {children}
      {action}
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-md border border-danger/30 bg-danger-soft px-6 py-10 text-center">
      <p className="text-sm font-semibold text-danger">Something went wrong</p>
      <p className="max-w-md text-xs text-ink-soft">{message || 'Please try again.'}</p>
      {onRetry && <button onClick={onRetry} className="btn-secondary mt-1 !py-1.5 text-xs">Try again</button>}
    </div>
  );
}

export function Skeleton({ className = '' }) {
  return <div className={`animate-pulse rounded-md bg-neutral-soft ${className}`} />;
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

  if (!open) return null;
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
      <div className="absolute inset-0 bg-ink/40" onClick={onClose} aria-hidden />
      <div role="dialog" aria-modal="true" className={`relative max-h-[90vh] w-full overflow-y-auto rounded-md border border-line bg-white p-5 shadow-pop ${wide ? 'max-w-3xl' : 'max-w-lg'}`}>
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-base font-semibold">{title}</h2>
          <button onClick={onClose} aria-label="Close" className="btn-ghost !px-2 !py-1">✕</button>
        </div>
        {children}
      </div>
    </div>,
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

/** Two-step destructive action: first click arms, second confirms. */
export function ConfirmButton({ label, confirmLabel = 'Confirm?', onConfirm, className = '', disabled }) {
  const [armed, setArmed] = useState(false);
  useEffect(() => {
    if (!armed) return;
    const t = setTimeout(() => setArmed(false), 3000);
    return () => clearTimeout(t);
  }, [armed]);
  return (
    <button
      type="button"
      disabled={disabled}
      className={armed ? 'btn-danger !px-2 !py-1 text-xs' : `btn-secondary !px-2 !py-1 text-xs ${className}`}
      onClick={async () => {
        if (!armed) { setArmed(true); return; }
        setArmed(false);
        await onConfirm?.();
      }}
    >
      {armed ? confirmLabel : label}
    </button>
  );
}
