import { useCallback, useEffect, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Inbox as InboxIcon, Paperclip, RefreshCw, Search } from 'lucide-react';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime, money } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Select, Skeleton, statusTone } from '../components/ui.jsx';

const STATUSES = ['', 'OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'RESOLVED', 'CLOSED'];
const STATUS_LABEL = { OPEN: 'Open', IN_PROGRESS: 'In progress', WAITING_FOR_CUSTOMER: 'Waiting', RESOLVED: 'Resolved', CLOSED: 'Closed' };
const CATEGORIES = ['', 'ORDER', 'MISSING_ITEM', 'WRONG_PRODUCT', 'DAMAGED_PRODUCT', 'DELIVERY_DELAY', 'PAYMENT', 'REFUND', 'PRODUCT_QUALITY', 'ACCOUNT', 'OTHER'];
const PRIORITIES = ['', 'LOW', 'NORMAL', 'HIGH', 'URGENT'];

const label = (s) => (s || '').replace(/_/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase());

export default function SupportPage() {
  const { id } = useParams();
  const [selectedId, setSelectedId] = useState(id ? Number(id) : null);
  useEffect(() => { if (id) setSelectedId(Number(id)); }, [id]);

  return (
    <div className="flex h-[calc(100dvh-8.5rem)] md:min-h-[540px] flex-col gap-4">
      <PageHeader title="Support inbox" subtitle="Two-way customer conversations" />
      <Inbox selectedId={selectedId} onSelect={setSelectedId} />
    </div>
  );
}

function Inbox({ selectedId, onSelect }) {
  const { toast, error: toastError } = useToast();
  const [filters, setFilters] = useState({ status: '', category: '', priority: '', storeId: '', search: '', unassignedOnly: false });
  const [searchInput, setSearchInput] = useState('');
  const [stores, setStores] = useState([]);
  const [queue, setQueue] = useState(null);
  const [err, setErr] = useState(null);
  const [page, setPage] = useState(0);
  const searchTimer = useRef(null);

  useEffect(() => {
    api('/admin/stores').then((r) => setStores(Array.isArray(r) ? r : r.content || [])).catch(() => {});
  }, []);

  const load = useCallback((p = 0) => {
    setErr(null);
    const params = { page: p, size: 30 };
    for (const [k, v] of Object.entries(filters)) {
      if (v === true) params[k] = true;
      else if (v !== '' && v != null) params[k] = v;
    }
    api('/admin/support/tickets', { params })
      .then((res) => {
        setQueue(res.content || []);
        setPage(res.page?.number ?? res.number ?? p);
      })
      .catch((e) => setErr(e.message));
  }, [filters]);

  useEffect(() => { load(0); }, [load]);
  // Refresh the queue periodically so unread badges stay current.
  useEffect(() => {
    const t = setInterval(() => load(page), 20000);
    return () => clearInterval(t);
  }, [load, page]);

  const setFilter = (k, v) => {
    if (k === 'search') {
      setSearchInput(v);
      clearTimeout(searchTimer.current);
      searchTimer.current = setTimeout(() => setFilters((f) => ({ ...f, search: v })), 350);
    } else {
      setFilters((f) => ({ ...f, [k]: v }));
    }
  };

  return (
    <div className={`grid min-h-0 flex-1 grid-cols-1 overflow-hidden rounded-xl border border-line bg-white shadow-xs ${selectedId ? 'lg:grid-cols-[320px_1fr_300px]' : 'lg:grid-cols-[340px_1fr]'}`}>
      {/* Left — ticket list */}
      <div className="flex min-h-0 flex-col border-r border-line bg-white">
        <div className="space-y-2 border-b border-line bg-canvas/50 p-3">
          <div className="flex items-center gap-1.5">
            <div className="relative flex-1">
              <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-muted" />
              <input
                className={inputCls('!h-9 pl-8 text-sm')}
                placeholder="Search ticket, customer, subject, order…"
                value={searchInput}
                onChange={(e) => setFilter('search', e.target.value)}
              />
            </div>
            <button
              type="button"
              onClick={() => load(page)}
              title="Refresh inbox"
              aria-label="Refresh inbox"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md border border-line bg-white text-ink-soft transition hover:border-brand hover:text-brand"
            >
              <RefreshCw size={14} />
            </button>
          </div>
          <div className="grid grid-cols-2 gap-1.5">
            <Select className="!h-8 text-xs" value={filters.status} onChange={(e) => setFilter('status', e.target.value)}>
              {STATUSES.map((s) => <option key={s || 'all'} value={s}>{s ? STATUS_LABEL[s] : 'All statuses'}</option>)}
            </Select>
            <Select className="!h-8 text-xs" value={filters.category} onChange={(e) => setFilter('category', e.target.value)}>
              {CATEGORIES.map((c) => <option key={c || 'all'} value={c}>{c ? label(c) : 'All categories'}</option>)}
            </Select>
            <Select className="!h-8 text-xs" value={filters.priority} onChange={(e) => setFilter('priority', e.target.value)}>
              {PRIORITIES.map((p) => <option key={p || 'all'} value={p}>{p ? p : 'All priorities'}</option>)}
            </Select>
            <Select className="!h-8 text-xs" value={filters.storeId} onChange={(e) => setFilter('storeId', e.target.value)}>
              <option value="">All outlets</option>
              {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </Select>
          </div>
          <label className="flex items-center gap-2 text-xs text-ink-soft">
            <input type="checkbox" checked={filters.unassignedOnly} onChange={(e) => setFilter('unassignedOnly', e.target.checked)} />
            Unassigned only
          </label>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto">
          {err ? <div className="p-3"><ErrorState message={err} onRetry={() => load(page)} /></div>
            : !queue ? <div className="p-3"><Skeleton className="h-16" /><Skeleton className="mt-2 h-16" /></div>
            : queue.length === 0 ? <EmptyState title="No tickets" body="Customer support tickets will appear here." />
            : queue.map((t) => (
              <button key={t.id} onClick={() => onSelect(t.id)}
                className={`block w-full border-b border-line px-3.5 py-3 text-left transition hover:bg-neutral-soft/50 ${selectedId === t.id ? 'border-l-2 border-l-brand bg-brand-soft/60' : ''}`}>
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono text-[11px] font-semibold text-brand">{t.ticketNumber}</span>
                  <span className="flex items-center gap-1.5">
                    {t.unreadCount > 0 && <span className="rounded-full bg-red-500 px-1.5 py-0.5 text-[10px] font-bold text-white">{t.unreadCount}</span>}
                    <Badge tone={t.priority === 'HIGH' || t.priority === 'URGENT' ? 'red' : 'gray'}>{t.priority}</Badge>
                  </span>
                </div>
                <p className="mt-0.5 truncate text-sm font-medium">{t.subject}</p>
                <p className="mt-0.5 line-clamp-1 text-xs text-muted">{t.lastMessagePreview || 'No messages yet'}</p>
                <div className="mt-1 flex items-center justify-between text-[11px] text-muted">
                  <span>{label(t.category)}{t.orderId ? ` · Order #${t.orderId}` : ''}</span>
                  <span>{formatDateTime(t.lastActivityAt || t.updatedAt)}</span>
                </div>
              </button>
            ))}
        </div>
      </div>

      {/* Middle — conversation (or unified empty state when nothing selected) */}
      <div className="flex min-h-0 flex-col bg-canvas/40">
        {selectedId ? (
          <Conversation key={selectedId} ticketId={selectedId} toast={toast} toastError={toastError} onChanged={() => load(page)} />
        ) : (
          <div className="flex flex-1 flex-col items-center justify-center gap-2.5 p-8 text-center">
            <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-brand-soft text-brand">
              <InboxIcon size={22} />
            </span>
            <p className="text-sm font-semibold text-ink">Select a ticket to view the conversation</p>
            <p className="max-w-xs text-xs text-muted">
              Choose a conversation from the left queue to reply to customers, add internal notes, or update ticket status.
            </p>
          </div>
        )}
      </div>

      {/* Right — details (shown only when a ticket is selected) */}
      {selectedId && (
        <div className="hidden min-h-0 overflow-y-auto border-l border-line bg-white p-4 lg:block">
          <TicketDetails key={`d-${selectedId}`} ticketId={selectedId} toast={toast} toastError={toastError} onChanged={() => { load(page); }} />
        </div>
      )}
    </div>
  );
}

function Conversation({ ticketId, toast, toastError, onChanged }) {
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [text, setText] = useState('');
  const [file, setFile] = useState(null);
  const [noteMode, setNoteMode] = useState(false);
  const [busy, setBusy] = useState(false);
  const [lightbox, setLightbox] = useState(null); // attachment url being inspected
  const bottomRef = useRef(null);
  const maxIdRef = useRef(0);

  const load = useCallback(() => {
    setErr(null);
    api(`/admin/support/tickets/${ticketId}`).then(setData).catch((e) => setErr(e.message));
  }, [ticketId]);
  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    const msgs = data?.messages || [];
    if (msgs.length) maxIdRef.current = Math.max(maxIdRef.current, ...msgs.map((m) => m.id));
  }, [data]);

  useEffect(() => {
    if (!data) return undefined;
    let cancelled = false;
    const tick = async () => {
      try {
        const fresh = await api(`/admin/support/tickets/${ticketId}/messages`, { params: { afterId: maxIdRef.current } });
        if (cancelled || !fresh?.length) return;
        fresh.forEach((m) => { maxIdRef.current = Math.max(maxIdRef.current, m.id); });
        setData((d) => {
          if (!d) return d;
          const seen = new Set((d.messages || []).map((m) => m.id));
          return { ...d, messages: [...(d.messages || []), ...fresh.filter((m) => !seen.has(m.id))] };
        });
        onChanged();
      } catch { /* transient — retry next tick */ }
    };
    const poll = setInterval(tick, 4000);
    const statusTick = setInterval(() => { if (!cancelled) api(`/admin/support/tickets/${ticketId}`).then((d) => { if (!cancelled) setData(d); }).catch(() => {}); }, 12000);
    return () => { cancelled = true; clearInterval(poll); clearInterval(statusTick); };
  }, [ticketId, data != null]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => { bottomRef.current?.scrollIntoView?.({ behavior: 'smooth' }); }, [data?.messages?.length]);

  const send = async (e) => {
    e.preventDefault();
    if (busy || (!text.trim() && !file)) return;
    setBusy(true);
    try {
      let res;
      if (noteMode) {
        res = await api(`/admin/support/tickets/${ticketId}/notes`, { method: 'POST', body: { body: text.trim() } });
      } else {
        const fd = new FormData();
        fd.append('body', text.trim());
        if (file) fd.append('file', file);
        res = await api(`/admin/support/tickets/${ticketId}/messages`, { method: 'POST', body: fd });
      }
      setText(''); setFile(null); setNoteMode(false);
      if (res) {
        maxIdRef.current = Math.max(maxIdRef.current, res.id);
        setData((d) => d && { ...d, messages: [...(d.messages || []), res] });
      }
      toast(noteMode ? 'Internal note added' : 'Reply sent');
      onChanged();
    } catch (e2) { toastError(e2.message); }
    finally { setBusy(false); }
  };

  if (err) return <ErrorState message={err} onRetry={load} />;
  if (!data) return <div className="p-4"><Skeleton className="h-96" /></div>;

  const t = data.ticket;
  const messages = data.messages || [];
  const closed = t.status === 'CLOSED';

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div className="flex items-center justify-between border-b border-line bg-white px-4 py-2.5">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold">{t.subject}</p>
          <p className="text-xs text-muted">{data.customer?.fullName || 'Customer'} · {t.ticketNumber}</p>
        </div>
        <Badge tone={statusTone(t.status)}>{STATUS_LABEL[t.status] || t.status}</Badge>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto p-4">
        <ul className="space-y-2.5">
          {messages.map((m) => m.kind === 'INTERNAL_NOTE' ? (
            <li key={m.id} className="flex justify-center">
              <div className="max-w-[85%] rounded-md border border-dashed border-amber-300 bg-amber-50 px-3 py-2 text-xs">
                <p className="font-semibold text-amber-800">Internal note{m.staff ? ' · staff' : ''} · {formatDateTime(m.createdAt)}</p>
                <p className="mt-0.5 whitespace-pre-wrap text-amber-900">{m.body}</p>
              </div>
            </li>
          ) : (
            <li key={m.id} className={`flex ${m.staff ? 'justify-end' : 'justify-start'}`}>
              <div className={`max-w-[75%] rounded-lg px-3 py-2 text-sm ${m.staff ? 'bg-brand text-white' : 'bg-white text-ink ring-1 ring-line'}`}>
                {m.attachmentUrl && (
                  <button type="button" onClick={() => setLightbox(m.attachmentUrl)}
                    className="mb-1.5 block overflow-hidden rounded-md ring-1 ring-black/10 transition-transform hover:scale-[1.02]"
                    aria-label="View attachment full size">
                    <img src={m.attachmentUrl} alt="attachment" className="max-h-44 w-auto max-w-full object-cover" loading="lazy" />
                  </button>
                )}
                <p className="whitespace-pre-wrap">{m.body}</p>
                <p className={`mt-1 text-[10px] ${m.staff ? 'text-white/70' : 'text-muted'}`}>{m.staff ? 'You' : 'Customer'} · {formatDateTime(m.createdAt)}</p>
              </div>
            </li>
          ))}
          {messages.length === 0 && <li key="empty" className="text-center text-sm text-muted">No messages yet.</li>}
        </ul>
        <div ref={bottomRef} />
      </div>

      <form onSubmit={send} className="border-t border-line bg-white p-3">
        {noteMode && <p className="mb-2 rounded bg-amber-50 px-2 py-1 text-xs text-amber-800">Internal note — only staff can see this.</p>}
        {file && <p className="mb-2 text-xs text-muted">Attached: {file.name} <button type="button" className="text-red-600" onClick={() => setFile(null)}>remove</button></p>}
        <div className="flex gap-2">
          {!noteMode && (
            <label className="flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-md border border-line text-ink-soft hover:text-ink" title="Attach image">
              <Paperclip size={16} aria-hidden />
              <input type="file" accept="image/jpeg,image/png,image/webp" className="hidden"
                onChange={(e) => {
                  const f = e.target.files?.[0] || null;
                  if (f && f.size > 5 * 1024 * 1024) { toastError('Image must be under 5 MB'); return; }
                  setFile(f);
                }} />
            </label>
          )}
          <input className={`${inputCls('!h-10 min-w-0 flex-1 text-sm')} ${noteMode ? '!border-amber-300' : ''}`}
            placeholder={noteMode ? 'Internal note (staff only)…' : 'Reply to customer…'}
            value={text} onChange={(e) => setText(e.target.value)} />
          <button type="button" onClick={() => { setNoteMode(!noteMode); setFile(null); }}
            className={`h-10 shrink-0 rounded-md px-3 text-xs font-semibold ring-1 ${noteMode ? 'bg-amber-100 text-amber-800 ring-amber-300' : 'bg-white text-ink-soft ring-line'}`}>
            {noteMode ? 'Reply' : 'Note'}
          </button>
          <button disabled={busy || !text.trim()} className="btn-primary h-10 shrink-0 !px-4 text-sm">{busy ? '…' : 'Send'}</button>
        </div>
        {closed && <p className="mt-2 text-xs text-muted">Ticket is closed — reopen it from the details panel to reply.</p>}
      </form>

      {/* Attachment lightbox — inspect photo proof (damaged/missing items) */}
      <Modal open={!!lightbox} onClose={() => setLightbox(null)} title="Attachment" wide>
        {lightbox && (
          <div className="flex flex-col items-center gap-3">
            <img src={lightbox} alt="Customer attachment" className="max-h-[70vh] w-auto max-w-full rounded-md object-contain" />
            <a href={lightbox} target="_blank" rel="noreferrer" className="text-xs font-medium text-brand hover:underline">
              Open original in new tab
            </a>
          </div>
        )}
      </Modal>
    </div>
  );
}

function TicketDetails({ ticketId, toast, toastError, onChanged }) {
  const [data, setData] = useState(null);
  const [assignee, setAssignee] = useState('');
  const [history, setHistory] = useState([]);
  const [compensating, setCompensating] = useState(null); // 'GATEWAY' | 'STORE_CREDIT'
  const [compForm, setCompForm] = useState({ amount: '', reason: '' });
  const [compBusy, setCompBusy] = useState(false);

  const load = useCallback(() => {
    api(`/admin/support/tickets/${ticketId}`).then((d) => {
      setData(d);
      setHistory(d.history || []);
      setAssignee(d.assignee?.id ?? '');
    }).catch(() => {});
  }, [ticketId]);
  useEffect(() => { load(); }, [load]);

  const update = async (body) => {
    try {
      await api(`/admin/support/tickets/${ticketId}`, { method: 'PUT', body });
      toast('Ticket updated');
      load(); onChanged();
    } catch (e) { toastError(e.message); }
  };

  const openComp = (channel) => {
    setCompensating(channel);
    setCompForm({ amount: '', reason: `Support ticket ${data?.ticket?.ticketNumber || ticketId}` });
  };

  async function submitComp(e) {
    e.preventDefault();
    if (!data?.order?.id) return;
    setCompBusy(true);
    try {
      const res = await api(`/admin/orders/${data.order.id}/refunds`, {
        method: 'POST', idemKey: newIdempotencyKey(),
        body: { amount: Number(compForm.amount), reason: compForm.reason.trim(), channel: compensating },
      });
      toast(compensating === 'STORE_CREDIT' ? 'Wallet credit issued' : 'Refund initiated');
      setCompensating(null);
      setCompForm({ amount: '', reason: '' });
      onChanged();
      return res;
    } catch (err) { toastError(err.message); }
    finally { setCompBusy(false); }
  }

  if (!data) return <Skeleton className="h-64" />;
  const t = data.ticket;
  const c = data.customer;

  return (
    <div>
      <h2 className="mb-3 text-sm font-semibold">Ticket details</h2>
      <dl className="space-y-2 text-sm">
        <Detail k="Ticket" v={<span className="font-mono text-xs">{t.ticketNumber}</span>} />
        <Detail k="Customer" v={c ? `${c.fullName || '—'}${c.phone ? ` · ${c.phone}` : ''}` : null} />
        <Detail k="Customer ID" v={c?.id} />
        <Detail k="Outlet" v={data.store?.name} />
        <Detail k="Order" v={data.order ? data.order.orderNumber : null} />
        <Detail k="Category" v={label(t.category)} />
        <Detail k="Created" v={formatDateTime(t.createdAt)} />
        <Detail k="Last activity" v={formatDateTime(t.lastActivityAt || t.updatedAt)} />
      </dl>

      <div className="mt-4 space-y-3 border-t border-line pt-3">
        <Field label="Status">
          <Select value={t.status} onChange={(e) => update({ status: e.target.value })}>
            {STATUSES.filter(Boolean).map((s) => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}
          </Select>
        </Field>
        <Field label="Priority">
          <Select value={t.priority || 'NORMAL'} onChange={(e) => update({ priority: e.target.value })}>
            {PRIORITIES.filter(Boolean).map((p) => <option key={p} value={p}>{p}</option>)}
          </Select>
        </Field>
        <Field label="Assign to staff (user ID)" hint={data.assignee ? `Currently: ${data.assignee.fullName}` : 'Enter a staff user ID'}>
          <div className="flex gap-2">
            <input className={inputCls('!h-9 text-sm')} type="number" value={assignee} onChange={(e) => setAssignee(e.target.value)} placeholder="e.g. 12" />
            <button onClick={() => assignee && update({ assignedTo: Number(assignee) })} className="btn-primary h-9 shrink-0 !px-3 text-xs">Assign</button>
          </div>
        </Field>
      </div>

      {data.order?.id && (
        <div className="mt-4 border-t border-line pt-3">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted">Customer compensation</h3>
          <p className="mb-2 text-xs text-muted">
            Order <span className="font-mono">{data.order.orderNumber}</span> — issue a partial refund or wallet credit.
          </p>
          <div className="flex gap-2">
            <button type="button" className="btn-secondary flex-1 !py-1.5 text-xs" onClick={() => openComp('GATEWAY')}>
              Partial refund
            </button>
            <button type="button" className="btn-secondary flex-1 !py-1.5 text-xs" onClick={() => openComp('STORE_CREDIT')}>
              Wallet credit
            </button>
          </div>
        </div>
      )}

      {history.length > 0 && (
        <div className="mt-4 border-t border-line pt-3">
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted">Status history</h3>
          <ul className="space-y-1.5">
            {history.map((h) => (
              <li key={h.id} className="text-xs text-ink-soft">
                <span className="font-medium">{h.fromStatus ? `${label(h.fromStatus)} → ` : ''}{label(h.toStatus)}</span>
                <span className="text-muted"> · {h.actorKind === 'STAFF' ? 'staff' : h.actorKind === 'CUSTOMER' ? 'customer' : 'system'} · {formatDateTime(h.createdAt)}</span>
                {h.note && <p className="text-muted">{h.note}</p>}
              </li>
            ))}
          </ul>
        </div>
      )}

      <Modal open={!!compensating} onClose={() => setCompensating(null)}
        title={compensating === 'STORE_CREDIT' ? 'Issue wallet credit' : 'Issue partial refund'}>
        <form onSubmit={submitComp} className="space-y-3">
          <p className="text-xs text-muted">
            {compensating === 'STORE_CREDIT'
              ? 'Credits the customer\'s wallet/store credit immediately (offline settlement — record the payout separately if needed).'
              : 'Refunds the amount to the original payment method via the payment gateway.'}
          </p>
          <Field label="Amount (₹)" required>
            <input type="number" step="0.01" min="0.01" required className={inputCls()}
              value={compForm.amount} onChange={(e) => setCompForm({ ...compForm, amount: e.target.value })} />
          </Field>
          <Field label="Reason" required>
            <input required className={inputCls()} value={compForm.reason}
              onChange={(e) => setCompForm({ ...compForm, reason: e.target.value })} />
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-secondary" onClick={() => setCompensating(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={compBusy}>
              {compBusy ? 'Processing…' : compensating === 'STORE_CREDIT' ? `Credit ${money(compForm.amount || 0)}` : `Refund ${money(compForm.amount || 0)}`}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

function Detail({ k, v }) {
  if (v == null || v === '') return null;
  return (
    <div className="flex justify-between gap-3">
      <dt className="shrink-0 text-muted">{k}</dt>
      <dd className="text-right">{v}</dd>
    </div>
  );
}
