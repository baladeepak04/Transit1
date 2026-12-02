import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Truck,
  IndianRupee,
  TrendingUp,
  Leaf,
  Route,
  Receipt,
  Wrench,
  ShieldAlert,
  SlidersHorizontal,
  Map,
  ShieldCheck,
  Fuel,
  CheckCircle2,
  Award,
  Navigation,
  Sparkles,
  ArrowRight,
  Clock,
} from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  Legend,
  AreaChart,
  Area,
  PieChart,
  Pie,
  Cell,
} from 'recharts';
import { Topbar, StatCard, Chip, DataFrame } from '../components/ui';
import RouteStrip from '../components/RouteStrip';
import RouteMap from '../components/RouteMap';
import { useAuth } from '../context/AuthContext';
import { useApi } from '../lib/useApi';
import { analyticsApi, intelligenceApi, routesApi, auditApi } from '../api/intelligence';
import { tripsApi } from '../api/trips';
import { driversApi } from '../api/drivers';
import { currency, number, daysUntil } from '../lib/format';
import { toneFor, statusLabel } from '../lib/statusTone';

const DONUT_COLORS = ['#10B981', '#F59E0B', '#EF4444', '#64748B'];

function SmartSuggestions({ title = 'Smart Suggestions & Next Actions', items = [] }) {
  if (!items.length) return null;
  return (
    <div className="suggest-strip">
      <div className="suggest-head">
        <span className="suggest-head-title">
          <Sparkles size={15} style={{ color: 'var(--primary)' }} />
          {title}
        </span>
        <Chip tone="blue">{items.length} recommendation{items.length > 1 ? 's' : ''}</Chip>
      </div>
      <div className="suggest-grid">
        {items.map((item, idx) => (
          <div className="suggest-item" key={idx}>
            <div>
              <b>{item.title}</b>
              <span>{item.detail}</span>
            </div>
            {item.to && (
              <Link to={item.to} className="btn sm" style={{ flexShrink: 0 }}>
                {item.cta || 'Open'} <ArrowRight size={12} />
              </Link>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}

function DriverDashboard({ overview, alerts, trips, corridors, reloadAll }) {
  const activeRuns = useMemo(
    () => (trips.data || []).filter((t) => t.status === 'DISPATCHED'),
    [trips.data]
  );
  const completedRuns = useMemo(
    () => (trips.data || []).filter((t) => t.status === 'COMPLETED').sort((a, b) => b.tripId - a.tripId),
    [trips.data]
  );
  const alertList = alerts.data?.alerts || [];
  const d = overview.data;
  const leadRun = activeRuns[0];

  return (
    <section>
      <Topbar
        eyebrow="Driver Duty Console"
        title="My Active Runs & Navigation"
        desc="Assigned dispatches, live route preview, fuel logging, and road safety advisories"
        actions={
          <>
            <Link to="/maintenance" className="btn">
              <Fuel size={14} /> Log Fuel Refill
            </Link>
            <Link to="/map" className="btn">
              <Map size={14} /> Route Map
            </Link>
            <Link to="/trips" className="btn primary">
              <CheckCircle2 size={14} /> Complete a Run
            </Link>
          </>
        }
      />

      {leadRun ? (
        <div className="panel" style={{ marginBottom: 16, borderColor: 'rgba(99, 102, 241, 0.35)' }}>
          <div className="panel-head">
            <div>
              <Chip tone="amber">Active Dispatch · Trip #{leadRun.tripId}</Chip>
              <h3 style={{ marginTop: 8, fontSize: 18 }}>
                {leadRun.source} → {leadRun.destination}
              </h3>
              <div className="sub">
                Vehicle {leadRun.vehicle?.registrationNumber} ({leadRun.vehicle?.vehicleName}) · Driver {leadRun.driver?.name}
              </div>
            </div>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <Link to="/map" className="btn">
                <Navigation size={14} /> Inspect Corridor
              </Link>
              <Link to="/trips" className="btn green">
                <CheckCircle2 size={14} /> Mark Run Completed
              </Link>
            </div>
          </div>
          <div className="panel-pad" style={{ display: 'flex', gap: 22, flexWrap: 'wrap', fontSize: 13 }}>
            <span><strong>Planned Distance:</strong> {number(leadRun.plannedDistance, 1)} km</span>
            <span><strong>Cargo Load:</strong> {number(leadRun.cargoWeight)} kg</span>
            <span><strong>Status:</strong> {statusLabel(leadRun.status)}</span>
          </div>
        </div>
      ) : (
        <div className="banner blue">
          <span>No trip is currently dispatched on the road. Check <b>My Runs</b> for completed logs or wait for your Fleet Manager&apos;s next assignment.</span>
          <Link to="/trips" className="btn sm">View Run History</Link>
        </div>
      )}

      <DataFrame loading={overview.loading} error={overview.error} onRetry={reloadAll}>
        <div className="stat-row">
          <StatCard
            label="Active Runs"
            value={activeRuns.length}
            delta="Currently dispatched on road"
            icon={Navigation}
            iconTone="amber"
          />
          <StatCard
            label="Completed Runs"
            value={completedRuns.length}
            delta="Verified & closed trips"
            icon={CheckCircle2}
            iconTone="green"
          />
          <StatCard
            label="Fleet Vehicles Ready"
            value={d ? `${d.availableVehicles} / ${d.totalVehicles}` : '—'}
            delta="Available for dispatch"
            icon={Truck}
            iconTone="blue"
          />
          <StatCard
            label="Safety Advisories"
            value={alertList.length}
            delta="License & maintenance notices"
            deltaTone={alertList.length > 0 ? 'warn' : 'up'}
            icon={ShieldAlert}
            iconTone="red"
          />
        </div>
      </DataFrame>

      <SmartSuggestions
        title="Driver Duty Suggestions"
        items={[
          leadRun
            ? { title: `Close Out Trip #${leadRun.tripId} Upon Arrival`, detail: `Record final odometer and actual toll/fuel figures in My Runs once delivery completes.`, to: '/trips', cta: 'Open Runs' }
            : { title: 'Review Completed Trip Logs', detail: 'Check route times and verify any open completion notes.', to: '/trips', cta: 'View Runs' },
          { title: 'Log Fuel & Odometer After Every Refill', detail: 'Accurate odometer readings keep preventive maintenance and efficiency scores green.', to: '/maintenance', cta: 'Log Fuel' },
          alertList[0] && { title: `Safety Notice: ${alertList[0].title}`, detail: alertList[0].detail, to: '/alerts', cta: 'Alerts' },
        ].filter(Boolean)}
      />

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Live Freight Corridors</h3>
              <div className="sub">Active &amp; recent route geometry</div>
            </div>
            <Link to="/map" className="btn sm">Full Map →</Link>
          </div>
          <div className="panel-pad">
            <DataFrame loading={corridors.loading} isEmpty={!corridors.data?.length} emptyLabel="No route corridors yet.">
              <RouteMap corridors={corridors.data || []} height={265} />
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Active &amp; Recent Runs</h3>
              <div className="sub">Latest 5 trip assignments</div>
            </div>
            <Link to="/trips" className="btn sm">All Runs →</Link>
          </div>
          <div className="panel-body">
            <DataFrame loading={trips.loading} isEmpty={!(trips.data || []).length} emptyLabel="No trips recorded.">
              {[...(activeRuns.length ? activeRuns : completedRuns)].slice(0, 5).map((t) => (
                <RouteStrip key={t.tripId} trip={t} />
              ))}
            </DataFrame>
          </div>
        </div>
      </div>
    </section>
  );
}

function SafetyDashboard({ overview, alerts, maintIntel, drivers, corridors, reloadAll }) {
  const alertList = alerts.data?.alerts || [];
  const maintList = maintIntel.data?.vehicles || [];
  const driverList = drivers.data || [];
  const d = overview.data;

  const avgSafety = useMemo(() => {
    if (!driverList.length) return 0;
    const sum = driverList.reduce((acc, x) => acc + Number(x.safetyScore || 0), 0);
    return Math.round(sum / driverList.length);
  }, [driverList]);

  const driversAtRisk = useMemo(
    () =>
      driverList.filter((drv) => {
        const days = daysUntil(drv.licenseExpiryDate);
        return drv.status === 'SUSPENDED' || (days !== null && days <= 30) || Number(drv.safetyScore) < 75;
      }),
    [driverList]
  );

  return (
    <section>
      <Topbar
        eyebrow="Safety & Compliance Command"
        title="Fleet Health & Risk Intelligence"
        desc="Real-time maintenance alerts, driver license expiry tracking, and safety compliance triage"
        actions={
          <>
            <Link to="/maintenance" className="btn">
              <Wrench size={14} /> Maintenance Console
            </Link>
            <Link to="/drivers" className="btn">
              <Award size={14} /> Driver Compliance
            </Link>
            <Link to="/alerts" className="btn primary">
              <ShieldAlert size={14} /> Full Risk Center
            </Link>
          </>
        }
      />

      <SmartSuggestions
        title="Safety Officer Action Suggestions"
        items={[
          alertList[0]
            ? { title: `Priority Blocker: ${alertList[0].title}`, detail: alertList[0].actionHint || alertList[0].detail, to: '/alerts', cta: 'Triage' }
            : { title: 'Compliance Healthy', detail: 'No critical compliance blockers currently active.', to: '/alerts', cta: 'Verify' },
          maintList[0]
            ? { title: `Inspect ${maintList[0].registrationNumber}`, detail: maintList[0].alerts?.[0] || `${number(maintList[0].kmSinceLastService)} km since last service.`, to: '/maintenance', cta: 'Schedule' }
            : null,
          driversAtRisk[0]
            ? { title: `Review ${driversAtRisk[0].name}`, detail: `Safety score ${driversAtRisk[0].safetyScore}/100 · License exp ${driversAtRisk[0].licenseExpiryDate}.`, to: '/drivers', cta: 'Update' }
            : null,
        ].filter(Boolean)}
      />

      <DataFrame loading={overview.loading} error={overview.error} onRetry={reloadAll}>
        {d && (
          <div className="stat-row">
            <StatCard
              label="Critical Risk Alerts"
              value={alertList.filter((a) => a.severity === 'CRITICAL').length}
              delta={`${alertList.length} total active compliance notices`}
              deltaTone={alertList.length > 0 ? 'bad' : 'up'}
              icon={ShieldAlert}
              iconTone="red"
            />
            <StatCard
              label="Maintenance Alerts"
              value={d.maintenanceAlertsCount}
              delta={`${d.activeMaintenanceCount} vehicle(s) currently in shop`}
              deltaTone={d.maintenanceAlertsCount > 0 ? 'warn' : 'up'}
              icon={Wrench}
              iconTone="amber"
            />
            <StatCard
              label="Drivers Flagged"
              value={driversAtRisk.length}
              delta={`${driverList.length} total drivers monitored`}
              deltaTone={driversAtRisk.length > 0 ? 'warn' : 'up'}
              icon={ShieldCheck}
              iconTone="blue"
            />
            <StatCard
              label="Avg Driver Safety"
              value={`${avgSafety}/100`}
              delta="Roster safety score benchmark"
              icon={Award}
              iconTone="green"
            />
          </div>
        )}
      </DataFrame>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Priority Risk &amp; Compliance Alerts</h3>
              <div className="sub">{alertList.length} active findings requiring review</div>
            </div>
            <Link to="/alerts" className="btn sm">Triage All →</Link>
          </div>
          <div className="panel-body">
            <DataFrame loading={alerts.loading} isEmpty={alertList.length === 0} emptyLabel="All fleet safety checks passed.">
              {alertList.slice(0, 6).map((a) => (
                <div className="alert-item" key={a.id}>
                  <div className={`alert-icon ${a.severity === 'CRITICAL' ? 'red' : 'amber'}`}>
                    {a.severity === 'CRITICAL' ? '!' : '⏱'}
                  </div>
                  <div className="alert-text">
                    <b>{a.title}</b>
                    <span>{a.detail}</span>
                    {a.actionHint && <span style={{ color: 'var(--blue-ink)', marginTop: 3 }}>Action: {a.actionHint}</span>}
                  </div>
                </div>
              ))}
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Predictive Service Health</h3>
              <div className="sub">Odometer intervals &amp; shop inspections</div>
            </div>
            <Link to="/maintenance" className="btn sm">Manage Shop →</Link>
          </div>
          <div className="panel-body">
            <DataFrame loading={maintIntel.loading} isEmpty={maintList.length === 0} emptyLabel="No vehicle service records.">
              <table>
                <thead>
                  <tr>
                    <th>Vehicle</th>
                    <th>Health</th>
                    <th>Km Since Service</th>
                    <th>Finding</th>
                  </tr>
                </thead>
                <tbody>
                  {maintList.slice(0, 6).map((v) => (
                    <tr key={v.vehicleId}>
                      <td>
                        <span className="row-name">{v.registrationNumber}</span>
                        <div className="row-sub">{v.vehicleName}</div>
                      </td>
                      <td>
                        <Chip tone={v.healthStatus === 'CRITICAL' ? 'red' : v.healthStatus === 'WARNING' ? 'amber' : 'green'}>
                          {v.healthStatus}
                        </Chip>
                      </td>
                      <td className="mono">{number(v.kmSinceLastService)} km</td>
                      <td className="row-sub">{v.alerts?.[0] || 'Within interval'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>
      </div>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Driver Compliance Watchlist</h3>
              <div className="sub">License validity &amp; safety ratings</div>
            </div>
            <Link to="/drivers" className="btn sm">Update Roster →</Link>
          </div>
          <div className="panel-body">
            <DataFrame loading={drivers.loading} isEmpty={driverList.length === 0} emptyLabel="No drivers registered.">
              <table>
                <thead>
                  <tr>
                    <th>Driver</th>
                    <th>License Expiry</th>
                    <th>Safety Score</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {driverList.slice(0, 6).map((drv) => {
                    const days = daysUntil(drv.licenseExpiryDate);
                    return (
                      <tr key={drv.driverId}>
                        <td>
                          <span className="row-name">{drv.name}</span>
                          <div className="row-sub">{drv.licenseCategory}</div>
                        </td>
                        <td>
                          <span className="mono">{drv.licenseExpiryDate}</span>
                          <div className="row-sub" style={{ color: days !== null && days < 0 ? 'var(--red-ink)' : undefined }}>
                            {days !== null && days < 0 ? `Expired ${Math.abs(days)}d ago` : days !== null ? `${days}d left` : ''}
                          </div>
                        </td>
                        <td className="mono">{drv.safetyScore}/100</td>
                        <td><Chip tone={toneFor(drv.status)}>{statusLabel(drv.status)}</Chip></td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Active On-Road Corridors</h3>
              <div className="sub">Live vehicle tracking map</div>
            </div>
            <Link to="/map" className="btn sm">Expand Map →</Link>
          </div>
          <div className="panel-pad">
            <DataFrame loading={corridors.loading} isEmpty={!corridors.data?.length} emptyLabel="No route corridors yet.">
              <RouteMap corridors={corridors.data || []} height={250} />
            </DataFrame>
          </div>
        </div>
      </div>
    </section>
  );
}

function FinanceDashboard({ overview, profitability, startDate, endDate, setStartDate, setEndDate, applyPreset, reloadAll }) {
  const d = overview.data;
  const prof = profitability.data;

  return (
    <section>
      <Topbar
        eyebrow="Financial & Cost Intelligence"
        title="Profitability & Margin Center"
        desc="Route margins, operating cost structure, vehicle ROI, and pre-dispatch fuel sensitivity modeling"
        actions={
          <>
            <div className="tab-pill">
              <button type="button" className={!startDate && !endDate ? 'on' : ''} onClick={() => applyPreset(0)}>
                All Time
              </button>
              <button type="button" onClick={() => applyPreset(30)}>30d</button>
              <button type="button" onClick={() => applyPreset(7)}>7d</button>
            </div>
            <input
              type="date"
              className="search"
              style={{ width: 140, flex: 'none' }}
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              title="Filter start date"
            />
            <input
              type="date"
              className="search"
              style={{ width: 140, flex: 'none' }}
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              title="Filter end date"
            />
            <Link to="/simulator" className="btn">
              <SlidersHorizontal size={14} /> What-If Simulator
            </Link>
            <Link to="/expenses" className="btn">
              <Receipt size={14} /> Expenses Ledger
            </Link>
            <Link to="/analytics" className="btn primary">
              <TrendingUp size={14} /> Full Analytics
            </Link>
          </>
        }
      />

      {d && (
        <SmartSuggestions
          title="Financial Optimization Suggestions"
          items={[
            prof?.mostProfitableRoutes?.[0] && {
              title: `Top Corridor: ${prof.mostProfitableRoutes[0].route}`,
              detail: `Delivering ${number(prof.mostProfitableRoutes[0].avgMarginPercent, 1)}% avg margin (${currency(prof.mostProfitableRoutes[0].profitPerKm)}/km). Prioritize load volume here.`,
              to: '/analytics',
              cta: 'Analyze',
            },
            prof?.lossMakingTrips?.[0]
              ? {
                  title: `Re-price Trip #${prof.lossMakingTrips[0].tripId}`,
                  detail: `Loss of ${currency(Math.abs(Number(prof.lossMakingTrips[0].profitOrLoss)))} on ${prof.lossMakingTrips[0].source} → ${prof.lossMakingTrips[0].destination}. Simulate break-even rate.`,
                  to: '/simulator',
                  cta: 'Simulate',
                }
              : {
                  title: 'Fuel Sensitivity Stress Test',
                  detail: 'Model a +15% diesel spike in What-If Simulator to lock margin buffers before new contracts.',
                  to: '/simulator',
                  cta: 'Simulate',
                },
            {
              title: 'Audit Expense Recovery',
              detail: `Operating spend sits at ${currency(d.totalOperatingExpenses)}. Review tolls & allowances for billing recovery.`,
              to: '/expenses',
              cta: 'Ledger',
            },
          ].filter(Boolean)}
        />
      )}

      <DataFrame loading={overview.loading} error={overview.error} onRetry={reloadAll}>
        {d && (
          <div className="stat-row">
            <StatCard
              label="Total Revenue"
              value={currency(d.totalRevenue)}
              delta={`${d.completedTrips} completed · ${d.activeTrips} active`}
              icon={IndianRupee}
              iconTone="green"
            />
            <StatCard
              label="Operating Expenses"
              value={currency(d.totalOperatingExpenses)}
              delta="Fuel + tolls + allowances + shop repairs"
              icon={Receipt}
              iconTone="amber"
            />
            <StatCard
              label="Net Profit"
              value={currency(d.netProfit)}
              delta={`${number(d.overallMarginPercent, 1)}% operating margin`}
              deltaTone={Number(d.netProfit) >= 0 ? 'up' : 'bad'}
              icon={TrendingUp}
              iconTone={Number(d.netProfit) >= 0 ? 'green' : 'red'}
            />
            <StatCard
              label="Fleet Fuel Economy"
              value={`${number(d.avgFleetFuelEfficiencyKmPerL, 1)} km/L`}
              delta={`Est. ${number(d.totalEstimatedCo2Kg, 0)} kg CO₂ footprint`}
              icon={Leaf}
              iconTone="blue"
            />
          </div>
        )}
      </DataFrame>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Revenue vs Cost Trend</h3>
              <div className="sub">Monthly financial performance</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 260 }}>
            <DataFrame loading={profitability.loading} error={profitability.error} isEmpty={!prof?.trends?.length} emptyLabel="No trend data yet.">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={prof?.trends || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                  <XAxis dataKey="period" tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <YAxis tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 11.5 }} />
                  <Area type="monotone" dataKey="revenue" name="Revenue" stroke="#10B981" fill="rgba(16,185,129,0.22)" strokeWidth={2.5} />
                  <Area type="monotone" dataKey="totalCost" name="Cost" stroke="#EF4444" fill="rgba(239,68,68,0.16)" strokeWidth={2} />
                </AreaChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Vehicle ROI Comparison</h3>
              <div className="sub">Revenue vs Net Profit per asset</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 260 }}>
            <DataFrame loading={profitability.loading} isEmpty={!prof?.vehiclePerformance?.length} emptyLabel="No vehicle financial data yet.">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={prof?.vehiclePerformance || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                  <XAxis dataKey="registrationNumber" tick={{ fontSize: 9.5, fill: '#94A3B8' }} />
                  <YAxis tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 11.5 }} />
                  <Bar dataKey="totalRevenue" name="Revenue" fill="#3B82F6" radius={[5, 5, 0, 0]} />
                  <Bar dataKey="netProfit" name="Net Profit" fill="#10B981" radius={[5, 5, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>
      </div>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Most Profitable Routes</h3>
              <div className="sub">Corridor margin &amp; profit/km</div>
            </div>
            <Link to="/analytics" className="btn sm">Deep Dive →</Link>
          </div>
          <div className="panel-body">
            <DataFrame isEmpty={!prof?.mostProfitableRoutes?.length} emptyLabel="No route profit records.">
              <table>
                <thead>
                  <tr>
                    <th>Route</th>
                    <th>Trips</th>
                    <th>Net Profit</th>
                    <th>Margin</th>
                  </tr>
                </thead>
                <tbody>
                  {(prof?.mostProfitableRoutes || []).slice(0, 6).map((r) => (
                    <tr key={r.route}>
                      <td>
                        <span className="row-name">{r.route}</span>
                        <div className="row-sub">{number(r.totalDistanceKm)} km · {currency(r.profitPerKm)}/km</div>
                      </td>
                      <td className="mono">{r.tripCount}</td>
                      <td className="mono" style={{ fontWeight: 600, color: Number(r.totalProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                        {currency(r.totalProfit)}
                      </td>
                      <td>
                        <Chip tone={r.avgMarginPercent >= 25 ? 'green' : r.avgMarginPercent >= 0 ? 'amber' : 'red'}>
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

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Loss-Making &amp; Low-Margin Audit</h3>
              <div className="sub">Trips requiring pricing or route review</div>
            </div>
            <Link to="/trips" className="btn sm">Trip Ledger →</Link>
          </div>
          <div className="panel-body">
            <DataFrame isEmpty={!prof?.lossMakingTrips?.length} emptyLabel="Great! Zero loss-making trips in this period.">
              <table>
                <thead>
                  <tr>
                    <th>Trip</th>
                    <th>Cost</th>
                    <th>Loss</th>
                    <th>Margin</th>
                  </tr>
                </thead>
                <tbody>
                  {(prof?.lossMakingTrips || []).slice(0, 5).map((t) => (
                    <tr key={t.tripId}>
                      <td>
                        <span className="row-name">#{t.tripId} · {t.source} → {t.destination}</span>
                        <div className="row-sub">Rev {currency(t.revenue)}</div>
                      </td>
                      <td className="mono">{currency(t.effectiveTotalCost)}</td>
                      <td className="mono" style={{ color: 'var(--red-ink)', fontWeight: 600 }}>{currency(t.profitOrLoss)}</td>
                      <td><Chip tone="red">{number(t.profitMarginPercent, 1)}%</Chip></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </DataFrame>
          </div>
        </div>
      </div>
    </section>
  );
}

export default function Dashboard() {
  const { user } = useAuth();
  const role = user?.role || 'FLEET_MANAGER';
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  const params = useMemo(() => {
    const p = {};
    if (startDate) p.startDate = startDate;
    if (endDate) p.endDate = endDate;
    return p;
  }, [startDate, endDate]);

  const overview = useApi(() => analyticsApi.dashboard(params), [startDate, endDate]);
  const alerts = useApi(() => intelligenceApi.alerts(), []);

  const needsProf = role === 'ADMIN' || role === 'FLEET_MANAGER' || role === 'FINANCIAL_ANALYST';
  const needsTrips = role === 'ADMIN' || role === 'FLEET_MANAGER' || role === 'DRIVER';
  const needsCorridors = role !== 'FINANCIAL_ANALYST';
  const needsSafety = role === 'SAFETY_OFFICER';

  const profitability = useApi(
    () => (needsProf ? analyticsApi.profitability(params) : Promise.resolve(null)),
    [startDate, endDate, needsProf]
  );
  const trips = useApi(() => (needsTrips ? tripsApi.list() : Promise.resolve([])), [needsTrips]);
  const corridors = useApi(() => (needsCorridors ? routesApi.corridors() : Promise.resolve([])), [needsCorridors]);
  const auditLogs = useApi(() => auditApi.list(), []);
  const maintIntel = useApi(
    () => (needsSafety ? intelligenceApi.maintenance() : Promise.resolve(null)),
    [needsSafety]
  );
  const drivers = useApi(() => (needsSafety ? driversApi.list() : Promise.resolve([])), [needsSafety]);

  const activeTrips = useMemo(
    () => (trips.data || []).filter((t) => t.status === 'DISPATCHED'),
    [trips.data]
  );

  const recentTrips = useMemo(
    () => [...(trips.data || [])].sort((a, b) => b.tripId - a.tripId).slice(0, 5),
    [trips.data]
  );

  const d = overview.data;
  const prof = profitability.data;
  const alertList = alerts.data?.alerts || [];

  const fleetStatusData = useMemo(() => {
    if (!d) return [];
    return [
      { name: 'Available', value: Number(d.availableVehicles || 0) },
      { name: 'On Trip', value: Number(d.onTripVehicles || 0) },
      { name: 'In Shop', value: Number(d.inShopVehicles || 0) },
      { name: 'Retired', value: Number(d.retiredVehicles || 0) },
    ].filter((x) => x.value > 0);
  }, [d]);

  function applyPreset(days) {
    if (!days) {
      setStartDate('');
      setEndDate('');
      return;
    }
    const end = new Date();
    const start = new Date();
    start.setDate(end.getDate() - days);
    setStartDate(start.toISOString().slice(0, 10));
    setEndDate(end.toISOString().slice(0, 10));
  }

  function reloadAll() {
    overview.reload();
    alerts.reload();
    auditLogs.reload();
    if (needsProf) profitability.reload();
    if (needsTrips) trips.reload();
    if (needsCorridors) corridors.reload();
    if (needsSafety) {
      maintIntel.reload();
      drivers.reload();
    }
  }

  if (role === 'DRIVER') {
    return <DriverDashboard overview={overview} alerts={alerts} trips={trips} corridors={corridors} reloadAll={reloadAll} />;
  }

  if (role === 'SAFETY_OFFICER') {
    return (
      <SafetyDashboard
        overview={overview}
        alerts={alerts}
        maintIntel={maintIntel}
        drivers={drivers}
        corridors={corridors}
        reloadAll={reloadAll}
      />
    );
  }

  if (role === 'FINANCIAL_ANALYST') {
    return (
      <FinanceDashboard
        overview={overview}
        profitability={profitability}
        startDate={startDate}
        endDate={endDate}
        setStartDate={setStartDate}
        setEndDate={setEndDate}
        applyPreset={applyPreset}
        reloadAll={reloadAll}
      />
    );
  }

  return (
    <section>
      <Topbar
        eyebrow={role === 'ADMIN' ? 'Platform & Fleet Decision Center' : 'Fleet Decision-Support Center'}
        title="Control Room"
        desc="Live fleet utilization, route profitability, risk intelligence & corridor telemetry"
        actions={
          <>
            <div className="tab-pill">
              <button type="button" className={!startDate && !endDate ? 'on' : ''} onClick={() => applyPreset(0)}>
                All Time
              </button>
              <button type="button" onClick={() => applyPreset(30)}>30d</button>
              <button type="button" onClick={() => applyPreset(7)}>7d</button>
            </div>
            <input
              type="date"
              className="search"
              style={{ width: 140, flex: 'none' }}
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              title="Filter start date"
            />
            <input
              type="date"
              className="search"
              style={{ width: 140, flex: 'none' }}
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              title="Filter end date"
            />
            <Link to="/simulator" className="btn">
              <SlidersHorizontal size={14} /> What-If Simulator
            </Link>
            <Link to="/map" className="btn">
              <Map size={14} /> Live Map
            </Link>
            {role === 'ADMIN' && (
              <Link to="/users" className="btn">
                <ShieldCheck size={14} /> Users
              </Link>
            )}
          </>
        }
      />

      <DataFrame loading={overview.loading} error={overview.error} onRetry={reloadAll}>
        {d && (
          <>
            <div className="stat-row">
              <StatCard
                label="Fleet availability"
                value={`${d.availableVehicles} / ${d.totalVehicles}`}
                delta={`${d.onTripVehicles} on trip · ${d.inShopVehicles} in shop · ${number(d.fleetUtilizationPercent, 1)}% utilized`}
                icon={Truck}
                iconTone="blue"
              />
              <StatCard
                label="Total revenue"
                value={currency(d.totalRevenue)}
                delta={`${d.activeTrips} active · ${d.completedTrips} completed trips`}
                icon={IndianRupee}
                iconTone="green"
              />
              <StatCard
                label="Net profit"
                value={currency(d.netProfit)}
                delta={`${number(d.overallMarginPercent, 1)}% margin · ${currency(d.totalOperatingExpenses)} cost`}
                deltaTone={Number(d.netProfit) >= 0 ? 'up' : 'bad'}
                icon={TrendingUp}
                iconTone={Number(d.netProfit) >= 0 ? 'green' : 'red'}
              />
              <StatCard
                label="Eco & efficiency"
                value={`${number(d.avgFleetFuelEfficiencyKmPerL, 1)} km/L`}
                delta={`Est. ${number(d.totalEstimatedCo2Kg, 0)} kg CO₂ (${number(d.avgCo2GramsPerKm, 0)} g/km)`}
                icon={Leaf}
                iconTone="green"
              />
            </div>

            <div className="stat-row">
              <StatCard
                label="Active trips"
                value={d.activeTrips}
                delta={`${d.draftTrips} pending draft(s)`}
                icon={Route}
                iconTone="blue"
              />
              <StatCard
                label="Operating expenses"
                value={currency(d.totalOperatingExpenses)}
                delta="Fuel + tolls + allowances + maintenance"
                icon={Receipt}
                iconTone="slate"
              />
              <StatCard
                label="Maintenance alerts"
                value={d.maintenanceAlertsCount}
                delta={`${d.activeMaintenanceCount} vehicle(s) in shop`}
                deltaTone={d.maintenanceAlertsCount > 0 ? 'warn' : 'up'}
                icon={Wrench}
                iconTone="amber"
              />
              <StatCard
                label="Risk & compliance"
                value={d.operationalRiskAlertsCount}
                delta={`${d.complianceAlertsCount} driver compliance issue(s)`}
                deltaTone={d.operationalRiskAlertsCount > 0 ? 'bad' : 'up'}
                icon={ShieldAlert}
                iconTone="red"
              />
            </div>

            <SmartSuggestions
              title="Executive Decision Suggestions"
              items={[
                d.availableVehicles > 0 && {
                  title: `${d.availableVehicles} Vehicle(s) Ready for Revenue`,
                  detail: `Fleet utilization is ${number(d.fleetUtilizationPercent, 1)}%. Run Dispatch Optimizer to assign the highest-margin haul.`,
                  to: '/dispatch',
                  cta: 'Optimize',
                },
                alertList[0] && {
                  title: `Resolve ${alertList[0].title}`,
                  detail: alertList[0].actionHint || alertList[0].detail,
                  to: '/alerts',
                  cta: 'Inspect',
                },
                prof?.mostProfitableRoutes?.[0] && {
                  title: `High-ROI Corridor: ${prof.mostProfitableRoutes[0].route}`,
                  detail: `Averaging ${number(prof.mostProfitableRoutes[0].avgMarginPercent, 1)}% margin · Benchmark alternatives in What-If Simulator.`,
                  to: '/simulator',
                  cta: 'Simulate',
                },
              ].filter(Boolean)}
            />
          </>
        )}
      </DataFrame>

      <div className="three-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Revenue vs Cost Trend</h3>
              <div className="sub">Monthly financial curve</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 245 }}>
            <DataFrame
              loading={profitability.loading}
              error={profitability.error}
              isEmpty={!prof?.trends?.length}
              emptyLabel="No financial trend data yet."
            >
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={prof?.trends || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                  <XAxis dataKey="period" tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <YAxis tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 11.5 }} />
                  <Area type="monotone" dataKey="revenue" name="Revenue" stroke="#10B981" fill="rgba(16,185,129,0.22)" strokeWidth={2.5} />
                  <Area type="monotone" dataKey="totalCost" name="Cost" stroke="#EF4444" fill="rgba(239,68,68,0.16)" strokeWidth={2} />
                </AreaChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Vehicle ROI Comparison</h3>
              <div className="sub">Revenue vs Net Profit</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 245 }}>
            <DataFrame
              loading={profitability.loading}
              error={profitability.error}
              isEmpty={!prof?.vehiclePerformance?.length}
              emptyLabel="No vehicle performance data yet."
            >
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={prof?.vehiclePerformance || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--line)" />
                  <XAxis dataKey="registrationNumber" tick={{ fontSize: 9.5, fill: '#94A3B8' }} />
                  <YAxis tick={{ fontSize: 10.5, fill: '#94A3B8' }} />
                  <Tooltip formatter={(val) => currency(val)} contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 11.5 }} />
                  <Bar dataKey="totalRevenue" name="Revenue" fill="#3B82F6" radius={[5, 5, 0, 0]} />
                  <Bar dataKey="netProfit" name="Net Profit" fill="#F59E0B" radius={[5, 5, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Fleet Allocation</h3>
              <div className="sub">Live vehicle status split</div>
            </div>
          </div>
          <div className="panel-pad" style={{ height: 245 }}>
            <DataFrame loading={overview.loading} isEmpty={fleetStatusData.length === 0} emptyLabel="No vehicles registered.">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={fleetStatusData}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="48%"
                    innerRadius={52}
                    outerRadius={80}
                    paddingAngle={4}
                  >
                    {fleetStatusData.map((_, idx) => (
                      <Cell key={idx} fill={DONUT_COLORS[idx % DONUT_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={{ borderRadius: 10, borderColor: 'var(--line)', fontSize: 12 }} />
                  <Legend wrapperStyle={{ fontSize: 11.5 }} />
                </PieChart>
              </ResponsiveContainer>
            </DataFrame>
          </div>
        </div>
      </div>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Live Corridor Network</h3>
              <div className="sub">Active &amp; recent freight corridors</div>
            </div>
            <Link to="/map" className="btn sm">Expand Map →</Link>
          </div>
          <div className="panel-pad">
            <DataFrame loading={corridors.loading} isEmpty={!corridors.data?.length} emptyLabel="No geolocated corridors yet.">
              <RouteMap corridors={corridors.data || []} height={265} />
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Actionable Risk &amp; Compliance Alerts</h3>
              <div className="sub">{alertList.length} active alert(s)</div>
            </div>
            <Link to="/alerts" className="btn sm">Risk Center</Link>
          </div>
          <div className="panel-body">
            <DataFrame
              loading={alerts.loading}
              error={alerts.error}
              isEmpty={alertList.length === 0}
              emptyLabel="All vehicles, drivers, and trips pass operational checks."
            >
              {alertList.slice(0, 5).map((a) => (
                <div className="alert-item" key={a.id}>
                  <div className={`alert-icon ${a.severity === 'CRITICAL' ? 'red' : 'amber'}`}>
                    {a.severity === 'CRITICAL' ? '!' : '⏱'}
                  </div>
                  <div className="alert-text">
                    <b>{a.title}</b>
                    <span>{a.detail}</span>
                    {a.actionHint && (
                      <span style={{ color: 'var(--blue-ink)', marginTop: 3 }}>Action: {a.actionHint}</span>
                    )}
                  </div>
                </div>
              ))}
            </DataFrame>
          </div>
        </div>
      </div>

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Live Dispatched &amp; Recent Trips</h3>
              <div className="sub">{activeTrips.length} currently on road</div>
            </div>
            <Link to="/trips" className="btn sm">All Trips</Link>
          </div>
          <div className="panel-body">
            <DataFrame
              loading={trips.loading}
              error={trips.error}
              onRetry={trips.reload}
              isEmpty={recentTrips.length === 0}
              emptyLabel="No trips logged yet."
            >
              {(activeTrips.length > 0 ? activeTrips : recentTrips).slice(0, 5).map((t) => (
                <RouteStrip key={t.tripId} trip={t} />
              ))}
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>Top Profitable Corridors</h3>
              <div className="sub">Route efficiency ranking</div>
            </div>
            <Link to="/analytics" className="btn sm">Analytics →</Link>
          </div>
          <div className="panel-body">
            <DataFrame isEmpty={!prof?.mostProfitableRoutes?.length} emptyLabel="No route profitability data yet.">
              <table>
                <thead>
                  <tr>
                    <th>Route</th>
                    <th>Trips</th>
                    <th>Profit</th>
                    <th>Margin</th>
                  </tr>
                </thead>
                <tbody>
                  {(prof?.mostProfitableRoutes || []).slice(0, 5).map((r) => (
                    <tr key={r.route}>
                      <td>
                        <span className="row-name">{r.route}</span>
                        <div className="row-sub">{number(r.totalDistanceKm)} km · {currency(r.profitPerKm)}/km</div>
                      </td>
                      <td className="mono">{r.tripCount}</td>
                      <td className="mono" style={{ fontWeight: 600, color: Number(r.totalProfit) >= 0 ? 'var(--green-ink)' : 'var(--red-ink)' }}>
                        {currency(r.totalProfit)}
                      </td>
                      <td>
                        <Chip tone={r.avgMarginPercent >= 25 ? 'green' : r.avgMarginPercent >= 0 ? 'amber' : 'red'}>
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

      <div className="panel">
        <div className="panel-head">
          <div>
            <h3>Operational Audit Timeline</h3>
            <div className="sub">Immutable log of dispatches, trip completions, maintenance &amp; driver updates</div>
          </div>
          <Chip tone="grey"><Clock size={12} /> {(auditLogs.data || []).length} events</Chip>
        </div>
        <div className="panel-body">
          <DataFrame loading={auditLogs.loading} isEmpty={!(auditLogs.data || []).length} emptyLabel="No operational activity recorded yet.">
            <table>
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Summary</th>
                  <th>Actor</th>
                  <th>Timestamp</th>
                </tr>
              </thead>
              <tbody>
                {(auditLogs.data || []).slice(0, 6).map((ev) => (
                  <tr key={ev.auditId}>
                    <td><Chip tone="blue">{statusLabel(ev.action)}</Chip></td>
                    <td>{ev.summary}</td>
                    <td>
                      <span className="row-name" style={{ fontSize: 12 }}>{ev.actorEmail}</span>
                      <div className="row-sub">{statusLabel(ev.actorRole)}</div>
                    </td>
                    <td className="mono">{new Date(ev.createdAt).toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </DataFrame>
        </div>
      </div>
    </section>
  );
}
