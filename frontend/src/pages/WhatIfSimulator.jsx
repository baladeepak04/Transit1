import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Plus, Play, Trash2, TrendingUp, Wallet, Leaf, ShieldCheck, Sparkles, Flame } from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  Legend,
} from 'recharts';
import { Topbar, StatCard, Chip, DataFrame } from '../components/ui';
import { useApi } from '../lib/useApi';
import { vehiclesApi } from '../api/vehicles';
import { simulatorApi } from '../api/intelligence';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { can } from '../lib/roles';
import { currency, number } from '../lib/format';

export default function WhatIfSimulator() {
  const { user } = useAuth();
  const canUseDispatch = can(user?.role, 'useDispatchOptimizer');
  const location = useLocation();
  const navigate = useNavigate();
  const toast = useToast();
  const vehicles = useApi(() => vehiclesApi.list(), []);

  const [scenarios, setScenarios] = useState(() => {
    if (location.state?.presetScenarios?.length) {
      return location.state.presetScenarios;
    }
    return [
      {
        scenarioName: 'Scenario A (Baseline)',
        vehicleId: '',
        plannedDistanceKm: '300',
        cargoWeightKg: '1400',
        fuelPricePerLiter: '100',
        expectedRevenue: '24000',
        routeLabel: 'Coimbatore -> Bengaluru',
      },
      {
        scenarioName: 'Scenario B (Alt Vehicle)',
        vehicleId: '',
        plannedDistanceKm: '300',
        cargoWeightKg: '1400',
        fuelPricePerLiter: '100',
        expectedRevenue: '24000',
        routeLabel: 'Coimbatore -> Bengaluru',
      },
      {
        scenarioName: 'Scenario C (Longer + ₹110 Fuel)',
        vehicleId: '',
        plannedDistanceKm: '320',
        cargoWeightKg: '1400',
        fuelPricePerLiter: '110',
        expectedRevenue: '24000',
        routeLabel: 'Alternate Corridor',
      },
    ];
  });

  const [comparison, setComparison] = useState(null);
  const [running, setRunning] = useState(false);

  useEffect(() => {
    const list = vehicles.data || [];
    if (list.length === 0) return;
    setScenarios((prev) =>
      prev.map((s, idx) => {
        if (s.vehicleId) return s;
        const chosen = list[Math.min(idx === 1 ? 1 : 0, list.length - 1)];
        return { ...s, vehicleId: String(chosen.vehicleId) };
      })
    );
  }, [vehicles.data]);

  function updateScenario(index, field, value) {
    setScenarios((prev) => prev.map((s, i) => (i === index ? { ...s, [field]: value } : s)));
  }

  function addScenario() {
    const firstVeh = vehicles.data?.[0]?.vehicleId ? String(vehicles.data[0].vehicleId) : '';
    const letter = String.fromCharCode(65 + scenarios.length);
    setScenarios((prev) => [
      ...prev,
      {
        scenarioName: `Scenario ${letter}`,
        vehicleId: prev[0]?.vehicleId || firstVeh,
        plannedDistanceKm: prev[0]?.plannedDistanceKm || '300',
        cargoWeightKg: prev[0]?.cargoWeightKg || '1400',
        fuelPricePerLiter: prev[0]?.fuelPricePerLiter || '100',
        expectedRevenue: prev[0]?.expectedRevenue || '24000',
        routeLabel: prev[0]?.routeLabel || 'Custom Scenario',
      },
    ]);
  }

  function addDetourStressTest() {
    const base = scenarios[0];
    if (!base) return;
    const detourKm = (Number(base.plannedDistanceKm || 300) * 1.15).toFixed(1);
    setScenarios((prev) => [
      ...prev,
      {
        ...base,
        scenarioName: `Traffic / Detour (+15% · ${detourKm} km)`,
        plannedDistanceKm: String(detourKm),
        routeLabel: 'Corridor Detour Test',
      },
    ]);
  }

  function addFuelStressTest() {
    const base = scenarios[0];
    if (!base) return;
    const hikedFuel = Math.round(Number(base.fuelPricePerLiter || 100) * 1.15);
    setScenarios((prev) => [
      ...prev,
      {
        ...base,
        scenarioName: `Fuel Shock (+15% @ ₹${hikedFuel})`,
        fuelPricePerLiter: String(hikedFuel),
        routeLabel: 'Fuel Sensitivity Test',
      },
    ]);
  }

  function compareTopFleetVehicles() {
    const list = (vehicles.data || []).filter((v) => v.status !== 'RETIRED').slice(0, 4);
    if (!list.length) return;
    const base = scenarios[0] || {
      plannedDistanceKm: '350',
      cargoWeightKg: '1400',
      fuelPricePerLiter: '100',
      expectedRevenue: '26000',
      routeLabel: 'Fleet Benchmark',
    };
    setScenarios(
      list.map((v, i) => ({
        scenarioName: `${String.fromCharCode(65 + i)}: ${v.registrationNumber}`,
        vehicleId: String(v.vehicleId),
        plannedDistanceKm: base.plannedDistanceKm,
        cargoWeightKg: base.cargoWeightKg,
        fuelPricePerLiter: base.fuelPricePerLiter,
        expectedRevenue: base.expectedRevenue,
        routeLabel: `${v.vehicleName} (${v.fuelType})`,
      }))
    );
    toast.info(`Loaded ${list.length} fleet vehicles for comparison.`);
  }

  function removeScenario(index) {
    if (scenarios.length <= 1) return;
    setScenarios((prev) => prev.filter((_, i) => i !== index));
  }

  async function runSimulation(e) {
    e.preventDefault();
    if (scenarios.some((s) => !s.vehicleId)) {
      toast.warn('Select a vehicle for every scenario.');
      return;
    }
    setRunning(true);
    try {
      const payload = {
        scenarios: scenarios.map((s) => ({
          scenarioName: s.scenarioName.trim(),
          vehicleId: Number(s.vehicleId),
          plannedDistanceKm: Number(s.plannedDistanceKm),
          cargoWeightKg: Number(s.cargoWeightKg),
          fuelPricePerLiter: Number(s.fuelPricePerLiter),
          expectedRevenue: Number(s.expectedRevenue),
          routeLabel: s.routeLabel,
        })),
      };
      const res = await simulatorApi.compare(payload);
      setComparison(res);
    } catch (err) {
      toast.error(err.message || 'Simulation failed');
    } finally {
      setRunning(false);
    }
  }

  function promoteWinnerToDispatch() {
    const best = comparison?.results?.find((r) => r.scenarioName === comparison.bestProfitScenario) || comparison?.results?.[0];
    if (!best) return;
    navigate('/dispatch', {
      state: {
        cargoWeight: String(best.cargoWeightKg),
        plannedDistance: String(best.plannedDistanceKm),
        expectedRevenue: String(best.expectedRevenue),
        fuelPricePerLiter: String(best.fuelPricePerLiter),
      },
    });
  }

  return (
    <section>
      <Topbar
        eyebrow="Scenario Modeling"
        title="What-If Trip Simulator"
        desc="Test vehicle swaps, fuel price hikes, route detours, and revenue targets before dispatching"
        actions={
          <>
            <button type="button" className="btn" onClick={compareTopFleetVehicles}>
              <Sparkles size={14} /> Compare Fleet Vehicles
            </button>
            <button type="button" className="btn" onClick={addFuelStressTest}>
              <Flame size={14} /> +15% Fuel Shock
            </button>
            <button type="button" className="btn" onClick={addDetourStressTest}>
              +15% Route Detour
            </button>
            <button type="button" className="btn" onClick={addScenario}>
              <Plus size={14} /> Add Scenario
            </button>
          </>
        }
      />

      <div className="banner amber">
        <span>
          <strong>Pre-Dispatch Simulation Mode:</strong> Scenario results are estimates computed from live vehicle data and are <b>not</b> saved as trips.
        </span>
      </div>

      <form onSubmit={runSimulation}>
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Scenario Matrix ({scenarios.length})</h3>
              <div className="sub">Adjust any parameter to model cost, margin, and CO₂ sensitivity</div>
            </div>
            <button type="submit" className="btn amber" disabled={running || vehicles.loading}>
              <Play size={14} /> {running ? 'Simulating…' : 'Run What-If Comparison'}
            </button>
          </div>
          <div className="panel-body">
            <table>
              <thead>
                <tr>
                  <th>Scenario Name</th>
                  <th>Vehicle</th>
                  <th>Route Label</th>
                  <th>Distance (km)</th>
                  <th>Cargo (kg)</th>
                  <th>Fuel (₹/L)</th>
                  <th>Revenue (₹)</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {scenarios.map((s, idx) => (
                  <tr key={idx}>
                    <td>
                      <input
                        className="search"
                        style={{ minWidth: 155 }}
                        required
                        value={s.scenarioName}
                        onChange={(e) => updateScenario(idx, 'scenarioName', e.target.value)}
                      />
                    </td>
                    <td>
                      <select
                        className="search"
                        style={{ minWidth: 175 }}
                        required
                        value={s.vehicleId}
                        onChange={(e) => updateScenario(idx, 'vehicleId', e.target.value)}
                      >
                        <option value="">Select vehicle…</option>
                        {(vehicles.data || []).map((v) => (
                          <option key={v.vehicleId} value={v.vehicleId}>
                            {v.registrationNumber} — {v.vehicleName} ({v.fuelType})
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <input
                        className="search"
                        style={{ minWidth: 135 }}
                        value={s.routeLabel}
                        onChange={(e) => updateScenario(idx, 'routeLabel', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        className="search"
                        style={{ width: 92, minWidth: 80 }}
                        type="number"
                        min="1"
                        step="0.1"
                        required
                        value={s.plannedDistanceKm}
                        onChange={(e) => updateScenario(idx, 'plannedDistanceKm', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        className="search"
                        style={{ width: 92, minWidth: 80 }}
                        type="number"
                        min="1"
                        step="1"
                        required
                        value={s.cargoWeightKg}
                        onChange={(e) => updateScenario(idx, 'cargoWeightKg', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        className="search"
                        style={{ width: 85, minWidth: 75 }}
                        type="number"
                        min="1"
                        step="0.5"
                        required
                        value={s.fuelPricePerLiter}
                        onChange={(e) => updateScenario(idx, 'fuelPricePerLiter', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        className="search"
                        style={{ width: 105, minWidth: 95 }}
                        type="number"
                        min="0"
                        step="10"
                        required
                        value={s.expectedRevenue}
                        onChange={(e) => updateScenario(idx, 'expectedRevenue', e.target.value)}
                      />
                    </td>
                    <td>
                      {scenarios.length > 1 && (
                        <button type="button" className="btn sm ghost" onClick={() => removeScenario(idx)} title="Remove scenario">
                          <Trash2 size={14} />
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </form>

      {comparison && (
        <>
          <div className="stat-row">
            <StatCard
              label="Highest Profit Scenario"
              value={comparison.bestProfitScenario}
              delta="Best net return (Estimate)"
              deltaTone="up"
              icon={TrendingUp}
              iconTone="green"
            />
            <StatCard
              label="Lowest Operating Cost"
              value={comparison.lowestCostScenario}
              delta="Minimum fuel + trip expense"
              icon={Wallet}
              iconTone="blue"
            />
            <StatCard
              label="Lowest CO₂ Footprint"
              value={comparison.lowestEmissionsScenario}
              delta="Greenest option (Estimate)"
              deltaTone="up"
              icon={Leaf}
              iconTone="green"
            />
            <StatCard
              label="Persistence Status"
              value="Estimate Only"
              delta="Not saved to trips ledger"
              icon={ShieldCheck}
              iconTone="amber"
            />
          </div>

          <div className="two-col even">
            <div className="panel">
              <div className="panel-head">
                <div>
                  <h3>Cost vs Expected Profit Comparison</h3>
                  <div className="sub">All values in ₹ (Estimates)</div>
                </div>
              </div>
              <div className="panel-pad" style={{ height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={comparison.results}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                    <XAxis dataKey="scenarioName" tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                    <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} />
                    <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    <Bar dataKey="estimatedTotalCost" name="Est. Cost" fill="#EF4444" radius={[6, 6, 0, 0]} />
                    <Bar dataKey="expectedProfit" name="Est. Profit" fill="#10B981" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="panel">
              <div className="panel-head">
                <div>
                  <h3>Fuel &amp; CO₂ Emissions Comparison</h3>
                  <div className="sub">Litres vs kg CO₂ (Estimates)</div>
                </div>
              </div>
              <div className="panel-pad" style={{ height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={comparison.results}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                    <XAxis dataKey="scenarioName" tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                    <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} />
                    <Tooltip contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    <Bar dataKey="estimatedFuelLiters" name="Fuel (L)" fill="#F59E0B" radius={[6, 6, 0, 0]} />
                    <Bar dataKey="estimatedCo2Kg" name="CO₂ (kg)" fill="#3B82F6" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </div>

          <div className="suggest-strip">
            <div className="suggest-head">
              <span className="suggest-head-title">
                <Sparkles size={15} style={{ color: 'var(--primary)' }} />
                Simulator Recommendation
              </span>
              <Chip tone="green">Best Choice: {comparison.bestProfitScenario}</Chip>
            </div>
            <div className="suggest-grid">
              <div className="suggest-item">
                <div>
                  <b>Profit Optimization</b>
                  <span>Selecting <strong>{comparison.bestProfitScenario}</strong> yields the highest estimated net profit across all {comparison.results.length} simulated runs.</span>
                </div>
              </div>
              <div className="suggest-item">
                <div>
                  <b>Cost &amp; Emissions Guidance</b>
                  <span><strong>{comparison.lowestCostScenario}</strong> minimizes total trip expenditure, while <strong>{comparison.lowestEmissionsScenario}</strong> produces the lowest CO₂ footprint.</span>
                </div>
              </div>
            </div>
          </div>

          <div className="panel">
            <div className="panel-head">
              <div>
                <h3>Scenario Breakdown Table (Estimates)</h3>
                <div className="sub">{comparison.notice}</div>
              </div>
              {canUseDispatch && (
                <button type="button" className="btn amber sm" onClick={promoteWinnerToDispatch}>
                  <Sparkles size={13} /> Send Winning Parameters to Dispatch
                </button>
              )}
            </div>
            <div className="panel-body">
              <DataFrame isEmpty={comparison.results.length === 0}>
                <table>
                  <thead>
                    <tr>
                      <th>Scenario</th>
                      <th>Vehicle</th>
                      <th>Efficiency</th>
                      <th>Est. Fuel</th>
                      <th>Est. Total Cost</th>
                      <th>Expected Profit</th>
                      <th>Margin</th>
                      <th>Break-Even / 25% Quote</th>
                      <th>Est. CO₂</th>
                      <th>Delta vs Baseline</th>
                    </tr>
                  </thead>
                  <tbody>
                    {comparison.results.map((r, i) => (
                      <tr key={r.scenarioName + i}>
                        <td>
                          <span className="row-name">{r.scenarioName}</span>
                          <div className="row-sub">{r.routeLabel || '—'} · {r.plannedDistanceKm} km</div>
                          {r.warnings?.length > 0 && (
                            <div className="field-error">{r.warnings.join(' · ')}</div>
                          )}
                        </td>
                        <td>
                          <span className="mono">{r.registrationNumber}</span>
                          <div className="row-sub">{r.vehicleName} ({number(r.utilizationPercent, 1)}% cap)</div>
                        </td>
                        <td className="mono">{number(r.effectiveKmPerLiter, 1)} km/L</td>
                        <td className="mono">{number(r.estimatedFuelLiters, 1)} L ({currency(r.estimatedFuelCost)})</td>
                        <td className="mono">{currency(r.estimatedTotalCost)}</td>
                        <td className="mono" style={{ fontWeight: 600, color: Number(r.expectedProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                          {currency(r.expectedProfit)}
                        </td>
                        <td>
                          <Chip tone={r.profitMarginPercent >= 25 ? 'green' : r.profitMarginPercent >= 0 ? 'amber' : 'red'}>
                            {number(r.profitMarginPercent, 1)}%
                          </Chip>
                        </td>
                        <td className="mono">
                          {currency(r.estimatedTotalCost)}
                          <div className="row-sub">25% target: {currency(Math.ceil(Number(r.estimatedTotalCost || 0) / 0.75))}</div>
                        </td>
                        <td className="mono">{number(r.estimatedCo2Kg, 1)} kg</td>
                        <td className="mono">
                          {i === 0 ? (
                            <Chip tone="grey">Baseline</Chip>
                          ) : (
                            <span style={{ color: Number(r.profitDeltaVsBaseline) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)', fontWeight: 600 }}>
                              {Number(r.profitDeltaVsBaseline) >= 0 ? '+' : ''}{currency(r.profitDeltaVsBaseline)} profit
                            </span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </DataFrame>
            </div>
          </div>
        </>
      )}
    </section>
  );
}
