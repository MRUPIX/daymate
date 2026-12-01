const API_BASE_URL = (import.meta.env.VITE_API_URL ?? '').trim().replace(/\/+$/, '');

export const AUTH_TOKEN_STORAGE_KEY = 'daymate.auth.access-token';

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

function getBrowserStorage(name) {
  try {
    return globalThis[name];
  } catch {
    return null;
  }
}

function safelyRead(storage) {
  try {
    return storage?.getItem(AUTH_TOKEN_STORAGE_KEY)?.trim() || null;
  } catch {
    return null;
  }
}

function safelyRemove(storage) {
  try {
    storage?.removeItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    // Authentication still works in memory when browser storage is unavailable.
  }
}

export function readStoredAuth() {
  const persistentToken = safelyRead(getBrowserStorage('localStorage'));
  if (persistentToken) {
    return { token: persistentToken, persistent: true };
  }

  const sessionToken = safelyRead(getBrowserStorage('sessionStorage'));
  if (sessionToken) {
    return { token: sessionToken, persistent: false };
  }

  return null;
}

export function storeAccessToken(token, persistent) {
  clearStoredAuth();

  try {
    const storage = getBrowserStorage(persistent ? 'localStorage' : 'sessionStorage');
    storage?.setItem(AUTH_TOKEN_STORAGE_KEY, token);
  } catch {
    // Keep the active session in React state if storage is blocked by the browser.
  }
}

export function clearStoredAuth() {
  safelyRemove(getBrowserStorage('localStorage'));
  safelyRemove(getBrowserStorage('sessionStorage'));
}
