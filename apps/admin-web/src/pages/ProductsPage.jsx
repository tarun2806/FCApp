import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api, downloadAdminCsv } from '../lib/api.js';
import { Badge, Card, EmptyState, ErrorState, inputCls, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

export default function ProductsPage() {
  const [q, setQ] = useState('');
  const [qInput, setQInput] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);

  function load(p = page.number, query = q) {
    setErr(null);
    api('/admin/products', { params: { q: query || undefined, page: p, size: 20, sort: 'name,asc' } })
      .then((res) => {
        // Spring PagedModel: { content: [...], page: { number, totalPages, totalElements } }
        const content = res.content || res;
        setData(content);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { load(0, ''); setQ(''); }, []);

  return (
    <div>
      <PageHeader
        title="Products"
        subtitle="Central catalogue — shared across outlets"
        actions={(
          <form className="flex w-full flex-wrap gap-2 sm:w-auto" onSubmit={(e) => { e.preventDefault(); setQ(qInput.trim()); load(0, qInput.trim()); }}>
            <input className={inputCls('!w-full sm:!w-56')} placeholder="Search name or SKU" value={qInput} onChange={(e) => setQInput(e.target.value)} />
            <button className="btn-secondary" type="submit">Search</button>
            <button type="button" className="btn-secondary" onClick={() => downloadAdminCsv('/admin/exports/products.csv', 'products.csv').catch((e) => setErr(e.message))}>Export CSV</button>
            <Link to="/imports" className="btn-secondary">Bulk import</Link>
            <Link to="/products/new" className="btn-primary">New product</Link>
          </form>
        )}
      />
      {err ? <ErrorState message={err} onRetry={() => load()} /> : !data ? <Skeleton className="h-96" /> : data.length === 0 ? (
        <EmptyState title="No products" hint="Create a product or run a bulk import." action={<div className="flex gap-2"><Link to="/imports" className="btn-secondary">Bulk import</Link><Link to="/products/new" className="btn-primary">New product</Link></div>} />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">SKU</th>
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Base unit</th>
                <th className="px-4 py-2.5 font-medium">Stock tracking</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
              </tr>
            </thead>
            <tbody>
              {data.map((p) => (
                <tr key={p.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5 font-mono text-xs">{p.sku}</td>
                  <td className="px-4 py-2.5">
                    <Link to={`/products/${p.id}`} className="font-medium text-brand hover:underline">{p.name}</Link>
                    {p.featured && <Badge tone="amber">featured</Badge>}
                  </td>
                  <td className="px-4 py-2.5">{p.customUnitLabel || p.baseUnit}</td>
                  <td className="px-4 py-2.5 text-ink-soft">{p.trackByVariant ? 'Per variant' : 'Shared pool'}</td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(p.active ? 'ACTIVE' : 'INACTIVE')}>{p.active ? 'Active' : 'Inactive'}</Badge></td>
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
