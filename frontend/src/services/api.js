import axios from 'axios';

/**
 * Shared Axios instance configured for the WorkSphere Spring Boot REST API.
 * Override the base URL by setting VITE_API_BASE_URL in frontend/.env.local.
 */
const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api',
  timeout: 8000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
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

/**
 * Extracts a user-friendly message and optional validation fieldErrors
 * from an Axios error returned by the Spring Boot GlobalExceptionHandler.
 */
export function extractApiError(error) {
  if (error?.response?.data) {
    const data = error.response.data;
    return {
      message: data.message || `Request failed with status ${error.response.status}.`,
      fieldErrors: data.fieldErrors || {},
      status: error.response.status,
      isNetworkError: false,
    };
  }
  return {
    message: 'Unable to reach the WorkSphere backend API. Verify Spring Boot is running on port 8080.',
    fieldErrors: {},
    status: null,
    isNetworkError: true,
  };
}

export const API_BASE_URL = api.defaults.baseURL;

export default api;
