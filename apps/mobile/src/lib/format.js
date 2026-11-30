const inr = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

export function money(v) {
  if (v === null || v === undefined || v === '') return '—';
  return inr.format(Number(v));
}

export function qty(v) {
  const n = Number(v);
  return Number.isInteger(n) ? String(n) : n.toFixed(3).replace(/0+$/, '').replace(/\.$/, '');
}

export function formatDate(iso) {
  if (!iso) return '';
  return new Date(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
}

export function formatDateTime(iso) {
  if (!iso) return '';
  return new Date(iso).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' });
}

export const ORDER_STATUS_LABELS = {
  PLACED: 'Order placed', CONFIRMED: 'Confirmed', PICKING: 'Picking',
  PREPARING: 'Preparing', PACKED: 'Packed', READY_FOR_DISPATCH: 'Ready for dispatch',
  OUT_FOR_DELIVERY: 'Out for delivery', DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled', FAILED: 'Failed',
};

export const STATUS_STEPS = ['PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED'];

export const AVAILABILITY_LABELS = {
  IN_STOCK: 'In stock', LOW_STOCK: 'Low stock', OUT_OF_STOCK: 'Out of stock',
  NOT_OFFERED: 'Not available', INACTIVE: 'Unavailable',
};

export function etaLabel(minutes) {
  if (minutes == null) return null;
  const m = Number(minutes);
  if (m < 60) return `${Math.round(m)} min`;
  const h = Math.floor(m / 60);
  const rem = Math.round(m % 60);
  return rem ? `${h}h ${rem}m` : `${h}h`;
}

export const COLORS = {
  brand: '#1b7a43', brandDark: '#145c33', brandSoft: '#e7f4ec',
  accent: '#e8a33d', ink: '#14201a', inkSoft: '#4a5a52', muted: '#8a978f',
  canvas: '#f6f8f6', line: '#e2e8e3',
  success: '#1e8e4e', successSoft: '#e9f7ee',
  warning: '#c77d0a', warningSoft: '#fdf3e3',
  danger: '#c0392b', dangerSoft: '#fdecea',
  info: '#2563a8', infoSoft: '#e8f0fb',
  neutral: '#6b7280', neutralSoft: '#f1f3f4',
};
