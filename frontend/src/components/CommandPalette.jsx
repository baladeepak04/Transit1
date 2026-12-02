import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Search,
  Sparkles,
  SlidersHorizontal,
  TrendingUp,
  Map,
  Truck,
  Users,
  Route,
  Wrench,
  Receipt,
  ShieldAlert,
  ShieldCheck,
  ArrowRight,
} from 'lucide-react';
import { searchApi } from '../api/intelligence';
import { useAuth } from '../context/AuthContext';
import { hasRouteAccess } from '../lib/roles';
import { Chip } from './ui';
import { toneFor, statusLabel } from '../lib/statusTone';

const QUICK_PAGES = [
  { label: 'Control Room (Dashboard)', path: '/', icon: TrendingUp },
  { label: 'Dispatch Optimizer', path: '/dispatch', icon: Sparkles },
  { label: 'What-If Simulator', path: '/simulator', icon: SlidersHorizontal },
  { label: 'Profit & Eco Analytics', path: '/analytics', icon: TrendingUp },
  { label: 'Live Fleet Corridor Map', path: '/map', icon: Map },
  { label: 'Trips & Ledger', path: '/trips', icon: Route },
  { label: 'Vehicles Fleet', path: '/vehicles', icon: Truck },
  { label: 'Drivers Roster', path: '/drivers', icon: Users },
  { label: 'Maintenance & Fuel', path: '/maintenance', icon: Wrench },
  { label: 'Risk & Alerts Center', path: '/alerts', icon: ShieldAlert },
  { label: 'Expenses Ledger', path: '/expenses', icon: Receipt },
  { label: 'Users & Roles', path: '/users', icon: ShieldCheck },
];

export default function CommandPalette({ open, onClose }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const [hits, setHits] = useState([]);
  const [searching, setSearching] = useState(false);

  const allowedPages = QUICK_PAGES.filter((p) => hasRouteAccess(user?.role, p.path));

  useEffect(() => {
    if (!open) {
      setQ('');
      setHits([]);
      return;
    }
    const timer = setTimeout(() => {
      if (!q.trim()) {
        setHits([]);
        return;
      }
      setSearching(true);
      searchApi
        .query(q.trim())
        .then((res) => {
          const all = res.results || [];
          setHits(all.filter((h) => hasRouteAccess(user?.role, h.path?.split('?')[0] || '/')));
        })
        .catch(() => setHits([]))
        .finally(() => setSearching(false));
    }, 180);
    return () => clearTimeout(timer);
  }, [q, open, user?.role]);

  if (!open) return null;

  function go(path) {
    onClose();
    navigate(path);
  }

  const filteredPages = q.trim()
    ? allowedPages.filter((p) => p.label.toLowerCase().includes(q.trim().toLowerCase()))
    : allowedPages;

  return (
    <div className="modal-overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="cmd-modal">
        <div className="cmd-input-row">
          <Search size={17} style={{ color: 'var(--ink-faint)' }} />
          <input
            autoFocus
            placeholder="Search or jump to an authorized page…"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Escape') onClose();
              if (e.key === 'Enter') {
                if (hits[0]) go(hits[0].path);
                else if (filteredPages[0]) go(filteredPages[0].path);
              }
            }}
          />
          <span className="kbd">ESC</span>
        </div>

        <div className="cmd-body">
          {q.trim() && (
            <div className="cmd-group">
              <div className="cmd-label">
                {searching ? 'Searching database…' : `Matches (${hits.length})`}
              </div>
              {hits.map((h) => (
                <button type="button" key={`${h.type}-${h.id}`} className="cmd-item" onClick={() => go(h.path)}>
                  <div>
                    <div className="row-name">{h.title}</div>
                    <div className="row-sub">{h.subtitle}</div>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    <Chip tone={toneFor(h.status)}>{statusLabel(h.status)}</Chip>
                    <ArrowRight size={14} style={{ color: 'var(--ink-faint)' }} />
                  </div>
                </button>
              ))}
              {!searching && hits.length === 0 && (
                <div className="row-sub" style={{ padding: '8px 12px' }}>No matching records in your workspace.</div>
              )}
            </div>
          )}

          <div className="cmd-group">
            <div className="cmd-label">Quick Navigation</div>
            {filteredPages.map((p) => {
              const Icon = p.icon;
              return (
                <button type="button" key={p.path} className="cmd-item" onClick={() => go(p.path)}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                    <Icon size={15} style={{ color: 'var(--amber)' }} />
                    <span className="row-name">{p.label}</span>
                  </div>
                  <ArrowRight size={14} style={{ color: 'var(--ink-faint)' }} />
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}
