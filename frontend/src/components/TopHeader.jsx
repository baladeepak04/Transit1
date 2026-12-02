import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Search, Bell, Sun, Moon, Sparkles, Menu, ArrowRight, ShieldAlert, SlidersHorizontal, Route } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';
import { useAuth } from '../context/AuthContext';
import { intelligenceApi } from '../api/intelligence';
import { getRoleMeta, hasRouteAccess } from '../lib/roles';
import { Chip } from './ui';

function getPrimaryCta(role) {
  switch (role) {
    case 'SAFETY_OFFICER':
      return { to: '/alerts', icon: ShieldAlert, label: 'Safety Alerts' };
    case 'FINANCIAL_ANALYST':
      return { to: '/simulator', icon: SlidersHorizontal, label: 'What-If Simulator' };
    case 'DRIVER':
      return { to: '/trips', icon: Route, label: 'My Runs' };
    default:
      return { to: '/dispatch', icon: Sparkles, label: 'Optimize Dispatch' };
  }
}

export default function TopHeader({ onOpenPalette, onToggleMobileMenu }) {
  const { theme, toggleTheme } = useTheme();
  const { user } = useAuth();
  const [bellOpen, setBellOpen] = useState(false);
  const [alerts, setAlerts] = useState([]);
  const popRef = useRef(null);

  const roleMeta = getRoleMeta(user?.role);
  const cta = getPrimaryCta(user?.role);
  const CtaIcon = cta.icon;

  useEffect(() => {
    intelligenceApi
      .alerts()
      .then((res) => setAlerts(res.alerts || []))
      .catch(() => {});
  }, []);

  useEffect(() => {
    function handleOutside(e) {
      if (popRef.current && !popRef.current.contains(e.target)) {
        setBellOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  const critCount = alerts.filter((a) => a.severity === 'CRITICAL').length;

  function resolveAlertTarget(category) {
    const preferred =
      category === 'MAINTENANCE' ? '/maintenance' : category === 'DRIVER_COMPLIANCE' ? '/drivers' : '/trips';
    if (hasRouteAccess(user?.role, preferred)) return preferred;
    return hasRouteAccess(user?.role, '/alerts') ? '/alerts' : '/';
  }

  return (
    <header className="top-header">
      <div className="top-header-left">
        <button
          type="button"
          className="icon-btn mobile-only-btn"
          onClick={onToggleMobileMenu}
          aria-label="Open navigation"
        >
          <Menu size={17} />
        </button>

        <button type="button" className="cmd-trigger" onClick={onOpenPalette}>
          <Search size={14} />
          <span>{roleMeta.searchPlaceholder}</span>
          <span className="kbd">Ctrl K</span>
        </button>
      </div>

      <div className="top-header-right">
        <span className="live-pill">
          <span className="live-dot" /> Live Telemetry
        </span>

        <div className="theme-switch" role="group" aria-label="Theme switcher">
          <button
            type="button"
            className={theme === 'light' ? 'on' : ''}
            onClick={() => theme !== 'light' && toggleTheme()}
            title="Light mode"
          >
            <Sun size={13} /> Light
          </button>
          <button
            type="button"
            className={theme === 'dark' ? 'on' : ''}
            onClick={() => theme !== 'dark' && toggleTheme()}
            title="Dark mode"
          >
            <Moon size={13} /> Dark
          </button>
        </div>

        <div className="bell-wrap" ref={popRef}>
          <button
            type="button"
            className="icon-btn"
            onClick={() => setBellOpen((o) => !o)}
            title="Operational & compliance alerts"
            aria-label="Alerts"
          >
            <Bell size={16} />
            {alerts.length > 0 && (
              <span className={`bell-badge ${critCount > 0 ? 'crit' : ''}`}>
                {alerts.length > 9 ? '9+' : alerts.length}
              </span>
            )}
          </button>

          {bellOpen && (
            <div className="bell-popover">
              <div className="bell-pop-head">
                <strong>Operational Alerts</strong>
                <Chip tone={critCount > 0 ? 'red' : 'amber'}>{alerts.length} active</Chip>
              </div>
              <div className="bell-pop-list">
                {alerts.length === 0 ? (
                  <div className="row-sub" style={{ padding: 20, textAlign: 'center' }}>
                    All fleet checks healthy.
                  </div>
                ) : (
                  alerts.map((a) => (
                    <Link
                      key={a.id}
                      to={resolveAlertTarget(a.category)}
                      className="bell-pop-item"
                      onClick={() => setBellOpen(false)}
                    >
                      <Chip tone={a.severity === 'CRITICAL' ? 'red' : 'amber'}>{a.severity}</Chip>
                      <div style={{ minWidth: 0 }}>
                        <div className="row-name" style={{ fontSize: 12 }}>{a.title}</div>
                        <div className="row-sub">{a.detail}</div>
                      </div>
                    </Link>
                  ))
                )}
              </div>
              <Link to="/alerts" className="bell-pop-foot" onClick={() => setBellOpen(false)}>
                View all {alerts.length} alerts in Risk Center <ArrowRight size={13} />
              </Link>
            </div>
          )}
        </div>

        <Link to={cta.to} className="btn primary sm">
          <CtaIcon size={13} /> {cta.label}
        </Link>
      </div>
    </header>
  );
}
