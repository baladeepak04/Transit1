import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ShieldAlert, AlertTriangle, CheckCircle2, ArrowRight, RefreshCw } from 'lucide-react';
import { Topbar, StatCard, Chip, DataFrame } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useApi } from '../lib/useApi';
import { intelligenceApi } from '../api/intelligence';
import { hasRouteAccess } from '../lib/roles';

const CATEGORIES = ['ALL', 'MAINTENANCE', 'DRIVER_COMPLIANCE', 'DISPATCH_RISK', 'PROFITABILITY', 'COST_RISK'];

function routeForCategory(category, role) {
  const target =
    category === 'MAINTENANCE' ? '/maintenance' : category === 'DRIVER_COMPLIANCE' ? '/drivers' : '/trips';
  return hasRouteAccess(role, target) ? target : '/trips';
}

export default function AlertsCenter() {
  const { user } = useAuth();
  const { data, loading, error, reload } = useApi(() => intelligenceApi.alerts(), []);
  const [severityFilter, setSeverityFilter] = useState('ALL');
  const [catFilter, setCatFilter] = useState('ALL');

  const alerts = useMemo(() => {
    let list = data?.alerts || [];
    if (severityFilter !== 'ALL') list = list.filter((a) => a.severity === severityFilter);
    if (catFilter !== 'ALL') list = list.filter((a) => a.category === catFilter);
    return list;
  }, [data, severityFilter, catFilter]);

  return (
    <section>
      <Topbar
        eyebrow="Operational Risk & Compliance"
        title="Risk &amp; Alerts Center"
        desc="Centralized operational, maintenance, driver license compliance, and margin risk diagnostics"
        actions={
          <button type="button" className="btn" onClick={reload}>
            <RefreshCw size={14} /> Refresh Checks
          </button>
        }
      />

      {data && (
        <div className="stat-row">
          <StatCard label="Total Active Alerts" value={data.totalAlerts} delta="Real-time rule evaluation" icon={ShieldAlert} iconTone="blue" />
          <StatCard label="Critical Blockers" value={data.criticalCount} delta="Dispatch blocked until resolved" deltaTone={data.criticalCount > 0 ? 'bad' : 'up'} icon={AlertTriangle} iconTone="red" />
          <StatCard label="Warnings" value={data.warningCount} delta="Upcoming service, expiry & margin" deltaTone="warn" icon={AlertTriangle} iconTone="amber" />
          <StatCard label="Enforcement Status" value="Active" delta="Backend validation enforced" deltaTone="up" icon={CheckCircle2} iconTone="green" />
        </div>
      )}

      <div className="panel">
        <div className="toolbar">
          <div className="tab-pill">
            {['ALL', 'CRITICAL', 'WARNING'].map((s) => (
              <button key={s} type="button" className={severityFilter === s ? 'on' : ''} onClick={() => setSeverityFilter(s)}>
                {s === 'ALL' ? 'All Severities' : s}
              </button>
            ))}
          </div>
          <select
            className="search"
            style={{ maxWidth: 220, flex: 'none' }}
            value={catFilter}
            onChange={(e) => setCatFilter(e.target.value)}
          >
            {CATEGORIES.map((c) => (
              <option key={c} value={c}>{c === 'ALL' ? 'All Categories' : c.replace(/_/g, ' ')}</option>
            ))}
          </select>
        </div>

        <div className="panel-body">
          <DataFrame
            loading={loading}
            error={error}
            onRetry={reload}
            isEmpty={alerts.length === 0}
            emptyLabel="No alerts match the selected filters."
          >
            {alerts.map((a) => (
              <div className="alert-item" key={a.id} style={{ justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap' }}>
                <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start', flex: 1, minWidth: 260 }}>
                  <div className={`alert-icon ${a.severity === 'CRITICAL' ? 'red' : 'amber'}`}>
                    {a.severity === 'CRITICAL' ? '!' : '⏱'}
                  </div>
                  <div className="alert-text">
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                      <b>{a.title}</b>
                      <Chip tone={a.severity === 'CRITICAL' ? 'red' : 'amber'}>{a.severity}</Chip>
                      <Chip tone="grey">{a.category.replace(/_/g, ' ')}</Chip>
                    </div>
                    <span>{a.detail}</span>
                    {a.actionHint && (
                      <span style={{ color: 'var(--blue-ink)', marginTop: 4 }}>Recommended action: {a.actionHint}</span>
                    )}
                  </div>
                </div>
                <Link to={routeForCategory(a.category, user?.role)} className="btn sm">
                  Inspect <ArrowRight size={13} />
                </Link>
              </div>
            ))}
          </DataFrame>
        </div>
      </div>
    </section>
  );
}

