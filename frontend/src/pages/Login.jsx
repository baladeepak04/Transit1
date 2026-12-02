import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Sparkles, SlidersHorizontal, TrendingUp, Eye, EyeOff, ArrowRight } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

const DEMO_SECRET = 'TransitOps#2026';

const DEMO_ROLES = [
  { label: 'Fleet Manager', email: 'manager@transitops.io', roleHint: 'Dispatch, Trips & Fleet' },
  { label: 'Admin', email: 'admin@transitops.io', roleHint: 'Full Platform & Users' },
  { label: 'Safety Officer', email: 'safety@transitops.io', roleHint: 'Alerts, Maint. & Licenses' },
  { label: 'Financial Analyst', email: 'finance@transitops.io', roleHint: 'ROI, Simulator & Costs' },
  { label: 'Driver', email: 'driver@transitops.io', roleHint: 'My Runs, Map & Fuel' },
];

export default function Login() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPw, setShowPw] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function doLogin(targetEmail, targetPassword) {
    setLoading(true);
    setError('');
    try {
      await login(targetEmail, targetPassword);
      navigate('/', { replace: true });
    } catch (err) {
      setError(err.message || 'Invalid email or password');
    } finally {
      setLoading(false);
    }
  }

  async function submit(e) {
    e.preventDefault();
    await doLogin(email, password);
  }

  return (
    <div className="login-shell">
      <div className="login-hero">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <div className="brand-mark" style={{ width: 40, height: 40, fontSize: 20 }}>T</div>
            <div>
              <div style={{ fontFamily: 'var(--display)', fontWeight: 700, fontSize: 22 }}>TransitOps</div>
              <div style={{ fontSize: 11, color: '#94A3B8', letterSpacing: 1.4, textTransform: 'uppercase' }}>
                Fleet Decision-Support Platform
              </div>
            </div>
          </div>

          <h1 style={{ fontFamily: 'var(--display)', fontSize: 38, lineHeight: 1.15, marginTop: 44, marginBottom: 14, letterSpacing: '-0.8px' }}>
            Dispatch the most profitable, safest vehicle on every route.
          </h1>
          <p style={{ color: '#94A3B8', fontSize: 15, lineHeight: 1.6, maxWidth: 480 }}>
            Real-time vehicle-driver optimization, multi-corridor OSRM routing, pre-dispatch what-if simulation, and role-tailored operational workspaces.
          </p>

          <div className="login-feature-list">
            <div className="login-feature">
              <div className="login-feature-icon"><Sparkles size={17} /></div>
              <div>
                <b style={{ display: 'block', fontSize: 13.5 }}>Intelligent Dispatch Optimizer</b>
                <span style={{ fontSize: 12.5, color: '#94A3B8' }}>Transparent multi-criteria scoring with explicit rejection diagnostics.</span>
              </div>
            </div>
            <div className="login-feature">
              <div className="login-feature-icon"><SlidersHorizontal size={17} /></div>
              <div>
                <b style={{ display: 'block', fontSize: 13.5 }}>What-If Scenario Simulator</b>
                <span style={{ fontSize: 12.5, color: '#94A3B8' }}>Compare vehicle swaps, fuel hikes, and detours before committing a haul.</span>
              </div>
            </div>
            <div className="login-feature">
              <div className="login-feature-icon"><TrendingUp size={17} /></div>
              <div>
                <b style={{ display: 'block', fontSize: 13.5 }}>Role-Focused Operational Views</b>
                <span style={{ fontSize: 12.5, color: '#94A3B8' }}>Dedicated workspaces for Managers, Safety, Finance, Drivers, and Admins.</span>
              </div>
            </div>
          </div>
        </div>

        <div style={{ fontSize: 12, color: '#64748B' }}>
          Spring Boot 3.5 · Java 21 · MySQL 8 · React 19 · Leaflet &amp; OSRM
        </div>
      </div>

      <div className="login-panel">
        <div className="login-card">
          <h2 style={{ fontFamily: 'var(--display)', fontSize: 24, fontWeight: 700, margin: '0 0 6px 0' }}>Sign in</h2>
          <p style={{ fontSize: 13.5, color: 'var(--ink-soft)', margin: '0 0 20px 0' }}>
            Sign in with your account or pick a role below for instant access.
          </p>

          <form onSubmit={submit} autoComplete="off" style={{ display: 'flex', flexDirection: 'column', gap: 13 }}>
            {error && <div className="error-state" style={{ margin: 0 }}>{error}</div>}
            <div className="field">
              <label>Email address</label>
              <input
                type="email"
                name="login_email"
                autoComplete="off"
                required
                autoFocus
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="manager@transitops.io"
              />
            </div>
            <div className="field">
              <label>Password</label>
              <div style={{ position: 'relative', display: 'flex', alignItems: 'center' }}>
                <input
                  type={showPw ? 'text' : 'password'}
                  name="login_secret"
                  autoComplete="new-password"
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  style={{ paddingRight: 38 }}
                />
                <button
                  type="button"
                  onClick={() => setShowPw((v) => !v)}
                  aria-label="Toggle password visibility"
                  style={{
                    position: 'absolute',
                    right: 8,
                    background: 'none',
                    border: 'none',
                    color: 'var(--ink-faint)',
                    cursor: 'pointer',
                    display: 'flex',
                  }}
                >
                  {showPw ? <EyeOff size={16} /> : <Eye size={16} />}
                </button>
              </div>
            </div>
            <button className="btn primary" type="submit" disabled={loading} style={{ marginTop: 4, padding: '10.5px 16px' }}>
              {loading ? 'Signing in…' : (
                <>
                  Sign in to Workspace <ArrowRight size={15} />
                </>
              )}
            </button>
          </form>

          <div style={{ marginTop: 20, paddingTop: 16, borderTop: '1px solid var(--line-soft)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
              <span style={{ fontWeight: 700, fontSize: 11, textTransform: 'uppercase', letterSpacing: '0.6px', color: 'var(--ink-faint)' }}>
                Quick Role Access
              </span>
              <span className="row-sub" style={{ marginTop: 0 }}>1-click sign in</span>
            </div>
            <div className="role-quick-grid">
              {DEMO_ROLES.map((r) => (
                <button
                  key={r.email}
                  type="button"
                  className={`role-quick-btn ${email === r.email ? 'selected' : ''}`}
                  disabled={loading}
                  onClick={() => {
                    setEmail(r.email);
                    setPassword(DEMO_SECRET);
                    doLogin(r.email, DEMO_SECRET);
                  }}
                >
                  <b>{r.label}</b>
                  <span>{r.roleHint}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
