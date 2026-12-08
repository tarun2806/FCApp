import { useEffect, useRef, useState } from 'react';

import { api, getAccessToken } from '../lib/api.js';
import { API_BASE_URL } from '../constants/config.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

export default function ImportsPage() {
  const { stores, storeId } = useAuth();
  const { toast, error: toastError } = useToast();
  const fileRef = useRef(null);
  const [history, setHistory] = useState(null);
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [mode, setMode] = useState('CREATE_ONLY');
  const [scopeStore, setScopeStore] = useState(storeId);
  const [busy, setBusy] = useState(false);
  const [preview, setPreview] = useState(null); // { import, rows }
  const [result, setResult] = useState(null);
  const [err, setErr] = useState(null);

  function load(p = page.number) {
    api('/admin/imports', { params: { page: p, size: 20 } })
      .then((res) => {
        setHistory(res.content || []);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => load(0), []);

  async function downloadTemplate() {
    const res = await fetch(`${API_BASE_URL}/admin/imports/template`, {
      headers: { Authorization: `Bearer ${getAccessToken()}` }, credentials: 'include',
    });
    if (!res.ok) { toastError('Template download failed'); return; }
    const blob = await res.blob();
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'product-import-template.csv';
    a.click();
    URL.revokeObjectURL(a.href);
  }

  async function upload(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    setBusy(true);
    setErr(null);
    try {
      const fd = new FormData();
      fd.append('file', file);
      fd.append('mode', mode);
      if (scopeStore) fd.append('storeId', String(scopeStore));
      const imp = await apiUpload('/admin/imports', fd);
      const pv = await api(`/admin/imports/${imp.id}`);
      setPreview({ import: imp, ...pv });
      setResult(null);
    } catch (err2) { toastError(err2.message); } finally {
      setBusy(false);
      e.target.value = '';
    }
  }

  async function apply(confirm) {
    if (!preview) return;
    setBusy(true);
    try {
      const res = await api(`/admin/imports/${preview.id}/apply`, {
        method: 'POST', body: { mode: preview.import?.mode || mode, confirm },
      });
      setResult(res);
      setPreview(null);
      toast(`Import applied: ${res.applied} rows`);
      load();
    } catch (err2) { toastError(err2.message); } finally { setBusy(false); }
  }

  async function openPreview(imp) {
    try {
      const pv = await api(`/admin/imports/${imp.id}`);
      setPreview({ import: imp, ...pv });
      setResult(null);
    } catch (e) { toastError(e.message); }
  }

  return (
    <div>
      <PageHeader
        title="Bulk import"
        subtitle="CSV product import — upload, validate, apply"
        actions={<button className="btn-secondary" onClick={downloadTemplate}>Download template</button>}
      />

      <Card className="mb-4 p-4">
        <div className="flex flex-wrap items-end gap-3">
          <Field label="Mode">
            <select className={inputCls('!w-full sm:!w-56')} value={mode} onChange={(e) => setMode(e.target.value)}>
              <option value="CREATE_ONLY">Create only (skip existing SKUs)</option>
              <option value="UPDATE_EXISTING">Update existing SKUs</option>
            </select>
          </Field>
          <Field label="Stock outlet (optional)" hint="Defaults to your current outlet context; 'None' imports catalogue data only.">
            <select className={inputCls('!w-full sm:!w-56')} value={scopeStore ?? ''} onChange={(e) => setScopeStore(e.target.value ? Number(e.target.value) : null)}>
              <option value="">None (catalogue only)</option>
              {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </Field>
          <div>
            <input ref={fileRef} type="file" accept=".csv,text/csv" className="hidden" onChange={upload} />
            <button className="btn-primary" disabled={busy} onClick={() => fileRef.current?.click()}>
              {busy ? 'Uploading…' : 'Upload CSV'}
            </button>
          </div>
        </div>
        <p className="mt-2 text-xs text-muted">Columns: sku, name, categorySlug, baseUnit, description, price, stock (optional — requires outlet scope; sets opening stock). With an outlet selected, imported products are offered, priced and stocked so they appear on the storefront. Validation runs on upload; nothing is written until you apply.</p>
      </Card>

      {result && (
        <Card className="mb-4 border-success p-4">
          <p className="text-sm font-medium text-success">Import complete — {result.applied} applied, {result.failed} failed.</p>
          {(result.failures || []).slice(0, 10).map((f, i) => <p key={i} className="mt-1 text-xs text-danger">{f}</p>)}
        </Card>
      )}

      {preview && (
        <Card className="mb-4 overflow-x-auto p-4">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-semibold">Preview — {preview.fileName}</h2>
              <p className="text-xs text-muted">{preview.successRows} valid · {preview.failedRows} with errors · mode {mode}</p>
            </div>
            <div className="flex gap-2">
              <button className="btn-secondary" onClick={() => setPreview(null)}>Discard</button>
              <button className="btn-primary" disabled={busy || preview.failedRows === preview.totalRows}
                onClick={() => apply(mode === 'UPDATE_EXISTING')}>
                {busy ? 'Applying…' : mode === 'UPDATE_EXISTING' ? 'Apply (updates existing)' : 'Apply import'}
              </button>
            </div>
          </div>
          <table className="w-full min-w-[640px] text-xs">
            <thead>
              <tr className="border-b border-line text-left text-muted">
                <th className="py-1.5 pr-3">Row</th><th className="py-1.5 pr-3">SKU</th><th className="py-1.5 pr-3">Name</th>
                <th className="py-1.5 pr-3">Category</th><th className="py-1.5 pr-3">Unit</th><th className="py-1.5 pr-3">Price</th>
                <th className="py-1.5">Status</th>
              </tr>
            </thead>
            <tbody>
              {(preview.rows || []).slice(0, 100).map((r) => (
                <tr key={r.row} className="border-b border-line last:border-0">
                  <td className="py-1.5 pr-3 font-tabular">{r.row}</td>
                  <td className="py-1.5 pr-3 font-mono">{r.sku}</td>
                  <td className="py-1.5 pr-3">{r.name}</td>
                  <td className="py-1.5 pr-3">{r.categorySlug}</td>
                  <td className="py-1.5 pr-3">{r.baseUnit}</td>
                  <td className="py-1.5 pr-3 font-tabular">{r.price}</td>
                  <td className="py-1.5">{r.error ? <Badge tone="red">{r.error}</Badge> : <Badge tone="green">OK</Badge>}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {(preview.rows || []).length > 100 && <p className="mt-2 text-xs text-muted">Showing first 100 of {preview.rows.length} rows.</p>}
        </Card>
      )}

      <h2 className="mb-2 text-sm font-semibold">Import history</h2>
      {err ? <ErrorState message={err} onRetry={load} /> : !history ? <Skeleton className="h-64" /> : history.length === 0 ? (
        <EmptyState title="No imports yet" />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">File</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium text-right">Rows</th>
                <th className="px-4 py-2.5 font-medium text-right">OK / failed</th>
                <th className="px-4 py-2.5 font-medium">Uploaded</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {history.map((imp) => (
                <tr key={imp.id} className="border-b border-line last:border-0">
                  <td className="px-4 py-2.5 font-medium">{imp.fileName}</td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(imp.status)}>{imp.status}</Badge></td>
                  <td className="px-4 py-2.5 text-right font-tabular">{imp.totalRows ?? '—'}</td>
                  <td className="px-4 py-2.5 text-right font-tabular">{imp.successRows ?? 0} / {imp.failedRows ?? 0}</td>
                  <td className="px-4 py-2.5 text-ink-soft">{formatDateTime(imp.createdAt)}</td>
                  <td className="px-4 py-2.5 text-right">
                    <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openPreview(imp)}>Preview</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page.number} totalPages={page.totalPages} onPage={load} />
        </Card>
      )}
    </div>
  );
}

async function apiUpload(path, formData) {
  const res = await fetch(`${API_BASE_URL}${path}`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${getAccessToken()}` },
    credentials: 'include',
    body: formData,
  });
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.message || `HTTP ${res.status}`);
  return data;
}
