import { Suspense, lazy } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ToastProvider } from './context/ToastContext';
import { ThemeProvider } from './context/ThemeContext';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './components/Layout';
import { hasRouteAccess } from './lib/roles';
import Login from './pages/Login';

const Dashboard = lazy(() => import('./pages/Dashboard'));
const DispatchOptimizer = lazy(() => import('./pages/DispatchOptimizer'));
const WhatIfSimulator = lazy(() => import('./pages/WhatIfSimulator'));
const Analytics = lazy(() => import('./pages/Analytics'));
const FleetMap = lazy(() => import('./pages/FleetMap'));
const Trips = lazy(() => import('./pages/Trips'));
const Vehicles = lazy(() => import('./pages/Vehicles'));
const Drivers = lazy(() => import('./pages/Drivers'));
const Maintenance = lazy(() => import('./pages/Maintenance'));
const AlertsCenter = lazy(() => import('./pages/AlertsCenter'));
const Expenses = lazy(() => import('./pages/Expenses'));
const Users = lazy(() => import('./pages/Users'));

function RoleRoute({ path, element }) {
  const { user } = useAuth();
  if (!hasRouteAccess(user?.role, path)) {
    return <Navigate to="/" replace />;
  }
  return element;
}

function LazyFallback() {
  return (
    <div className="skeleton-wrap">
      <div className="skeleton-bar" style={{ width: '35%', height: 22 }} />
      <div className="skeleton-bar" style={{ width: '65%' }} />
      <div className="skeleton-bar" style={{ width: '100%', height: 140, marginTop: 8 }} />
    </div>
  );
}

export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<Login />} />

            <Route
              element={
                <ProtectedRoute>
                  <Layout />
                </ProtectedRoute>
              }
            >
              <Route path="/" element={<Suspense fallback={<LazyFallback />}><Dashboard /></Suspense>} />
              <Route path="/dispatch" element={<RoleRoute path="/dispatch" element={<Suspense fallback={<LazyFallback />}><DispatchOptimizer /></Suspense>} />} />
              <Route path="/simulator" element={<RoleRoute path="/simulator" element={<Suspense fallback={<LazyFallback />}><WhatIfSimulator /></Suspense>} />} />
              <Route path="/analytics" element={<RoleRoute path="/analytics" element={<Suspense fallback={<LazyFallback />}><Analytics /></Suspense>} />} />
              <Route path="/map" element={<RoleRoute path="/map" element={<Suspense fallback={<LazyFallback />}><FleetMap /></Suspense>} />} />
              <Route path="/trips" element={<RoleRoute path="/trips" element={<Suspense fallback={<LazyFallback />}><Trips /></Suspense>} />} />
              <Route path="/vehicles" element={<RoleRoute path="/vehicles" element={<Suspense fallback={<LazyFallback />}><Vehicles /></Suspense>} />} />
              <Route path="/drivers" element={<RoleRoute path="/drivers" element={<Suspense fallback={<LazyFallback />}><Drivers /></Suspense>} />} />
              <Route path="/maintenance" element={<RoleRoute path="/maintenance" element={<Suspense fallback={<LazyFallback />}><Maintenance /></Suspense>} />} />
              <Route path="/alerts" element={<RoleRoute path="/alerts" element={<Suspense fallback={<LazyFallback />}><AlertsCenter /></Suspense>} />} />
              <Route path="/expenses" element={<RoleRoute path="/expenses" element={<Suspense fallback={<LazyFallback />}><Expenses /></Suspense>} />} />
              <Route path="/users" element={<RoleRoute path="/users" element={<Suspense fallback={<LazyFallback />}><Users /></Suspense>} />} />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
        </AuthProvider>
      </ToastProvider>
    </ThemeProvider>
  );
}
