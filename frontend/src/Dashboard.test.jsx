import { render, screen, waitForElementToBeRemoved, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App.jsx';

function formatLocalDateKey(date = new Date()) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

function shiftDays(date, delta) {
  const copy = new Date(date);
  copy.setDate(copy.getDate() + delta);
  return copy;
}

function createSeedTasks() {
  const todayKey = formatLocalDateKey(new Date());
  const tomorrowKey = formatLocalDateKey(shiftDays(new Date(), 1));
  const weekKey = formatLocalDateKey(shiftDays(new Date(), 3));

  return [
    {
      id: 1,
      title: 'مرور برنامه‌ی هفتگی',
      description: 'اولویت‌های این هفته را مرتب و زمان‌بندی کن.',
      priority: 'medium',
      dueDate: todayKey,
      dueTime: '08:00',
      completed: true,
      overdue: false,
      schedule: 'today',
      category: 'work',
    },
    {
      id: 2,
      title: 'جلسه با تیم طراحی',
      description: 'نسخه‌ی جدید داشبورد و بازخوردهای کاربران را مرور کنیم.',
      priority: 'high',
      dueDate: todayKey,
      dueTime: '09:30',
      completed: false,
      overdue: true,
      schedule: 'today',
      category: 'work',
    },
    {
      id: 3,
      title: 'پاسخ به ایمیل‌های مهم',
      description: 'پیام‌های علامت‌گذاری‌شده‌ی صندوق ورودی را بررسی کن.',
      priority: 'medium',
      dueDate: todayKey,
      dueTime: '11:15',
      completed: true,
      overdue: false,
      schedule: 'today',
      category: 'work',
    },
    {
      id: 4,
      title: 'آماده‌سازی گزارش پیشرفت',
      description: 'خلاصه‌ی دستاوردها و موانع این ماه را ثبت کن.',
      priority: 'high',
      dueDate: todayKey,
      dueTime: '14:00',
      completed: false,
      overdue: false,
      schedule: 'today',
      category: 'work',
    },
    {
      id: 5,
      title: 'سی دقیقه مطالعه',
      description: 'فصل سوم کتاب عادت‌های اتمی را تمام کن.',
      priority: 'low',
      dueDate: todayKey,
      dueTime: '18:00',
      completed: false,
      overdue: false,
      schedule: 'today',
      category: 'personal',
    },
    {
      id: 6,
      title: 'پیاده‌روی عصرگاهی',
      description: 'یک مسیر کوتاه و آرام برای پایان روز.',
      priority: 'low',
      dueDate: todayKey,
      dueTime: '19:30',
      completed: false,
      overdue: false,
      schedule: 'today',
      category: 'health',
    },
    {
      id: 7,
      title: 'تکمیل طرح ارائه',
      description: 'اسلایدهای جمع‌بندی و زمان‌بندی اجرا را آماده کن.',
      priority: 'high',
      dueDate: tomorrowKey,
      dueTime: '10:00',
      completed: false,
      overdue: false,
      schedule: 'tomorrow',
      category: 'work',
    },
    {
      id: 8,
      title: 'رزرو وقت دندان‌پزشک',
      description: 'برای معاینه‌ی دوره‌ای یک زمان مناسب پیدا کن.',
      priority: 'low',
      dueDate: weekKey,
      dueTime: '12:00',
      completed: false,
      overdue: false,
      schedule: 'week',
      category: 'health',
    },
  ];
}

function createStatisticsPayload(tasks, period, search = '') {
  const query = search.trim().toLowerCase();
  const filtered = query
    ? tasks.filter((task) => `${task.title} ${task.description ?? ''}`.toLowerCase().includes(query))
    : tasks;
  const completedCount = filtered.filter((task) => task.completed).length;
  const totalCount = filtered.length;
  const completionRate = totalCount === 0 ? 0 : Math.round((completedCount / totalCount) * 100);
  const todayKey = formatLocalDateKey(new Date());
  const yesterdayKey = formatLocalDateKey(shiftDays(new Date(), -1));

  return {
    period,
    from: yesterdayKey,
    to: todayKey,
    totalCount,
    completedCount,
    completionRate,
    previousRate: 25,
    rateChange: completionRate - 25,
    completedChange: completedCount,
    activeDays: totalCount > 0 ? 2 : 0,
    currentStreak: totalCount > 0 ? 1 : 0,
    bestStreak: totalCount > 0 ? 2 : 0,
    goal: 85,
    points: [
      {
        startDate: yesterdayKey,
        endDate: yesterdayKey,
        label: yesterdayKey,
        completed: 1,
        total: 2,
        percentage: 50,
      },
      {
        startDate: todayKey,
        endDate: todayKey,
        label: todayKey,
        completed: completedCount,
        total: Math.max(totalCount, 1),
        percentage: completionRate,
      },
    ],
    categoryBreakdown: [],
    priorityBreakdown: [],
  };
}

async function renderDashboard(path = '/dashboard') {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
  await screen.findByRole('button', { name: 'خروج' });
  const loadingNotice = screen.queryByText(/در حال بارگذاری کارها از پایگاه داده/);
  if (loadingNotice) {
    await waitForElementToBeRemoved(() => screen.queryByText(/در حال بارگذاری کارها از پایگاه داده/));
  }
}

describe('task management dashboard', () => {
  let storedTasks;
  let nextTaskId;
  let userTheme;

  beforeEach(() => {
    storedTasks = createSeedTasks();
    nextTaskId = 100;
    userTheme = 'classic';

    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (input, init = {}) => {
      const url = typeof input === 'string' ? input : input.url;
      const method = (init.method ?? 'GET').toUpperCase();

      if (url === '/api/auth/refresh') {
        return Response.json({
          accessToken: 'access-token',
          user: { username: 'sara_ahmadi', fullName: 'سارا احمدی', email: 'sara@example.com', theme: userTheme },
        });
      }

      if (url === '/api/auth/preferences' && method === 'PATCH') {
        const body = JSON.parse(init.body);
        userTheme = body.theme;
        return Response.json({
          username: 'sara_ahmadi',
          fullName: 'سارا احمدی',
          email: 'sara@example.com',
          theme: userTheme,
        });
      }

      if (url.startsWith('/api/tasks/parse-prompt') && method === 'POST') {
        const { prompt } = JSON.parse(init.body);
        const tomorrowKey = formatLocalDateKey(shiftDays(new Date(), 1));
        return Response.json({
          title: prompt.includes('امتحان') ? 'امتحان' : prompt,
          description: `ثبت‌شده از پرامپت: ${prompt}`,
          priority: 'high',
          category: 'work',
          dueDate: tomorrowKey,
          dueTime: '04:00',
          schedule: 'tomorrow',
          parserSource: 'rules',
        });
      }

      if (url.startsWith('/api/tasks/from-prompt') && method === 'POST') {
        const { prompt } = JSON.parse(init.body);
        const tomorrowKey = formatLocalDateKey(shiftDays(new Date(), 1));
        const created = {
          id: nextTaskId++,
          title: prompt.includes('امتحان') ? 'امتحان' : prompt,
          description: `ثبت‌شده از پرامپت: ${prompt}`,
          priority: 'high',
          category: 'work',
          schedule: 'tomorrow',
          dueDate: tomorrowKey,
          dueTime: '04:00',
          completed: false,
          overdue: false,
        };
        storedTasks = [...storedTasks, created];
        return Response.json(created, { status: 201 });
      }

      if (url.startsWith('/api/tasks/statistics')) {
        const parsed = new URL(url, 'http://localhost');
        const period = parsed.searchParams.get('period') || 'month';
        const search = parsed.searchParams.get('search') || '';
        return Response.json(createStatisticsPayload(storedTasks, period, search));
      }

      if (url === '/api/tasks' && method === 'GET') {
        return Response.json([...storedTasks]);
      }

      if (url === '/api/tasks' && method === 'POST') {
        const payload = JSON.parse(init.body);
        const created = {
          id: nextTaskId++,
          title: payload.title,
          description: payload.description || '',
          priority: payload.priority || 'medium',
          category: payload.category || 'work',
          schedule: payload.schedule || 'today',
          dueDate: payload.dueDate || formatLocalDateKey(new Date()),
          dueTime: payload.dueTime || '17:00',
          completed: false,
          overdue: false,
        };
        storedTasks = [...storedTasks, created];
        return Response.json(created, { status: 201 });
      }

      const toggleMatch = url.match(/^\/api\/tasks\/(\d+)\/toggle$/);
      if (toggleMatch && method === 'PATCH') {
        const taskId = Number(toggleMatch[1]);
        storedTasks = storedTasks.map((task) => (
          task.id === taskId ? { ...task, completed: !task.completed } : task
        ));
        return Response.json(storedTasks.find((task) => task.id === taskId));
      }

      const deleteMatch = url.match(/^\/api\/tasks\/(\d+)$/);
      if (deleteMatch && method === 'DELETE') {
        const taskId = Number(deleteMatch[1]);
        storedTasks = storedTasks.filter((task) => task.id !== taskId);
        return new Response(null, { status: 204 });
      }

      return new Response(null, { status: 404 });
    }));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    window.localStorage.clear();
    delete document.documentElement.dataset.theme;
  });

  it('renders the overview, task list, progress, chart, and statistics', async () => {
    await renderDashboard();

    expect(screen.getByRole('heading', { level: 1, name: /سارا/ })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'امروز در یک نگاه' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'کارهای امروز' })).toBeInTheDocument();
    expect(screen.getByLabelText('پیشرفت روزانه 33 درصد')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /نمودار بهره‌وری روزانه/ })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'آمارهای سریع' })).toBeInTheDocument();
  });

  it('updates daily progress immediately when a task is completed', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    const taskCheckbox = screen.getByRole('checkbox', { name: 'انجام کار جلسه با تیم طراحی' });
    await user.click(taskCheckbox);

    expect(await screen.findByRole('checkbox', { name: 'بازگرداندن کار جلسه با تیم طراحی' })).toBeChecked();
    expect(screen.getByLabelText('پیشرفت روزانه 50 درصد')).toBeInTheDocument();
  });

  it('filters tasks by priority and searches the visible list', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('button', { name: 'زیاد' }));

    expect(screen.getByText('جلسه با تیم طراحی')).toBeInTheDocument();
    expect(screen.getByText('آماده‌سازی گزارش پیشرفت')).toBeInTheDocument();
    expect(screen.queryByText('سی دقیقه مطالعه')).not.toBeInTheDocument();

    const searchInput = screen.getByLabelText('جست‌وجوی کارها');
    await user.keyboard('{Control>}k{/Control}');
    expect(searchInput).toHaveFocus();
    await user.type(searchInput, 'گزارش');

    expect(screen.queryByText('جلسه با تیم طراحی')).not.toBeInTheDocument();
    expect(screen.getByText('آماده‌سازی گزارش پیشرفت')).toBeInTheDocument();
  });

  it('adds a new task through the backend modal form', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('button', { name: 'کار جدید' }));

    const dialog = screen.getByRole('dialog', { name: 'افزودن کار جدید' });
    await user.type(within(dialog).getByLabelText(/^عنوان کار/), 'برنامه‌ریزی فردا');
    await user.type(within(dialog).getByLabelText(/توضیح کوتاه/), 'سه اولویت اصلی را مشخص کن.');
    await user.selectOptions(within(dialog).getByLabelText('اولویت'), 'high');
    await user.click(within(dialog).getByRole('button', { name: 'افزودن به امروز' }));

    expect(await screen.findByText('برنامه‌ریزی فردا')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByLabelText('پیشرفت روزانه 29 درصد')).toBeInTheDocument();
  });

  it('opens the full task page, filters completed work, and deletes a task', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('link', { name: 'کارهای من' }));

    expect(screen.getByRole('heading', { level: 1, name: 'کارهای من' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'کارهای من' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByText('تکمیل طرح ارائه')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'حذف کار تکمیل طرح ارائه' }));
    expect(screen.queryByText('تکمیل طرح ارائه')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'نمایش انجام‌شده' }));

    expect(screen.getByText('مرور برنامه‌ی هفتگی')).toBeInTheDocument();
  });

  it('adds a scheduled task from the full task page', async () => {
    const user = userEvent.setup();
    await renderDashboard('/tasks');

    await user.click(screen.getByRole('button', { name: 'افزودن کار جدید' }));

    const dialog = screen.getByRole('dialog', { name: 'افزودن کار جدید' });
    await user.type(within(dialog).getByLabelText(/^عنوان کار/), 'تماس با مربی');
    await user.selectOptions(within(dialog).getByLabelText('زمان‌بندی'), 'tomorrow');
    await user.selectOptions(within(dialog).getByLabelText('فهرست'), 'health');
    await user.click(within(dialog).getByRole('button', { name: 'افزودن کار' }));

    expect(await screen.findByText('تماس با مربی')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('opens the Persian calendar from the sidebar and changes months', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('link', { name: 'تقویم' }));

    expect(screen.getByRole('heading', { level: 1, name: 'تقویم' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'تقویم' })).toHaveAttribute('aria-current', 'page');

    const currentCalendar = screen.getByLabelText(/^تقویم /);
    const currentCalendarLabel = currentCalendar.getAttribute('aria-label');
    await user.click(screen.getByRole('button', { name: 'ماه بعد' }));

    expect(screen.queryByLabelText(currentCalendarLabel)).not.toBeInTheDocument();
    expect(screen.getByLabelText(/^تقویم /)).toBeInTheDocument();
  });

  it('adds a task to the selected calendar day', async () => {
    const user = userEvent.setup();
    await renderDashboard('/calendar');

    await user.click(screen.getByRole('button', { name: 'افزودن کار در این روز' }));

    const dialog = screen.getByRole('dialog', { name: 'افزودن کار جدید' });
    expect(within(dialog).getByText('تاریخ انجام')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/^عنوان کار/), 'مرور برنامه‌ی ماه');
    await user.selectOptions(within(dialog).getByLabelText('فهرست'), 'personal');
    await user.click(within(dialog).getByRole('button', { name: 'افزودن به این روز' }));

    const agenda = screen.getByRole('region', { name: 'برنامه‌ی روز انتخاب‌شده' });
    expect(await within(agenda).findByText('مرور برنامه‌ی ماه')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('opens the statistics page and switches reporting periods', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('link', { name: 'آمارها' }));

    expect(screen.getByRole('heading', { level: 1, name: 'آمارها' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'آمارها' })).toHaveAttribute('aria-current', 'page');
    expect(await screen.findByRole('img', { name: /نمودار روند تکمیل کارها/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'این ماه' })).toHaveAttribute('aria-pressed', 'true');

    await user.click(screen.getByRole('button', { name: 'امسال' }));

    expect(screen.getByRole('button', { name: 'امسال' })).toHaveAttribute('aria-pressed', 'true');
    expect(await screen.findByRole('img', { name: /در امسال/ })).toBeInTheDocument();
  });

  it('shows a retryable error banner when loading tasks fails and recovers on retry', async () => {
    let failTasks = true;
    fetch.mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.url;
      if (url === '/api/auth/refresh') {
        return Response.json({
          accessToken: 'access-token',
          user: { username: 'sara_ahmadi', fullName: 'سارا احمدی', email: 'sara@example.com' },
        });
      }
      if (url === '/api/tasks' && failTasks) {
        return Response.json({ code: 'server_error', message: 'خطا در دریافت اطلاعات از سرور' }, { status: 500 });
      }
      if (url === '/api/tasks') {
        return Response.json([...storedTasks]);
      }
      return Response.json([]);
    });

    const user = userEvent.setup();
    await renderDashboard();

    expect(await screen.findByRole('alert')).toHaveTextContent('خطا در دریافت اطلاعات از سرور');
    failTasks = false;
    await user.click(screen.getByRole('button', { name: 'تلاش مجدد' }));

    expect(await screen.findByText('جلسه با تیم طراحی')).toBeInTheDocument();
    expect(screen.queryByText('خطا در دریافت اطلاعات از سرور')).not.toBeInTheDocument();
  });

  it('creates a task directly from a natural language prompt and supports preview edit', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    const promptInput = screen.getByLabelText('متن دستور برای ساخت کار');
    await user.type(promptInput, 'فردا ساعت 4 امتحان دارم');
    await user.click(screen.getByRole('button', { name: 'ساخت کار با پرامپت' }));

    expect(await screen.findByText(/کار «امتحان» برای/)).toBeInTheDocument();
    expect(promptInput).toHaveValue('');

    await user.type(promptInput, 'فردا ساعت 4 امتحان ریاضی دارم');
    await user.click(screen.getByRole('button', { name: 'پیش‌نمایش' }));

    const previewForm = await screen.findByRole('form', { name: 'پیش‌نمایش کار استخراج‌شده' });
    const titleField = within(previewForm).getByLabelText('عنوان کار');
    await user.clear(titleField);
    await user.type(titleField, 'امتحان ریاضی');
    await user.click(within(previewForm).getByRole('button', { name: 'تایید و ذخیره' }));

    expect(await screen.findByText(/کار «امتحان ریاضی» برای/)).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'کارهای من' }));
    expect(screen.getByText('امتحان ریاضی')).toBeInTheDocument();
  });

  it('opens profile settings and switches between classic and icpc themes', async () => {
    const user = userEvent.setup();
    await renderDashboard();

    await user.click(screen.getByRole('link', { name: 'تنظیمات' }));

    expect(await screen.findByRole('heading', { level: 1, name: 'تنظیمات پروفایل و ظاهر' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'تنظیمات' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('radio', { name: /تم کلاسیک/ })).toHaveAttribute('aria-checked', 'true');
    expect(document.documentElement.dataset.theme).toBe('classic');

    await user.click(screen.getByRole('radio', { name: /تم دوم/ }));

    expect(await screen.findByText('تم انتخاب‌شده ذخیره شد و در حساب کاربری شما اعمال گردید.')).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /تم دوم/ })).toHaveAttribute('aria-checked', 'true');
    expect(document.documentElement.dataset.theme).toBe('icpc');
  });
});
