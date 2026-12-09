import { useEffect, useMemo, useState } from 'react';
import { motion } from 'motion/react';

import { api } from '../lib/api.js';
import { money } from '../lib/format.js';
import { Skeleton } from './ui.jsx';
import { useReduced } from './animate.jsx';

const DAY_MS = 86400000;
const ZONE = 'Asia/Kolkata';

function dayKey(d) {
  // YYYY-MM-DD in Asia/Kolkata for stable bucketing.
  return new Date(d).toLocaleDateString('en-CA', { timeZone: ZONE });
}
function dayLabel(key) {
  return new Date(`${key}T00:00:00+05:30`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

/**
 * Fetch per-day revenue for a date range by pulling each visible outlet's
 * order list (the analytics API only exposes range totals) and bucketing
 * `totalAmount` by placed date. Cancelled/failed orders excluded.
 * range: { from: Date, to: Date } — capped at 62 days.
 */
export function useDailyRevenue(stores, scopeStoreId, range) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);

  const storeIds = useMemo(() => {
    if (scopeStoreId) return [scopeStoreId];
    return (stores || []).slice(0, 8).map((s) => s.id);
  }, [stores, scopeStoreId]);

  const fromKey = range?.from ? dayKey(range.from) : null;
  const toKey = range?.to ? dayKey(range.to) : null;

  useEffect(() => {
    let cancelled = false;
    setData(null); setError(null);
    if (!storeIds.length || !fromKey || !toKey) { setData(null); return undefined; }

    // Build the day series between the two keys (inclusive), capped at 62.
    const start = new Date(`${fromKey}T00:00:00+05:30`).getTime();
    const end = new Date(`${toKey}T00:00:00+05:30`).getTime();
    let keys = [];
    for (let t = start; t <= end && keys.length < 62; t += DAY_MS) {
      keys.push(dayKey(new Date(t)));
    }
    if (!keys.length) { setData([]); return undefined; }

    const fromIso = new Date(`${fromKey}T00:00:00+05:30`).toISOString();
    const toIso = new Date(new Date(`${toKey}T00:00:00+05:30`).getTime() + DAY_MS - 1).toISOString();

    (async () => {
      try {
        const totals = new Map(keys.map((k) => [k, 0]));
        await Promise.all(storeIds.map(async (sid) => {
          try {
            const res = await api(`/admin/stores/${sid}/orders`, {
              params: { from: fromIso, to: toIso, size: 100 },
            });
            for (const o of res.content || []) {
              if (['CANCELLED', 'FAILED'].includes(o.status)) continue;
              const k = dayKey(o.placedAt || o.createdAt);
              if (totals.has(k)) totals.set(k, totals.get(k) + Number(o.totalAmount || 0));
            }
          } catch { /* one outlet failing shouldn't blank the chart */ }
        }));
        if (!cancelled) {
          setData(keys.map((k, i) => ({
            key: k,
            label: keys.length <= 8 || i === keys.length - 1 ? dayLabel(k) : (i % Math.ceil(keys.length / 8) === 0 ? dayLabel(k) : ''),
            value: totals.get(k) || 0,
          })));
        }
      } catch (e) {
        if (!cancelled) setError(e.message);
      }
    })();
    return () => { cancelled = true; };
  }, [storeIds.join(','), fromKey, toKey]); // eslint-disable-line react-hooks/exhaustive-deps

  return { data, error };
}

/** Responsive SVG area/line chart for daily revenue. */
export function RevenueAreaChart({ data, height = 180 }) {
  const reduce = useReduced();
  const W = 640, H = height, PAD = { t: 12, r: 8, b: 22, l: 8 };
  const iw = W - PAD.l - PAD.r, ih = H - PAD.t - PAD.b;
  const max = Math.max(...(data || []).map((d) => d.value), 1);
  const pts = (data || []).map((d, i) => ({
    x: PAD.l + (data.length <= 1 ? iw / 2 : (i / (data.length - 1)) * iw),
    y: PAD.t + ih - (d.value / max) * ih,
    ...d,
  }));
  const line = pts.map((p, i) => `${i ? 'L' : 'M'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
  const area = `${line} L${pts[pts.length - 1]?.x.toFixed(1) ?? PAD.l},${PAD.t + ih} L${pts[0]?.x.toFixed(1) ?? PAD.l},${PAD.t + ih} Z`;
  const gid = 'rev-grad';

  if (!data?.length) return <Skeleton className="h-40 w-full" />;
  const allZero = pts.every((p) => p.value === 0);

  return (
    <div>
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full" role="img" aria-label="Revenue trend">
        <defs>
          <linearGradient id={gid} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#1b7a43" stopOpacity="0.28" />
            <stop offset="100%" stopColor="#1b7a43" stopOpacity="0.02" />
          </linearGradient>
        </defs>
        {[0.25, 0.5, 0.75].map((f) => (
          <line key={f} x1={PAD.l} x2={W - PAD.r} y1={PAD.t + ih * f} y2={PAD.t + ih * f} stroke="#e2e8e3" strokeWidth="1" strokeDasharray="3 4" />
        ))}
        {!allZero && (
          <motion.path d={area} fill={`url(#${gid})`}
            initial={reduce ? false : { opacity: 0 }} animate={{ opacity: 1 }}
            transition={{ duration: 0.7, delay: 0.5, ease: 'easeOut' }} />
        )}
        {!allZero && (
          <motion.path d={line} fill="none" stroke="#1b7a43" strokeWidth="2.5" strokeLinejoin="round" strokeLinecap="round"
            initial={reduce ? false : { pathLength: 0 }} animate={{ pathLength: 1 }}
            transition={{ duration: 0.9, ease: 'easeInOut' }} />
        )}
        {pts.map((p) => (
          <g key={p.key}>
            {!allZero && p.value > 0 && <circle cx={p.x} cy={p.y} r="3" fill="#1b7a43" stroke="#fff" strokeWidth="1.5" />}
            <text x={p.x} y={H - 6} textAnchor="middle" fontSize="10" fill="#8a978f">{p.label}</text>
          </g>
        ))}
      </svg>
      {allZero && <p className="mt-1 text-center text-xs text-muted">No revenue in this period yet.</p>}
      <div className="mt-1 flex justify-between text-[11px] text-muted">
        <span>Low {money(0)}</span>
        <span className="font-semibold text-ink">Peak {money(max)}</span>
      </div>
    </div>
  );
}

const STATUS_COLORS = {
  PLACED: '#e8a33d', CONFIRMED: '#2563a8', PICKING: '#7c3aed', PACKED: '#0891b2',
  READY_FOR_DISPATCH: '#0d9488', OUT_FOR_DELIVERY: '#d97706', DELIVERED: '#1e8e4e',
  CANCELLED: '#c0392b', FAILED: '#6b7280',
};

/** Horizontal 100%-stacked breakdown bar + legend for order statuses. */
export function StatusBreakdown({ byStatus }) {
  const reduce = useReduced();
  const entries = Object.entries(byStatus || {}).filter(([, c]) => Number(c) > 0);
  const total = entries.reduce((a, [, c]) => a + Number(c), 0);
  if (!entries.length) return <p className="text-sm text-muted">No orders yet.</p>;
  return (
    <div>
      <div className="flex h-3.5 w-full overflow-hidden rounded-full bg-neutral-soft">
        {entries.map(([st, c], i) => (
          <motion.div key={st} title={`${st.replace(/_/g, ' ')}: ${c}`}
            initial={reduce ? false : { scaleX: 0 }} animate={{ scaleX: 1 }}
            transition={{ duration: 0.5, delay: i * 0.06, ease: 'easeOut' }}
            style={{ width: `${(Number(c) / total) * 100}%`, background: STATUS_COLORS[st] || '#6b7280', transformOrigin: 'left' }} />
        ))}
      </div>
      <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1.5">
        {entries.map(([st, c]) => (
          <span key={st} className="inline-flex items-center gap-1.5 text-xs text-ink-soft">
            <span className="h-2.5 w-2.5 rounded-sm" style={{ background: STATUS_COLORS[st] || '#6b7280' }} />
            {st.replace(/_/g, ' ')}
            <span className="font-tabular font-semibold text-ink">{c}</span>
            <span className="text-muted">({Math.round((Number(c) / total) * 100)}%)</span>
          </span>
        ))}
      </div>
    </div>
  );
}

/** Simple horizontal comparison bars (e.g. gross sales per outlet). */
export function CompareBars({ rows, getLabel, getValue, format = money }) {
  const reduce = useReduced();
  const max = Math.max(...rows.map((r) => Number(getValue(r) || 0)), 1);
  return (
    <div className="space-y-2.5">
      {rows.map((r, i) => {
        const v = Number(getValue(r) || 0);
        return (
          <div key={i} className="flex items-center gap-3 text-sm">
            <span className="w-36 shrink-0 truncate text-ink-soft sm:w-44" title={getLabel(r)}>{getLabel(r)}</span>
            <div className="h-5 min-w-0 flex-1 overflow-hidden rounded bg-neutral-soft">
              <motion.div
                initial={reduce ? false : { scaleX: 0 }} animate={{ scaleX: 1 }}
                transition={{ duration: 0.6, delay: Math.min(i * 0.05, 0.4), ease: 'easeOut' }}
                className="h-full origin-left rounded bg-gradient-to-r from-brand/80 to-brand"
                style={{ width: `${Math.max(2, (v / max) * 100)}%` }} />
            </div>
            <span className="w-24 shrink-0 text-right font-tabular text-xs font-semibold sm:w-28">{format(v)}</span>
          </div>
        );
      })}
    </div>
  );
}
