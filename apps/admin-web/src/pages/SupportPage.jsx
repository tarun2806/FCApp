import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

const STATUSES = ['', 'OPEN', 'IN_PROGRESS', 'WAITING_ON_CUSTOMER', 'RESOLVED', 'CLOSED'];

export default function SupportPage() {
  const { id } = useParams();
  if (id) return <TicketDetail id={id} />;
  return <TicketQueue />;
}

function TicketQueue() {
  const { toast } = useToast();
  const [status, setStatus] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);

  function load(p = page.number, st = status) {
    setErr(null);
    api('/admin/support/tickets', { params: { status: st || undefined, page: p, size: 20 } })
      .then((res) => {
        setData(res.content || []);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => load(0, status), [status]);

  async function setTicketStatus(t, st) {
    try {
      await api(`/admin/support/tickets/${t.id}`, { method: 'PUT', body: { status: st } });
      toast('Ticket updated');
      load();
    } catch (e) { toast(e.message); }
  }

  return (
    <div>
      <PageHeader title="Support tickets" subtitle="Customer issues across all outlets" />
      <div className="mb-4 flex flex-wrap gap-1.5">
        {STATUSES.map((s) => (
          <button key={s || 'all'} onClick={() => setStatus(s)}
            className={`rounded-full px-3 py-1 text-xs font-medium ${status === s ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
            {s ? s.replace(/_/g, ' ') : 'All'}
          </button>
        ))}
      </div>
      {err ? <ErrorState message={err} onRetry={() => load()} /> : !data ? <Skeleton className="h-96" /> : data.length === 0 ? (
        <EmptyState title="No tickets" />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Ticket</th>
                <th className="px-4 py-2.5 font-medium">Subject</th>
                <th className="px-4 py-2.5 font-medium">Category</th>
                <th className="px-4 py-2.5 font-medium">Priority</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium">Updated</th>
              </tr>
            </thead>
            <tbody>
              {data.map((t) => (
                <tr key={t.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5">
                    <Link to={`/support/${t.id}`} className="font-mono text-xs font-medium text-brand hover:underline">{t.ticketNumber}</Link>
                  </td>
                  <td className="px-4 py-2.5 font-medium">{t.subject}</td>
                  <td className="px-4 py-2.5 text-ink-soft">{t.category}</td>
                  <td className="px-4 py-2.5"><Badge tone={t.priority === 'HIGH' || t.priority === 'URGENT' ? 'red' : 'gray'}>{t.priority}</Badge></td>
                  <td className="px-4 py-2.5">
                    <select className={inputCls('!w-auto !py-1 text-xs')} value={t.status}
                      onChange={(e) => setTicketStatus(t, e.target.value)}>
                      {STATUSES.filter(Boolean).map((s) => <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>)}
                    </select>
                  </td>
                  <td className="px-4 py-2.5 text-xs text-muted">{formatDateTime(t.updatedAt || t.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page.number} totalPages={page.totalPages} onPage={(p) => load(p)} />
        </Card>
      )}
    </div>
  );
}

function TicketDetail({ id }) {
  const { toast, error: toastError } = useToast();
  const [ticket, setTicket] = useState(null);
  const [err, setErr] = useState(null);
  const [reply, setReply] = useState('');
  const [busy, setBusy] = useState(false);

  function load() {
    setErr(null);
    api(`/admin/support/tickets/${id}`).then(setTicket).catch((e) => setErr(e.message));
  }
  useEffect(load, [id]); // eslint-disable-line react-hooks/exhaustive-deps

  async function send(e) {
    e.preventDefault();
    if (!reply.trim()) return;
    setBusy(true);
    try {
      await api(`/admin/support/tickets/${id}/messages`, { method: 'POST', body: { body: reply.trim() } });
      setReply('');
      toast('Reply sent');
      load();
    } catch (e2) { toastError(e2.message); } finally { setBusy(false); }
  }

  if (err) return <ErrorState message={err} onRetry={load} />;
  if (!ticket) return <Skeleton className="h-96" />;

  const t = ticket.ticket || ticket;
  const messages = ticket.messages || [];

  return (
    <div>
      <PageHeader
        title={t.ticketNumber || `Ticket #${id}`}
        subtitle={t.subject || ''}
        actions={<Badge tone={statusTone(t.status)}>{(t.status || '').replace(/_/g, ' ')}</Badge>}
      />
      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="p-4 lg:col-span-2">
          <h2 className="mb-3 text-sm font-semibold">Conversation</h2>
          {messages.length === 0 ? <p className="text-sm text-muted">No messages.</p> : (
            <ul className="space-y-2">
              {messages.map((m) => (
                <li key={m.id} className={`rounded-md px-3 py-2 text-sm ${m.staff ? 'ml-8 bg-brand-soft' : 'mr-8 bg-neutral-soft'}`}>
                  <div className="mb-0.5 text-xs text-muted">{m.staff ? 'staff' : 'customer'} · {formatDateTime(m.createdAt)}</div>
                  <div className="whitespace-pre-wrap">{m.body}</div>
                </li>
              ))}
            </ul>
          )}
          <form onSubmit={send} className="mt-4 flex gap-2">
            <input className={`${inputCls()} min-w-0 flex-1`} placeholder="Write a reply…" value={reply} onChange={(e) => setReply(e.target.value)} />
            <button className="btn-primary" disabled={busy}>{busy ? '…' : 'Send'}</button>
          </form>
        </Card>
        <Card className="p-4">
          <h2 className="mb-3 text-sm font-semibold">Details</h2>
          <dl className="space-y-1.5 text-sm">
            <Detail k="Category" v={t.category} />
            <Detail k="Priority" v={t.priority} />
            <Detail k="Order" v={t.orderId ? `#${t.orderId}` : null} />
            <Detail k="Created" v={formatDateTime(t.createdAt)} />
          </dl>
        </Card>
      </div>
    </div>
  );
}

function Detail({ k, v }) {
  if (v == null || v === '') return null;
  return (
    <div className="flex justify-between gap-3">
      <dt className="text-muted">{k}</dt>
      <dd className="text-right">{v}</dd>
    </div>
  );
}
