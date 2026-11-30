import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Field, inputCls, Skeleton } from '../components/ui.jsx';
import { formatDateTime } from '../lib/format.js';

const CATEGORIES = ['ORDER', 'PAYMENT', 'DELIVERY', 'PRODUCT', 'OTHER'];

export default function SupportPage() {
  const { isAuthed, ready } = useAuth();
  const [openId, setOpenId] = useState(null);
  if (!isAuthed) {
    return <EmptyState title="Sign in to contact support" action={<Link to="/login?next=/support" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }
  return openId ? <TicketDetail id={openId} onBack={() => setOpenId(null)} /> : <TicketList onOpen={setOpenId} ready={ready} />;
}

function TicketList({ onOpen, ready }) {
  const toast = useToast();
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ category: 'ORDER', subject: '', description: '' });
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/support/tickets', { params: { size: 30 } })
      .then((r) => setItems(r.content || r || []))
      .catch((e) => setError(e));
  }, []);
  useEffect(() => { if (ready) load(); }, [ready, load]);

  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      const res = await api('/support/tickets', { method: 'POST', body: form });
      toast.toast('Ticket created — we\'ll get back to you');
      setShowForm(false); setForm({ category: 'ORDER', subject: '', description: '' });
      load();
      const id = res?.ticket?.id ?? res?.id;
      if (id) onOpen(id);
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  return (
    <div className="mx-auto max-w-2xl">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold">Help & support</h1>
        <button onClick={() => setShowForm(!showForm)} className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">+ New ticket</button>
      </div>

      {showForm && (
        <form onSubmit={submit} className="mt-4 grid gap-4 rounded-md border border-line bg-white p-5 shadow-card">
          <Field label="Category">
            <select className={inputCls} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
              {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </Field>
          <Field label="Subject" required><input required className={inputCls} value={form.subject} onChange={(e) => setForm({ ...form, subject: e.target.value })} /></Field>
          <Field label="Describe the issue" required><textarea required rows={4} className={inputCls} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></Field>
          <button disabled={busy} className="h-11 rounded-md bg-brand font-semibold text-white disabled:opacity-50">{busy ? 'Submitting…' : 'Submit ticket'}</button>
        </form>
      )}

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={load} /></div>}
      {!items && !error && <div className="mt-4 space-y-3">{[0, 1].map((i) => <Skeleton key={i} className="h-16" />)}</div>}
      {items?.length === 0 && !showForm && <EmptyState title="No support tickets" body="Questions about an order? Create a ticket and we'll help." />}

      <ul className="mt-4 space-y-2">
        {(items || []).map((t) => {
          const id = t.id ?? t.ticket?.id;
          const num = t.ticketNumber || t.ticket?.ticketNumber || `#${id}`;
          const subject = t.subject || t.ticket?.subject || '';
          const status = t.status || t.ticket?.status || '';
          return (
            <li key={id}>
              <button onClick={() => onOpen(id)} className="flex w-full items-center justify-between gap-3 rounded-md border border-line bg-white p-4 text-left shadow-card hover:border-brand">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold">{num} — {subject}</p>
                  <p className="mt-0.5 text-xs text-muted">{t.category || ''} · {formatDateTime(t.updatedAt || t.createdAt)}</p>
                </div>
                <span className="shrink-0 rounded-full bg-neutral-soft px-2.5 py-1 text-[11px] font-semibold text-neutral">{(status || '').replace(/_/g, ' ') || 'OPEN'}</span>
              </button>
            </li>
          );
        })}
      </ul>
    </div>
  );
}

function TicketDetail({ id, onBack }) {
  const toast = useToast();
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [reply, setReply] = useState('');
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api(`/support/tickets/${id}`).then(setData).catch((e) => setError(e));
  }, [id]);
  useEffect(load, [load]);

  const send = async (e) => {
    e.preventDefault();
    if (!reply.trim()) return;
    setBusy(true);
    try {
      await api(`/support/tickets/${id}/messages`, { method: 'POST', body: { body: reply.trim() } });
      setReply(''); load();
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  if (error) return <ErrorCard error={error} onRetry={load} />;
  if (!data) return <Skeleton className="h-96" />;

  const t = data.ticket || data;
  const messages = data.messages || t.messages || [];

  return (
    <div className="mx-auto max-w-2xl">
      <button onClick={onBack} className="text-sm font-medium text-brand hover:underline">← All tickets</button>
      <h1 className="mt-2 text-xl font-bold">{t.ticketNumber || `Ticket #${id}`}</h1>
      <p className="mt-0.5 text-sm text-ink-soft">{t.subject}</p>

      <div className="mt-4 rounded-md border border-line bg-white p-5">
        <ul className="space-y-3">
          {messages.map((m) => (
            <li key={m.id} className={`rounded-md px-3 py-2 text-sm ${m.staff || m.senderType === 'STAFF' ? 'ml-8 bg-brand-soft' : 'mr-8 bg-neutral-soft'}`}>
              <p className="whitespace-pre-wrap">{m.body || m.message}</p>
              <p className="mt-1 text-[11px] text-muted">{formatDateTime(m.createdAt)}</p>
            </li>
          ))}
          {messages.length === 0 && <li className="text-sm text-muted">No messages yet.</li>}
        </ul>
        <form onSubmit={send} className="mt-4 flex gap-2">
          <input className={`${inputCls} min-w-0 flex-1`} placeholder="Write a reply…" value={reply} onChange={(e) => setReply(e.target.value)} />
          <button disabled={busy} className="h-11 shrink-0 rounded-md bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">{busy ? '…' : 'Send'}</button>
        </form>
      </div>
    </div>
  );
}
