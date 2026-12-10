import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

const STATUSES = ['', 'PENDING', 'IN_REVIEW', 'ACCEPTED', 'REJECTED'];
const CAT_LABEL = { VEGETABLES: 'Vegetables', FRUITS: 'Fruits', FLOWERS: 'Flowers', SPROUTS: 'Sprouts', MASALA_ITEMS: 'Masala', OTHER: 'Other' };

export default function SuggestionsPage() {
  const { toast, error: toastError } = useToast();
  const [status, setStatus] = useState('');
  const [pageNum, setPageNum] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [note, setNote] = useState({});

  function load(p = pageNum) {
    setErr(null);
    api('/admin/product-suggestions', { params: { page: p, size: 20, ...(status ? { status } : {}) } })
      .then((res) => {
        setData(res.content || []);
        setPageNum(res.page?.number ?? p);
        setTotalPages(res.page?.totalPages ?? 1);
      })
      .catch((e) => setErr(e.message));
  }
  // Reload from the first page whenever the status filter changes.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { setPageNum(0); load(0); }, [status]);

  async function review(s, st) {
    try {
      await api(`/admin/product-suggestions/${s.id}/review`, {
        method: 'POST', body: { status: st, adminNote: note[s.id] || null },
      });
      toast(`Marked ${st.toLowerCase()}`);
      load(pageNum);
    } catch (e) { toastError(e.message); }
  }

  return (
    <div>
      <PageHeader title="Product suggestions" subtitle="Customer-submitted catalogue requests — review before adding" />
      <div className="mb-4 flex flex-wrap gap-1.5">
        {STATUSES.map((s) => (
          <button key={s || 'all'} onClick={() => setStatus(s)}
            className={`rounded-full px-3 py-1 text-xs font-medium ${status === s ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
            {s ? s.replace(/_/g, ' ') : 'All'}
          </button>
        ))}
      </div>
      {err ? <ErrorState message={err} onRetry={() => load()} /> : !data ? <Skeleton className="h-96" /> : data.length === 0 ? (
        <EmptyState title="No suggestions" />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line text-left text-xs uppercase text-muted">
                <th className="px-4 py-3">Product</th><th className="px-4 py-3">Category</th>
                <th className="px-4 py-3">Details</th><th className="px-4 py-3">Submitted</th>
                <th className="px-4 py-3">Status</th><th className="px-4 py-3">Review</th>
              </tr>
            </thead>
            <tbody>
              {data.map((s) => (
                <tr key={s.id} className="border-b border-line last:border-0">
                  <td className="px-4 py-3 font-medium">{s.productName}</td>
                  <td className="px-4 py-3">{CAT_LABEL[s.category] || s.category}</td>
                  <td className="max-w-[220px] px-4 py-3 text-muted">
                    {[s.brand, s.description].filter(Boolean).join(' — ') || '—'}
                    {s.adminNote && <p className="mt-1 text-xs italic">Note: {s.adminNote}</p>}
                  </td>
                  <td className="px-4 py-3 text-xs text-muted">{formatDateTime(s.createdAt)}</td>
                  <td className="px-4 py-3"><Badge tone={statusTone(s.status)}>{s.status.replace(/_/g, ' ')}</Badge></td>
                  <td className="px-4 py-3">
                    <div className="flex flex-col gap-1.5">
                      <input placeholder="Note (optional)" value={note[s.id] || ''}
                        onChange={(e) => setNote({ ...note, [s.id]: e.target.value })}
                        className="h-8 w-36 rounded border border-line px-2 text-xs" />
                      <div className="flex gap-1">
                        {['IN_REVIEW', 'ACCEPTED', 'REJECTED'].map((st) => (
                          <button key={st} onClick={() => review(s, st)}
                            className="rounded bg-brand-soft px-2 py-1 text-[11px] font-semibold text-brand-dark hover:bg-brand hover:text-white">
                            {st === 'IN_REVIEW' ? 'Review' : st[0] + st.slice(1).toLowerCase()}
                          </button>
                        ))}
                      </div>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      {data && data.length > 0 && (
        <div className="mt-4"><Pagination page={pageNum} totalPages={totalPages} onPage={(n) => load(n)} /></div>
      )}
    </div>
  );
}
