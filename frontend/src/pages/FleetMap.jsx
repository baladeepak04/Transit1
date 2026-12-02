import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Sparkles } from 'lucide-react';
import { Topbar, Chip, DataFrame } from '../components/ui';
import RouteMap from '../components/RouteMap';
import { useAuth } from '../context/AuthContext';
import { useApi } from '../lib/useApi';
import { routesApi } from '../api/intelligence';
import { can } from '../lib/roles';
import { toneFor, statusLabel } from '../lib/statusTone';
import { number } from '../lib/format';

export default function FleetMap() {
  const { user } = useAuth();
  const canOptimize = can(user?.role, 'useDispatchOptimizer');
  const { data, loading, error, reload } = useApi(() => routesApi.corridors(), []);
  const [filter, setFilter] = useState('ALL');
  const [selected, setSelected] = useState(null);
  const [routeDetail, setRouteDetail] = useState(null);

  const corridors = useMemo(() => {
    const list = data || [];
    if (filter === 'ALL') return list;
    return list.filter((c) => c.status === filter);
  }, [data, filter]);

  async function inspectCorridor(c) {
    setSelected(c);
    try {
      const est = await routesApi.estimate({
        source: c.source,
        destination: c.destination,
        sourceLat: c.sourceLat,
        sourceLng: c.sourceLng,
        destLat: c.destLat,
        destLng: c.destLng,
      });
      setRouteDetail(est);
    } catch {
      setRouteDetail(null);
    }
  }

  return (
    <section>
      <Topbar
        eyebrow="Geospatial Corridor Intelligence"
        title="Live Fleet Corridor Map"
        desc="Interactive English Esri Street Map + OSRM driving geometry for active & planned routes"
        actions={
          <>
            <div className="tab-pill">
              {['ALL', 'DISPATCHED', 'COMPLETED', 'DRAFT'].map((s) => (
                <button key={s} type="button" className={filter === s ? 'on' : ''} onClick={() => setFilter(s)}>
                  {s === 'ALL' ? 'All Corridors' : statusLabel(s)}
                </button>
              ))}
            </div>
            {selected && (
              <button type="button" className="btn sm" onClick={() => { setSelected(null); setRouteDetail(null); }}>
                Show All Routes
              </button>
            )}
            {canOptimize && (
              <Link to="/dispatch" className="btn amber">
                <Sparkles size={14} /> Optimize New Route
              </Link>
            )}
          </>
        }
      />

      <div className="two-col">
        <div className="panel">
          <div className="panel-head">
            <div>
              <h3>{selected ? `Focused: ${selected.source} → ${selected.destination}` : 'Active & Historical Freight Corridors'}</h3>
              <div className="sub">
                {selected
                  ? `${selected.registrationNumber} · ${selected.driverName}`
                  : 'Amber = Dispatched on road · Green = Completed · Click a corridor on the right to inspect live OSRM geometry'}
              </div>
            </div>
          </div>
          <div className="panel-pad">
            <DataFrame loading={loading} error={error} onRetry={reload} isEmpty={corridors.length === 0} emptyLabel="No geolocated corridors found.">
              <RouteMap
                route={routeDetail}
                corridors={routeDetail ? undefined : corridors}
                onSelectCorridor={inspectCorridor}
                height={470}
              />
            </DataFrame>
          </div>
        </div>

        <div className="panel">
          <div className="panel-head">
            <h3>Corridors ({corridors.length})</h3>
            <span className="sub">Click to zoom &amp; trace OSRM route</span>
          </div>
          <div className="panel-body">
            <DataFrame loading={loading} error={error} isEmpty={corridors.length === 0} emptyLabel="No corridors match filter.">
              {corridors.map((c) => (
                <button
                  type="button"
                  key={c.tripId}
                  onClick={() => inspectCorridor(c)}
                  className="cmd-item"
                  style={{
                    borderRadius: 0,
                    padding: '13px 18px',
                    borderBottom: '1px solid var(--line-soft)',
                    background: selected?.tripId === c.tripId ? 'var(--selected-row)' : undefined,
                  }}
                >
                  <div>
                    <div className="row-name">#{c.tripId} · {c.source} → {c.destination}</div>
                    <div className="row-sub">{c.registrationNumber} ({c.vehicleName}) · {c.driverName}</div>
                    <div className="mono" style={{ marginTop: 3 }}>{number(c.distanceKm)} km</div>
                  </div>
                  <Chip tone={toneFor(c.status)}>{statusLabel(c.status)}</Chip>
                </button>
              ))}
            </DataFrame>
          </div>
        </div>
      </div>
    </section>
  );
}

