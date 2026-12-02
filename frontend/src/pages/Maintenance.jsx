import { useState } from 'react';
import { Wrench, Fuel, CheckCircle2, AlertTriangle, ShieldCheck, Trash2, Plus } from 'lucide-react';
import { Topbar, StatCard, Chip, DataFrame } from '../components/ui';
import Modal, { Field } from '../components/Modal';
import ConfirmDialog from '../components/ConfirmDialog';
import { useApi } from '../lib/useApi';
import { maintenanceLogsApi } from '../api/maintenanceLogs';
import { fuelLogsApi } from '../api/fuelLogs';
import { vehiclesApi } from '../api/vehicles';
import { intelligenceApi } from '../api/intelligence';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { can } from '../lib/roles';
import { toneFor, statusLabel } from '../lib/statusTone';
import { currency, number, dateShort } from '../lib/format';

const emptyMaintForm = { vehicleId: '', maintenanceType: '', issue: '', description: '', cost: '', startDate: '' };
const emptyFuelForm = { vehicleId: '', fuelDate: '', liters: '', cost: '', odometerReading: '', remarks: '' };

function efficiencyTone(kmPerL) {
  if (kmPerL >= 8) return 'green';
  if (kmPerL >= 6) return 'amber';
  return 'red';
}

export default function Maintenance() {
  const { user } = useAuth();
  const role = user?.role;
  const canManageMaint = can(role, 'manageMaintenance');
  const canManageFuel = can(role, 'manageFuel');
  const toast = useToast();
  const maintenance = useApi(() => maintenanceLogsApi.list(), []);
  const fuel = useApi(() => fuelLogsApi.list(), []);
  const vehicles = useApi(() => vehiclesApi.list(), []);
  const intel = useApi(() => intelligenceApi.maintenance(), []);

  const [showMaintForm, setShowMaintForm] = useState(false);
  const [maintForm, setMaintForm] = useState(emptyMaintForm);
  const [maintErrors, setMaintErrors] = useState({});
  const [savingMaint, setSavingMaint] = useState(false);

  const [showFuelForm, setShowFuelForm] = useState(false);
  const [fuelForm, setFuelForm] = useState(emptyFuelForm);
  const [fuelErrors, setFuelErrors] = useState({});
  const [savingFuel, setSavingFuel] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  function reloadAll() {
    maintenance.reload();
    fuel.reload();
    vehicles.reload();
    intel.reload();
  }

  async function submitMaintenance(e) {
    e.preventDefault();
    setSavingMaint(true);
    setMaintErrors({});
    try {
      await maintenanceLogsApi.create({
        vehicle: { vehicleId: Number(maintForm.vehicleId) },
        maintenanceType: maintForm.maintenanceType,
        issue: maintForm.issue,
        description: maintForm.description,
        cost: Number(maintForm.cost),
        startDate: maintForm.startDate,
      });
      toast.success('Maintenance logged (vehicle moved to IN_SHOP).');
      setShowMaintForm(false);
      setMaintForm(emptyMaintForm);
      reloadAll();
    } catch (err) {
      setMaintErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not log maintenance');
    } finally {
      setSavingMaint(false);
    }
  }

  async function completeMaintenance(m) {
    try {
      await maintenanceLogsApi.update(m.maintenanceId, {
        ...m,
        vehicle: { vehicleId: m.vehicle?.vehicleId },
        status: 'COMPLETED',
        endDate: new Date().toISOString().slice(0, 10),
      });
      toast.success(`Service completed for ${m.vehicle?.registrationNumber}. Vehicle returned to AVAILABLE.`);
      reloadAll();
    } catch (err) {
      toast.error(err.message || 'Could not complete maintenance');
    }
  }

  async function submitFuel(e) {
    e.preventDefault();
    setSavingFuel(true);
    setFuelErrors({});
    try {
      await fuelLogsApi.create({
        vehicle: { vehicleId: Number(fuelForm.vehicleId) },
        fuelDate: fuelForm.fuelDate,
        liters: Number(fuelForm.liters),
        cost: Number(fuelForm.cost),
        odometerReading: Number(fuelForm.odometerReading),
        remarks: fuelForm.remarks,
      });
      toast.success('Fuel log recorded.');
      setShowFuelForm(false);
      setFuelForm(emptyFuelForm);
      reloadAll();
    } catch (err) {
      setFuelErrors(err.response?.data?.fieldErrors || { _general: err.message });
      toast.error(err.message || 'Could not log fuel');
    } finally {
      setSavingFuel(false);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      if (deleteTarget.kind === 'maint') {
        await maintenanceLogsApi.remove(deleteTarget.id);
      } else {
        await fuelLogsApi.remove(deleteTarget.id);
      }
      toast.info('Record deleted.');
      setDeleteTarget(null);
      reloadAll();
    } catch (err) {
      toast.error(err.message || 'Delete failed');
    } finally {
      setDeleting(false);
    }
  }

  const mi = intel.data;

  return (
    <section>
      <Topbar
        eyebrow={role === 'DRIVER' ? 'Fuel & Vehicle Care' : role === 'SAFETY_OFFICER' ? 'Inspection & Health' : 'Fleet Health & Telemetry'}
        title={role === 'DRIVER' ? 'Fuel Refill Log & Vehicle Status' : role === 'SAFETY_OFFICER' ? 'Maintenance Intelligence & Shop' : role === 'FINANCIAL_ANALYST' ? 'Fuel & Service Costs' : 'Maintenance Intelligence & Fuel'}
        desc={
          role === 'DRIVER'
            ? 'Record fuel refills with odometer readings and view active vehicle service alerts'
            : 'Rule-based preventive alerts, vehicle risk scoring, service work orders, and fuel logs'
        }
        actions={
          <>
            {canManageFuel && (
              <button type="button" className="btn" onClick={() => setShowFuelForm(true)}>
                <Fuel size={14} /> Log fuel
              </button>
            )}
            {canManageMaint && (
              <button type="button" className="btn amber" onClick={() => setShowMaintForm(true)}>
                <Plus size={14} /> Log maintenance
              </button>
            )}
          </>
        }
      />

      {mi && (
        <div className="stat-row">
          <StatCard label="Fleet Monitored" value={mi.totalVehicles} delta="Active health tracking" icon={Wrench} iconTone="blue" />
          <StatCard label="Healthy Vehicles" value={mi.healthyCount} deltaTone="up" delta="Within service intervals" icon={ShieldCheck} iconTone="green" />
          <StatCard label="Attention Needed" value={mi.attentionNeededCount} deltaTone="warn" delta="Due soon or fuel drop" icon={AlertTriangle} iconTone="amber" />
          <StatCard label="Critical / In Shop" value={mi.criticalCount} deltaTone={mi.criticalCount > 0 ? 'bad' : 'up'} delta={`${mi.alerts.length} total alert(s)`} icon={AlertTriangle} iconTone="red" />
        </div>
      )}

      {mi && (
        <div className="two-col">
          <div className="panel">
            <div className="panel-head">
              <div>
                <h3>Vehicle Health &amp; Risk Matrix</h3>
                <div className="sub">Configurable odometer &amp; efficiency thresholds</div>
              </div>
            </div>
            <div className="panel-body">
              <table>
                <thead>
                  <tr>
                    <th>Vehicle</th>
                    <th>Since Last Service</th>
                    <th>Fuel Trend</th>
                    <th>Risk Score</th>
                    <th>Health</th>
                  </tr>
                </thead>
                <tbody>
                  {mi.vehicleHealthSummaries.map((vh) => (
                    <tr key={vh.vehicleId}>
                      <td>
                        <span className="row-name">{vh.registrationNumber}</span>
                        <div className="row-sub">{vh.vehicleName} · {statusLabel(vh.status)}</div>
                      </td>
                      <td className="mono">
                        {number(vh.currentOdometer - vh.lastServiceOdometer, 0)} / {number(vh.serviceIntervalKm, 0)} km
                        <div className="row-sub">
                          {vh.kmUntilNextService <= 0
                            ? `Overdue by ${number(Math.abs(vh.kmUntilNextService), 0)} km`
                            : `${number(vh.kmUntilNextService, 0)} km remaining`}
                        </div>
                      </td>
                      <td className="mono">
                        {number(vh.observedKmPerLiter, 1)} km/L
                        {vh.efficiencyChangePercent !== 0 && (
                          <div className="row-sub" style={{ color: vh.efficiencyChangePercent < 0 ? 'var(--red-ink)' : 'var(--green-ink)' }}>
                            {vh.efficiencyChangePercent > 0 ? '+' : ''}{vh.efficiencyChangePercent}% trend
                          </div>
                        )}
                      </td>
                      <td className="mono">{number(vh.riskScore, 0)} / 100</td>
                      <td>
                        <Chip tone={vh.healthStatus === 'HEALTHY' ? 'green' : vh.healthStatus === 'ATTENTION' ? 'amber' : 'red'}>
                          {vh.healthStatus}
                        </Chip>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="panel">
            <div className="panel-head">
              <h3>Explainable Maintenance Alerts</h3>
              <span className="sub">{mi.alerts.length} active</span>
            </div>
            <div className="panel-body">
              <DataFrame isEmpty={mi.alerts.length === 0} emptyLabel="All vehicles are within maintenance thresholds.">
                {mi.alerts.map((a, i) => (
                  <div className="alert-item" key={`${a.vehicleId}-${a.alertType}-${i}`}>
                    <div className={`alert-icon ${a.severity === 'CRITICAL' ? 'red' : 'amber'}`}>
                      {a.severity === 'CRITICAL' ? '!' : '⏱'}
                    </div>
                    <div className="alert-text">
                      <b>{a.title} — {a.registrationNumber}</b>
                      <span>{a.explanation}</span>
                      <span style={{ color: 'var(--blue-ink)', marginTop: 3 }}>Recommended: {a.recommendedAction}</span>
                    </div>
                  </div>
                ))}
              </DataFrame>
            </div>
          </div>
        </div>
      )}

      <div className="panel">
        <div className="panel-head">
          <h3>Maintenance Work Orders</h3>
          <span className="sub">{maintenance.data?.filter((m) => m.status === 'ACTIVE').length ?? 0} active</span>
        </div>
        <div className="panel-body">
          <DataFrame
            loading={maintenance.loading}
            error={maintenance.error}
            onRetry={maintenance.reload}
            isEmpty={(maintenance.data || []).length === 0}
            emptyLabel="No maintenance logged yet."
          >
            <table>
              <thead><tr><th>Vehicle</th><th>Type</th><th>Issue</th><th>Cost</th><th>Start</th><th>Status</th>{canManageMaint && <th>Actions</th>}</tr></thead>
              <tbody>
                {(maintenance.data || []).map((m) => (
                  <tr key={m.maintenanceId}>
                    <td className="mono">{m.vehicle?.registrationNumber || '—'}</td>
                    <td>{m.maintenanceType}</td>
                    <td>{m.issue}</td>
                    <td className="mono">{currency(m.cost)}</td>
                    <td className="mono">{dateShort(m.startDate)}</td>
                    <td><Chip tone={toneFor(m.status)}>{statusLabel(m.status)}</Chip></td>
                    {canManageMaint && (
                      <td>
                        <div style={{ display: 'flex', gap: 6 }}>
                          {m.status === 'ACTIVE' && (
                            <button type="button" className="btn sm green" onClick={() => completeMaintenance(m)}>
                              <CheckCircle2 size={12} /> Complete
                            </button>
                          )}
                          <button
                            type="button"
                            className="btn sm ghost"
                            onClick={() => setDeleteTarget({ kind: 'maint', id: m.maintenanceId, label: m.issue })}
                            title="Delete maintenance log"
                          >
                            <Trash2 size={13} />
                          </button>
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

      <div className="panel">
        <div className="panel-head">
          <h3>Fuel Logs</h3>
          <span className="sub">{(fuel.data || []).length} entries</span>
        </div>
        <div className="panel-body">
          <DataFrame
            loading={fuel.loading}
            error={fuel.error}
            onRetry={fuel.reload}
            isEmpty={(fuel.data || []).length === 0}
            emptyLabel="No fuel logs yet."
          >
            <table>
              <thead><tr><th>Vehicle</th><th>Date</th><th>Litres</th><th>Cost</th><th>Odometer</th><th>Efficiency</th>{canManageFuel && <th>Actions</th>}</tr></thead>
              <tbody>
                {(fuel.data || []).map((f) => {
                  const kmPerL = f.fuelConsumed && f.liters ? f.fuelConsumed / f.liters : null;
                  return (
                    <tr key={f.fuelLogId}>
                      <td className="mono">{f.vehicle?.registrationNumber || '—'}</td>
                      <td className="mono">{dateShort(f.fuelDate)}</td>
                      <td className="mono">{number(f.liters, 1)} L</td>
                      <td className="mono">{currency(f.cost)}</td>
                      <td className="mono">{number(f.odometerReading)} km</td>
                      <td>{kmPerL ? <Chip tone={efficiencyTone(kmPerL)}>{kmPerL.toFixed(1)} km/l</Chip> : '—'}</td>
                      {canManageFuel && (
                        <td>
                          <button
                            type="button"
                            className="btn sm ghost"
                            onClick={() => setDeleteTarget({ kind: 'fuel', id: f.fuelLogId, label: `${f.liters}L fuel log` })}
                            title="Delete fuel log"
                          >
                            <Trash2 size={13} />
                          </button>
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

      {showMaintForm && (
        <Modal
          title="Log maintenance"
          onClose={() => setShowMaintForm(false)}
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowMaintForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="maint-form" disabled={savingMaint}>{savingMaint ? 'Saving…' : 'Log maintenance'}</button>
            </>
          }
        >
          <form id="maint-form" onSubmit={submitMaintenance} style={{ display: 'contents' }}>
            {maintErrors._general && <div className="field-error">{maintErrors._general}</div>}
            <Field label="Vehicle" error={maintErrors.vehicle}>
              <select required value={maintForm.vehicleId} onChange={(e) => setMaintForm((f) => ({ ...f, vehicleId: e.target.value }))}>
                <option value="">Select vehicle…</option>
                {(vehicles.data || []).map((v) => (
                  <option key={v.vehicleId} value={v.vehicleId}>{v.registrationNumber} — {v.vehicleName}</option>
                ))}
              </select>
            </Field>
            <Field label="Maintenance type" error={maintErrors.maintenanceType}>
              <input required value={maintForm.maintenanceType} onChange={(e) => setMaintForm((f) => ({ ...f, maintenanceType: e.target.value }))} placeholder="Engine service" />
            </Field>
            <Field label="Issue" error={maintErrors.issue}>
              <input required value={maintForm.issue} onChange={(e) => setMaintForm((f) => ({ ...f, issue: e.target.value }))} placeholder="Overheating on long haul" />
            </Field>
            <Field label="Description">
              <textarea rows={3} value={maintForm.description} onChange={(e) => setMaintForm((f) => ({ ...f, description: e.target.value }))} />
            </Field>
            <Field label="Cost (₹)" error={maintErrors.cost}>
              <input required type="number" min="0" step="0.01" value={maintForm.cost} onChange={(e) => setMaintForm((f) => ({ ...f, cost: e.target.value }))} />
            </Field>
            <Field label="Start date" error={maintErrors.startDate}>
              <input required type="date" value={maintForm.startDate} onChange={(e) => setMaintForm((f) => ({ ...f, startDate: e.target.value }))} />
            </Field>
          </form>
        </Modal>
      )}

      {showFuelForm && (
        <Modal
          title="Log fuel"
          onClose={() => setShowFuelForm(false)}
          footer={
            <>
              <button type="button" className="btn ghost" onClick={() => setShowFuelForm(false)}>Cancel</button>
              <button type="submit" className="btn amber" form="fuel-form" disabled={savingFuel}>{savingFuel ? 'Saving…' : 'Log fuel'}</button>
            </>
          }
        >
          <form id="fuel-form" onSubmit={submitFuel} style={{ display: 'contents' }}>
            {fuelErrors._general && <div className="field-error">{fuelErrors._general}</div>}
            <Field label="Vehicle" error={fuelErrors.vehicle}>
              <select required value={fuelForm.vehicleId} onChange={(e) => setFuelForm((f) => ({ ...f, vehicleId: e.target.value }))}>
                <option value="">Select vehicle…</option>
                {(vehicles.data || []).map((v) => (
                  <option key={v.vehicleId} value={v.vehicleId}>{v.registrationNumber} — {v.vehicleName}</option>
                ))}
              </select>
            </Field>
            <Field label="Fuel date" error={fuelErrors.fuelDate}>
              <input required type="date" value={fuelForm.fuelDate} onChange={(e) => setFuelForm((f) => ({ ...f, fuelDate: e.target.value }))} />
            </Field>
            <Field label="Litres" error={fuelErrors.liters}>
              <input required type="number" min="0.1" step="0.1" value={fuelForm.liters} onChange={(e) => setFuelForm((f) => ({ ...f, liters: e.target.value }))} />
            </Field>
            <Field label="Cost (₹)" error={fuelErrors.cost}>
              <input required type="number" min="1" step="0.01" value={fuelForm.cost} onChange={(e) => setFuelForm((f) => ({ ...f, cost: e.target.value }))} />
            </Field>
            <Field label="Odometer reading (km)" error={fuelErrors.odometerReading}>
              <input required type="number" min="0" step="0.1" value={fuelForm.odometerReading} onChange={(e) => setFuelForm((f) => ({ ...f, odometerReading: e.target.value }))} />
            </Field>
            <Field label="Remarks">
              <input value={fuelForm.remarks} onChange={(e) => setFuelForm((f) => ({ ...f, remarks: e.target.value }))} />
            </Field>
          </form>
        </Modal>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete Log?"
        message={`Delete "${deleteTarget?.label}" permanently?`}
        confirmLabel="Delete"
        confirmTone="red"
        busy={deleting}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </section>
  );
}
