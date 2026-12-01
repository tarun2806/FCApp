import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { Badge, Card, EmptyState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

const EMPTY = { parentId: '', name: '', imageUrl: '', sortOrder: '0', active: true };

export default function CategoriesPage() {
  const { user } = useAuth();
  const canManage = isAllOutlet(user?.roles || []);
  const { toast, error: toastError } = useToast();
  const [tree, setTree] = useState(null);
  const [editing, setEditing] = useState(null); // null | 'new' | category
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  function load() {
    api('/admin/categories', { params: { all: 'true' } }).then(setTree).catch((e) => toastError(e.message));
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
      sortOrder: String(c.sortOrder ?? 0), active: true,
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
      ...(editing === 'new' ? { active: form.active } : {}),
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

  async function remove(c) {
    try {
      await api(`/admin/categories/${c.id}`, { method: 'DELETE' });
      toast('Category deactivated');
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
        subtitle="Catalogue grouping shown to customers"
        actions={canManage && <button className="btn-primary" onClick={() => openNew()}>New category</button>}
      />
      {!tree ? <Skeleton className="h-64" /> : flat.length === 0 ? (
        <EmptyState title="No categories" hint="Create categories to organise the catalogue." />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[560px] text-sm">
            <tbody>
              {flat.map((c) => (
                <tr key={c.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5" style={{ paddingLeft: `${16 + c.depth * 24}px` }}>
                    <span className="font-medium">{c.name}</span>
                    <span className="ml-2 font-mono text-xs text-muted">/{c.slug}</span>
                  </td>
                  <td className="px-4 py-2.5 text-xs text-muted">order {c.sortOrder}</td>
                  <td className="px-4 py-2.5 text-right">
                    <div className="flex justify-end gap-2">
                      {canManage && <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openNew(c.id)}>+ child</button>}
                      {canManage && <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openEdit(c)}>Edit</button>}
                      {canManage && <button className="btn-ghost !px-2 !py-1 text-xs text-danger" onClick={() => remove(c)}>Deactivate</button>}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      <Modal open={!!editing} onClose={() => setEditing(null)} title={editing === 'new' ? 'New category' : 'Edit category'}>
        <form onSubmit={save} className="space-y-3">
          <Field label="Name"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
          <Field label="Parent">
            <select className={inputCls()} value={form.parentId} onChange={(e) => setForm({ ...form, parentId: e.target.value })}>
              <option value="">Top level</option>
              {flat.filter((c) => editing !== 'new' || c.id !== editing?.id).map((c) => (
                <option key={c.id} value={c.id}>{'— '.repeat(c.depth)}{c.name}</option>
              ))}
            </select>
          </Field>
          <Field label="Image URL"><input className={inputCls()} value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} /></Field>
          <Field label="Sort order"><input type="number" className={inputCls()} value={form.sortOrder} onChange={(e) => setForm({ ...form, sortOrder: e.target.value })} /></Field>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /> Active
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
