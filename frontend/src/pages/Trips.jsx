import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Search, Sparkles, Plus, MapPin, Play, CheckCircle2, XCircle, Download, Printer, Clock } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import RouteMap from '../components/RouteMap';
import { useApi } from '../lib/useApi';
import { tripsApi } from '../api/trips';
import { vehiclesApi } from '../api/vehicles';
import { driversApi } from '../api/drivers';
import { analyticsApi, routesApi, auditApi } from '../api/intelligence';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { can } from '../lib/roles';
import { exportToCsv } from '../lib/exportCsv';
import { toneFor, statusLabel } from '../lib/statusTone';
import { currency, number } from '../lib/format';

const STATUSES = ['DRAFT', 'DISPATCHED', 'COMPLETED', 'CANCELLED'];

const emptyForm = {
  source: '',
  destination: '',
  cargoWeight: '',
  plannedDistance: '',
  revenue: '',
  vehicleId: '',
  driverId: '',
  dispatchNow: false,
};

export default function Trips() {
  const { user } = useAuth();
  const role = user?.role;
  const canCreateTrip = can(role, 'createTrips');
  const canDispatch = can(role, 'dispatchTrips');
  const canComplete = can(role, 'completeTrips');
  const canCancel = can(role, 'cancelTrips');

  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => tripsApi.list(), []);
  const vehicles = useApi(() => (canCreateTrip ? vehiclesApi.list({ status: 'AVAILABLE' }) : Promise.resolve([])), [canCreateTrip]);
  const drivers = useApi(() => (canCreateTrip ? driversApi.list({ status: 'AVAILABLE' }) : Promise.resolve([])), [canCreateTrip]);

  const [filter, setFilter] = useState('ALL');
  const [query, setQuery] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const [completeModal, setCompleteModal] = useState(null);
  const [completeForm, setCompleteForm] = useState({
    actualDistance: '',
    finalOdometer: '',
    fuelConsumed: '',
    revenue: '',
    fuelCost: '',
    tollCost: '',
    driverAllowance: '',
    otherCost: '',
    notes: '',
  });
  const [completing, setCompleting] = useState(false);

  const [detailModal, setDetailModal] = useState(null);
  const [detailProf, setDetailProf] = useState(null);
  const [detailRoute, setDetailRoute] = useState(null);
  const [detailAudit, setDetailAudit] = useState([]);
  const [detailLoading, setDetailLoading] = useState(false);

  const [confirmAction, setConfirmAction] = useState(null);
  const [actionBusy, setActionBusy] = useState(false);

  const filtered = useMemo(() => {
    let list = [...(data || [])].sort((a, b) => b.tripId - a.tripId);
    if (filter !== 'ALL') list = list.filter((t) => t.status === filter);
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      list = list.filter(
        (t) =>
          String(t.tripId).includes(q) ||
          t.source?.toLowerCase().includes(q) ||
          t.destination?.toLowerCase().includes(q) ||
          t.vehicle?.registrationNumber?.toLowerCase().includes(q) ||
          t.driver?.name?.toLowerCase().includes(q)
      );
    }
    return list;
  }, [data, filter, query]);

  function reloadAll() {
    reload();
    vehicles.reload();
    drivers.reload();
  }

  function updateField(name, value) {
    setForm((f) => ({ ...f, [name]: value }));
  }

  function handleExportCsv() {
    exportToCsv(
      'transitops-trips.csv',
      ['Trip ID', 'Source', 'Destination', 'Vehicle', 'Driver', 'Cargo (kg)', 'Planned (km)', 'Actual (km)', 'Revenue (INR)', 'Status'],
      filtered.map((t) => [
        t.tripId,
        t.source,
        t.destination,
        t.vehicle?.registrationNumber || '',
        t.driver?.name || '',
        t.cargoWeight,
        t.plannedDistance,
        t.actualDistance ?? '',
        t.revenue ?? 0,
        t.status,
      ])
    );
    toast.success(`Exported ${filtered.length} trips to CSV.`);
  }

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    try {
      await tripsApi.create({
        source: form.source,
        destination: form.destination,
        cargoWeight: Number(form.cargoWeight),
        plannedDistance: Number(form.plannedDistance),
        revenue: form.revenue ? Number(form.revenue) : 0,
        status: form.dispatchNow ? 'DISPATCHED' : 'DRAFT',
        vehicle: { vehicleId: Number(form.vehicleId) },
        driver: { driverId: Number(form.driverId) },
      });
      toast.success(form.dispatchNow ? 'Trip created and dispatched!' : 'Draft trip created.');
      setShowForm(false);
      setForm(emptyForm);
      reloadAll();
    } catch (err) {
      setErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not create trip');
    } finally {
      setSaving(false);
    }
  }

  async function handleDispatch(trip) {
    try {
      await tripsApi.dispatch(trip.tripId);
      toast.success(`Trip #${trip.tripId} dispatched!`);
      reloadAll();
    } catch (err) {
      toast.error(err.message || 'Dispatch failed');
    }
  }

  function openComplete(trip) {
    const startOdo = Number(trip.vehicle?.currentOdometer || 0);
    const estDist = Number(trip.plannedDistance || 0);
    setCompleteForm({
      actualDistance: String(estDist),
      finalOdometer: String(Math.round((startOdo + estDist) * 10) / 10),
      fuelConsumed: trip.estimatedFuelLiters ? String(trip.estimatedFuelLiters) : '',
      revenue: trip.revenue != null ? String(trip.revenue) : '',
      fuelCost: trip.estimatedFuelCost != null ? String(trip.estimatedFuelCost) : '',
      tollCost: trip.estimatedTollCost != null ? String(trip.estimatedTollCost) : '',
      driverAllowance: trip.estimatedDriverAllowance != null ? String(trip.estimatedDriverAllowance) : '',
      otherCost: trip.estimatedOtherCost != null ? String(trip.estimatedOtherCost) : '',
      notes: '',
    });
    setCompleteModal(trip);
  }

  async function submitComplete(e) {
    e.preventDefault();
    if (!completeModal) return;
    setCompleting(true);
    try {
      await tripsApi.complete(completeModal.tripId, {
        actualDistance: completeForm.actualDistance ? Number(completeForm.actualDistance) : null,
        finalOdometer: completeForm.finalOdometer ? Number(completeForm.finalOdometer) : null,
        fuelConsumed: completeForm.fuelConsumed ? Number(completeForm.fuelConsumed) : null,
        revenue: completeForm.revenue ? Number(completeForm.revenue) : null,
        fuelCost: completeForm.fuelCost ? Number(completeForm.fuelCost) : null,
        tollCost: completeForm.tollCost ? Number(completeForm.tollCost) : null,
        driverAllowance: completeForm.driverAllowance ? Number(completeForm.driverAllowance) : null,
        otherCost: completeForm.otherCost ? Number(completeForm.otherCost) : null,
        notes: completeForm.notes || null,
      });
      toast.success(`Trip #${completeModal.tripId} completed and reconciled!`);
      setCompleteModal(null);
      reloadAll();
    } catch (err) {
      toast.error(err.message || 'Failed to complete trip');
    } finally {
      setCompleting(false);
    }
  }

  async function openDetail(trip) {
    setDetailModal(trip);
    setDetailProf(null);
    setDetailRoute(null);
    setDetailAudit([]);
    setDetailLoading(true);
    try {
      const [prof, route, audits] = await Promise.all([
        analyticsApi.tripProfitability(trip.tripId),
        routesApi.estimate({
          source: trip.source,
          destination: trip.destination,
          sourceLat: trip.sourceLat,
          sourceLng: trip.sourceLng,
          destLat: trip.destLat,
          destLng: trip.destLng,
        }),
        auditApi.list({ entityType: 'TRIP', entityId: trip.tripId }).catch(() => []),
      ]);
      setDetailProf(prof);
      setDetailRoute(route);
      setDetailAudit(audits || []);
    } catch (err) {
      toast.error(err.message || 'Could not load trip details');
    } finally {
      setDetailLoading(false);
    }
  }

  async function runConfirmAction() {
    if (!confirmAction) return;
    setActionBusy(true);
    try {
      if (confirmAction.type === 'cancel') {
        await tripsApi.cancel(confirmAction.trip.tripId);
        toast.info(`Trip #${confirmAction.trip.tripId} cancelled.`);
      } else if (confirmAction.type === 'delete') {
        await tripsApi.remove(confirmAction.trip.tripId);
        toast.info(`Trip #${confirmAction.trip.tripId} deleted.`);
      }
      setConfirmAction(null);
      reloadAll();
    } catch (err) {
      toast.error(err.message || 'Action failed');
    } finally {
      setActionBusy(false);
    }
  }

  const costVariance = detailProf && !detailProf.usingEstimatedCost
    ? Number(detailProf.actualRecordedCost) - Number(detailProf.estimatedTotalCost)
    : null;

  return (
    <section>
      <Topbar
        eyebrow={role === 'DRIVER' ? 'Active Duty' : role === 'FINANCIAL_ANALYST' ? 'Financial Audit' : role === 'SAFETY_OFFICER' ? 'Compliance Review' : 'Fleet Operations'}
        title={role === 'DRIVER' ? 'My Runs & Completion' : role === 'FINANCIAL_ANALYST' ? 'Trips & Profit Ledger' : 'Trips & Ledger'}
        desc={
          role === 'DRIVER'
            ? 'Review active dispatches, inspect route corridors, and mark completed runs'
            : canCreateTrip
              ? 'Create, dispatch, complete, and audit route profitability'
              : 'Inspect trip records, actual vs estimated costs, and route geometry'
        }
        actions={
          <>
            <button type="button" className="btn" onClick={handleExportCsv} disabled={filtered.length === 0}>
              <Download size={14} /> Export CSV
            </button>
            {canCreateTrip && (
              <>
                <Link to="/dispatch" className="btn"><Sparkles size={14} /> Dispatch Optimizer</Link>
                <button type="button" className="btn amber" onClick={() => setShowForm(true)}>
                  <Plus size={14} /> Quick Trip
                </button>
              </>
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
            <input className="search" placeholder="Search by trip #, route, vehicle or driver…" value={query} onChange={(e) => setQuery(e.target.value)} />
          </div>
        </div>
        <div className="panel-body">
          <DataFrame
            loading={loading}
            error={error}
            onRetry={reload}
            isEmpty={filtered.length === 0}
            emptyLabel="No trips match. Try clearing filters, or use Dispatch Optimizer."
          >
            <table>
              <thead>
                <tr>
                  <th>Trip</th>
                  <th>Route</th>
                  <th>Vehicle / Driver</th>
                  <th>Cargo</th>
                  <th>Distance</th>
                  <th>Revenue</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((t) => (
                  <tr key={t.tripId}>
                    <td className="mono">#{t.tripId}</td>
                    <td>
                      <span className="row-name">{t.source} → {t.destination}</span>
                      {t.optimizationObjective && (
                        <div className="row-sub">
                          {statusLabel(t.optimizationObjective)}
                          {t.recommendationScore ? ` · Score ${number(t.recommendationScore, 1)}` : ''}
                        </div>
                      )}
                    </td>
                    <td>
                      <span className="row-name">{t.vehicle?.registrationNumber || '—'}</span>
                      <div className="row-sub">{t.driver?.name || '—'}</div>
                    </td>
                    <td className="mono">{number(t.cargoWeight, 0)} kg</td>
                    <td className="mono">
                      {t.actualDistance ? `${number(t.actualDistance)} km` : `${number(t.plannedDistance)} km (plan)`}
                    </td>
                    <td className="mono">{currency(t.revenue)}</td>
                    <td><Chip tone={toneFor(t.status)}>{statusLabel(t.status)}</Chip></td>
                    <td>
                      <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                        <button type="button" className="btn sm" onClick={() => openDetail(t)}>
                          <MapPin size={12} /> Profit &amp; Map
                        </button>
                        {canDispatch && t.status === 'DRAFT' && (
                          <button type="button" className="btn sm amber" onClick={() => handleDispatch(t)}>
                            <Play size={12} /> Dispatch
                          </button>
                        )}
                        {canComplete && t.status === 'DISPATCHED' && (
                          <button type="button" className="btn sm green" onClick={() => openComplete(t)}>
                            <CheckCircle2 size={12} /> Complete
                          </button>
                        )}
                        {canCancel && (t.status === 'DRAFT' || t.status === 'DISPATCHED') && (
                          <button
                            type="button"
                            className="btn sm ghost"
                            onClick={() => setConfirmAction({ type: 'cancel', trip: t })}
                          >
                            <XCircle size={12} /> Cancel
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </DataFrame>
        </div>
      </div>

      {showForm && (
        <Modal
          title="Quick Create Trip"
          onClose={() => setShowForm(false)}
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="trip-form" disabled={saving}>{saving ? 'Saving…' : 'Create trip'}</button>
            </>
          }
        >
          <form id="trip-form" onSubmit={submit} style={{ display: 'contents' }}>
            {errors._general && <div className="field-error">{errors._general}</div>}
            <div className="form-grid">
              <Field label="Source" error={errors.source}>
                <input required value={form.source} onChange={(e) => updateField('source', e.target.value)} placeholder="Coimbatore" />
              </Field>
              <Field label="Destination" error={errors.destination}>
                <input required value={form.destination} onChange={(e) => updateField('destination', e.target.value)} placeholder="Salem" />
              </Field>
              <Field label="Vehicle" error={errors.vehicle}>
                <select required value={form.vehicleId} onChange={(e) => updateField('vehicleId', e.target.value)}>
                  <option value="">Select available vehicle…</option>
                  {(vehicles.data || []).map((v) => (
                    <option key={v.vehicleId} value={v.vehicleId}>
                      {v.registrationNumber} — {v.vehicleName} ({number(v.maximumLoadCapacity)} kg)
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Driver" error={errors.driver}>
                <select required value={form.driverId} onChange={(e) => updateField('driverId', e.target.value)}>
                  <option value="">Select available driver…</option>
                  {(drivers.data || []).map((d) => (
                    <option key={d.driverId} value={d.driverId}>
                      {d.name} — {d.licenseCategory} (Exp {d.licenseExpiryDate})
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Cargo weight (kg)" error={errors.cargoWeight}>
                <input required type="number" min="1" step="1" value={form.cargoWeight} onChange={(e) => updateField('cargoWeight', e.target.value)} />
              </Field>
              <Field label="Planned distance (km)" error={errors.plannedDistance}>
                <input required type="number" min="1" step="0.1" value={form.plannedDistance} onChange={(e) => updateField('plannedDistance', e.target.value)} />
              </Field>
              <Field label="Expected revenue (₹)" error={errors.revenue}>
                <input type="number" min="0" step="10" value={form.revenue} onChange={(e) => updateField('revenue', e.target.value)} />
              </Field>
              <Field label="Dispatch mode">
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, marginTop: 8, textTransform: 'none', fontSize: 13 }}>
                  <input type="checkbox" style={{ width: 'auto' }} checked={form.dispatchNow} onChange={(e) => updateField('dispatchNow', e.target.checked)} />
                  Dispatch immediately
                </label>
              </Field>
            </div>
          </form>
        </Modal>
      )}

      {completeModal && (
        <Modal
          title={`Complete Trip #${completeModal.tripId} (${completeModal.source} → ${completeModal.destination})`}
          onClose={() => setCompleteModal(null)}
          wide
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setCompleteModal(null)}>Cancel</button>
              <button type="submit" className="btn green" form="complete-form" disabled={completing}>
                {completing ? 'Reconciling…' : 'Complete & Record Financials'}
              </button>
            </>
          }
        >
          <form id="complete-form" onSubmit={submitComplete} style={{ display: 'contents' }}>
            <div className="form-grid three">
              <Field label="Actual distance (km)">
                <input required type="number" min="1" step="0.1" value={completeForm.actualDistance} onChange={(e) => setCompleteForm({ ...completeForm, actualDistance: e.target.value })} />
              </Field>
              <Field label="Final odometer (km)">
                <input required type="number" min="0" step="0.1" value={completeForm.finalOdometer} onChange={(e) => setCompleteForm({ ...completeForm, finalOdometer: e.target.value })} />
              </Field>
              <Field label="Fuel consumed (L)">
                <input type="number" min="0" step="0.1" value={completeForm.fuelConsumed} onChange={(e) => setCompleteForm({ ...completeForm, fuelConsumed: e.target.value })} />
              </Field>
              <Field label="Final revenue (₹)">
                <input type="number" min="0" step="1" value={completeForm.revenue} onChange={(e) => setCompleteForm({ ...completeForm, revenue: e.target.value })} />
              </Field>
              <Field label="Actual fuel cost (₹)">
                <input type="number" min="0" step="1" value={completeForm.fuelCost} onChange={(e) => setCompleteForm({ ...completeForm, fuelCost: e.target.value })} />
              </Field>
              <Field label="Toll expenses (₹)">
                <input type="number" min="0" step="1" value={completeForm.tollCost} onChange={(e) => setCompleteForm({ ...completeForm, tollCost: e.target.value })} />
              </Field>
              <Field label="Driver allowance (₹)">
                <input type="number" min="0" step="1" value={completeForm.driverAllowance} onChange={(e) => setCompleteForm({ ...completeForm, driverAllowance: e.target.value })} />
              </Field>
              <Field label="Other operating costs (₹)">
                <input type="number" min="0" step="1" value={completeForm.otherCost} onChange={(e) => setCompleteForm({ ...completeForm, otherCost: e.target.value })} />
              </Field>
              <Field label="Completion notes">
                <input value={completeForm.notes} onChange={(e) => setCompleteForm({ ...completeForm, notes: e.target.value })} placeholder="Delivered on schedule" />
              </Field>
            </div>
          </form>
        </Modal>
      )}

      {detailModal && (
        <Modal
          title={`Trip #${detailModal.tripId} — Manifest, Profitability & Route Intelligence`}
          onClose={() => setDetailModal(null)}
          wide
          footer={
            <>
              <button type="button" className="btn" onClick={() => window.print()}>
                <Printer size={14} /> Print / Save Manifest PDF
              </button>
              <button type="button" className="btn primary" onClick={() => setDetailModal(null)}>Close</button>
            </>
          }
        >
          <DataFrame loading={detailLoading}>
            {detailProf && (
              <>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <Chip tone="grey">Created</Chip>
                    <Chip tone={detailModal.dispatchTime ? 'blue' : 'grey'}>
                      {detailModal.dispatchTime ? 'Dispatched' : 'Pending Dispatch'}
                    </Chip>
                    <Chip tone={detailModal.status === 'COMPLETED' ? 'green' : detailModal.status === 'CANCELLED' ? 'red' : 'grey'}>
                      {statusLabel(detailModal.status)}
                    </Chip>
                  </div>
                  {costVariance !== null && (
                    <Chip tone={costVariance <= 0 ? 'green' : 'amber'}>
                      {costVariance <= 0
                        ? `Saved ${currency(Math.abs(costVariance))} vs estimate`
                        : `${currency(costVariance)} over estimate`}
                    </Chip>
                  )}
                </div>

                <div className="stat-row" style={{ marginBottom: 8 }}>
                  <div className="stat-card">
                    <div className="label">Revenue</div>
                    <div className="value" style={{ fontSize: 22 }}>{currency(detailProf.revenue)}</div>
                    <div className="delta">{currency(detailProf.revenuePerKm)}/km</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">{detailProf.usingEstimatedCost ? 'Estimated Cost' : 'Actual Recorded Cost'}</div>
                    <div className="value" style={{ fontSize: 22 }}>{currency(detailProf.effectiveTotalCost)}</div>
                    <div className="delta">{currency(detailProf.costPerKm)}/km (Est: {currency(detailProf.estimatedTotalCost)})</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">Profit / Loss</div>
                    <div className="value" style={{ fontSize: 22, color: Number(detailProf.profitOrLoss) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                      {currency(detailProf.profitOrLoss)}
                    </div>
                    <div className="delta">{number(detailProf.profitMarginPercent, 1)}% margin</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">Est. CO₂</div>
                    <div className="value" style={{ fontSize: 22 }}>{number(detailProf.estimatedCo2Kg, 1)} kg</div>
                    <div className="delta">{number(detailProf.distanceKm, 1)} km</div>
                  </div>
                </div>

                <table>
                  <thead>
                    <tr><th>Cost Component</th><th>Actual Recorded</th><th>Pre-Dispatch Estimate</th></tr>
                  </thead>
                  <tbody>
                    <tr><td>Fuel Cost</td><td className="mono">{currency(detailProf.actualFuelCost)}</td><td className="mono">{currency(detailProf.estimatedFuelCost)}</td></tr>
                    <tr><td>Toll Expenses</td><td className="mono">{currency(detailProf.actualTollExpenses)}</td><td className="mono">{currency(detailProf.estimatedTollCost)}</td></tr>
                    <tr><td>Driver Expenses</td><td className="mono">{currency(detailProf.actualDriverExpenses)}</td><td className="mono">{currency(detailProf.estimatedDriverExpenses)}</td></tr>
                    <tr><td>Other Operating Expenses</td><td className="mono">{currency(detailProf.actualOtherExpenses)}</td><td className="mono">{currency(detailProf.estimatedOtherExpenses)}</td></tr>
                  </tbody>
                </table>
              </>
            )}
            {detailRoute && <RouteMap route={detailRoute} height={240} />}
            {detailAudit.length > 0 && (
              <div style={{ marginTop: 8, paddingTop: 12, borderTop: '1px solid var(--line-soft)' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 700, fontSize: 12.5, marginBottom: 8 }}>
                  <Clock size={14} style={{ color: 'var(--primary)' }} /> Immutable Audit Trail
                </div>
                <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                  {detailAudit.map((ev) => (
                    <div key={ev.auditId} style={{ display: 'flex', justifyContent: 'space-between', gap: 10, fontSize: 12, color: 'var(--ink-soft)' }}>
                      <span><b>{statusLabel(ev.action)}:</b> {ev.summary}</span>
                      <span className="mono">{ev.actorRole} · {new Date(ev.createdAt).toLocaleString()}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </DataFrame>
        </Modal>
      )}

      <ConfirmDialog
        open={Boolean(confirmAction)}
        title={confirmAction?.type === 'cancel' ? 'Cancel Trip?' : 'Delete Trip?'}
        message={
          confirmAction?.type === 'cancel'
            ? `Cancel Trip #${confirmAction?.trip?.tripId} (${confirmAction?.trip?.source} → ${confirmAction?.trip?.destination}) and release assigned vehicle/driver?`
            : `Permanently remove Trip #${confirmAction?.trip?.tripId}?`
        }
        confirmLabel={confirmAction?.type === 'cancel' ? 'Cancel Trip' : 'Delete'}
        confirmTone="red"
        busy={actionBusy}
        onConfirm={runConfirmAction}
        onCancel={() => setConfirmAction(null)}
      />
    </section>
  );
}
