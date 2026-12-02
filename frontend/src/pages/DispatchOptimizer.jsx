import { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Sparkles, MapPin, SlidersHorizontal, Send, CheckCircle2, AlertTriangle, Lightbulb } from 'lucide-react';
import {
  ResponsiveContainer,
  RadarChart,
  PolarGrid,
  PolarAngleAxis,
  Radar,
  Tooltip,
} from 'recharts';
import { Topbar, Chip, DataFrame } from '../components/ui';
import { Field } from '../components/Modal';
import RouteMap from '../components/RouteMap';
import { dispatchApi, routesApi } from '../api/intelligence';
import { tripsApi } from '../api/trips';
import { useToast } from '../context/ToastContext';
import { currency, number } from '../lib/format';

const OBJECTIVES = [
  { value: 'BALANCED', label: 'Balanced', desc: 'Cost, profit, fuel & safety' },
  { value: 'HIGHEST_PROFIT', label: 'Highest Profit', desc: 'Maximizes net margin' },
  { value: 'LOWEST_COST', label: 'Lowest Cost', desc: 'Minimizes operating spend' },
  { value: 'BEST_FUEL_EFFICIENCY', label: 'Best Fuel', desc: 'Lowest litres & CO₂' },
  { value: 'LOWEST_RISK', label: 'Lowest Risk', desc: 'Safety & low wear priority' },
];

const ROUTE_PRESETS = [
  { label: 'Coimbatore → Chennai', source: 'Coimbatore', destination: 'Chennai', distance: '505', cargo: '2200', revenue: '32000' },
  { label: 'Bengaluru → Hyderabad', source: 'Bengaluru', destination: 'Hyderabad', distance: '570', cargo: '3000', revenue: '38500' },
  { label: 'Coimbatore → Kochi', source: 'Coimbatore', destination: 'Kochi', distance: '195', cargo: '1400', revenue: '16500' },
  { label: 'Chennai → Madurai', source: 'Chennai', destination: 'Madurai', distance: '462', cargo: '8200', revenue: '41000' },
];

const FUEL_PRESETS = [
  { label: 'Chennai ₹101', price: '101' },
  { label: 'Bengaluru ₹102', price: '102' },
  { label: 'Delhi ₹88', price: '88' },
  { label: 'CNG ₹84', price: '84' },
];

const BUFFER_OPTIONS = [
  { label: 'Standard (0%)', pct: 0 },
  { label: 'Peak Traffic (+10%)', pct: 10 },
  { label: 'Weather / Detour (+20%)', pct: 20 },
];

export default function DispatchOptimizer() {
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();

  const [form, setForm] = useState(() => ({
    source: location.state?.source || 'Coimbatore',
    destination: location.state?.destination || 'Chennai',
    cargoWeight: location.state?.cargoWeight || '2200',
    plannedDistance: location.state?.plannedDistance || '505',
    expectedRevenue: location.state?.expectedRevenue || '32000',
    plannedDepartureDate: new Date().toISOString().slice(0, 16),
    objective: 'HIGHEST_PROFIT',
    fuelPricePerLiter: location.state?.fuelPricePerLiter || '100',
  }));

  const [useCustomWeights, setUseCustomWeights] = useState(false);
  const [weights, setWeights] = useState({
    cost: 20,
    profit: 25,
    fuelEfficiency: 15,
    utilization: 15,
    maintenanceRisk: 15,
    driverEligibility: 10,
  });

  const [loading, setLoading] = useState(false);
  const [routeLoading, setRouteLoading] = useState(false);
  const [dispatching, setDispatching] = useState(false);
  const [result, setResult] = useState(null);
  const [selectedCandidate, setSelectedCandidate] = useState(null);
  const [routeData, setRouteData] = useState(null);
  const [activeAltIdx, setActiveAltIdx] = useState(0);
  const [bufferPct, setBufferPct] = useState(0);
  const [targetMarginPct, setTargetMarginPct] = useState(25);
  const [error, setError] = useState('');

  // Preload initial corridor route so the English map opens directly on the India corridor
  useEffect(() => {
    routesApi
      .estimate({ source: form.source, destination: form.destination })
      .then((est) => {
        setRouteData(est);
        setActiveAltIdx(0);
      })
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const active = selectedCandidate || result?.bestRecommendation;

  const radarData = useMemo(() => {
    if (!active) return [];
    const b = active.scoreBreakdown;
    return [
      { metric: 'Cost', score: b.costScore },
      { metric: 'Profit', score: b.profitScore },
      { metric: 'Fuel', score: b.fuelScore },
      { metric: 'Utilization', score: b.utilizationScore },
      { metric: 'Maint. Safe', score: b.maintenanceSafetyScore },
      { metric: 'Driver', score: b.driverScore },
    ];
  }, [active]);

  function applyPreset(p) {
    setForm((f) => ({
      ...f,
      source: p.source,
      destination: p.destination,
      plannedDistance: p.distance,
      cargoWeight: p.cargo,
      expectedRevenue: p.revenue,
    }));
    routesApi
      .estimate({ source: p.source, destination: p.destination })
      .then((est) => {
        setRouteData(est);
        setActiveAltIdx(0);
        setForm((f) => ({ ...f, plannedDistance: String(est.distanceKm) }));
      })
      .catch(() => {});
  }

  function selectRouteAlternative(idx) {
    setActiveAltIdx(idx);
    const alt = routeData?.alternatives?.[idx];
    if (alt) {
      setForm((f) => ({ ...f, plannedDistance: String(alt.distanceKm) }));
    }
  }

  async function estimateRoute() {
    if (!form.source.trim() || !form.destination.trim()) {
      toast.warn('Enter source and destination first.');
      return;
    }
    setRouteLoading(true);
    try {
      const est = await routesApi.estimate({
        source: form.source.trim(),
        destination: form.destination.trim(),
      });
      setRouteData(est);
      setActiveAltIdx(0);
      setForm((f) => ({ ...f, plannedDistance: String(est.distanceKm) }));
      toast.info(
        `Route estimated: ${est.distanceKm} km${est.alternatives?.length > 1 ? ` (${est.alternatives.length} corridors found)` : ''}`
      );
    } catch (err) {
      toast.error(err.message || 'Route estimation failed');
    } finally {
      setRouteLoading(false);
    }
  }

  const effectiveDistanceKm = useMemo(() => {
    const base = Number(form.plannedDistance || 0);
    return Number((base * (1 + bufferPct / 100)).toFixed(1));
  }, [form.plannedDistance, bufferPct]);

  async function runOptimizer(e) {
    e.preventDefault();
    setLoading(true);
    setError('');
    try {
      const payload = {
        source: form.source.trim(),
        destination: form.destination.trim(),
        cargoWeight: Number(form.cargoWeight),
        plannedDistance: effectiveDistanceKm > 0 ? effectiveDistanceKm : Number(form.plannedDistance),
        expectedRevenue: Number(form.expectedRevenue || 0),
        plannedDepartureDate: form.plannedDepartureDate ? `${form.plannedDepartureDate}:00` : null,
        objective: form.objective,
        fuelPricePerLiter: form.fuelPricePerLiter ? Number(form.fuelPricePerLiter) : 100,
        customWeights: useCustomWeights ? weights : null,
      };
      const res = await dispatchApi.recommend(payload);
      setResult(res);
      setSelectedCandidate(res.bestRecommendation || null);
      if (form.source && form.destination) {
        routesApi.estimate({ source: form.source, destination: form.destination })
          .then((est) => {
            setRouteData(est);
            setActiveAltIdx(0);
          })
          .catch(() => {});
      }
    } catch (err) {
      setError(err.message || 'Failed to run dispatch optimizer');
      toast.error(err.message || 'Optimizer error');
    } finally {
      setLoading(false);
    }
  }

  async function createAndDispatch(candidate, dispatchImmediately) {
    if (!candidate) return;
    setDispatching(true);
    try {
      const alt = routeData?.alternatives?.[activeAltIdx];
      const tripPayload = {
        source: form.source.trim(),
        destination: form.destination.trim(),
        cargoWeight: Number(form.cargoWeight),
        plannedDistance: Number(form.plannedDistance),
        revenue: Number(form.expectedRevenue || 0),
        plannedDepartureDate: form.plannedDepartureDate ? `${form.plannedDepartureDate}:00` : null,
        status: dispatchImmediately ? 'DISPATCHED' : 'DRAFT',
        optimizationObjective: result?.objective || form.objective,
        recommendationScore: candidate.recommendationScore,
        estimatedFuelLiters: candidate.estimatedFuelLiters,
        estimatedFuelCost: candidate.estimatedFuelCost,
        estimatedTollCost: candidate.estimatedTollCost,
        estimatedDriverAllowance: candidate.estimatedDriverAllowance,
        estimatedOtherCost: candidate.estimatedOtherCost,
        estimatedTotalCost: candidate.estimatedTotalCost,
        estimatedCo2Kg: candidate.estimatedCo2Kg,
        sourceLat: routeData?.sourceLat ?? null,
        sourceLng: routeData?.sourceLng ?? null,
        destLat: routeData?.destLat ?? null,
        destLng: routeData?.destLng ?? null,
        routeDistanceKm: alt?.distanceKm ?? routeData?.distanceKm ?? Number(form.plannedDistance),
        routeDurationMinutes: alt?.durationMinutes ?? routeData?.durationMinutes ?? null,
        vehicle: { vehicleId: candidate.vehicleId },
        driver: { driverId: candidate.driverId },
      };
      const created = await tripsApi.create(tripPayload);
      toast.success(
        dispatchImmediately
          ? `Trip #${created.tripId} dispatched with ${candidate.registrationNumber} & ${candidate.driverName}!`
          : `Draft Trip #${created.tripId} saved.`
      );
      navigate('/trips');
    } catch (err) {
      toast.error(err.message || 'Could not create trip');
    } finally {
      setDispatching(false);
    }
  }

  function sendToSimulator() {
    if (!result?.recommendations?.length) return;
    const uniqueVehicles = [];
    const seen = new Set();
    for (const r of result.recommendations) {
      if (!seen.has(r.vehicleId)) {
        seen.add(r.vehicleId);
        uniqueVehicles.push(r);
      }
      if (uniqueVehicles.length >= 3) break;
    }
    navigate('/simulator', {
      state: {
        presetScenarios: uniqueVehicles.map((c, idx) => ({
          scenarioName: `Scenario ${String.fromCharCode(65 + idx)} — ${c.registrationNumber}`,
          vehicleId: String(c.vehicleId),
          plannedDistanceKm: String(form.plannedDistance),
          cargoWeightKg: String(form.cargoWeight),
          fuelPricePerLiter: String(form.fuelPricePerLiter || 100),
          expectedRevenue: String(form.expectedRevenue || 0),
          routeLabel: `${form.source} -> ${form.destination}`,
        })),
      },
    });
  }

  const insights = result?.smartInsights;

  return (
    <section>
      <Topbar
        eyebrow="Signature Decision Engine"
        title="Intelligent Dispatch Optimizer"
        desc="Score every eligible vehicle-driver pair and compare live multi-corridor routes"
      />

      <div className="two-col">
        <form className="panel" onSubmit={runOptimizer}>
          <div className="panel-head">
            <div>
              <h3>Trip &amp; Optimization Parameters</h3>
              <div className="sub">Backed by real vehicle fuel logs, maintenance history, and driver compliance</div>
            </div>
            <button type="button" className="btn sm" onClick={estimateRoute} disabled={routeLoading}>
              <MapPin size={13} /> {routeLoading ? 'Estimating…' : 'Estimate Route via Map'}
            </button>
          </div>
          <div className="panel-pad" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            {error && <div className="error-state" style={{ margin: 0 }}>{error}</div>}

            <div className="preset-chips">
              <span className="row-sub" style={{ alignSelf: 'center', marginRight: 4 }}>Presets:</span>
              {ROUTE_PRESETS.map((p) => (
                <button type="button" key={p.label} className="preset-chip" onClick={() => applyPreset(p)}>
                  {p.label}
                </button>
              ))}
            </div>

            <div className="form-grid">
              <Field label="Source">
                <input required value={form.source} onChange={(e) => setForm({ ...form, source: e.target.value })} placeholder="Coimbatore" />
              </Field>
              <Field label="Destination">
                <input required value={form.destination} onChange={(e) => setForm({ ...form, destination: e.target.value })} placeholder="Chennai" />
              </Field>
              <Field label="Cargo weight (kg)">
                <input required type="number" min="1" step="1" value={form.cargoWeight} onChange={(e) => setForm({ ...form, cargoWeight: e.target.value })} />
              </Field>
              <Field label="Planned distance (km)">
                <input required type="number" min="1" step="0.1" value={form.plannedDistance} onChange={(e) => setForm({ ...form, plannedDistance: e.target.value })} />
              </Field>
              <Field label="Expected revenue (₹)">
                <input required type="number" min="0" step="10" value={form.expectedRevenue} onChange={(e) => setForm({ ...form, expectedRevenue: e.target.value })} />
              </Field>
              <Field label="Fuel price (₹ / litre)">
                <input required type="number" min="1" step="0.5" value={form.fuelPricePerLiter} onChange={(e) => setForm({ ...form, fuelPricePerLiter: e.target.value })} />
              </Field>
              <Field label="Planned departure">
                <input type="datetime-local" value={form.plannedDepartureDate} onChange={(e) => setForm({ ...form, plannedDepartureDate: e.target.value })} />
              </Field>
              <Field label="Corridor Traffic / Weather Buffer">
                <div className="preset-chips" style={{ marginTop: 4 }}>
                  {BUFFER_OPTIONS.map((b) => (
                    <button
                      type="button"
                      key={b.pct}
                      className={`preset-chip ${bufferPct === b.pct ? 'active' : ''}`}
                      style={bufferPct === b.pct ? { borderColor: 'var(--primary)', background: 'var(--primary-soft)', color: 'var(--ink)' } : undefined}
                      onClick={() => setBufferPct(b.pct)}
                    >
                      {b.label}
                    </button>
                  ))}
                </div>
                {bufferPct > 0 && (
                  <div className="row-sub" style={{ marginTop: 4 }}>
                    Buffered distance used in scoring: <b className="mono">{effectiveDistanceKm} km</b>
                  </div>
                )}
              </Field>
            </div>

            <div className="preset-chips">
              <span className="row-sub" style={{ alignSelf: 'center', marginRight: 4 }}>Fuel city rates:</span>
              {FUEL_PRESETS.map((fp) => (
                <button
                  type="button"
                  key={fp.label}
                  className="preset-chip"
                  onClick={() => setForm((f) => ({ ...f, fuelPricePerLiter: fp.price }))}
                >
                  {fp.label}
                </button>
              ))}
            </div>

            <div className="field">
              <label>Optimization Objective</label>
              <div className="obj-grid">
                {OBJECTIVES.map((o) => (
                  <button
                    type="button"
                    key={o.value}
                    className={`obj-card ${form.objective === o.value ? 'active' : ''}`}
                    onClick={() => setForm({ ...form, objective: o.value })}
                  >
                    <b>{o.label}</b>
                    <span>{o.desc}</span>
                  </button>
                ))}
              </div>
            </div>

            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 10, paddingTop: 4 }}>
              <label style={{ display: 'flex', alignItems: 'center', gap: 7, fontSize: 12.5, color: 'var(--ink-soft)', cursor: 'pointer' }}>
                <input type="checkbox" checked={useCustomWeights} onChange={(e) => setUseCustomWeights(e.target.checked)} />
                Override scoring weights manually
              </label>
              <button type="submit" className="btn primary" disabled={loading}>
                <Sparkles size={14} /> {loading ? 'Evaluating Fleet…' : 'Generate Recommendations'}
              </button>
            </div>

            {useCustomWeights && (
              <div className="form-grid three" style={{ background: 'var(--panel-alt)', padding: 12, borderRadius: 10, border: '1px solid var(--line)' }}>
                {Object.entries(weights).map(([k, val]) => (
                  <Field key={k} label={`${k} (${val})`}>
                    <input
                      type="range"
                      min="0"
                      max="100"
                      value={val}
                      onChange={(e) => setWeights({ ...weights, [k]: Number(e.target.value) })}
                    />
                  </Field>
                ))}
              </div>
            )}
          </div>
        </form>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Route Intelligence Preview</h3>
              <div className="sub">English Esri Map + OSRM multi-corridor routing</div>
            </div>
          </div>
          <div className="panel-pad" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {routeData?.alternatives?.length > 1 && (
              <div className="tab-pill">
                {routeData.alternatives.map((alt, idx) => (
                  <button
                    type="button"
                    key={alt.index}
                    className={activeAltIdx === idx ? 'on' : ''}
                    onClick={() => selectRouteAlternative(idx)}
                  >
                    {alt.label} · {number(alt.distanceKm, 0)} km
                  </button>
                ))}
              </div>
            )}
            <RouteMap route={routeData} activeAlternativeIndex={activeAltIdx} height={320} />
          </div>
        </div>
      </div>

      {result && (
        <>
          {result.operationalWarnings?.length > 0 && (
            <div className="banner amber">
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <AlertTriangle size={16} />
                <span><strong>Operational Warnings:</strong> {result.operationalWarnings.join(' · ')}</span>
              </div>
            </div>
          )}

          {insights && insights.highlights?.length > 0 && (
            <div className="banner green">
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                <Lightbulb size={16} />
                <strong>Decision Insights:</strong>
                <span>{insights.highlights.join(' · ')}</span>
              </div>
              <Chip tone={insights.marginHealth === 'STRONG' ? 'green' : insights.marginHealth === 'MODERATE' ? 'blue' : 'amber'}>
                Margin: {insights.marginHealth}
              </Chip>
            </div>
          )}

          <div className="banner blue">
            <div>
              <strong>Scoring Formula:</strong> <span className="mono">{result.scoringFormula}</span>
            </div>
            <div className="mono">
              Evaluated {result.totalVehiclesEvaluated} vehicles × {result.totalDriversEvaluated} drivers → {result.eligibleCombinationsCount} eligible pairs
            </div>
          </div>

          {active ? (
            <div className="panel hero-rec">
              <div className="panel-head">
                <div>
                  <Chip tone={active.rank === 1 ? 'blue' : 'grey'}>
                    {active.rank === 1 ? '★ Top Recommended Pair' : `Selected Alternative #${active.rank}`}
                  </Chip>
                  <h3 style={{ marginTop: 8, fontSize: 19 }}>
                    {active.registrationNumber} ({active.vehicleName}) + {active.driverName}
                  </h3>
                  <div className="sub">
                    {active.vehicleType} · {active.fuelType} · Capacity {number(active.maximumLoadCapacity)} kg ({number(active.utilizationPercent, 1)}% utilized) · Driver safety {active.driverSafetyScore}/100
                  </div>
                </div>
                <div style={{ textAlign: 'right' }}>
                  <div className="score-pill">{number(active.recommendationScore, 1)} / 100</div>
                  <div className="row-sub" style={{ marginTop: 4 }}>Optimization Score</div>
                </div>
              </div>

              <div className="panel-pad">
                <div className="stat-row" style={{ marginBottom: 16 }}>
                  <div className="stat-card">
                    <div className="label">Est. Total Cost</div>
                    <div className="value">{currency(active.estimatedTotalCost)}</div>
                    <div className="delta">Fuel {currency(active.estimatedFuelCost)} + Expenses {currency(active.estimatedTripExpenses)}</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">Expected Profit</div>
                    <div className="value" style={{ color: Number(active.expectedProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                      {currency(active.expectedProfit)}
                    </div>
                    <div className="delta">{number(active.profitMarginPercent, 1)}% profit margin</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">Fuel Burn</div>
                    <div className="value">{number(active.estimatedFuelLiters, 1)} L</div>
                    <div className="delta">{number(active.effectiveKmPerLiter, 1)} km/L ({active.efficiencySource.replace(/_/g, ' ').toLowerCase()})</div>
                  </div>
                  <div className="stat-card">
                    <div className="label">Est. CO₂ Emissions</div>
                    <div className="value">{number(active.estimatedCo2Kg, 1)} kg</div>
                    <div className="delta">Maintenance risk {number(active.vehicleRiskScore, 0)}/100</div>
                  </div>
                </div>

                {(() => {
                  const totalCost = Number(active.estimatedTotalCost || 0);
                  const dist = effectiveDistanceKm > 0 ? effectiveDistanceKm : Number(form.plannedDistance || 1);
                  const marginRatio = Math.min(0.85, Math.max(0.05, Number(targetMarginPct) / 100));
                  const minQuote = Math.ceil(totalCost / (1 - marginRatio));
                  const minRatePerKm = minQuote / Math.max(1, dist);
                  return (
                    <div className="suggest-strip" style={{ marginBottom: 16 }}>
                      <div className="suggest-head">
                        <span className="suggest-head-title">
                          Break-Even &amp; Minimum Freight Quote Calculator
                        </span>
                        <div className="tab-pill">
                          {[15, 20, 25, 30].map((m) => (
                            <button
                              type="button"
                              key={m}
                              className={targetMarginPct === m ? 'on' : ''}
                              onClick={() => setTargetMarginPct(m)}
                            >
                              {m}% Margin
                            </button>
                          ))}
                        </div>
                      </div>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12, fontSize: 12.5 }}>
                        <span>
                          <strong>Break-Even Quote:</strong> <span className="mono">{currency(totalCost)}</span> ({currency(totalCost / Math.max(1, dist))}/km)
                        </span>
                        <span>
                          <strong>Min Freight Quote ({targetMarginPct}% Margin):</strong> <span className="mono" style={{ color: 'var(--green-ink)', fontWeight: 700 }}>{currency(minQuote)}</span> ({currency(minRatePerKm)}/km)
                        </span>
                        <button
                          type="button"
                          className="btn sm"
                          onClick={() => {
                            setForm((f) => ({ ...f, expectedRevenue: String(minQuote) }));
                            toast.info(`Updated Expected Revenue to ${currency(minQuote)} (${targetMarginPct}% margin target).`);
                          }}
                        >
                          Apply Freight Quote
                        </button>
                      </div>
                    </div>
                  );
                })()}

                <div className="two-col even" style={{ alignItems: 'center' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>Why this combination was recommended</div>
                    <ul style={{ margin: 0, paddingLeft: 18, fontSize: 12.5, color: 'var(--ink-soft)', lineHeight: 1.75 }}>
                      {active.explanations.map((ex, i) => <li key={i}>{ex}</li>)}
                    </ul>
                    {active.warnings?.length > 0 && (
                      <div className="field-error" style={{ marginTop: 8 }}>
                        Warnings: {active.warnings.join(' · ')}
                      </div>
                    )}

                    <div className="breakdown-grid" style={{ marginTop: 14 }}>
                      {[
                        ['Cost Efficiency', active.scoreBreakdown.costScore],
                        ['Profitability', active.scoreBreakdown.profitScore],
                        ['Fuel Efficiency', active.scoreBreakdown.fuelScore],
                        ['Load Utilization', active.scoreBreakdown.utilizationScore],
                        ['Maint. Safety', active.scoreBreakdown.maintenanceSafetyScore],
                        ['Driver Rating', active.scoreBreakdown.driverScore],
                      ].map(([label, val]) => (
                        <div className="breakdown-item" key={label}>
                          <div className="bk-top"><span>{label}</span><strong className="mono">{number(val, 1)}</strong></div>
                          <div className="bk-bar"><div className="bk-fill" style={{ width: `${Math.min(100, val)}%` }} /></div>
                        </div>
                      ))}
                    </div>
                  </div>

                  <div style={{ height: 260 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <RadarChart data={radarData}>
                        <PolarGrid stroke="var(--line)" />
                        <PolarAngleAxis dataKey="metric" tick={{ fontSize: 11, fill: '#94A3B8' }} />
                        <Tooltip contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                        <Radar name="Score" dataKey="score" stroke="#6366F1" fill="#6366F1" fillOpacity={0.28} strokeWidth={2.5} />
                      </RadarChart>
                    </ResponsiveContainer>
                  </div>
                </div>

                <div style={{ display: 'flex', gap: 10, marginTop: 18, flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                  <button type="button" className="btn" onClick={sendToSimulator}>
                    <SlidersHorizontal size={14} /> Compare in What-If Simulator
                  </button>
                  <button type="button" className="btn" disabled={dispatching} onClick={() => createAndDispatch(active, false)}>
                    <CheckCircle2 size={14} /> Save as Draft Trip
                  </button>
                  <button type="button" className="btn primary" disabled={dispatching} onClick={() => createAndDispatch(active, true)}>
                    <Send size={14} /> {dispatching ? 'Dispatching…' : 'Confirm & Dispatch Trip'}
                  </button>
                </div>
              </div>
            </div>
          ) : (
            <div className="panel">
              <DataFrame isEmpty emptyLabel="No eligible vehicle-driver combination satisfies all constraints. Review the rejection reasons below." />
            </div>
          )}

          <div className="panel">
            <div className="panel-head">
              <div>
                <h3>All Ranked Combinations</h3>
                <div className="sub">Click any row to inspect its radar profile, explanation &amp; sub-scores</div>
              </div>
            </div>
            <div className="panel-body">
              <DataFrame isEmpty={result.recommendations.length === 0} emptyLabel="No eligible pairs found.">
                <table>
                  <thead>
                    <tr>
                      <th>Rank</th>
                      <th>Vehicle</th>
                      <th>Driver</th>
                      <th>Score</th>
                      <th>Utilization</th>
                      <th>Fuel</th>
                      <th>Est. Cost</th>
                      <th>Expected Profit</th>
                      <th>Est. CO₂</th>
                    </tr>
                  </thead>
                  <tbody>
                    {result.recommendations.map((c) => (
                      <tr
                        key={`${c.vehicleId}-${c.driverId}`}
                        className={`clickable ${active?.vehicleId === c.vehicleId && active?.driverId === c.driverId ? 'selected-row' : ''}`}
                        onClick={() => setSelectedCandidate(c)}
                      >
                        <td className="mono">#{c.rank}</td>
                        <td>
                          <span className="row-name">{c.registrationNumber}</span>
                          <div className="row-sub">{c.vehicleName} · {c.fuelType}</div>
                        </td>
                        <td>
                          <span className="row-name">{c.driverName}</span>
                          <div className="row-sub">Safety {c.driverSafetyScore}/100</div>
                        </td>
                        <td><Chip tone={c.rank === 1 ? 'blue' : 'grey'}>{number(c.recommendationScore, 1)}</Chip></td>
                        <td className="mono">{number(c.utilizationPercent, 1)}%</td>
                        <td className="mono">{number(c.estimatedFuelLiters, 1)} L ({number(c.effectiveKmPerLiter, 1)} km/L)</td>
                        <td className="mono">{currency(c.estimatedTotalCost)}</td>
                        <td className="mono" style={{ color: Number(c.expectedProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)', fontWeight: 600 }}>
                          {currency(c.expectedProfit)} ({number(c.profitMarginPercent, 1)}%)
                        </td>
                        <td className="mono">{number(c.estimatedCo2Kg, 1)} kg</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </DataFrame>
            </div>
          </div>

          <div className="two-col even">
            <div className="panel">
              <div className="panel-head">
                <h3>Rejected Vehicles</h3>
                <span className="sub">{result.rejectedVehicles.length} excluded</span>
              </div>
              <div className="panel-body">
                <DataFrame isEmpty={result.rejectedVehicles.length === 0} emptyLabel="All fleet vehicles are eligible.">
                  {result.rejectedVehicles.map((rv) => (
                    <div className="alert-item" key={rv.id}>
                      <div className="alert-icon red">✕</div>
                      <div className="alert-text">
                        <b>{rv.name} <span className="mono">[{rv.status}]</span></b>
                        <span>{rv.secondaryInfo}</span>
                        <span style={{ color: 'var(--red-ink)' }}>{rv.reasons.join(' · ')}</span>
                      </div>
                    </div>
                  ))}
                </DataFrame>
              </div>
            </div>

            <div className="panel">
              <div className="panel-head">
                <h3>Rejected Drivers</h3>
                <span className="sub">{result.rejectedDrivers.length} excluded</span>
              </div>
              <div className="panel-body">
                <DataFrame isEmpty={result.rejectedDrivers.length === 0} emptyLabel="All drivers are eligible.">
                  {result.rejectedDrivers.map((rd) => (
                    <div className="alert-item" key={rd.id}>
                      <div className="alert-icon red">✕</div>
                      <div className="alert-text">
                        <b>{rd.name} <span className="mono">[{rd.status}]</span></b>
                        <span>{rd.secondaryInfo}</span>
                        <span style={{ color: 'var(--red-ink)' }}>{rd.reasons.join(' · ')}</span>
                      </div>
                    </div>
                  ))}
                </DataFrame>
              </div>
            </div>
          </div>
        </>
      )}
    </section>
  );
}
