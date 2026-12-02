import { Inbox } from 'lucide-react';

export function Chip({ tone = 'grey', children, dot = true }) {
  return (
    <span className={`chip ${tone}`}>
      {dot && <span className="dot-i" />}
      {children}
    </span>
  );
}

export function StatCard({ label, value, delta, deltaTone, icon: Icon, iconTone = 'slate' }) {
  return (
    <div className="stat-card">
      <div className="stat-card-top">
        <div className="label">{label}</div>
        {Icon && (
          <div className={`stat-icon ${iconTone}`}>
            <Icon size={16} />
          </div>
        )}
      </div>
      <div className="value">{value}</div>
      {delta && <div className={`delta ${deltaTone || ''}`}>{delta}</div>}
    </div>
  );
}

export function Topbar({ eyebrow, title, desc, actions }) {
  return (
    <div className="topbar">
      <div>
        {eyebrow && <div className="topbar-eyebrow">{eyebrow}</div>}
        <h1>{title}</h1>
        {desc && <div className="desc">{desc}</div>}
      </div>
      {actions && <div className="topbar-actions">{actions}</div>}
    </div>
  );
}

export function LoadingState() {
  return (
    <div className="skeleton-wrap" aria-busy="true" aria-label="Loading">
      <div className="skeleton-bar" style={{ width: '42%' }} />
      <div className="skeleton-bar" style={{ width: '88%' }} />
      <div className="skeleton-bar" style={{ width: '74%' }} />
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  return (
    <div className="error-state">
      {message || 'Something went wrong talking to the backend.'}
      {onRetry && (
        <button type="button" className="btn sm ghost" style={{ marginLeft: 10 }} onClick={onRetry}>
          Retry
        </button>
      )}
    </div>
  );
}

export function EmptyState({ label = 'Nothing here yet.' }) {
  return (
    <div className="empty-state">
      <Inbox size={26} strokeWidth={1.6} />
      <span>{label}</span>
    </div>
  );
}

export function DataFrame({ loading, error, onRetry, isEmpty, emptyLabel, children }) {
  if (loading) return <LoadingState />;
  if (error) return <ErrorState message={error} onRetry={onRetry} />;
  if (isEmpty) return <EmptyState label={emptyLabel} />;
  return children;
}
