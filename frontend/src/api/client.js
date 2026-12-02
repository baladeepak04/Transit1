import axios from 'axios';

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8081/api',
  headers: { 'Content-Type': 'application/json' },
});

client.interceptors.request.use((config) => {
  const token = localStorage.getItem('transitops_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

client.interceptors.response.use(
  (res) => res,
  (err) => {
    const status = err.response?.status;
    if (status === 401 && !err.config?.url?.includes('/auth/login')) {
      localStorage.removeItem('transitops_token');
      localStorage.removeItem('transitops_user');
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }
    const data = err.response?.data;
    const message =
      data?.error ||
      data?.message ||
      (!err.response ? 'Cannot reach TransitOps backend (port 8081). Please verify the server is running and retry.' : null) ||
      err.message ||
      'Request failed';
    return Promise.reject({ ...err, message });
  }
);

export default client;
