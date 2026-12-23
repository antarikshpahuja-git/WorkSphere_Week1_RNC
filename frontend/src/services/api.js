import axios from 'axios';

/**
 * Shared Axios instance configured for the WorkSphere Spring Boot REST API.
 * Day 2 uses static prototype data; Day 3 connects /api/tasks endpoints here.
 */
const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  timeout: 8000,
  headers: {
    'Content-Type': 'application/json',
  },
});

export async function fetchTasks() {
  const response = await api.get('/tasks');
  return response.data;
}

export async function createTask(payload) {
  const response = await api.post('/tasks', payload);
  return response.data;
}

export default api;
