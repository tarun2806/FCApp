import { API_BASE_URL } from '../constants/config.js';

const inr = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

/** Resolve backend-relative asset paths (/uploads/...) against the API origin. */
export function assetUrl(u) {
  if (!u) return null;
  if (/^https?:\/\//i.test(u)) return u;
  if (u.startsWith('/')) {
    if (!API_BASE_URL) return u;
    try {
      return `${new URL(API_BASE_URL, 'http://localhost').origin}${u}`;
    } catch {
      return u;
    }
  }
  return u;
}

/** "250 g" + unit "g" → "250 g"; "1 kg" + "kg" → "1 kg"; null name + "BUNCH" → "BUNCH". */
export function variantLabel(name, unit) {
  return [name,
    unit && !(name || '').toLowerCase().includes(String(unit).toLowerCase()) ? unit : null,
  ].filter(Boolean).join(' · ');
}

export function money(v) {
  if (v === null || v === undefined || v === '') return '—';
  return inr.format(Number(v));
}

/** Join address parts for display, tolerating stored values that carry
 *  stray trailing commas ("5th Cross," → no ",," artifacts). */
export function joinAddr(parts) {
  return parts
    .map((s) => String(s ?? '').trim().replace(/,+$/, '').trim())
    .filter(Boolean)
    // collapse adjacent duplicates from legacy rows (area already ends in the city)
    .filter((s, i, arr) => i === 0 || s !== arr[i - 1])
    .join(', ');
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

export function etaLabel(minutes) {
  if (minutes === null || minutes === undefined) return null;
  if (minutes < 60) return `${minutes} min`;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m ? `${h}h ${m}m` : `${h}h`;
}

export const ORDER_STATUS_LABELS = {
  PLACED: 'Order placed',
  CONFIRMED: 'Confirmed',
  PICKING: 'Picking',
  PACKED: 'Packed',
  READY_FOR_DISPATCH: 'Ready for dispatch',
  OUT_FOR_DELIVERY: 'Out for delivery',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
  FAILED: 'Failed',
};

export const STATUS_STEPS = ['PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED'];
