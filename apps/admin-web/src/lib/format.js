import { API_BASE_URL } from '../constants/config.js';

const API_ORIGIN = (() => {
  try { return new URL(API_BASE_URL).origin; } catch { return ''; }
})();

export function assetUrl(path) {
  if (!path) return '';
  if (/^https?:\/\//i.test(path)) return path;
  return `${API_ORIGIN}${path.startsWith('/') ? path : `/${path}`}`;
}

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

export const NEXT_ACTIONS = {
  PLACED: ['CONFIRMED', 'CANCELLED', 'FAILED'],
  CONFIRMED: ['PICKING', 'CANCELLED', 'FAILED'],
  PICKING: ['PACKED', 'FAILED'],
  PACKED: ['READY_FOR_DISPATCH', 'FAILED'],
  READY_FOR_DISPATCH: ['OUT_FOR_DELIVERY', 'FAILED'],
  OUT_FOR_DELIVERY: ['DELIVERED', 'FAILED'],
};

export const ACTION_LABELS = {
  CONFIRMED: 'Confirm order',
  PICKING: 'Start picking',
  PACKED: 'Mark packed',
  READY_FOR_DISPATCH: 'Ready for dispatch',
  OUT_FOR_DELIVERY: 'Out for delivery',
  DELIVERED: 'Mark delivered',
  CANCELLED: 'Cancel order',
  FAILED: 'Mark failed',
};

export const STATUS_STEPS = ['PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED'];
