import { useState } from 'react';
import { UserPlus, Edit3, Trash2 } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import { useApi } from '../lib/useApi';
import { usersApi, rolesApi } from '../api/users';
import { useToast } from '../context/ToastContext';
import { statusLabel } from '../lib/statusTone';

const emptyForm = { name: '', email: '', password: '', roleId: '', enabled: true };

export default function Users() {
  const toast = useToast();
  const users = useApi(() => usersApi.list(), []);
  const roles = useApi(() => rolesApi.list(), []);
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  function openInvite() {
    setEditingId(null);
    setForm(emptyForm);
    setErrors({});
    setShowForm(true);
  }

  function openEdit(u) {
    setEditingId(u.userId);
    setForm({
      name: u.name || '',
      email: u.email || '',
      password: '',
      roleId: u.role?.roleId ? String(u.role.roleId) : '',
      enabled: Boolean(u.enabled),
    });
    setErrors({});
    setShowForm(true);
  }

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    const payload = {
      name: form.name,
      email: form.email,
      enabled: form.enabled,
      role: { roleId: Number(form.roleId) },
    };
    if (form.password) payload.password = form.password;

    try {
      if (editingId) {
        await usersApi.update(editingId, payload);
        toast.success('User updated.');
      } else {
        await usersApi.create(payload);
        toast.success('User invited.');
      }
      setShowForm(false);
      setForm(emptyForm);
      users.reload();
    } catch (err) {
      setErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not save user');
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await usersApi.remove(deleteTarget.userId);
      toast.info(`Deleted user ${deleteTarget.email}.`);
      setDeleteTarget(null);
      users.reload();
    } catch (err) {
      toast.error(err.message || 'Could not delete user');
    } finally {
      setDeleting(false);
    }
  }

  return (
    <section>
      <Topbar
        eyebrow="Administration"
        title="Users &amp; Roles"
        desc="Role-based access control across the platform (Admin only)"
        actions={
          <button type="button" className="btn amber" onClick={openInvite}>
            <UserPlus size={14} /> Invite user
          </button>
        }
      />
      <div className="panel">
        <div className="panel-body">
          <DataFrame
            loading={users.loading}
            error={users.error}
            onRetry={users.reload}
            isEmpty={(users.data || []).length === 0}
            emptyLabel="No users yet."
          >
            <table>
              <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {(users.data || []).map((u) => (
                  <tr key={u.userId}>
                    <td className="row-name">{u.name}</td>
                    <td className="mono">{u.email}</td>
                    <td><Chip tone="grey">{u.role?.name ? statusLabel(u.role.name) : '—'}</Chip></td>
                    <td><Chip tone={u.enabled ? 'green' : 'red'}>{u.enabled ? 'Active' : 'Disabled'}</Chip></td>
                    <td>
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button type="button" className="btn sm" onClick={() => openEdit(u)}><Edit3 size={12} /> Edit</button>
                        <button type="button" className="btn sm ghost" onClick={() => setDeleteTarget(u)} title="Delete user"><Trash2 size={13} /></button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </DataFrame>
        </div>
      </div>
      <p className="note">Roles map to RoleName in the backend — Admin, Fleet Manager, Driver, Safety Officer, Financial Analyst.</p>

      {showForm && (
        <Modal
          title={editingId ? 'Edit user' : 'Invite user'}
          onClose={() => setShowForm(false)}
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="user-form" disabled={saving}>
                {saving ? 'Saving…' : editingId ? 'Save changes' : 'Invite user'}
              </button>
            </>
          }
        >
          <form id="user-form" onSubmit={submit} style={{ display: 'contents' }}>
            {errors._general && <div className="field-error">{errors._general}</div>}
            <Field label="Name" error={errors.name}>
              <input required value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} />
            </Field>
            <Field label="Email" error={errors.email}>
              <input required type="email" value={form.email} onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))} />
            </Field>
            <Field label={editingId ? 'New password (leave blank to keep)' : 'Temporary password'} error={errors.password}>
              <input required={!editingId} type="password" value={form.password} onChange={(e) => setForm((f) => ({ ...f, password: e.target.value }))} />
            </Field>
            <Field label="Role" error={errors.role}>
              <select required value={form.roleId} onChange={(e) => setForm((f) => ({ ...f, roleId: e.target.value }))}>
                <option value="">Select role…</option>
                {(roles.data || []).map((r) => (
                  <option key={r.roleId} value={r.roleId}>{statusLabel(r.name)}</option>
                ))}
              </select>
            </Field>
            {editingId && (
              <Field label="Account status">
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, textTransform: 'none', fontSize: 13 }}>
                  <input type="checkbox" style={{ width: 'auto' }} checked={form.enabled} onChange={(e) => setForm((f) => ({ ...f, enabled: e.target.checked }))} />
                  Enabled
                </label>
              </Field>
            )}
          </form>
        </Modal>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete User?"
        message={`Remove ${deleteTarget?.email}?`}
        confirmLabel="Delete User"
        confirmTone="red"
        busy={deleting}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </section>
  );
}
