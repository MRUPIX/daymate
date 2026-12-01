import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App.jsx';
import { AUTH_TOKEN_STORAGE_KEY } from './auth.js';

const authenticatedUser = {
  id: 'a76e31c6-72e5-4acf-b6fd-6a138fdd4995',
  fullName: 'سارا احمدی',
  email: 'sara@example.com',
  createdAt: '2026-11-13T10:00:00Z',
};

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

function jsonResponse(body, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: vi.fn().mockResolvedValue(JSON.stringify(body)),
  };
}

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('Persian authentication pages', () => {
  it('renders the login page in Persian and switches to signup', async () => {
    const user = userEvent.setup();
    renderAt('/login');

    expect(screen.getByRole('heading', { name: 'دوباره خوش آمدید' })).toBeInTheDocument();
    expect(screen.getByLabelText(/^ایمیل/)).toBeInTheDocument();
    expect(screen.getByLabelText(/^رمز عبور/)).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'ساخت حساب' }));

    expect(screen.getByRole('heading', { name: 'حساب خود را بسازید' })).toBeInTheDocument();
    expect(screen.getByLabelText(/^نام و نام خانوادگی/)).toBeInTheDocument();
    expect(screen.getByLabelText(/^تکرار رمز عبور/)).toBeInTheDocument();
  });

  it('shows Persian validation messages for an incomplete signup', async () => {
    const user = userEvent.setup();
    renderAt('/signup');

    await user.click(screen.getByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(screen.getByText('لطفاً نام و نام خانوادگی خود را وارد کنید.')).toBeInTheDocument();
    expect(screen.getByText('وارد کردن ایمیل الزامی است.')).toBeInTheDocument();
    expect(screen.getByText('وارد کردن رمز عبور الزامی است.')).toBeInTheDocument();
    expect(
      screen.getByText('برای ادامه، قوانین استفاده و حریم خصوصی را بپذیرید.'),
    ).toBeInTheDocument();
  });

  it('logs in through the backend and persists a remembered session', async () => {
    const user = userEvent.setup();
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({
      accessToken: 'login-token',
      tokenType: 'Bearer',
      expiresIn: 3600,
      user: authenticatedUser,
    }));
    vi.stubGlobal('fetch', fetchMock);
    renderAt('/login');

    await user.type(screen.getByLabelText(/^ایمیل/), 'sara@example.com');
    await user.type(screen.getByLabelText(/^رمز عبور/), 'secure-password');
    await user.click(screen.getByRole('checkbox', { name: 'مرا به خاطر بسپار' }));
    await user.click(screen.getByRole('button', { name: 'ورود به دی‌میت' }));

    expect(
      await screen.findByRole('heading', { name: 'خوش آمدید، سارا احمدی' }),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/auth/login',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({
          email: 'sara@example.com',
          password: 'secure-password',
        }),
      }),
    );
    expect(localStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe('login-token');
    expect(sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  });

  it('creates an account through the backend and starts a session', async () => {
    const user = userEvent.setup();
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({
      accessToken: 'signup-token',
      tokenType: 'Bearer',
      expiresIn: 3600,
      user: authenticatedUser,
    }, 201));
    vi.stubGlobal('fetch', fetchMock);
    renderAt('/signup');

    await user.type(screen.getByLabelText(/^نام و نام خانوادگی/), 'سارا احمدی');
    await user.type(screen.getByLabelText(/^ایمیل/), 'sara@example.com');
    await user.type(screen.getByLabelText(/^رمز عبور/), 'secure-password');
    await user.type(screen.getByLabelText(/^تکرار رمز عبور/), 'secure-password');
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(
      await screen.findByRole('heading', { name: 'خوش آمدید، سارا احمدی' }),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/auth/signup',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({
          fullName: 'سارا احمدی',
          email: 'sara@example.com',
          password: 'secure-password',
        }),
      }),
    );
    expect(sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBe('signup-token');
  });

  it('shows a localized backend error for an existing email', async () => {
    const user = userEvent.setup();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({
      code: 'email_in_use',
      message: 'An account with this email already exists.',
      fieldErrors: {},
    }, 409)));
    renderAt('/signup');

    await user.type(screen.getByLabelText(/^نام و نام خانوادگی/), 'سارا احمدی');
    await user.type(screen.getByLabelText(/^ایمیل/), 'sara@example.com');
    await user.type(screen.getByLabelText(/^رمز عبور/), 'secure-password');
    await user.type(screen.getByLabelText(/^تکرار رمز عبور/), 'secure-password');
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(await screen.findByText('قبلاً حسابی با این ایمیل ساخته شده است.')).toBeInTheDocument();
    expect(screen.getByLabelText(/^ایمیل/)).toHaveFocus();
  });

  it('restores a saved session, protects the app route, and signs out', async () => {
    const user = userEvent.setup();
    localStorage.setItem(AUTH_TOKEN_STORAGE_KEY, 'saved-token');
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(authenticatedUser));
    vi.stubGlobal('fetch', fetchMock);
    renderAt('/app');

    expect(screen.getByRole('heading', { name: 'در حال بررسی حساب شما' })).toBeInTheDocument();
    expect(
      await screen.findByRole('heading', { name: 'خوش آمدید، سارا احمدی' }),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/auth/me',
      expect.objectContaining({
        headers: expect.objectContaining({ Authorization: 'Bearer saved-token' }),
      }),
    );

    await user.click(screen.getByRole('button', { name: 'خروج از حساب' }));

    expect(screen.getByRole('heading', { name: 'دوباره خوش آمدید' })).toBeInTheDocument();
    expect(localStorage.getItem(AUTH_TOKEN_STORAGE_KEY)).toBeNull();
  });
});
