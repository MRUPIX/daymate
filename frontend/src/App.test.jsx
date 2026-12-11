import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { StrictMode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App.jsx';

const session = {
  accessToken: 'access-token',
  user: { username: 'sara_ahmadi', fullName: 'Sara_Ahmadi', email: 'sara@example.com' },
};

function renderAt(path) {
  return render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </StrictMode>,
  );
}

async function fillSignup(user) {
  await user.type(await screen.findByLabelText(/^نام کاربری/), ' Sara_Ahmadi ');
  await user.type(screen.getByLabelText(/^ایمیل/), 'sara@example.com');
  await user.type(screen.getByLabelText(/^رمز عبور/), 'secure-password');
  await user.click(screen.getByRole('checkbox', { name: /قوانین استفاده/ }));
}

describe('Persian authentication pages', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (url) => {
      if (String(url).startsWith('/api/tasks')) {
        return Response.json([]);
      }
      return Response.json({ code: 'invalid_or_expired_token' }, { status: 401 });
    }));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    window.localStorage.clear();
    delete document.documentElement.dataset.theme;
  });

  it('renders the login page in Persian and switches to signup', async () => {
    const user = userEvent.setup();
    renderAt('/login');

    expect(await screen.findByRole('heading', { name: 'خوش آمدید' })).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(screen.getByLabelText(/^ایمیل یا نام کاربری/)).toBeInTheDocument();
    expect(screen.getByLabelText(/^رمز عبور/)).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'ساخت حساب' }));

    expect(screen.getByRole('heading', { name: 'حساب خود را بسازید' })).toBeInTheDocument();
    expect(screen.getByLabelText(/^نام کاربری/)).toBeInTheDocument();
    expect(screen.getByLabelText(/^ایمیل/)).toBeInTheDocument();
    expect(screen.queryByLabelText(/^تکرار رمز عبور/)).not.toBeInTheDocument();
  });

  it('shows Persian validation messages for an incomplete signup', async () => {
    const user = userEvent.setup();
    renderAt('/signup');

    await user.click(await screen.findByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(screen.getByText('وارد کردن نام کاربری الزامی است.')).toBeInTheDocument();
    expect(screen.getByText('وارد کردن ایمیل الزامی است.')).toBeInTheDocument();
    expect(screen.getByText('وارد کردن رمز عبور الزامی است.')).toBeInTheDocument();
    expect(
      screen.getByText('برای ادامه، قوانین استفاده و حریم خصوصی را بپذیرید.'),
    ).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it('sends username, email, and password on signup and opens the dashboard', async () => {
    const user = userEvent.setup();
    fetch.mockImplementation(async (url) => {
      if (url === '/api/auth/signup') {
        return Response.json(session, { status: 201 });
      }
      if (String(url).startsWith('/api/tasks')) {
        return Response.json([]);
      }
      return Response.json({ code: 'invalid_or_expired_token' }, { status: 401 });
    });
    renderAt('/signup');

    await fillSignup(user);
    await user.click(screen.getByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(await screen.findByRole('heading', { level: 1, name: /Sara_Ahmadi/ })).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/auth/signup', expect.objectContaining({
      method: 'POST',
      credentials: 'include',
      body: JSON.stringify({ username: 'Sara_Ahmadi', email: 'sara@example.com', password: 'secure-password' }),
    }));
  });

  it.each(['sara@example.com', 'sara_ahmadi'])(
    'sends the login identifier %s and opens the dashboard',
    async (identifier) => {
      const user = userEvent.setup();
      fetch.mockImplementation(async (url) => {
        if (url === '/api/auth/login') {
          return Response.json(session);
        }
        if (String(url).startsWith('/api/tasks')) {
          return Response.json([]);
        }
        return Response.json({ code: 'invalid_or_expired_token' }, { status: 401 });
      });
      renderAt('/login');

      await user.type(await screen.findByLabelText(/^ایمیل یا نام کاربری/), identifier);
      await user.type(screen.getByLabelText(/^رمز عبور/), 'secure-password');
      await user.click(screen.getByRole('checkbox', { name: 'مرا به خاطر بسپار' }));
      await user.click(screen.getByRole('button', { name: 'ورود به دی‌میت' }));

      expect(await screen.findByRole('heading', { level: 1, name: /Sara_Ahmadi/ })).toBeInTheDocument();
      expect(fetch).toHaveBeenCalledWith('/api/auth/login', expect.objectContaining({
        method: 'POST',
        credentials: 'include',
        body: JSON.stringify({ identifier, password: 'secure-password', rememberMe: true }),
      }));
    },
  );

  it.each([
    ['username_in_use', 'این نام کاربری قبلاً ثبت شده است.', /^نام کاربری/],
    ['email_in_use', 'این ایمیل قبلاً ثبت شده است.', /^ایمیل/],
  ])('shows server error %s on the correct signup field', async (code, message, label) => {
    const user = userEvent.setup();
    fetch.mockImplementation(async (url) => {
      if (url === '/api/auth/signup') {
        return Response.json({ code }, { status: 409 });
      }
      return Response.json({ code: 'invalid_or_expired_token' }, { status: 401 });
    });
    renderAt('/signup');

    await fillSignup(user);
    await user.click(screen.getByRole('button', { name: 'ساخت حساب کاربری' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByLabelText(label)).toHaveFocus();
  });

  it('keeps the user on the login form when the server rejects credentials', async () => {
    const user = userEvent.setup();
    fetch.mockImplementation(async (url) => {
      if (url === '/api/auth/login') {
        return Response.json({ code: 'invalid_credentials' }, { status: 401 });
      }
      return Response.json({ code: 'invalid_or_expired_token' }, { status: 401 });
    });
    renderAt('/login');

    await user.type(await screen.findByLabelText(/^ایمیل یا نام کاربری/), 'sara_ahmadi');
    await user.type(screen.getByLabelText(/^رمز عبور/), 'wrong-password');
    await user.click(screen.getByRole('button', { name: 'ورود به دی‌میت' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('ایمیل، نام کاربری یا رمز عبور نادرست است.');
    expect(screen.getByRole('heading', { name: 'خوش آمدید' })).toBeInTheDocument();
  });

  it('redirects an unauthenticated visitor away from the dashboard', async () => {
    renderAt('/dashboard');

    expect(await screen.findByRole('heading', { name: 'خوش آمدید' })).toBeInTheDocument();
  });

  it('allows switching themes on the login page', async () => {
    const user = userEvent.setup();
    renderAt('/login');

    const toggle = await screen.findByRole('button', { name: 'تغییر تم ظاهری' });
    expect(document.documentElement.dataset.theme).toBe('classic');

    await user.click(toggle);
    expect(document.documentElement.dataset.theme).toBe('icpc');

    await user.click(toggle);
    expect(document.documentElement.dataset.theme).toBe('classic');
  });

  it('restores a session on reload and revokes it on logout', async () => {
    const user = userEvent.setup();
    fetch.mockReset().mockImplementation(async (url) => {
      if (url === '/api/auth/refresh') {
        return Response.json(session);
      }
      if (url === '/api/auth/logout') {
        return new Response(null, { status: 204 });
      }
      if (String(url).startsWith('/api/tasks')) {
        return Response.json([]);
      }
      return new Response(null, { status: 404 });
    });
    renderAt('/dashboard');

    expect(await screen.findByRole('heading', { level: 1, name: /Sara_Ahmadi/ })).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/auth/refresh', expect.objectContaining({
      method: 'POST', credentials: 'include',
    }));
    await user.click(screen.getByRole('button', { name: 'خروج' }));

    expect(await screen.findByRole('heading', { name: 'خوش آمدید' })).toBeInTheDocument();
    expect(fetch).toHaveBeenLastCalledWith('/api/auth/logout', expect.objectContaining({
      method: 'POST', headers: expect.objectContaining({ Authorization: 'Bearer access-token' }),
    }));
  });
});
