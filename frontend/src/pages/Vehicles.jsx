import { useMemo, useState } from 'react';
import { Plus, Search, Edit3, Trash2, Download } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import { useApi } from '../lib/useApi';
import { vehiclesApi } from '../api/vehicles';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { can } from '../lib/roles';
import { exportToCsv } from '../lib/exportCsv';
import { toneFor, statusLabel } from '../lib/statusTone';
import { currency, number } from '../lib/format';

const STATUSES = ['AVAILABLE', 'ON_TRIP', 'IN_SHOP', 'RETIRED'];
const FUEL_TYPES = ['DIESEL', 'PETROL', 'CNG', 'ELECTRIC'];

const emptyForm = {
  registrationNumber: '',
  vehicleName: '',
  vehicleModel: '',
  vehicleType: 'LCV',
  maximumLoadCapacity: '',
  currentOdometer: '',
  acquisitionCost: '',
  region: '',
  fuelType: 'DIESEL',
  expectedFuelEfficiencyKmPerL: '',
  serviceIntervalKm: '10000',
  lastServiceOdometer: '0',
  status: 'AVAILABLE',
};

export default function Vehicles() {
  const { user } = useAuth();
  const canManage = can(user?.role, 'manageVehicles');
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => vehiclesApi.list(), []);
  const [filter, setFilter] = useState('ALL');
  const [query, setQuery] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const filtered = useMemo(() => {
    let list = data || [];
    if (filter !== 'ALL') list = list.filter((v) => v.status === filter);
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      list = list.filter(
        (v) =>
          v.registrationNumber?.toLowerCase().includes(q) ||
          v.vehicleName?.toLowerCase().includes(q) ||
          v.vehicleModel?.toLowerCase().includes(q) ||
          v.region?.toLowerCase().includes(q)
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

  function openEdit(v) {
    setEditingId(v.vehicleId);
    setForm({
      registrationNumber: v.registrationNumber || '',
      vehicleName: v.vehicleName || '',
      vehicleModel: v.vehicleModel || '',
      vehicleType: v.vehicleType || 'LCV',
      maximumLoadCapacity: String(v.maximumLoadCapacity ?? ''),
      currentOdometer: String(v.currentOdometer ?? ''),
      acquisitionCost: String(v.acquisitionCost ?? ''),
      region: v.region || '',
      fuelType: v.fuelType || 'DIESEL',
      expectedFuelEfficiencyKmPerL: v.expectedFuelEfficiencyKmPerL != null ? String(v.expectedFuelEfficiencyKmPerL) : '',
      serviceIntervalKm: v.serviceIntervalKm != null ? String(v.serviceIntervalKm) : '10000',
      lastServiceOdometer: v.lastServiceOdometer != null ? String(v.lastServiceOdometer) : '0',
      status: v.status || 'AVAILABLE',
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
      registrationNumber: form.registrationNumber,
      vehicleName: form.vehicleName,
      vehicleModel: form.vehicleModel,
      vehicleType: form.vehicleType,
      maximumLoadCapacity: Number(form.maximumLoadCapacity),
      currentOdometer: Number(form.currentOdometer),
      acquisitionCost: Number(form.acquisitionCost),
      region: form.region,
      fuelType: form.fuelType,
      expectedFuelEfficiencyKmPerL: form.expectedFuelEfficiencyKmPerL ? Number(form.expectedFuelEfficiencyKmPerL) : null,
      serviceIntervalKm: form.serviceIntervalKm ? Number(form.serviceIntervalKm) : 10000,
      lastServiceOdometer: form.lastServiceOdometer ? Number(form.lastServiceOdometer) : 0,
      status: form.status,
    };

    try {
      if (editingId) {
        await vehiclesApi.update(editingId, payload);
        toast.success('Vehicle updated.');
      } else {
        await vehiclesApi.create(payload);
        toast.success('Vehicle registered.');
      }
      setShowForm(false);
      setForm(emptyForm);
      reload();
    } catch (err) {
      setErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not save vehicle');
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await vehiclesApi.remove(deleteTarget.vehicleId);
      toast.info(`Removed ${deleteTarget.registrationNumber}.`);
      setDeleteTarget(null);
      reload();
    } catch (err) {
      toast.error(err.message || 'Could not delete vehicle');
    } finally {
      setDeleting(false);
    }
  }

  function handleExportCsv() {
    exportToCsv(
      'transitops-vehicles.csv',
      ['Registration', 'Name', 'Model', 'Type', 'Fuel', 'Capacity (kg)', 'Odometer (km)', 'Expected km/L', 'Region', 'Status'],
      filtered.map((v) => [
        v.registrationNumber, v.vehicleName, v.vehicleModel, v.vehicleType,
        v.fuelType, v.maximumLoadCapacity, v.currentOdometer,
        v.expectedFuelEfficiencyKmPerL ?? '', v.region || '', v.status,
      ])
    );
    toast.success(`Exported ${filtered.length} vehicles to CSV.`);
  }

  return (
    <section>
      <Topbar
        eyebrow={canManage ? 'Fleet Registry' : 'Fleet Health Inspection'}
        title={canManage ? 'Vehicles' : 'Vehicles Health'}
        desc={`${data?.length ?? '—'} vehicles registered with fuel, capacity, and service telemetry`}
        actions={
          <>
            <button type="button" className="btn" onClick={handleExportCsv} disabled={filtered.length === 0}>
              <Download size={14} /> Export CSV
            </button>
            {canManage && (
              <button type="button" className="btn amber" onClick={openCreate}>
                <Plus size={14} /> Register vehicle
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
            <input
              className="search"
              placeholder="Search by plate, name, model or region…"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>
        </div>
        <div className="panel-body">
          <DataFrame
            loading={loading}
            error={error}
            onRetry={reload}
            isEmpty={filtered.length === 0}
            emptyLabel="No vehicles match. Try clearing filters, or register your first vehicle."
          >
            <table>
              <thead>
                <tr>
                  <th>Vehicle</th>
                  <th>Type &amp; Fuel</th>
                  <th>Capacity</th>
                  <th>Odometer</th>
                  <th>Efficiency</th>
                  <th>Region</th>
                  <th>Status</th>
                  {canManage && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {filtered.map((v) => (
                  <tr key={v.vehicleId}>
                    <td>
                      <span className="mono row-name" style={{ fontWeight: 600 }}>{v.registrationNumber}</span>
                      <div className="row-sub">{v.vehicleName} · {v.vehicleModel}</div>
                    </td>
                    <td>
                      {v.vehicleType}
                      <div className="row-sub">{v.fuelType || 'DIESEL'}</div>
                    </td>
                    <td className="mono">{number(v.maximumLoadCapacity)} kg</td>
                    <td className="mono">
                      {number(v.currentOdometer)} km
                      <div className="row-sub">Interval {number(v.serviceIntervalKm || 10000)} km</div>
                    </td>
                    <td className="mono">
                      {v.expectedFuelEfficiencyKmPerL ? `${number(v.expectedFuelEfficiencyKmPerL, 1)} km/L` : 'Auto'}
                      <div className="row-sub">Acq {currency(v.acquisitionCost)}</div>
                    </td>
                    <td>{v.region || '—'}</td>
                    <td><Chip tone={toneFor(v.status)}>{statusLabel(v.status)}</Chip></td>
                    {canManage && (
                      <td>
                        <div style={{ display: 'flex', gap: 6 }}>
                          <button type="button" className="btn sm" onClick={() => openEdit(v)}><Edit3 size={12} /> Edit</button>
                          <button type="button" className="btn sm ghost" onClick={() => setDeleteTarget(v)} title="Delete vehicle"><Trash2 size={13} /></button>
                        </div>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </DataFrame>
        </div>
      </div>

      {showForm && (
        <Modal
          title={editingId ? 'Edit vehicle' : 'Register vehicle'}
          onClose={() => setShowForm(false)}
          wide
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="vehicle-form" disabled={saving}>
                {saving ? 'Saving…' : editingId ? 'Save changes' : 'Register vehicle'}
              </button>
            </>
          }
        >
          <form id="vehicle-form" onSubmit={submit} style={{ display: 'contents' }}>
            {errors._general && <div className="field-error">{errors._general}</div>}
            <div className="form-grid">
              <Field label="Registration number" error={errors.registrationNumber}>
                <input required value={form.registrationNumber} onChange={(e) => updateField('registrationNumber', e.target.value)} placeholder="TN 09 AB 4471" />
              </Field>
              <Field label="Vehicle name" error={errors.vehicleName}>
                <input required value={form.vehicleName} onChange={(e) => updateField('vehicleName', e.target.value)} placeholder="Tata Ace Gold" />
              </Field>
              <Field label="Model" error={errors.vehicleModel}>
                <input required value={form.vehicleModel} onChange={(e) => updateField('vehicleModel', e.target.value)} placeholder="2024 BS6" />
              </Field>
              <Field label="Type" error={errors.vehicleType}>
                <select value={form.vehicleType} onChange={(e) => updateField('vehicleType', e.target.value)}>
                  <option value="LCV">LCV</option>
                  <option value="MCV">MCV</option>
                  <option value="HGV">HGV</option>
                  <option value="Mini Truck">Mini Truck</option>
                  <option value="EV Van">EV Van</option>
                </select>
              </Field>
              <Field label="Max load capacity (kg)" error={errors.maximumLoadCapacity}>
                <input required type="number" min="1" step="1" value={form.maximumLoadCapacity} onChange={(e) => updateField('maximumLoadCapacity', e.target.value)} />
              </Field>
              <Field label="Current odometer (km)" error={errors.currentOdometer}>
                <input required type="number" min="0" step="0.1" value={form.currentOdometer} onChange={(e) => updateField('currentOdometer', e.target.value)} />
              </Field>
              <Field label="Acquisition cost (₹)" error={errors.acquisitionCost}>
                <input required type="number" min="1" step="1" value={form.acquisitionCost} onChange={(e) => updateField('acquisitionCost', e.target.value)} />
              </Field>
              <Field label="Region">
                <input value={form.region} onChange={(e) => updateField('region', e.target.value)} placeholder="Coimbatore" />
              </Field>
              <Field label="Fuel type">
                <select value={form.fuelType} onChange={(e) => updateField('fuelType', e.target.value)}>
                  {FUEL_TYPES.map((ft) => <option key={ft} value={ft}>{ft}</option>)}
                </select>
              </Field>
              <Field label="Expected efficiency (km/L)">
                <input type="number" min="1" step="0.1" value={form.expectedFuelEfficiencyKmPerL} onChange={(e) => updateField('expectedFuelEfficiencyKmPerL', e.target.value)} placeholder="12.5" />
              </Field>
              <Field label="Service interval (km)">
                <input type="number" min="1000" step="500" value={form.serviceIntervalKm} onChange={(e) => updateField('serviceIntervalKm', e.target.value)} />
              </Field>
              <Field label="Last service odometer (km)">
                <input type="number" min="0" step="1" value={form.lastServiceOdometer} onChange={(e) => updateField('lastServiceOdometer', e.target.value)} />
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
        title="Delete Vehicle?"
        message={`Remove ${deleteTarget?.registrationNumber} (${deleteTarget?.vehicleName}) and its associated history?`}
        confirmLabel="Delete Vehicle"
        confirmTone="red"
        busy={deleting}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </section>
  );
}
