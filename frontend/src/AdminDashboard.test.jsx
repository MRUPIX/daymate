import { render, screen, waitForElementToBeRemoved, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App.jsx';

describe('admin management panel', () => {
  let users;
  let tasks;
  let sessions;
  let currentUser;

  beforeEach(() => {
    currentUser = {
      id: 'admin-1',
      username: 'admin',
      fullName: 'مدیر سیستم',
      email: 'admin@daymate.local',
      role: 'ADMIN',
      enabled: true,
      emailVerified: true,
    };

    users = [
      {
        id: 'admin-1',
        username: 'admin',
        fullName: 'مدیر سیستم',
        email: 'admin@daymate.local',
        role: 'ADMIN',
        enabled: true,
        emailVerified: true,
        createdAt: '2026-12-01T10:00:00Z',
        taskCount: 1,
        completedTaskCount: 1,
        activeSessionCount: 1,
      },
      {
        id: 'user-2',
        username: 'sara_ahmadi',
        fullName: 'سارا احمدی',
        email: 'sara@example.com',
        role: 'USER',
        enabled: true,
        emailVerified: false,
        createdAt: '2026-12-07T08:30:00Z',
        taskCount: 1,
        completedTaskCount: 0,
        activeSessionCount: 1,
      },
    ];

    tasks = [
      {
        id: 11,
        userId: 'user-2',
        ownerName: 'سارا احمدی',
        ownerUsername: 'sara_ahmadi',
        ownerEmail: 'sara@example.com',
        title: 'مرور طراحی ادمین',
        description: 'بررسی دسترسی‌ها',
        priority: 'high',
        category: 'work',
        dueDate: '2026-12-08',
        dueTime: '14:00',
        schedule: 'today',
        completed: false,
        overdue: false,
      },
    ];

    sessions = [
      {
        id: 'session-2',
        userId: 'user-2',
        ownerName: 'سارا احمدی',
        ownerUsername: 'sara_ahmadi',
        ownerEmail: 'sara@example.com',
        rememberMe: true,
        createdAt: '2026-12-08T07:00:00Z',
        lastUsedAt: '2026-12-08T09:00:00Z',
        expiresAt: '2027-01-07T07:00:00Z',
        revokedAt: null,
        active: true,
      },
    ];

    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (input, init = {}) => {
      const url = typeof input === 'string' ? input : input.url;
      const method = (init.method ?? 'GET').toUpperCase();

      if (url === '/api/auth/refresh') {
        return Response.json({
          accessToken: 'admin-token',
          user: currentUser,
        });
      }

      if (url.startsWith('/api/tasks')) {
        return Response.json([]);
      }

      if (url === '/api/admin/overview') {
        return Response.json({
          totalUsers: users.length,
          activeUsers: users.filter((u) => u.enabled).length,
          disabledUsers: users.filter((u) => !u.enabled).length,
          adminCount: users.filter((u) => u.role === 'ADMIN').length,
          activeSessions: sessions.filter((s) => s.active).length,
          totalTasks: tasks.length,
          completedTasks: tasks.filter((t) => t.completed).length,
          pendingTasks: tasks.filter((t) => !t.completed).length,
          overdueTasks: 0,
          completionRate: tasks.length === 0 ? 0 : Math.round((tasks.filter((t) => t.completed).length / tasks.length) * 100),
          recentUsersCount: users.length,
          recentUsers: users.slice(0, 5),
          recentTasks: tasks.slice(0, 5),
        });
      }

      if (url.startsWith('/api/admin/users/') && method === 'PATCH') {
        const userId = url.split('/')[4];
        const body = JSON.parse(init.body);
        users = users.map((user) => (user.id === userId ? { ...user, ...body } : user));
        return Response.json(users.find((user) => user.id === userId));
      }

      if (url.startsWith('/api/admin/users/') && method === 'DELETE') {
        const userId = url.split('/')[4];
        users = users.filter((user) => user.id !== userId);
        return new Response(null, { status: 204 });
      }

      if (url.startsWith('/api/admin/users') && method === 'GET') {
        return Response.json(users);
      }

      if (/^\/api\/admin\/tasks\/\d+\/toggle$/.test(url) && method === 'PATCH') {
        const taskId = Number(url.split('/')[4]);
        tasks = tasks.map((task) => (task.id === taskId ? { ...task, completed: !task.completed } : task));
        return Response.json(tasks.find((task) => task.id === taskId));
      }

      if (/^\/api\/admin\/tasks\/\d+$/.test(url) && method === 'DELETE') {
        const taskId = Number(url.split('/')[4]);
        tasks = tasks.filter((task) => task.id !== taskId);
        return new Response(null, { status: 204 });
      }

      if (url.startsWith('/api/admin/tasks') && method === 'GET') {
        return Response.json(tasks);
      }

      if (url.startsWith('/api/admin/sessions/') && url.endsWith('/revoke') && method === 'POST') {
        const sessionId = url.split('/')[4];
        sessions = sessions.map((s) => (s.id === sessionId ? { ...s, active: false, revokedAt: '2026-12-08T10:00:00Z' } : s));
        return new Response(null, { status: 204 });
      }

      if (url.startsWith('/api/admin/sessions') && method === 'GET') {
        const parsed = new URL(url, 'http://localhost');
        const status = parsed.searchParams.get('status') || 'all';
        const filtered = status === 'active' ? sessions.filter((s) => s.active) : sessions;
        return Response.json(filtered);
      }

      return new Response(null, { status: 404 });
    }));
  });

  afterEach(() => vi.unstubAllGlobals());

  it('redirects non-admin users away from /admin and hides the admin sidebar link', async () => {
    currentUser = {
      id: 'user-2',
      username: 'sara_ahmadi',
      fullName: 'سارا احمدی',
      email: 'sara@example.com',
      role: 'USER',
      enabled: true,
      emailVerified: true,
    };

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { name: 'امروز در یک نگاه' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'پنل مدیریت' })).not.toBeInTheDocument();
  });

  it('renders admin overview and manages users, tasks, and active sessions', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <App />
      </MemoryRouter>,
    );

    expect(await screen.findByRole('heading', { level: 1, name: 'پنل مدیریت دی‌میت' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'پنل مدیریت' })).toHaveAttribute('aria-current', 'page');
    const loading = screen.queryByText(/در حال بارگذاری اطلاعات مدیریت/);
    if (loading) {
      await waitForElementToBeRemoved(() => screen.queryByText(/در حال بارگذاری اطلاعات مدیریت/));
    }

    expect(await screen.findByText('آخرین کاربران')).toBeInTheDocument();
    expect(screen.getByText('سارا احمدی')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'کاربران' }));
    expect(await screen.findByRole('heading', { name: /مدیریت کاربران/ })).toBeInTheDocument();

    const saraRow = screen.getByText('سارا احمدی').closest('tr');
    await user.click(within(saraRow).getByRole('button', { name: 'ارتقا به مدیر' }));
    expect(await within(screen.getByText('سارا احمدی').closest('tr')).findByRole('button', { name: 'تبدیل به کاربر' })).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'کارها' }));
    expect(await screen.findByText('مرور طراحی ادمین')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'تکمیل' }));
    expect(await screen.findByRole('button', { name: 'بازگردانی' })).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'نشست‌های فعال' }));
    expect(await screen.findByRole('button', { name: 'لغو نشست' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'لغو نشست' }));
    expect(await screen.findByText('نشستی برای نمایش وجود ندارد.')).toBeInTheDocument();
  });
});
