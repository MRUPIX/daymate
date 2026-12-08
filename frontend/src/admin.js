import { authorizedRequest } from './auth.js';

function buildQuery(params = {}) {
  const searchParams = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      searchParams.set(key, String(value));
    }
  }
  const query = searchParams.toString();
  return query ? `?${query}` : '';
}

export function getAdminOverview(token, options = {}) {
  return authorizedRequest('/api/admin/overview', {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function listAdminUsers(token, params = {}, options = {}) {
  return authorizedRequest(`/api/admin/users${buildQuery(params)}`, {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function updateAdminUser(token, userId, payload, options = {}) {
  return authorizedRequest(`/api/admin/users/${userId}`, {
    method: 'PATCH',
    body: payload,
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function deleteAdminUser(token, userId, options = {}) {
  return authorizedRequest(`/api/admin/users/${userId}`, {
    method: 'DELETE',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function revokeAdminUserSessions(token, userId, options = {}) {
  return authorizedRequest(`/api/admin/users/${userId}/revoke-sessions`, {
    method: 'POST',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function listAdminTasks(token, params = {}, options = {}) {
  return authorizedRequest(`/api/admin/tasks${buildQuery(params)}`, {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function toggleAdminTask(token, taskId, options = {}) {
  return authorizedRequest(`/api/admin/tasks/${taskId}/toggle`, {
    method: 'PATCH',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function deleteAdminTask(token, taskId, options = {}) {
  return authorizedRequest(`/api/admin/tasks/${taskId}`, {
    method: 'DELETE',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function listAdminSessions(token, params = {}, options = {}) {
  return authorizedRequest(`/api/admin/sessions${buildQuery(params)}`, {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function revokeAdminSession(token, sessionId, options = {}) {
  return authorizedRequest(`/api/admin/sessions/${sessionId}/revoke`, {
    method: 'POST',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}
