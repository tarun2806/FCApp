import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { motion } from 'motion/react';
import { MessageSquarePlus, Paperclip, Search, Send, X } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Field, inputCls, Skeleton } from '../components/ui.jsx';
import { Stagger, StaggerItem, FadeIn } from '../components/animate.jsx';
import { formatDateTime } from '../lib/format.js';

const CATEGORIES = [
  ['ORDER', 'Order issue'],
  ['MISSING_ITEM', 'Missing item'],
  ['WRONG_PRODUCT', 'Wrong product'],
  ['DAMAGED_PRODUCT', 'Damaged product'],
  ['DELIVERY_DELAY', 'Delivery delay'],
  ['PAYMENT', 'Payment issue'],
  ['REFUND', 'Refund issue'],
  ['PRODUCT_QUALITY', 'Product quality'],
  ['ACCOUNT', 'Account issue'],
  ['OTHER', 'Other'],
];
const CAT_LABEL = Object.fromEntries(CATEGORIES);

const QUICK_TOPICS = [
  { category: 'DELIVERY_DELAY', title: 'Order delayed', sub: 'Check delivery ETA or rider status' },
  { category: 'MISSING_ITEM', title: 'Missing or damaged item', sub: 'Report missing, wrong, or damaged produce' },
  { category: 'REFUND', title: 'Payment or refund', sub: 'Billing questions or refund status' },
  { category: 'PRODUCT_QUALITY', title: 'Product quality', sub: 'Freshness or packaging feedback' },
];

const STATUS_TABS = [
  ['', 'All'],
  ['OPEN', 'Open'],
  ['IN_PROGRESS', 'In progress'],
  ['WAITING_FOR_CUSTOMER', 'Waiting on you'],
  ['RESOLVED', 'Resolved'],
  ['CLOSED', 'Closed'],
];

const STATUS_STYLE = {
  OPEN: 'bg-amber-100 text-amber-800',
  IN_PROGRESS: 'bg-blue-100 text-blue-800',
  WAITING_FOR_CUSTOMER: 'bg-accent-soft text-accent-dark',
  RESOLVED: 'bg-green-100 text-green-800',
  CLOSED: 'bg-neutral-soft text-muted',
};

export default function SupportPage() {
  const { isAuthed, ready } = useAuth();
  const [params] = useSearchParams();
  const presetOrder = params.get('orderId') || '';
  const presetOrderNumber = params.get('orderNumber') || '';
  const [view, setView] = useState(presetOrder || presetOrderNumber
    ? { name: 'new', orderId: presetOrder, orderNumber: presetOrderNumber, category: 'ORDER' }
    : { name: 'list' });
  if (!isAuthed) {
    return <EmptyState title="Sign in to contact support" action={<Link to="/login?next=/support" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }
  if (view.name === 'new') {
    return (
      <NewTicket
        ready={ready}
        presetCategory={view.category || 'ORDER'}
        presetOrderId={view.orderId || ''}
        presetOrderNumber={view.orderNumber || ''}
        onDone={(id) => setView({ name: 'ticket', id })}
        onBack={() => setView({ name: 'list' })}
      />
    );
  }
  if (view.name === 'ticket') return <TicketChat id={view.id} onBack={() => setView({ name: 'list' })} />;
  return (
    <TicketList
      ready={ready}
      onOpen={(id) => setView({ name: 'ticket', id })}
      onNew={(category = 'ORDER') => setView({ name: 'new', category })}
    />
  );
}

function StatusBadge({ status }) {
  return <span className={`shrink-0 rounded-full px-2.5 py-1 text-[11px] font-semibold ${STATUS_STYLE[status] || 'bg-neutral-soft text-muted'}`}>{(status || '').replace(/_/g, ' ')}</span>;
}

function TicketList({ ready, onOpen, onNew }) {
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [tab, setTab] = useState('');
  const [query, setQuery] = useState('');

  const load = useCallback(() => {
    setError(null);
    api('/support/tickets', { params: { size: 50 } })
      .then((r) => setItems(r.content || []))
      .catch((e) => setError(e));
  }, []);
  useEffect(() => { if (ready) load(); }, [ready, load]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (items || []).filter((t) => {
      if (tab && t.status !== tab) return false;
      if (!q) return true;
      return String(t.ticketNumber || '').toLowerCase().includes(q)
        || String(t.subject || '').toLowerCase().includes(q)
        || String(t.lastMessagePreview || '').toLowerCase().includes(q);
    });
  }, [items, tab, query]);

  return (
    <div className="mx-auto max-w-2xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold">Help & support</h1>
          <p className="mt-0.5 text-sm text-muted">
            Track and continue your support conversations ·{' '}
            <Link to="/faq" className="font-medium text-brand hover:underline">Browse FAQs</Link>
          </p>
        </div>
        <button onClick={() => onNew('ORDER')} className="inline-flex items-center gap-1.5 rounded-lg bg-brand px-4 py-2 text-sm font-semibold text-white shadow-xs transition hover:bg-brand-dark">
          <MessageSquarePlus size={15} /> + Raise ticket
        </button>
      </div>

      {/* Quick-help topics */}
      <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
        {QUICK_TOPICS.map((topic) => (
          <button
            key={topic.category}
            type="button"
            onClick={() => onNew(topic.category)}
            className="rounded-xl border border-black/[0.06] bg-white p-3 text-left shadow-xs transition hover:border-brand hover:bg-brand-soft/25"
          >
            <p className="text-xs font-semibold text-ink">{topic.title}</p>
            <p className="mt-0.5 line-clamp-2 text-[11px] text-muted">{topic.sub}</p>
          </button>
        ))}
      </div>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-1 gap-1.5 overflow-x-auto pb-1">
          {STATUS_TABS.map(([v, label]) => (
            <button key={v || 'all'} onClick={() => setTab(v)}
              className={`shrink-0 rounded-full px-3 py-1 text-xs font-medium ${tab === v ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
              {label}
            </button>
          ))}
        </div>
        <div className="relative w-full sm:w-52">
          <Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search tickets…"
            aria-label="Search tickets"
            className="h-9 w-full rounded-lg border border-line bg-white pl-8 pr-7 text-xs outline-none focus:border-brand"
          />
          {query && (
            <button type="button" onClick={() => setQuery('')} aria-label="Clear search" className="absolute right-2 top-1/2 -translate-y-1/2 text-muted hover:text-ink">
              <X size={13} />
            </button>
          )}
        </div>
      </div>

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={load} /></div>}
      {!items && !error && <div className="mt-4 space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20" />)}</div>}
      {items && filtered.length === 0 && (
        <EmptyState
          title={tab || query ? 'No matching tickets' : 'No support tickets'}
          body={tab || query ? 'Try clearing your filter or search.' : 'Questions about an order or a product? Raise a ticket and our team will help.'}
        />
      )}

      <Stagger className="mt-4 space-y-2">
        {filtered.map((t) => (
          <StaggerItem key={t.id}>
            <button onClick={() => onOpen(t.id)} className="flex w-full items-start justify-between gap-3 rounded-xl border border-black/[0.06] bg-white p-4 text-left shadow-xs transition hover:border-brand hover:shadow-sm">
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <span className="font-mono text-xs font-semibold text-brand">{t.ticketNumber}</span>
                  {t.unreadCount > 0 && <span className="rounded-full bg-red-500 px-1.5 py-0.5 text-[10px] font-bold text-white">{t.unreadCount} new</span>}
                </div>
                <p className="mt-1 truncate text-sm font-semibold">{t.subject}</p>
                <p className="mt-0.5 line-clamp-1 text-xs text-muted">{t.lastMessagePreview || 'No messages yet'}</p>
                <p className="mt-1 text-[11px] text-muted">
                  {CAT_LABEL[t.category] || t.category}
                  {t.orderId ? ` · Order #${t.orderId}` : ''}
                  {` · ${formatDateTime(t.lastActivityAt || t.updatedAt)}`}
                </p>
              </div>
              <StatusBadge status={t.status} />
            </button>
          </StaggerItem>
        ))}
      </Stagger>
    </div>
  );
}

function NewTicket({ ready, presetCategory = 'ORDER', presetOrderId = '', presetOrderNumber = '', onDone, onBack }) {
  const toast = useToast();
  const [form, setForm] = useState({ category: presetCategory, subject: '', description: '', orderId: presetOrderId });
  const [orders, setOrders] = useState([]);
  const [file, setFile] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!ready) return;
    api('/orders', { params: { size: 50 } })
      .then((r) => {
        const list = r.content || [];
        setOrders(list);
        if (!presetOrderId && presetOrderNumber) {
          const match = list.find((o) => o.orderNumber === presetOrderNumber);
          if (match?.id != null) {
            setForm((f) => (f.orderId ? f : { ...f, orderId: String(match.id) }));
          }
        }
      })
      .catch(() => setOrders([]));
  }, [ready, presetOrderId, presetOrderNumber]);

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setError(null);
    try {
      const fd = new FormData();
      fd.append('category', form.category);
      fd.append('subject', form.subject);
      fd.append('description', form.description);
      if (form.orderId) fd.append('orderId', form.orderId);
      if (file) fd.append('file', file);
      const res = await api('/support/tickets', { method: 'POST', body: fd });
      toast.toast(`Ticket ${res?.ticket?.ticketNumber || ''} created — we'll get back to you`);
      const id = res?.ticket?.id;
      if (id) onDone(id); else onBack();
    } catch (err) {
      setError(err);
      toast.error(err.message);
    } finally { setBusy(false); }
  };

  return (
    <div className="mx-auto max-w-2xl">
      <button onClick={onBack} className="text-sm font-medium text-brand hover:underline">← All tickets</button>
      <h1 className="mt-2 font-display text-xl font-bold">Raise a support ticket</h1>
      <form onSubmit={submit} className="mt-4 grid gap-4 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
        <Field label="Issue category" required>
          <select className={inputCls} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
            {CATEGORIES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </Field>
        <Field label="Related order" hint="Optional — links this ticket to an order">
          <select className={inputCls} value={form.orderId} onChange={(e) => setForm({ ...form, orderId: e.target.value })}>
            <option value="">No specific order</option>
            {orders.map((o) => <option key={o.id} value={o.id}>{o.orderNumber} — {formatDateTime(o.createdAt || o.placedAt)}</option>)}
          </select>
        </Field>
        <Field label="Subject" required><input required maxLength={200} className={inputCls} value={form.subject} onChange={(e) => setForm({ ...form, subject: e.target.value })} placeholder="Short summary of the issue" /></Field>
        <Field label="Describe the issue" required hint="Include order number, item names, and what happened">
          <textarea required rows={5} className={inputCls} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <Field label="Attach an image" hint="Optional — JPEG/PNG/WebP up to 5 MB">
          <input type="file" accept="image/jpeg,image/png,image/webp" className="text-sm"
            onChange={(e) => {
              const f = e.target.files?.[0] || null;
              if (f && f.size > 5 * 1024 * 1024) { toast.error('Image must be under 5 MB'); e.target.value = ''; setFile(null); return; }
              setFile(f);
            }} />
        </Field>
        {error && <p className="text-sm text-red-600">{error.message}</p>}
        <button disabled={busy} className="h-11 rounded-lg bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">{busy ? 'Submitting…' : 'Submit ticket'}</button>
      </form>
    </div>
  );
}

function TicketChat({ id, onBack }) {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [text, setText] = useState('');
  const [file, setFile] = useState(null);
  const [busy, setBusy] = useState(false);
  const [reopening, setReopening] = useState(false);
  const bottomRef = useRef(null);
  const maxIdRef = useRef(0);
  useEffect(() => {
    const msgs = data?.messages || [];
    if (msgs.length) maxIdRef.current = Math.max(maxIdRef.current, ...msgs.map((m) => m.id));
  }, [data]);

  const load = useCallback(() => {
    setError(null);
    api(`/support/tickets/${id}`).then(setData).catch((e) => setError(e));
  }, [id]);
  useEffect(() => { load(); }, [load]);

  // Near-real-time: incremental message poll every 4s + status refresh every 12s.
  useEffect(() => {
    if (!data) return undefined;
    let cancelled = false;
    const tick = async () => {
      try {
        const fresh = await api(`/support/tickets/${id}/messages`, { params: { afterId: maxIdRef.current } });
        if (cancelled || !fresh?.length) return;
        fresh.forEach((m) => { maxIdRef.current = Math.max(maxIdRef.current, m.id); });
        setData((d) => {
          if (!d) return d;
          const seen = new Set((d.messages || []).map((m) => m.id));
          const merged = [...(d.messages || []), ...fresh.filter((m) => !seen.has(m.id))];
          return { ...d, messages: merged };
        });
      } catch { /* transient poll failure — next tick retries */ }
    };
    const poll = setInterval(tick, 4000);
    const statusTick = setInterval(() => { if (!cancelled) api(`/support/tickets/${id}`).then((d) => { if (!cancelled) setData(d); }).catch(() => {}); }, 12000);
    return () => { cancelled = true; clearInterval(poll); clearInterval(statusTick); };
  }, [id, data != null]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => { bottomRef.current?.scrollIntoView?.({ behavior: 'smooth' }); }, [data?.messages?.length]);

  const send = async (e) => {
    e.preventDefault();
    if (!text.trim() && !file) return;
    setBusy(true);
    try {
      const fd = new FormData();
      fd.append('body', text.trim());
      if (file) fd.append('file', file);
      const res = await api(`/support/tickets/${id}/messages`, { method: 'POST', body: fd });
      setText(''); setFile(null);
      if (res) maxIdRef.current = Math.max(maxIdRef.current, res.id);
      setData((d) => d && { ...d, messages: [...(d.messages || []), res] });
      load();
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  const reopen = async () => {
    setReopening(true);
    try {
      const d = await api(`/support/tickets/${id}/reopen`, { method: 'POST', body: {} });
      setData(d);
      toast.toast('Ticket reopened — our team has been notified');
    } catch (err) { toast.error(err.message); }
    finally { setReopening(false); }
  };

  if (error) return <div className="mx-auto max-w-2xl"><ErrorCard error={error} onRetry={load} /></div>;
  if (!data) return <div className="mx-auto max-w-2xl"><Skeleton className="h-96" /></div>;

  const t = data.ticket;
  const messages = data.messages || [];
  const closed = t.status === 'CLOSED';
  const resolved = t.status === 'RESOLVED';

  return (
    <div className="mx-auto flex h-[calc(100dvh-8rem)] max-w-2xl flex-col">
      <button onClick={onBack} className="self-start text-sm font-medium text-brand hover:underline">← All tickets</button>
      <div className="mt-2 flex items-start justify-between gap-3 rounded-xl border border-black/[0.06] bg-white p-3.5 shadow-xs">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <h1 className="truncate text-base font-bold">{t.ticketNumber} — {t.subject}</h1>
            {!closed && (
              <span className="inline-flex shrink-0 items-center gap-1 rounded-full bg-green-50 px-2 py-0.5 text-[10px] font-semibold text-green-700">
                <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-green-500" /> Live
              </span>
            )}
          </div>
          <p className="mt-0.5 text-xs text-muted">{CAT_LABEL[t.category] || t.category}{data.order ? ` · Order ${data.order.orderNumber}` : ''}{data.store ? ` · ${data.store.name}` : ''}</p>
        </div>
        <StatusBadge status={t.status} />
      </div>

      <FadeIn className="mt-3 flex-1 overflow-y-auto rounded-xl border border-black/[0.06] bg-[#fbfaf7] p-4">
        <ul className="space-y-3">
          {messages.map((m) => (
            <motion.li key={m.id}
              initial={{ opacity: 0, y: 10, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }}
              transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
              className={`flex ${m.staff ? 'justify-start' : 'justify-end'}`}>
              <div className={`max-w-[80%] rounded-2xl px-3.5 py-2.5 text-sm shadow-xs ${m.staff ? 'rounded-bl-md border border-black/[0.06] bg-white text-ink' : 'rounded-br-md bg-brand text-white'}`}>
                <p className={`mb-0.5 text-[10px] font-semibold ${m.staff ? 'text-brand' : 'text-white/80'}`}>
                  {m.staff ? 'Support Team' : 'You'}
                </p>
                {m.attachmentUrl && (
                  <a href={m.attachmentUrl} target="_blank" rel="noreferrer">
                    <img src={m.attachmentUrl} alt="attachment" className="mb-1 max-h-40 rounded-md" />
                  </a>
                )}
                <p className="whitespace-pre-wrap">{m.body}</p>
                <p className={`mt-1 text-[10px] ${m.staff ? 'text-muted' : 'text-white/70'}`}>{formatDateTime(m.createdAt)}</p>
              </div>
            </motion.li>
          ))}
          {messages.length === 0 && <li className="text-center text-sm text-muted">No messages yet — say hello below.</li>}
        </ul>
        <div ref={bottomRef} />
      </FadeIn>

      {resolved && (
        <div className="mt-3 flex items-center justify-between rounded-lg border border-green-200 bg-green-50 px-4 py-2.5 text-sm">
          <span className="text-green-800">This ticket was marked resolved. Still need help?</span>
          <button onClick={reopen} disabled={reopening} className="rounded-md bg-green-600 px-3 py-1.5 text-xs font-semibold text-white disabled:opacity-50">
            {reopening ? 'Reopening…' : 'Reopen ticket'}
          </button>
        </div>
      )}
      {closed && <p className="mt-3 rounded-lg bg-neutral-soft px-4 py-2.5 text-sm text-muted">This conversation is closed. Raise a new ticket if you need further help.</p>}

      {!closed && (
        <form onSubmit={send} className="mt-3 grid gap-2">
          {file && (
            <div className="flex items-center justify-between rounded-lg border border-line bg-white px-3 py-1.5 text-xs">
              <span className="truncate text-ink-soft">Attached: <strong>{file.name}</strong></span>
              <button type="button" className="ml-2 font-medium text-danger hover:underline" onClick={() => setFile(null)}>Remove</button>
            </div>
          )}
          <div className="flex gap-2">
            <label className="flex h-11 w-11 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-line bg-white text-ink-soft transition hover:border-brand hover:text-brand" title="Attach image">
              <Paperclip size={18} />
              <input type="file" accept="image/jpeg,image/png,image/webp" className="hidden"
                onChange={(e) => {
                  const f = e.target.files?.[0] || null;
                  if (f && f.size > 5 * 1024 * 1024) { toast.error('Image must be under 5 MB'); return; }
                  setFile(f);
                }} />
            </label>
            <input className={`${inputCls} min-w-0 flex-1 rounded-lg`} placeholder="Write a message…" value={text} onChange={(e) => setText(e.target.value)} />
            <button disabled={busy || (!text.trim() && !file)} className="inline-flex h-11 shrink-0 items-center gap-1.5 rounded-lg bg-brand px-4 text-sm font-semibold text-white transition hover:bg-brand-dark disabled:opacity-50">
              <Send size={15} /> {busy ? '…' : 'Send'}
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
