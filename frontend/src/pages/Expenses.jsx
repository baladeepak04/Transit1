import { useMemo, useState } from 'react';
import { Plus, Trash2, Download } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import { useApi } from '../lib/useApi';
import { expensesApi } from '../api/expenses';
import { vehiclesApi } from '../api/vehicles';
import { tripsApi } from '../api/trips';
import { useToast } from '../context/ToastContext';
import { exportToCsv } from '../lib/exportCsv';
import { statusLabel } from '../lib/statusTone';
import { currency, dateShort } from '../lib/format';

const EXPENSE_TYPES = [
  'TOLL',
  'DRIVER_ALLOWANCE',
  'PARKING',
  'LOADING_UNLOADING',
  'INSURANCE',
  'PERMIT',
  'TYRE',
  'CLEANING',
  'OTHER',
];

const SWATCH = {
  TOLL: '#2563EB',
  DRIVER_ALLOWANCE: '#10B981',
  PARKING: '#64748B',
  LOADING_UNLOADING: '#334155',
  INSURANCE: '#059669',
  PERMIT: '#94A3B8',
  TYRE: '#F59E0B',
  CLEANING: '#8B5CF6',
  OTHER: '#CBD5E1',
};

const emptyForm = { vehicleId: '', tripId: '', expenseType: 'TOLL', amount: '', expenseDate: '', description: '' };

export default function Expenses() {
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => expensesApi.list(), []);
  const vehicles = useApi(() => vehiclesApi.list(), []);
  const trips = useApi(() => tripsApi.list(), []);

  const [typeFilter, setTypeFilter] = useState('ALL');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const filtered = useMemo(() => {
    const list = data || [];
    if (typeFilter === 'ALL') return list;
    return list.filter((e) => e.expenseType === typeFilter);
  }, [data, typeFilter]);

  const byType = useMemo(() => {
    const totals = {};
    (data || []).forEach((e) => {
      totals[e.expenseType] = (totals[e.expenseType] || 0) + Number(e.amount || 0);
    });
    return Object.entries(totals).sort((a, b) => b[1] - a[1]);
  }, [data]);

  const total = byType.reduce((sum, [, v]) => sum + v, 0);

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    try {
      await expensesApi.create({
        vehicle: { vehicleId: Number(form.vehicleId) },
        trip: form.tripId ? { tripId: Number(form.tripId) } : null,
        expenseType: form.expenseType,
        amount: Number(form.amount),
        expenseDate: form.expenseDate,
        description: form.description,
      });
      toast.success('Expense recorded.');
      setShowForm(false);
      setForm(emptyForm);
      reload();
    } catch (err) {
      setErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not record expense');
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await expensesApi.remove(deleteTarget.expenseId);
      toast.info('Expense removed.');
      setDeleteTarget(null);
      reload();
    } catch (err) {
      toast.error(err.message || 'Could not delete expense');
    } finally {
      setDeleting(false);
    }
  }

  function handleExportCsv() {
    exportToCsv(
      'transitops-expenses.csv',
      ['Expense ID', 'Vehicle', 'Type', 'Amount (INR)', 'Date', 'Description'],
      filtered.map((e) => [e.expenseId, e.vehicle?.registrationNumber || '', e.expenseType, e.amount, e.expenseDate, e.description || ''])
    );
    toast.success(`Exported ${filtered.length} expenses to CSV.`);
  }

  return (
    <section>
      <Topbar
        eyebrow="Financial Ledger"
        title="Expenses"
        desc="Toll, driver allowances, permits, and trip-linked operating costs"
        actions={
          <>
            <button type="button" className="btn" onClick={handleExportCsv} disabled={filtered.length === 0}>
              <Download size={14} /> Export CSV
            </button>
            <button type="button" className="btn amber" onClick={() => setShowForm(true)}>
              <Plus size={14} /> Log expense
            </button>
          </>
        }
      />
      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <h3>Recorded Expenses</h3>
            <select
              className="search"
              style={{ width: 185, flex: 'none' }}
              value={typeFilter}
              onChange={(e) => setTypeFilter(e.target.value)}
            >
              <option value="ALL">All types</option>
              {EXPENSE_TYPES.map((t) => <option key={t} value={t}>{statusLabel(t)}</option>)}
            </select>
          </div>
          <div className="panel-body">
            <DataFrame
              loading={loading}
              error={error}
              onRetry={reload}
              isEmpty={filtered.length === 0}
              emptyLabel="No expenses logged yet."
            >
              <table>
                <thead><tr><th>Vehicle</th><th>Type</th><th>Description</th><th>Amount</th><th>Date</th><th /></tr></thead>
                <tbody>
                  {filtered.map((e) => (
                    <tr key={e.expenseId}>
                      <td className="mono">{e.vehicle?.registrationNumber || '—'}</td>
                      <td><Chip tone="grey">{statusLabel(e.expenseType)}</Chip></td>
                      <td className="row-sub" style={{ color: 'var(--ink-soft)' }}>{e.description || '—'}</td>
                      <td className="mono">{currency(e.amount)}</td>
                      <td className="mono">{dateShort(e.expenseDate)}</td>
                      <td>
                        <button type="button" className="btn sm ghost" onClick={() => setDeleteTarget(e)} title="Delete expense">
                          <Trash2 size={13} />
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>
        <div className="panel">
          <div className="panel-head"><h3>Breakdown by Category</h3><span className="sub">{currency(total)} total</span></div>
          <DataFrame loading={loading} error={error} isEmpty={byType.length === 0} emptyLabel="Nothing to break down yet.">
            <div className="expense-legend">
              {byType.map(([type, amt]) => (
                <div className="expense-row" key={type}>
                  <span className="swatch" style={{ background: SWATCH[type] || '#CBD5E1' }} />
                  {statusLabel(type)}
                  <span className="amt">{currency(amt)}</span>
                </div>
              ))}
            </div>
          </DataFrame>
        </div>
      </div>

      {showForm && (
        <Modal
          title="Log expense"
          onClose={() => setShowForm(false)}
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="expense-form" disabled={saving}>{saving ? 'Saving…' : 'Log expense'}</button>
            </>
          }
        >
          <form id="expense-form" onSubmit={submit} style={{ display: 'contents' }}>
            {errors._general && <div className="field-error">{errors._general}</div>}
            <Field label="Vehicle" error={errors.vehicle}>
              <select required value={form.vehicleId} onChange={(e) => setForm((f) => ({ ...f, vehicleId: e.target.value }))}>
                <option value="">Select vehicle…</option>
                {(vehicles.data || []).map((v) => (
                  <option key={v.vehicleId} value={v.vehicleId}>{v.registrationNumber} — {v.vehicleName}</option>
                ))}
              </select>
            </Field>
            <Field label="Link to Trip (optional, for Trip Profitability)">
              <select value={form.tripId} onChange={(e) => setForm((f) => ({ ...f, tripId: e.target.value }))}>
                <option value="">General vehicle expense (no trip)</option>
                {(trips.data || []).map((t) => (
                  <option key={t.tripId} value={t.tripId}>#{t.tripId} — {t.source} → {t.destination}</option>
                ))}
              </select>
            </Field>
            <Field label="Type" error={errors.expenseType}>
              <select value={form.expenseType} onChange={(e) => setForm((f) => ({ ...f, expenseType: e.target.value }))}>
                {EXPENSE_TYPES.map((t) => <option key={t} value={t}>{statusLabel(t)}</option>)}
              </select>
            </Field>
            <Field label="Amount (₹)" error={errors.amount}>
              <input required type="number" min="1" step="0.01" value={form.amount} onChange={(e) => setForm((f) => ({ ...f, amount: e.target.value }))} />
            </Field>
            <Field label="Date" error={errors.expenseDate}>
              <input required type="date" value={form.expenseDate} onChange={(e) => setForm((f) => ({ ...f, expenseDate: e.target.value }))} />
            </Field>
            <Field label="Description">
              <input value={form.description} onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))} />
            </Field>
          </form>
        </Modal>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete Expense?"
        message={`Delete ${deleteTarget ? statusLabel(deleteTarget.expenseType) : ''} expense (${currency(deleteTarget?.amount)})?`}
        confirmLabel="Delete"
        confirmTone="red"
        busy={deleting}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </section>
  );
}
