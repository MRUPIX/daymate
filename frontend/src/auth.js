const API_BASE_URL = (import.meta.env.VITE_API_URL ?? '').trim().replace(/\/+$/, '');

export class ApiError extends Error {
  constructor({ code, message, status = 0, fieldErrors = {} }) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function apiRequest(path, { body, method = 'GET', signal, token } = {}) {
  const headers = {
    Accept: 'application/json',
  };

  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'include',
      signal,
    });
  } catch (error) {
    if (error?.name === 'AbortError') {
      throw error;
    }

    throw new ApiError({
      code: 'network_error',
      message: 'The authentication service could not be reached.',
    });
  }

  const responseText = await response.text();
  let payload = null;

  if (responseText) {
    try {
      payload = JSON.parse(responseText);
    } catch {
      payload = null;
    }
  }

  if (!response.ok) {
    throw new ApiError({
      code: payload?.code ?? 'request_failed',
      message: payload?.message ?? 'The request could not be completed.',
      status: response.status,
      fieldErrors: payload?.fieldErrors ?? {},
    });
  }

  return payload;
}

function assertAuthResponse(payload) {
  if (!payload?.accessToken || !payload?.user) {
    throw new ApiError({
      code: 'invalid_response',
      message: 'The authentication service returned an invalid response.',
    });
  }

  return payload;
}

export async function login(credentials, options = {}) {
  const payload = await apiRequest('/api/auth/login', {
    method: 'POST',
    body: credentials,
    signal: options.signal,
  });
  return assertAuthResponse(payload);
}

export async function signup(details, options = {}) {
  const payload = await apiRequest('/api/auth/signup', {
    method: 'POST',
    body: details,
    signal: options.signal,
  });
  return assertAuthResponse(payload);
}

export function getCurrentUser(token, options = {}) {
  return apiRequest('/api/auth/me', {
    token,
    signal: options.signal,
  });
}

export function updatePreferences(token, preferences, options = {}) {
  return authorizedRequest('/api/auth/preferences', {
    method: 'PATCH',
    body: preferences,
    token,
    signal: options.signal,
    onSession: options.onSession,
  });
}

let refreshRequest;

export function refreshSession() {
  // A refresh rotates the cookie. Share the request across concurrent callers.
  if (!refreshRequest) {
    refreshRequest = apiRequest('/api/auth/refresh', { method: 'POST' })
      .then(assertAuthResponse)
      .finally(() => { refreshRequest = undefined; });
  }
  return refreshRequest;
}

export async function authorizedRequest(path, { body, method = 'GET', signal, token, onSession } = {}) {
  try {
    return await apiRequest(path, { body, method, signal, token });
  } catch (error) {
    if (error?.status !== 401 || signal?.aborted) {
      throw error;
    }
    const refreshed = await refreshSession();
    onSession?.(refreshed);
    return apiRequest(path, { body, method, signal, token: refreshed.accessToken });
  }
}

export async function logout(token) {
  const revokeSession = (accessToken) => apiRequest('/api/auth/logout', {
    method: 'POST',
    token: accessToken,
  });

  try {
    await revokeSession(token);
  } catch (error) {
    if (error.status !== 401) throw error;

    const session = await refreshSession().catch((refreshError) => {
      if (refreshError.status !== 401) throw refreshError;
      return null;
    });
    if (session) await revokeSession(session.accessToken);
  }
}
