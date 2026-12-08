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

export function listTasks(token, params = {}, options = {}) {
  return authorizedRequest(`/api/tasks${buildQuery(params)}`, {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function createTask(token, task, options = {}) {
  return authorizedRequest('/api/tasks', {
    method: 'POST',
    body: task,
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function toggleTaskStatus(token, taskId, options = {}) {
  return authorizedRequest(`/api/tasks/${taskId}/toggle`, {
    method: 'PATCH',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function deleteTaskById(token, taskId, options = {}) {
  return authorizedRequest(`/api/tasks/${taskId}`, {
    method: 'DELETE',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function getTaskStatistics(token, { period = 'month', search = '' } = {}, options = {}) {
  return authorizedRequest(`/api/tasks/statistics${buildQuery({ period, search })}`, {
    method: 'GET',
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function parseTaskPrompt(token, prompt, options = {}) {
  return authorizedRequest('/api/tasks/parse-prompt', {
    method: 'POST',
    body: { prompt },
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

export function createTaskFromPrompt(token, prompt, options = {}) {
  return authorizedRequest('/api/tasks/from-prompt', {
    method: 'POST',
    body: { prompt },
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}
