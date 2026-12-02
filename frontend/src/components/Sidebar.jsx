import { NavLink, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  Sparkles,
  SlidersHorizontal,
  TrendingUp,
  Map,
  Route,
  Truck,
  Users,
  Wrench,
  Receipt,
  ShieldAlert,
  ShieldCheck,
  LogOut,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { getRoleMeta, hasRouteAccess } from '../lib/roles';

function initials(name) {
  if (!name) return '?';
  const parts = name.trim().split(/\s+/);
  return ((parts[0]?.[0] || '') + (parts[1]?.[0] || '')).toUpperCase() || name[0].toUpperCase();
}

function Item({ to, icon: Icon, children, onSelect }) {
  return (
    <NavLink
      to={to}
      className={({ isActive }) => 'nav-item' + (isActive ? ' active' : '')}
      end={to === '/'}
      onClick={onSelect}
    >
      <Icon size={16} />
      {children}
    </NavLink>
  );
}

function getNavSections(role) {
  const isDriver = role === 'DRIVER';
  const isSafety = role === 'SAFETY_OFFICER';
  const isFinance = role === 'FINANCIAL_ANALYST';

  const sections = [
    {
      title: null,
      items: [
        {
          to: '/',
          icon: LayoutDashboard,
          label: isDriver ? 'Duty Console' : isSafety ? 'Safety Command' : isFinance ? 'Finance Overview' : 'Control Room',
        },
      ],
    },
    {
      title: isFinance ? 'Profit & Modeling' : isDriver ? 'Navigation & Runs' : 'Decision Engine',
      items: [
        { to: '/dispatch', icon: Sparkles, label: 'Dispatch Optimizer' },
        { to: '/simulator', icon: SlidersHorizontal, label: 'What-If Simulator' },
        { to: '/analytics', icon: TrendingUp, label: 'Profit & Eco Analytics' },
        { to: '/map', icon: Map, label: isDriver ? 'Route Map' : 'Live Corridor Map' },
      ],
    },
    {
      title: isDriver ? 'Active Duty' : 'Fleet Operations',
      items: [
        { to: '/trips', icon: Route, label: isDriver ? 'My Runs & Completion' : isFinance ? 'Trips & Profit Ledger' : 'Trips & Ledger' },
        { to: '/vehicles', icon: Truck, label: isSafety ? 'Vehicles Health' : 'Vehicles' },
        { to: '/drivers', icon: Users, label: isSafety ? 'Driver Compliance' : 'Drivers' },
      ],
    },
    {
      title: isFinance ? 'Costs & Risk' : isDriver ? 'Fuel & Safety' : 'Health & Risk',
      items: [
        {
          to: '/maintenance',
          icon: Wrench,
          label: isDriver ? 'Fuel Refill Log' : isFinance ? 'Fuel & Service Costs' : 'Maintenance & Fuel',
        },
        { to: '/alerts', icon: ShieldAlert, label: isDriver ? 'Safety Advisories' : 'Risk & Alerts Center' },
        { to: '/expenses', icon: Receipt, label: 'Expenses' },
      ],
    },
    {
      title: 'Administration',
      items: [
        { to: '/users', icon: ShieldCheck, label: 'Users & Roles' },
      ],
    },
  ];

  return sections
    .map((sec) => ({
      ...sec,
      items: sec.items.filter((item) => hasRouteAccess(role, item.to)),
    }))
    .filter((sec) => sec.items.length > 0);
}

export default function Sidebar({ open = false, onClose }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const roleMeta = getRoleMeta(user?.role);
  const sections = getNavSections(user?.role);

  function handleLogout() {
    logout();
    navigate('/login', { replace: true });
  }

  return (
    <>
      <div className={`sidebar-backdrop ${open ? 'open' : ''}`} onClick={onClose} />
      <aside className={`sidebar ${open ? 'open' : ''}`}>
        <NavLink to="/" className="brand" onClick={onClose}>
          <div className="brand-mark">T</div>
          <div>
            <div className="brand-name">TransitOps</div>
            <div className="brand-sub">{roleMeta.shortLabel} Workspace</div>
          </div>
        </NavLink>
        <nav>
          {sections.map((sec, idx) => (
            <div key={sec.title || `sec-${idx}`}>
              {sec.title && <div className="nav-divider">{sec.title}</div>}
              {sec.items.map((item) => (
                <Item key={item.to} to={item.to} icon={item.icon} onSelect={onClose}>
                  {item.label}
                </Item>
              ))}
            </div>
          ))}
        </nav>
        <div className="sidebar-footer">
          <div className="avatar">{initials(user?.name)}</div>
          <div className="who">
            <b>{user?.name || 'Signed in'}</b>
            <span>{roleMeta.label}</span>
          </div>
          <button type="button" className="logout-btn" title="Sign out" onClick={handleLogout} aria-label="Sign out">
            <LogOut size={14} />
          </button>
        </div>
      </aside>
    </>
  );
}
