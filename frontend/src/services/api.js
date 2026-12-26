import axios from 'axios';

/**
 * Shared Axios configuration for the WorkSphere Spring Boot REST API.
 * Override the base URL by setting VITE_API_BASE_URL in frontend/.env.local.
 *
 * Security model:
 * - Access JWT is stored strictly in module memory (never localStorage or sessionStorage).
 * - Refresh token is managed exclusively via backend-issued HttpOnly cookies.
 * - CSRF token is read explicitly from the XSRF-TOKEN cookie and attached as X-XSRF-TOKEN
 *   on cookie-authenticated endpoints (/auth/refresh, /auth/logout).
 */
/**
 * Resolves the API base URL without falling back to localhost in production builds.
 * - Explicit VITE_API_BASE_URL always wins (trailing slashes stripped).
 * - Production builds default to same-origin '/api' (served via Cloudflare Pages Function proxy).
 * - Local development defaults to 'http://localhost:8080/api'.
 */
const DEFAULT_API_BASE_URL = import.meta.env.PROD ? '/api' : 'http://localhost:8080/api';

export function resolveApiBaseUrl(configuredUrl = import.meta.env.VITE_API_BASE_URL) {
  const configured = typeof configuredUrl === 'string'
    ? configuredUrl.trim().replace(/\/+$/, '')
    : '';
  return configured || DEFAULT_API_BASE_URL;
}

export const API_BASE_URL = resolveApiBaseUrl();

// Allow extended wait for initial cold-start wake-up on free-tier hosting (no infinite retries).
export const AUTH_WAKE_TIMEOUT_MS = 70000;
export const DEFAULT_REQUEST_TIMEOUT_MS = 15000;

const CSRF_COOKIE_NAME = 'XSRF-TOKEN';
const CSRF_HEADER_NAME = 'X-XSRF-TOKEN';

const DEFAULT_HEADERS = {
  'Content-Type': 'application/json',
  Accept: 'application/json',
};

// Bare Axios instance for authentication lifecycle calls so they never recurse through 401 interceptors.
const authClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: AUTH_WAKE_TIMEOUT_MS,
  withCredentials: true,
  headers: DEFAULT_HEADERS,
});

// Shared API instance for authenticated resource calls.
const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: DEFAULT_REQUEST_TIMEOUT_MS,
  withCredentials: true,
  headers: DEFAULT_HEADERS,
});

// In-memory auth state only.
let accessToken = null;
let authGeneration = 0;
let refreshPromise = null;
let startupRestorePromise = null;
let authFailureHandler = null;

export function getAccessToken() {
  return accessToken;
}

export function setAccessToken(token) {
  accessToken = token || null;
}

export function clearAccessToken() {
  accessToken = null;
}

export function setAuthFailureHandler(handler) {
  authFailureHandler = typeof handler === 'function' ? handler : null;
}

function readCookie(name) {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const encodedName = `${encodeURIComponent(name)}=`;
  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    if (trimmed.startsWith(encodedName)) {
      const rawValue = trimmed.slice(encodedName.length);
      try {
        return decodeURIComponent(rawValue);
      } catch {
        return rawValue;
      }
    }
  }
  return null;
}

function setHeader(headers, name, value) {
  if (!headers) return { [name]: value };
  if (typeof headers.set === 'function') {
    headers.set(name, value);
    return headers;
  }
  return { ...headers, [name]: value };
}

function isAuthEndpoint(url = '') {
  return (
    url.includes('/auth/login') ||
    url.includes('/auth/refresh') ||
    url.includes('/auth/logout') ||
    url.includes('/auth/csrf') ||
    url.includes('/auth/forgot-password') ||
    url.includes('/auth/reset-password')
  );
}

function isCsrfFailure(error) {
  if (error?.response?.status !== 403) return false;
  const message = String(error?.response?.data?.message || '').toLowerCase();
  return message.includes('csrf');
}

function createAuthCancelledError() {
  const err = new Error('Authentication state changed while refreshing session.');
  err.code = 'AUTH_STATE_CHANGED';
  return err;
}

export async function fetchCsrf() {
  await authClient.get('/auth/csrf');
  return readCookie(CSRF_COOKIE_NAME);
}

async function ensureCsrfToken(forceRefresh = false) {
  if (!forceRefresh) {
    const existing = readCookie(CSRF_COOKIE_NAME);
    if (existing) return existing;
  }
  return fetchCsrf();
}

async function postWithCsrf(url, data = null, extraHeaders = {}, hasRetriedCsrf = false) {
  const csrfToken = await ensureCsrfToken(hasRetriedCsrf);
  let headers = { ...extraHeaders };
  if (csrfToken) {
    headers = setHeader(headers, CSRF_HEADER_NAME, csrfToken);
  }

  try {
    return await authClient.post(url, data, { headers });
  } catch (error) {
    if (!hasRetriedCsrf && isCsrfFailure(error)) {
      return postWithCsrf(url, data, extraHeaders, true);
    }
    throw error;
  }
}

/**
 * Serializes refresh requests across multiple open browser tabs on the same origin
 * using the Web Locks API when supported (falls back to direct execution otherwise).
 */
async function withCrossTabRefreshLock(operation) {
  if (typeof navigator !== 'undefined' && typeof navigator.locks?.request === 'function') {
    return navigator.locks.request('worksphere-auth-refresh', operation);
  }
  return operation();
}

/**
 * Single-flight refresh mechanism.
 * Multiple simultaneous callers share one in-flight POST /api/auth/refresh request
 * within a tab, and Web Locks coordinate concurrent refreshes across open tabs.
 */
export function refreshAccessToken() {
  if (refreshPromise) {
    return refreshPromise;
  }

  const generationAtStart = authGeneration;

  refreshPromise = (async () => {
    const response = await withCrossTabRefreshLock(() => postWithCsrf('/auth/refresh'));

    // Discard stale refresh result if logout or a fresh login occurred while waiting.
    if (generationAtStart !== authGeneration) {
      throw createAuthCancelledError();
    }

    const data = response.data;
    if (!data?.accessToken || !data?.user) {
      throw new Error('Invalid refresh response from server.');
    }

    setAccessToken(data.accessToken);
    return data;
  })().finally(() => {
    refreshPromise = null;
  });

  return refreshPromise;
}

/**
 * Deduplicated initial session restoration helper.
 * Prevents React StrictMode double-mount from triggering two sequential refresh rotations
 * before the user signs in or out.
 */
export function restoreSessionOnce() {
  if (!startupRestorePromise) {
    startupRestorePromise = refreshAccessToken();
  }
  return startupRestorePromise;
}

api.interceptors.request.use((config) => {
  const url = config?.url || '';
  if (
    accessToken &&
    !url.includes('/auth/login') &&
    !url.includes('/auth/refresh') &&
    !url.includes('/auth/csrf')
  ) {
    config.headers = setHeader(config.headers, 'Authorization', `Bearer ${accessToken}`);
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error?.config;
    const status = error?.response?.status;
    const url = originalRequest?.url || '';

    if (
      status !== 401 ||
      !originalRequest ||
      originalRequest._retry ||
      isAuthEndpoint(url)
    ) {
      return Promise.reject(error);
    }

    originalRequest._retry = true;
    const generationAtError = authGeneration;

    try {
      await refreshAccessToken();

      if (generationAtError !== authGeneration || !accessToken) {
        return Promise.reject(createAuthCancelledError());
      }

      originalRequest.headers = setHeader(
        originalRequest.headers,
        'Authorization',
        `Bearer ${accessToken}`
      );
      return api(originalRequest);
    } catch (refreshError) {
      if (generationAtError === authGeneration && refreshError?.code !== 'AUTH_STATE_CHANGED') {
        clearAccessToken();
        authFailureHandler?.();
      }
      return Promise.reject(refreshError);
    }
  }
);

export async function loginApi({ email, password }) {
  const response = await authClient.post('/auth/login', {
    email: email.trim(),
    password,
  });

  const data = response.data;
  if (!data?.accessToken || !data?.user) {
    throw new Error('Invalid login response from server.');
  }

  // Advance generation so any older in-flight refresh cannot overwrite this new session.
  authGeneration += 1;
  startupRestorePromise = null;
  setAccessToken(data.accessToken);

  // Best-effort warm-up of CSRF cookie so subsequent refresh/logout requests have it ready.
  fetchCsrf().catch(() => {});

  return data;
}

export function refreshApi() {
  return refreshAccessToken();
}

export async function logoutApi() {
  const tokenSnapshot = accessToken;

  // Invalidate local auth state immediately so racing refreshes cannot restore the session.
  authGeneration += 1;
  startupRestorePromise = null;
  clearAccessToken();

  const extraHeaders = tokenSnapshot
    ? { Authorization: `Bearer ${tokenSnapshot}` }
    : {};

  await postWithCsrf('/auth/logout', null, extraHeaders);
}

export async function fetchCurrentUser() {
  const response = await api.get('/auth/me');
  return response.data;
}

export async function forgotPasswordApi(email) {
  const response = await authClient.post('/auth/forgot-password', {
    email: String(email || '').trim(),
  });
  return response.data;
}

export async function validateResetTokenApi(token) {
  const response = await authClient.post('/auth/reset-password/validate', {
    token: String(token || '').trim(),
  });
  return response.data;
}

export async function resetPasswordApi({ token, newPassword }) {
  const response = await authClient.post('/auth/reset-password', {
    token: String(token || '').trim(),
    newPassword,
  });
  return response.data;
}

// --- Admin User Management (/api/admin/users, ADMIN only) ---

export async function fetchAdminUsers() {
  const response = await api.get('/admin/users');
  return response.data;
}

export async function fetchAdminUser(id) {
  const response = await api.get(`/admin/users/${id}`);
  return response.data;
}

export async function createAdminUser(payload) {
  const response = await api.post('/admin/users', payload);
  return response.data;
}

export async function updateAdminUserRole(id, role) {
  const response = await api.patch(`/admin/users/${id}/role`, { role });
  return response.data;
}

export async function updateAdminUserStatus(id, active) {
  const response = await api.patch(`/admin/users/${id}/status`, { active });
  return response.data;
}

// --- Team & Membership Management (/api/teams) ---

export async function fetchTeams() {
  const response = await api.get('/teams');
  return response.data;
}

export async function fetchTeam(id) {
  const response = await api.get(`/teams/${id}`);
  return response.data;
}

export async function createTeam(payload) {
  const response = await api.post('/teams', payload);
  return response.data;
}

export async function updateTeamManager(teamId, managerId) {
  const response = await api.patch(`/teams/${teamId}/manager`, { managerId });
  return response.data;
}

export async function fetchTeamMembers(teamId) {
  const response = await api.get(`/teams/${teamId}/members`);
  return response.data;
}

export async function addTeamMember(teamId, userId) {
  const response = await api.post(`/teams/${teamId}/members`, { userId });
  return response.data;
}

export async function removeTeamMember(teamId, userId) {
  await api.delete(`/teams/${teamId}/members/${userId}`);
}

// --- Projects (/api/projects) ---

export async function fetchProjects() {
  const response = await api.get('/projects');
  return response.data;
}

export async function fetchProject(id) {
  const response = await api.get(`/projects/${id}`);
  return response.data;
}

export async function createProject(payload) {
  const response = await api.post('/projects', payload);
  return response.data;
}

export async function fetchTasks() {
  const response = await api.get('/tasks');
  return response.data;
}

export async function fetchTask(id) {
  const response = await api.get(`/tasks/${id}`);
  return response.data;
}

export async function createTask(payload) {
  const response = await api.post('/tasks', payload);
  return response.data;
}

export async function updateTask(id, payload) {
  const response = await api.put(`/tasks/${id}`, payload);
  return response.data;
}

export async function updateTaskStatus(id, status) {
  const response = await api.patch(`/tasks/${id}/status`, { status });
  return response.data;
}

export async function deleteTask(id) {
  await api.delete(`/tasks/${id}`);
}

/**
 * Extracts a user-friendly message and optional validation fieldErrors
 * from an Axios error returned by the Spring Boot GlobalExceptionHandler.
 */
export function extractApiError(error) {
  if (error?.response) {
    const status = error.response.status;
    const data = error.response.data || {};
    let message = data.message || `Request failed with status ${status}.`;

    if (status === 403 && String(message).toLowerCase().includes('csrf')) {
      message =
        'Security token validation failed. Please refresh the page and ensure cookies are enabled for this origin.';
    }

    return {
      message,
      fieldErrors: data.fieldErrors || {},
      status,
      isNetworkError: false,
    };
  }

  const isTimeout =
    error?.code === 'ECONNABORTED' ||
    String(error?.message || '').toLowerCase().includes('timeout');

  if (isTimeout) {
    return {
      message:
        'The server took too long to respond. If WorkSphere was waking up from idle, please wait a moment and try again.',
      fieldErrors: {},
      status: null,
      isNetworkError: true,
      isTimeout: true,
    };
  }

  return {
    message:
      'Unable to reach the WorkSphere backend API. Verify the service is running and reachable.',
    fieldErrors: {},
    status: null,
    isNetworkError: true,
    isTimeout: false,
  };
}

export default api;
