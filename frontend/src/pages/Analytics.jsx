import { useMemo, useState } from 'react';
import { IndianRupee, Fuel, Wrench, TrendingUp, AlertCircle, Leaf, Download, Sparkles } from 'lucide-react';
import {
  ResponsiveContainer,
  LineChart,
  Line,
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
import { analyticsApi } from '../api/intelligence';
import { vehiclesApi } from '../api/vehicles';
import { exportToCsv } from '../lib/exportCsv';
import { useToast } from '../context/ToastContext';
import { currency, number } from '../lib/format';

export default function Analytics() {
  const toast = useToast();
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [vehicleId, setVehicleId] = useState('');

  const params = useMemo(() => {
    const p = {};
    if (startDate) p.startDate = startDate;
    if (endDate) p.endDate = endDate;
    if (vehicleId) p.vehicleId = vehicleId;
    return p;
  }, [startDate, endDate, vehicleId]);

  const vehicles = useApi(() => vehiclesApi.list(), []);
  const prof = useApi(() => analyticsApi.profitability(params), [startDate, endDate, vehicleId]);
  const eco = useApi(() => analyticsApi.eco(), []);

  const p = prof.data;
  const e = eco.data;

  function handleExportCsv() {
    const rows = p?.tripBreakdowns || [];
    exportToCsv(
      'transitops-profitability-ledger.csv',
      ['Trip ID', 'Route', 'Vehicle', 'Status', 'Distance (km)', 'Revenue (INR)', 'Effective Cost (INR)', 'Cost Source', 'Profit (INR)', 'Margin (%)', 'Cost/km', 'Est CO2 (kg)'],
      rows.map((t) => [
        t.tripId, t.route, t.registrationNumber, t.status, t.distanceKm,
        t.revenue, t.effectiveTotalCost, t.usingEstimatedCost ? 'Estimated' : 'Actual',
        t.profitOrLoss, t.profitMarginPercent, t.costPerKm, t.estimatedCo2Kg,
      ])
    );
    toast.success(`Exported ${rows.length} profitability records to CSV.`);
  }

  return (
    <section>
      <Topbar
        eyebrow="Financial & Sustainability Intelligence"
        title="Profitability &amp; Eco-Fleet Analytics"
        desc="Route margins, vehicle ROI, actual vs estimated cost breakdowns, and CO₂ footprint"
        actions={
          <>
            <button type="button" className="btn" onClick={handleExportCsv} disabled={!p?.tripBreakdowns?.length}>
              <Download size={14} /> Export Ledger CSV
            </button>
            <select
              className="search"
              style={{ width: 170, flex: 'none' }}
              value={vehicleId}
              onChange={(ev) => setVehicleId(ev.target.value)}
            >
              <option value="">All vehicles</option>
              {(vehicles.data || []).map((v) => (
                <option key={v.vehicleId} value={v.vehicleId}>{v.registrationNumber}</option>
              ))}
            </select>
            <input type="date" className="search" style={{ width: 145, flex: 'none' }} value={startDate} onChange={(ev) => setStartDate(ev.target.value)} />
            <input type="date" className="search" style={{ width: 145, flex: 'none' }} value={endDate} onChange={(ev) => setEndDate(ev.target.value)} />
            {(startDate || endDate || vehicleId) && (
              <button type="button" className="btn ghost" onClick={() => { setStartDate(''); setEndDate(''); setVehicleId(''); }}>
                Clear
              </button>
            )}
          </>
        }
      />

      <DataFrame loading={prof.loading} error={prof.error} onRetry={prof.reload}>
        {p && (
          <>
            <div className="stat-row five">
              <StatCard label="Revenue" value={currency(p.totalRevenue)} delta={`${p.totalTripsAnalyzed} trip(s)`} icon={IndianRupee} iconTone="green" />
              <StatCard label="Fuel Cost" value={currency(p.totalFuelCost)} delta="Recorded fuel logs" icon={Fuel} iconTone="amber" />
              <StatCard label="Expenses & Maint." value={currency(Number(p.totalTripExpenses) + Number(p.totalMaintenanceCost))} delta={`Maint: ${currency(p.totalMaintenanceCost)}`} icon={Wrench} iconTone="slate" />
              <StatCard
                label="Net Profit"
                value={currency(p.netProfit)}
                delta={`${number(p.overallMarginPercent, 1)}% margin`}
                deltaTone={Number(p.netProfit) >= 0 ? 'up' : 'bad'}
                icon={TrendingUp}
                iconTone={Number(p.netProfit) >= 0 ? 'green' : 'red'}
              />
              <StatCard
                label="Avg Profit / km"
                value={`${currency(p.avgProfitPerKm)}/km`}
                delta={`${p.lossMakingTripsCount} loss-making trip(s)`}
                deltaTone={p.lossMakingTripsCount > 0 ? 'warn' : 'up'}
                icon={AlertCircle}
                iconTone={p.lossMakingTripsCount > 0 ? 'red' : 'blue'}
              />
            </div>

            <div className="suggest-strip">
              <div className="suggest-head">
                <span className="suggest-head-title">
                  <Sparkles size={15} style={{ color: 'var(--primary)' }} />
                  Profitability &amp; Sustainability Recommendations
                </span>
                <Chip tone="blue">Live Telemetry Insights</Chip>
              </div>
              <div className="suggest-grid">
                {p.vehiclePerformance?.[0] && (
                  <div className="suggest-item">
                    <div>
                      <b>Top Asset ROI: {p.vehiclePerformance[0].registrationNumber}</b>
                      <span>Generated {currency(p.vehiclePerformance[0].netProfit)} net profit across {p.vehiclePerformance[0].tripCount} run(s). Prioritize for long-haul contracts.</span>
                    </div>
                  </div>
                )}
                {p.leastProfitableRoutes?.[0] && (
                  <div className="suggest-item">
                    <div>
                      <b>Review Low-Margin Route: {p.leastProfitableRoutes[0].route}</b>
                      <span>Margin sits at {number(p.leastProfitableRoutes[0].avgMarginPercent, 1)}%. Increase freight quote or assign a higher-km/L truck.</span>
                    </div>
                  </div>
                )}
                {e?.savingsOpportunity && (
                  <div className="suggest-item">
                    <div>
                      <b>Eco-Fleet Savings Lever</b>
                      <span>{e.savingsOpportunity.summary}</span>
                    </div>
                  </div>
                )}
              </div>
            </div>
          </>
        )}
      </DataFrame>

      <div className="two-col even">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Revenue, Fuel &amp; Expense Trends</h3>
              <div className="sub">Monthly financial breakdown</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 270 }}>
            <DataFrame loading={prof.loading} isEmpty={!p?.trends?.length} emptyLabel="No monthly trends yet.">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={p?.trends || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="period" tick={{ fontSize: 11, fill: '#64748B' }} />
                  <YAxis tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: '#E2E8F0', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Line type="monotone" dataKey="revenue" name="Revenue" stroke="#10B981" strokeWidth={2.5} />
                  <Line type="monotone" dataKey="fuelCost" name="Fuel Cost" stroke="#F59E0B" strokeWidth={2} />
                  <Line type="monotone" dataKey="otherExpenses" name="Trip Expenses" stroke="#2563EB" strokeWidth={2} />
                  <Line type="monotone" dataKey="profit" name="Net Profit" stroke="#0F172A" strokeWidth={2} />
                </LineChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Eco-Fleet Efficiency &amp; CO₂ / km</h3>
              <div className="sub">Lower g CO₂/km indicates cleaner operations (Estimates)</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 270 }}>
            <DataFrame loading={eco.loading} isEmpty={!e?.vehicleMetrics?.length} emptyLabel="No eco data yet.">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={e?.vehicleMetrics || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="registrationNumber" tick={{ fontSize: 10, fill: '#64748B' }} />
                  <YAxis tick={{ fontSize: 11, fill: '#64748B' }} />
                  <Tooltip contentStyle={{ borderRadius: 10, borderColor: '#E2E8F0', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Bar dataKey="co2GramsPerKm" name="g CO₂ / km (Est.)" fill="#2563EB" radius={[6, 6, 0, 0]} />
                  <Bar dataKey="effectiveKmPerLiter" name="km / L" fill="#10B981" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>
      </div>

      {e && (
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3><Leaf size={17} color="#10B981" /> Eco-Fleet Sustainability Metrics <Chip tone="blue">Estimates</Chip></h3>
              <div className="sub">{e.methodologyNote}</div>
            </div>
            <div className="mono">
              Total: {number(e.totalEstimatedCo2Kg, 1)} kg CO₂ · Avg {number(e.avgCo2GramsPerKm, 0)} g/km · {number(e.avgCo2KgPerTrip, 1)} kg/trip
            </div>
          </div>
          {e.savingsOpportunity && (
            <div className="banner green" style={{ margin: '16px 20px 0 20px' }}>
              <span>
                <strong>Green Dispatch Opportunity:</strong> {e.savingsOpportunity.summary}
              </span>
            </div>
          )}
          <div className="panel-body" style={{ marginTop: 10 }}>
            <table>
              <thead>
                <tr>
                  <th>Vehicle</th>
                  <th>Fuel Type</th>
                  <th>Efficiency</th>
                  <th>Emission Factor</th>
                  <th>Fuel Logged</th>
                  <th>Distance</th>
                  <th>Est. CO₂</th>
                  <th>Est. g CO₂ / km</th>
                  <th>Fuel Cost / km</th>
                </tr>
              </thead>
              <tbody>
                {e.vehicleMetrics.map((vm) => (
                  <tr key={vm.vehicleId}>
                    <td>
                      <span className="row-name">{vm.registrationNumber}</span>
                      <div className="row-sub">{vm.vehicleName} · {vm.vehicleType}</div>
                    </td>
                    <td><Chip tone={vm.fuelType === 'CNG' || vm.fuelType === 'ELECTRIC' ? 'green' : 'grey'}>{vm.fuelType}</Chip></td>
                    <td className="mono">{number(vm.effectiveKmPerLiter, 1)} km/L</td>
                    <td className="mono">{vm.emissionFactorKgPerL} kg/L</td>
                    <td className="mono">{number(vm.totalFuelLiters, 1)} L</td>
                    <td className="mono">{number(vm.totalDistanceKm, 0)} km</td>
                    <td className="mono">{number(vm.estimatedCo2Kg, 1)} kg</td>
                    <td className="mono">{number(vm.co2GramsPerKm, 0)} g/km</td>
                    <td className="mono">{currency(vm.estimatedFuelCostPerKm)}/km</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <div className="two-col even">
        <div className="panel">
          <div className="panel-head">
            <h3>Most Profitable Routes</h3>
            <span className="sub">Top performing corridors</span>
          </div>
          <div className="panel-body">
            <DataFrame isEmpty={!p?.mostProfitableRoutes?.length} emptyLabel="No routes yet.">
              <table>
                <thead><tr><th>Route</th><th>Trips</th><th>Profit</th><th>Margin</th><th>Profit/km</th></tr></thead>
                <tbody>
                  {(p?.mostProfitableRoutes || []).map((r) => (
                    <tr key={r.route}>
                      <td className="row-name">{r.route}</td>
                      <td className="mono">{r.tripCount}</td>
                      <td className="mono" style={{ color: Number(r.totalProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)', fontWeight: 600 }}>{currency(r.totalProfit)}</td>
                      <td className="mono">{number(r.avgMarginPercent, 1)}%</td>
                      <td className="mono">{currency(r.profitPerKm)}/km</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <h3>Least Profitable &amp; Loss-Making Routes</h3>
            <span className="sub">{p?.lossMakingTripsCount ?? 0} loss-making trip(s)</span>
          </div>
          <div className="panel-body">
            <DataFrame isEmpty={!p?.leastProfitableRoutes?.length} emptyLabel="No routes yet.">
              <table>
                <thead><tr><th>Route</th><th>Trips</th><th>Cost</th><th>Profit</th><th>Margin</th></tr></thead>
                <tbody>
                  {(p?.leastProfitableRoutes || []).map((r) => (
                    <tr key={r.route}>
                      <td className="row-name">{r.route}</td>
                      <td className="mono">{r.tripCount}</td>
                      <td className="mono">{currency(r.totalCost)}</td>
                      <td className="mono" style={{ color: Number(r.totalProfit) >= 0 ? 'var(--ink)' : 'var(--red-ink)', fontWeight: 600 }}>{currency(r.totalProfit)}</td>
                      <td>
                        <Chip tone={r.avgMarginPercent >= 15 ? 'green' : r.avgMarginPercent >= 0 ? 'amber' : 'red'}>
                          {number(r.avgMarginPercent, 1)}%
                        </Chip>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>
      </div>

      {p?.tripBreakdowns?.length > 0 && (
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Trip-by-Trip Profitability Ledger</h3>
              <div className="sub">Actual recorded costs clearly distinguished from pre-dispatch estimates</div>
            </div>
          </div>
          <div className="panel-body">
            <table>
              <thead>
                <tr>
                  <th>Trip</th>
                  <th>Route</th>
                  <th>Vehicle</th>
                  <th>Revenue</th>
                  <th>Fuel</th>
                  <th>Tolls &amp; Driver &amp; Other</th>
                  <th>Total Cost</th>
                  <th>Profit / Loss</th>
                  <th>Cost / km</th>
                </tr>
              </thead>
              <tbody>
                {p.tripBreakdowns.map((t) => (
                  <tr key={t.tripId}>
                    <td className="mono">#{t.tripId}</td>
                    <td>
                      <span className="row-name">{t.route}</span>
                      <div className="row-sub">{t.distanceKm} km · {t.status}</div>
                    </td>
                    <td className="mono">{t.registrationNumber}</td>
                    <td className="mono">{currency(t.revenue)}</td>
                    <td className="mono">{currency(t.usingEstimatedCost ? t.estimatedFuelCost : t.actualFuelCost)}</td>
                    <td className="mono">
                      {currency(
                        t.usingEstimatedCost
                          ? Number(t.estimatedTollCost) + Number(t.estimatedDriverExpenses) + Number(t.estimatedOtherExpenses)
                          : Number(t.actualTollExpenses) + Number(t.actualDriverExpenses) + Number(t.actualOtherExpenses)
                      )}
                    </td>
                    <td>
                      <span className="mono">{currency(t.effectiveTotalCost)}</span>
                      <div className="row-sub">{t.usingEstimatedCost ? 'Estimated' : 'Actual recorded'}</div>
                    </td>
                    <td className="mono" style={{ fontWeight: 600, color: Number(t.profitOrLoss) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                      {currency(t.profitOrLoss)} ({number(t.profitMarginPercent, 1)}%)
                    </td>
                    <td className="mono">{currency(t.costPerKm)}/km</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </section>
  );
}
