import { useMemo, useState } from 'react';
import { Plus, Search, Edit3, Trash2, Download } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import { useApi } from '../lib/useApi';
import { driversApi } from '../api/drivers';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { can } from '../lib/roles';
import { exportToCsv } from '../lib/exportCsv';
import { toneFor, statusLabel } from '../lib/statusTone';
import { daysUntil } from '../lib/format';

const STATUSES = ['AVAILABLE', 'ON_TRIP', 'OFF_DUTY', 'SUSPENDED'];

const emptyForm = {
  name: '',
  licenseNumber: '',
  licenseCategory: 'HGV',
  licenseExpiryDate: '',
  contactNumber: '',
  safetyScore: '90',
  allowedVehicleTypes: 'LCV,MCV,HGV',
  maxDailyDistanceKm: '700',
  restrictions: '',
  accountEmail: '',
  status: 'AVAILABLE',
};

function barColor(score) {
  if (score >= 80) return 'var(--green)';
  if (score >= 60) return 'var(--amber)';
  return 'var(--red)';
}

export default function Drivers() {
  const { user } = useAuth();
  const canManage = can(user?.role, 'manageDrivers');
  const canDelete = can(user?.role, 'deleteDrivers');
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => driversApi.list(), []);
  const [filter, setFilter] = useState('ALL');
  const [query, setQuery] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const rows = useMemo(() => {
    let list = data || [];
    if (filter !== 'ALL') list = list.filter((d) => d.status === filter);
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      list = list.filter(
        (d) =>
          d.name?.toLowerCase().includes(q) ||
          d.licenseNumber?.toLowerCase().includes(q) ||
          d.licenseCategory?.toLowerCase().includes(q)
      );
    }
    return list;
  }, [data, filter, query]);

  function openCreate() {
    setEditingId(null);
    setForm(emptyForm);
    setErrors({});
    setShowForm(true);
  }

  function openEdit(d) {
    setEditingId(d.driverId);
    setForm({
      name: d.name || '',
      licenseNumber: d.licenseNumber || '',
      licenseCategory: d.licenseCategory || 'HGV',
      licenseExpiryDate: d.licenseExpiryDate || '',
      contactNumber: d.contactNumber || '',
      safetyScore: String(d.safetyScore ?? 85),
      allowedVehicleTypes: d.allowedVehicleTypes || '',
      maxDailyDistanceKm: d.maxDailyDistanceKm != null ? String(d.maxDailyDistanceKm) : '',
      restrictions: d.restrictions || '',
      accountEmail: d.accountEmail || '',
      status: d.status || 'AVAILABLE',
    });
    setErrors({});
    setShowForm(true);
  }

  function updateField(name, value) {
    setForm((f) => ({ ...f, [name]: value }));
  }

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    const payload = {
      name: form.name,
      licenseNumber: form.licenseNumber,
      licenseCategory: form.licenseCategory,
      licenseExpiryDate: form.licenseExpiryDate,
      contactNumber: form.contactNumber,
      safetyScore: Number(form.safetyScore),
      allowedVehicleTypes: form.allowedVehicleTypes || null,
      maxDailyDistanceKm: form.maxDailyDistanceKm ? Number(form.maxDailyDistanceKm) : null,
      restrictions: form.restrictions || null,
      accountEmail: form.accountEmail?.trim() || null,
      status: form.status,
    };

    try {
      if (editingId) {
        await driversApi.update(editingId, payload);
        toast.success('Driver updated.');
      } else {
        await driversApi.create(payload);
        toast.success('Driver added.');
      }
      setShowForm(false);
      setForm(emptyForm);
      reload();
    } catch (err) {
      setErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not save driver');
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await driversApi.remove(deleteTarget.driverId);
      toast.info(`Removed driver ${deleteTarget.name}.`);
      setDeleteTarget(null);
      reload();
    } catch (err) {
      toast.error(err.message || 'Could not delete driver');
    } finally {
      setDeleting(false);
    }
  }

  function handleExportCsv() {
    exportToCsv(
      'transitops-drivers.csv',
      ['Name', 'License Number', 'Category', 'Expiry Date', 'Contact', 'Safety Score', 'Allowed Types', 'Max Daily km', 'Status'],
      rows.map((d) => [
        d.name, d.licenseNumber, d.licenseCategory, d.licenseExpiryDate,
        d.contactNumber, d.safetyScore, d.allowedVehicleTypes || 'All', d.maxDailyDistanceKm ?? '', d.status,
      ])
    );
    toast.success(`Exported ${rows.length} drivers to CSV.`);
  }

  return (
    <section>
      <Topbar
        eyebrow="Crew & Compliance"
        title={user?.role === 'SAFETY_OFFICER' ? 'Driver Compliance' : 'Drivers'}
        desc="Licences, vehicle certifications, safety scores and duty status"
        actions={
          <>
            <button type="button" className="btn" onClick={handleExportCsv} disabled={rows.length === 0}>
              <Download size={14} /> Export CSV
            </button>
            {canManage && (
              <button type="button" className="btn amber" onClick={openCreate}>
                <Plus size={14} /> Add driver
              </button>
            )}
          </>
        }
      />

      <div className="panel">
        <div className="toolbar">
          <div className="tab-pill">
            <button type="button" className={filter === 'ALL' ? 'on' : ''} onClick={() => setFilter('ALL')}>All</button>
            {STATUSES.map((s) => (
              <button type="button" key={s} className={filter === s ? 'on' : ''} onClick={() => setFilter(s)}>
                {statusLabel(s)}
              </button>
            ))}
          </div>
          <div className="search-wrap">
            <Search size={15} />
            <input className="search" placeholder="Search driver or license…" value={query} onChange={(e) => setQuery(e.target.value)} />
          </div>
        </div>
        <div className="panel-body">
          <DataFrame
            loading={loading}
            error={error}
            onRetry={reload}
            isEmpty={rows.length === 0}
            emptyLabel="No drivers match current filters."
          >
            <table>
              <thead>
                <tr>
                  <th>Driver</th>
                  <th>Licence</th>
                  <th>Expiry</th>
                  <th>Certifications</th>
                  <th>Safety score</th>
                  <th>Status</th>
                  {canManage && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {rows.map((d) => {
                  const dLeft = daysUntil(d.licenseExpiryDate);
                  return (
                    <tr key={d.driverId}>
                      <td>
                        <span className="row-name">{d.name}</span>
                        <div className="row-sub">{d.contactNumber}</div>
                      </td>
                      <td className="mono">{d.licenseCategory} · {d.licenseNumber}</td>
                      <td>
                        {dLeft !== null && dLeft < 0 ? (
                          <Chip tone="red">Expired ({d.licenseExpiryDate})</Chip>
                        ) : dLeft !== null && dLeft <= 30 ? (
                          <Chip tone={dLeft <= 14 ? 'red' : 'amber'}>{dLeft} days left</Chip>
                        ) : (
                          d.licenseExpiryDate
                        )}
                      </td>
                      <td>
                        <span className="mono">{d.allowedVehicleTypes || 'All types'}</span>
                        {d.maxDailyDistanceKm && <div className="row-sub">Max {d.maxDailyDistanceKm} km/day</div>}
                        {d.restrictions && <div className="row-sub" style={{ color: 'var(--amber-ink)' }}>{d.restrictions}</div>}
                      </td>
                      <td>
                        <span className="bar-track">
                          <span className="bar-fill" style={{ width: `${d.safetyScore}%`, background: barColor(d.safetyScore) }} />
                        </span>
                        {d.safetyScore}
                      </td>
                      <td><Chip tone={toneFor(d.status)}>{statusLabel(d.status)}</Chip></td>
                      {canManage && (
                        <td>
                          <div style={{ display: 'flex', gap: 6 }}>
                            <button type="button" className="btn sm" onClick={() => openEdit(d)}><Edit3 size={12} /> Edit</button>
                            {canDelete && (
                              <button type="button" className="btn sm ghost" onClick={() => setDeleteTarget(d)} title="Delete driver"><Trash2 size={13} /></button>
                            )}
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </DataFrame>
        </div>
      </div>

      {showForm && (
        <Modal
          title={editingId ? 'Edit driver' : 'Add driver'}
          onClose={() => setShowForm(false)}
          wide
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="driver-form" disabled={saving}>
                {saving ? 'Saving…' : editingId ? 'Save changes' : 'Add driver'}
              </button>
            </>
          }
        >
          <form id="driver-form" onSubmit={submit} style={{ display: 'contents' }}>
            {errors._general && <div className="field-error">{errors._general}</div>}
            <div className="form-grid">
              <Field label="Name" error={errors.name}>
                <input required value={form.name} onChange={(e) => updateField('name', e.target.value)} />
              </Field>
              <Field label="License number" error={errors.licenseNumber}>
                <input required value={form.licenseNumber} onChange={(e) => updateField('licenseNumber', e.target.value)} />
              </Field>
              <Field label="License category" error={errors.licenseCategory}>
                <input required value={form.licenseCategory} onChange={(e) => updateField('licenseCategory', e.target.value)} placeholder="HGV / LCV" />
              </Field>
              <Field label="License expiry date" error={errors.licenseExpiryDate}>
                <input required type="date" value={form.licenseExpiryDate} onChange={(e) => updateField('licenseExpiryDate', e.target.value)} />
              </Field>
              <Field label="Contact number" error={errors.contactNumber}>
                <input required value={form.contactNumber} onChange={(e) => updateField('contactNumber', e.target.value)} placeholder="10-digit mobile" />
              </Field>
              <Field label="Safety score (0–100)" error={errors.safetyScore}>
                <input required type="number" min="0" max="100" value={form.safetyScore} onChange={(e) => updateField('safetyScore', e.target.value)} />
              </Field>
              <Field label="Allowed vehicle types">
                <input value={form.allowedVehicleTypes} onChange={(e) => updateField('allowedVehicleTypes', e.target.value)} placeholder="LCV,MCV,HGV" />
              </Field>
              <Field label="Max daily distance (km)">
                <input type="number" min="50" step="10" value={form.maxDailyDistanceKm} onChange={(e) => updateField('maxDailyDistanceKm', e.target.value)} />
              </Field>
              <Field label="Restrictions">
                <input value={form.restrictions} onChange={(e) => updateField('restrictions', e.target.value)} placeholder="Optional notes" />
              </Field>
              <Field label="Linked account email (for Driver Portal)">
                <input type="email" value={form.accountEmail} onChange={(e) => updateField('accountEmail', e.target.value)} placeholder="driver@transitops.io" />
              </Field>
              {editingId && (
                <Field label="Status">
                  <select value={form.status} onChange={(e) => updateField('status', e.target.value)}>
                    {STATUSES.map((s) => <option key={s} value={s}>{statusLabel(s)}</option>)}
                  </select>
                </Field>
              )}
            </div>
          </form>
        </Modal>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete Driver?"
        message={`Remove ${deleteTarget?.name} from the driver roster?`}
        confirmLabel="Delete Driver"
        confirmTone="red"
        busy={deleting}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </section>
  );
}
