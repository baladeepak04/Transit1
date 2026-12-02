import client from './client';

export const dispatchApi = {
  recommend: (payload) => client.post('/dispatch/recommend', payload).then((r) => r.data),
};

export const simulatorApi = {
  compare: (payload) => client.post('/simulator/compare', payload).then((r) => r.data),
};

export const routesApi = {
  estimate: (payload) => client.post('/routes/estimate', payload).then((r) => r.data),
  corridors: () => client.get('/routes/corridors').then((r) => r.data),
};

export const analyticsApi = {
  dashboard: (params) => client.get('/analytics/dashboard', { params }).then((r) => r.data),
  profitability: (params) => client.get('/analytics/profitability', { params }).then((r) => r.data),
  tripProfitability: (tripId) => client.get(`/analytics/trips/${tripId}/profitability`).then((r) => r.data),
  allTripProfitability: (params) => client.get('/analytics/trips/profitability', { params }).then((r) => r.data),
  eco: () => client.get('/analytics/eco').then((r) => r.data),
};

export const intelligenceApi = {
  maintenance: () => client.get('/maintenance/intelligence').then((r) => r.data),
  alerts: () => client.get('/alerts').then((r) => r.data),
};

export const searchApi = {
  query: (q) => client.get('/search', { params: { q } }).then((r) => r.data),
};

export const auditApi = {
  list: (params) => client.get('/audit-logs', { params }).then((r) => r.data),
};
