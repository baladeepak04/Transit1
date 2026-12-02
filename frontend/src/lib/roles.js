export const ROLE_META = {
  ADMIN: {
    label: 'System Administrator',
    shortLabel: 'Admin',
    workspaceTitle: 'Platform & Fleet Control Room',
    searchPlaceholder: 'Search vehicles, drivers, trips, or jump to a page…',
    routes: ['/', '/dispatch', '/simulator', '/analytics', '/map', '/trips', '/vehicles', '/drivers', '/maintenance', '/alerts', '/expenses', '/users'],
  },
  FLEET_MANAGER: {
    label: 'Fleet Manager',
    shortLabel: 'Fleet Manager',
    workspaceTitle: 'Fleet Decision-Support Center',
    searchPlaceholder: 'Search vehicles, drivers, trips, routes…',
    routes: ['/', '/dispatch', '/simulator', '/analytics', '/map', '/trips', '/vehicles', '/drivers', '/maintenance', '/alerts', '/expenses'],
  },
  SAFETY_OFFICER: {
    label: 'Safety & Compliance Officer',
    shortLabel: 'Safety Officer',
    workspaceTitle: 'Safety & Compliance Command',
    searchPlaceholder: 'Search drivers, maintenance logs, vehicles, alerts…',
    routes: ['/', '/alerts', '/maintenance', '/drivers', '/vehicles', '/map', '/trips'],
  },
  FINANCIAL_ANALYST: {
    label: 'Financial Analyst',
    shortLabel: 'Financial Analyst',
    workspaceTitle: 'Profitability & Cost Intelligence',
    searchPlaceholder: 'Search trips, expenses, fuel logs, analytics…',
    routes: ['/', '/analytics', '/simulator', '/expenses', '/trips', '/maintenance', '/alerts'],
  },
  DRIVER: {
    label: 'Fleet Driver',
    shortLabel: 'Driver',
    workspaceTitle: 'Driver Duty Console',
    searchPlaceholder: 'Search my trips, corridors, fuel logs…',
    routes: ['/', '/trips', '/map', '/maintenance', '/alerts'],
  },
};

const CAPABILITIES = {
  ADMIN: new Set([
    'manageUsers',
    'manageVehicles',
    'manageDrivers',
    'deleteDrivers',
    'createTrips',
    'dispatchTrips',
    'completeTrips',
    'cancelTrips',
    'deleteTrips',
    'manageMaintenance',
    'manageFuel',
    'manageExpenses',
    'useDispatchOptimizer',
    'useSimulator',
    'viewAnalytics',
    'viewMap',
  ]),
  FLEET_MANAGER: new Set([
    'manageVehicles',
    'manageDrivers',
    'deleteDrivers',
    'createTrips',
    'dispatchTrips',
    'completeTrips',
    'cancelTrips',
    'deleteTrips',
    'manageMaintenance',
    'manageFuel',
    'manageExpenses',
    'useDispatchOptimizer',
    'useSimulator',
    'viewAnalytics',
    'viewMap',
  ]),
  SAFETY_OFFICER: new Set([
    'manageDrivers',
    'manageMaintenance',
    'viewMap',
  ]),
  FINANCIAL_ANALYST: new Set([
    'manageFuel',
    'manageExpenses',
    'useSimulator',
    'viewAnalytics',
  ]),
  DRIVER: new Set([
    'completeTrips',
    'manageFuel',
    'viewMap',
  ]),
};

export function getRoleMeta(role) {
  return ROLE_META[role] || ROLE_META.FLEET_MANAGER;
}

export function hasRouteAccess(role, path) {
  if (!role) return false;
  const meta = ROLE_META[role];
  if (!meta) return path === '/';
  return meta.routes.includes(path);
}

export function can(role, capability) {
  if (!role) return false;
  return CAPABILITIES[role]?.has(capability) || false;
}

