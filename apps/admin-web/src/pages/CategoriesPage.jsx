import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

const EMPTY = { parentId: '', name: '', imageUrl: '', sortOrder: '0', active: true };

export default function CategoriesPage() {
  const { user } = useAuth();
  const canManage = isAllOutlet(user?.roles || []);
  const { toast, error: toastError } = useToast();
  const [tree, setTree] = useState(null);
  const [err, setErr] = useState(null);
  const [editing, setEditing] = useState(null); // null | 'new' | category
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  function load() {
    setErr(null);
    api('/admin/categories', { params: { all: 'true' } }).then(setTree).catch((e) => { setErr(e.message); toastError(e.message); });
  }
  useEffect(load, []); // eslint-disable-line react-hooks/exhaustive-deps

  function openNew(parentId = '') {
    setEditing('new');
    setForm({ ...EMPTY, parentId: parentId ?? '' });
  }
  function openEdit(c) {
    setEditing(c);
    setForm({
      parentId: c.parentId ?? '', name: c.name, imageUrl: c.imageUrl || '',
      sortOrder: String(c.sortOrder ?? 0), active: c.active !== false,
    });
  }

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    const body = {
      parentId: form.parentId === '' ? null : Number(form.parentId),
      name: form.name.trim(),
      imageUrl: form.imageUrl || null,
      sortOrder: Number(form.sortOrder) || 0,
      active: form.active,
    };
    try {
      if (editing === 'new') {
        await api('/admin/categories', { method: 'POST', body });
        toast('Category created');
      } else {
        await api(`/admin/categories/${editing.id}`, { method: 'PUT', body });
        toast('Category saved');
      }
      setEditing(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  async function toggleActive(c) {
    try {
      if (c.active !== false) {
        await api(`/admin/categories/${c.id}`, { method: 'DELETE' });
        toast('Category deactivated');
      } else {
        await api(`/admin/categories/${c.id}`, {
          method: 'PUT',
          body: {
            parentId: c.parentId ?? null,
            name: c.name,
            imageUrl: c.imageUrl || null,
            sortOrder: c.sortOrder ?? 0,
            active: true,
          },
        });
        toast('Category activated');
      }
      load();
    } catch (err) { toastError(err.message); }
  }

  const flat = [];
  (function walk(nodes, depth = 0) {
    (nodes || []).forEach((c) => { flat.push({ ...c, depth }); walk(c.children, depth + 1); });
  })(tree);

  return (
    <div>
      <PageHeader
        title="Categories"
        subtitle="Organise products into main categories and optional sub-categories shown in the store"
        actions={canManage && <button className="btn-primary" onClick={() => openNew()}>New category</button>}
      />
      {err ? <ErrorState message={err} onRetry={load} /> : !tree ? <Skeleton className="h-64" /> : flat.length === 0 ? (
        <EmptyState title="No categories" hint="Create categories to organise the catalogue." action={canManage && <button className="btn-primary" onClick={() => openNew()}>New category</button>} />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[560px] text-sm">
            <thead>
              <tr className="border-b border-line text-left text-xs font-medium text-muted">
                <th className="px-4 py-2.5">Category</th>
                <th className="px-4 py-2.5">Order</th>
                <th className="px-4 py-2.5">Status</th>
                <th className="px-4 py-2.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody>
              {flat.map((c) => {
                const isActive = c.active !== false;
                return (
                  <tr key={c.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                    <td className="px-4 py-2.5" style={{ paddingLeft: `${16 + c.depth * 24}px` }}>
                      {c.depth > 0 && <span className="mr-1.5 text-muted">↳</span>}
                      <span className={`font-medium ${isActive ? '' : 'text-muted line-through'}`}>{c.name}</span>
                      {c.depth > 0 && <span className="ml-2 rounded bg-neutral-soft px-1.5 py-0.5 text-[11px] text-muted">Sub-category</span>}
                    </td>
                    <td className="px-4 py-2.5 text-xs text-muted font-tabular">{c.sortOrder}</td>
                    <td className="px-4 py-2.5">
                      <Badge tone={statusTone(isActive ? 'ACTIVE' : 'INACTIVE')}>{isActive ? 'Active' : 'Inactive'}</Badge>
                    </td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="flex justify-end gap-2">
                        {canManage && c.depth === 0 && (
                          <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openNew(c.id)}>+ Sub-category</button>
                        )}
                        {canManage && <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openEdit(c)}>Edit</button>}
                        {canManage && (
                          <button
                            className={`btn-ghost !px-2 !py-1 text-xs ${isActive ? 'text-danger' : 'text-brand-dark'}`}
                            onClick={() => toggleActive(c)}
                          >
                            {isActive ? 'Deactivate' : 'Activate'}
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </Card>
      )}

      <Modal open={!!editing} onClose={() => setEditing(null)} title={editing === 'new' ? 'New category' : 'Edit category'}>
        <form onSubmit={save} className="space-y-3">
          <Field label="Category name"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
          <Field label="Group under" hint="Keep as Main category for a top-level section, or pick a main category to make this a sub-category">
            <select className={inputCls()} value={form.parentId} onChange={(e) => setForm({ ...form, parentId: e.target.value })}>
              <option value="">Main category (top-level)</option>
              {flat.filter((c) => c.depth === 0 && (editing === 'new' || c.id !== editing?.id)).map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </Field>
          <Field label="Image URL"><input className={inputCls()} value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} /></Field>
          <Field label="Display order"><input type="number" className={inputCls()} value={form.sortOrder} onChange={(e) => setForm({ ...form, sortOrder: e.target.value })} /></Field>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /> Active (visible to customers)
          </label>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" className="btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
