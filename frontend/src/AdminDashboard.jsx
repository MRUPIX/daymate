import { useEffect, useState } from 'react';
import {
  deleteAdminTask,
  deleteAdminUser,
  getAdminOverview,
  listAdminSessions,
  listAdminTasks,
  listAdminUsers,
  revokeAdminSession,
  revokeAdminUserSessions,
  toggleAdminTask,
  updateAdminUser,
} from './admin.js';
import {
  DashboardIcon,
  FULL_DATE_FORMATTER,
  PRIORITIES,
  Sidebar,
  TASK_CATEGORIES,
  TopBar,
  toPersianDigits,
} from './Dashboard.jsx';
import './dashboard.css';
import './icpc-theme.css';

const ADMIN_TABS = [
  { id: 'overview', label: 'نمای کلی', icon: 'chart' },
  { id: 'users', label: 'کاربران', icon: 'users' },
  { id: 'tasks', label: 'کارها', icon: 'tasks' },
  { id: 'sessions', label: 'نشست‌های فعال', icon: 'shield' },
];

const ADMIN_ERROR_MESSAGES = {
  cannot_modify_self: 'امکان تغییر وضعیت یا حذف حساب و نشست فعلی خودتان وجود ندارد.',
  last_admin_required: 'حداقل یک حساب مدیر فعال باید در سیستم باقی بماند.',
  forbidden: 'شما دسترسی لازم برای انجام عملیات مدیریت را ندارید.',
  user_not_found: 'کاربر مورد نظر پیدا نشد.',
  task_not_found: 'کار مورد نظر پیدا نشد.',
  session_not_found: 'نشست مورد نظر پیدا نشد.',
};

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('fa-IR-u-ca-persian', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

function formatDateTime(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return DATE_TIME_FORMATTER.format(date);
}

function getAdminErrorMessage(error, fallback) {
  return ADMIN_ERROR_MESSAGES[error?.code] ?? error?.message ?? fallback;
}

function AdminOverviewTab({ overview, onSelectTab }) {
  const cards = [
    {
      label: 'کل کاربران',
      value: overview.totalUsers,
      detail: `${toPersianDigits(overview.activeUsers)} فعال · ${toPersianDigits(overview.adminCount)} مدیر`,
      tone: 'total',
      icon: 'users',
    },
    {
      label: 'نشست‌های فعال',
      value: overview.activeSessions,
      detail: `${toPersianDigits(overview.recentUsersCount)} ثبت‌نام در ۷ روز اخیر`,
      tone: 'pending',
      icon: 'shield',
    },
    {
      label: 'همه‌ی کارها',
      value: overview.totalTasks,
      detail: `${toPersianDigits(overview.completedTasks)} انجام‌شده · ${toPersianDigits(overview.pendingTasks)} در انتظار`,
      tone: 'completed',
      icon: 'stack',
    },
    {
      label: 'نرخ تکمیل سیستم',
      value: `${toPersianDigits(overview.completionRate)}٪`,
      detail: `${toPersianDigits(overview.overdueTasks)} کار عقب‌افتاده`,
      tone: 'overdue',
      icon: 'target',
    },
  ];

  return (
    <div className="admin-tab-content">
      <section className="summary-grid" aria-label="شاخص‌های کلیدی سیستم">
        {cards.map((card) => (
          <article className={`summary-card summary-card-${card.tone}`} key={card.label}>
            <span className="summary-icon">
              <DashboardIcon name={card.icon} />
            </span>
            <div>
              <span className="summary-label">{card.label}</span>
              <strong className="summary-value">
                {typeof card.value === 'number' ? toPersianDigits(card.value) : card.value}
              </strong>
              <span className="summary-detail">{card.detail}</span>
            </div>
          </article>
        ))}
      </section>

      <div className="admin-overview-grid">
        <section className="dashboard-card admin-panel-card" aria-labelledby="admin-recent-users-title">
          <div className="tasks-card-header">
            <div>
              <span className="section-kicker">حساب‌های اخیر</span>
              <h2 id="admin-recent-users-title">آخرین کاربران</h2>
            </div>
            <button className="admin-link-button" type="button" onClick={() => onSelectTab('users')}>
              مدیریت کاربران
            </button>
          </div>
          {overview.recentUsers.length === 0 ? (
            <p className="notification-empty">کاربری ثبت نشده است.</p>
          ) : (
            <ul className="admin-compact-list">
              {overview.recentUsers.map((account) => (
                <li key={account.id}>
                  <div>
                    <strong><bdi>{account.fullName}</bdi></strong>
                    <small><bdi>{account.email}</bdi></small>
                  </div>
                  <div className="admin-compact-meta">
                    <span className={`admin-badge ${account.role === 'ADMIN' ? 'admin-badge-admin' : ''}`}>
                      {account.role === 'ADMIN' ? 'مدیر' : 'کاربر'}
                    </span>
                    <span className={`admin-badge ${account.enabled ? 'admin-badge-active' : 'admin-badge-danger'}`}>
                      {account.enabled ? 'فعال' : 'مسدود'}
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="dashboard-card admin-panel-card" aria-labelledby="admin-recent-tasks-title">
          <div className="tasks-card-header">
            <div>
              <span className="section-kicker">فعالیت کاربران</span>
              <h2 id="admin-recent-tasks-title">آخرین کارها</h2>
            </div>
            <button className="admin-link-button" type="button" onClick={() => onSelectTab('tasks')}>
              مشاهده‌ی همه
            </button>
          </div>
          {overview.recentTasks.length === 0 ? (
            <p className="notification-empty">هنوز کاری ثبت نشده است.</p>
          ) : (
            <ul className="admin-compact-list">
              {overview.recentTasks.map((task) => (
                <li key={task.id}>
                  <div>
                    <strong>{task.title}</strong>
                    <small><bdi>{task.ownerUsername || task.ownerEmail}</bdi></small>
                  </div>
                  <div className="admin-compact-meta">
                    <span className={`admin-badge ${task.completed ? 'admin-badge-active' : ''}`}>
                      {task.completed ? 'انجام‌شده' : 'در انتظار'}
                    </span>
                    <span className="admin-badge">{toPersianDigits(String(task.dueDate))}</span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}

function AdminUsersTab({
  users,
  currentUserId,
  roleFilter,
  statusFilter,
  pendingUserId,
  onRoleFilter,
  onStatusFilter,
  onToggleRole,
  onToggleEnabled,
  onVerifyEmail,
  onRevokeSessions,
  onDeleteUser,
}) {
  return (
    <section className="dashboard-card admin-panel-card" aria-labelledby="admin-users-heading">
      <div className="tasks-card-header">
        <div>
          <span className="section-kicker">کنترل دسترسی</span>
          <h2 id="admin-users-heading">مدیریت کاربران ({toPersianDigits(users.length)})</h2>
        </div>
        <div className="admin-filters">
          <label className="sr-only" htmlFor="admin-role-filter">فیلتر نقش</label>
          <select id="admin-role-filter" value={roleFilter} onChange={(e) => onRoleFilter(e.target.value)}>
            <option value="all">همه‌ی نقش‌ها</option>
            <option value="ADMIN">مدیر</option>
            <option value="USER">کاربر عادی</option>
          </select>
          <label className="sr-only" htmlFor="admin-status-filter">فیلتر وضعیت</label>
          <select id="admin-status-filter" value={statusFilter} onChange={(e) => onStatusFilter(e.target.value)}>
            <option value="all">همه‌ی وضعیت‌ها</option>
            <option value="active">فعال</option>
            <option value="disabled">مسدود</option>
            <option value="verified">ایمیل تاییدشده</option>
            <option value="unverified">تاییدنشده</option>
          </select>
        </div>
      </div>

      {users.length === 0 ? (
        <p className="notification-empty">کاربری با این مشخصات پیدا نشد.</p>
      ) : (
        <div className="admin-table-wrap">
          <table className="admin-table">
            <thead>
              <tr>
                <th>کاربر</th>
                <th>نقش</th>
                <th>وضعیت</th>
                <th>کارها</th>
                <th>نشست فعال</th>
                <th>عضویت</th>
                <th>عملیات</th>
              </tr>
            </thead>
            <tbody>
              {users.map((account) => {
                const isSelf = account.id === currentUserId;
                const isBusy = pendingUserId === account.id;
                const nextRole = account.role === 'ADMIN' ? 'USER' : 'ADMIN';

                return (
                  <tr key={account.id}>
                    <td>
                      <div className="admin-user-cell">
                        <strong><bdi>{account.fullName}</bdi></strong>
                        <small><bdi>{account.username ? `@${account.username} · ` : ''}{account.email}</bdi></small>
                      </div>
                    </td>
                    <td>
                      <span className={`admin-badge ${account.role === 'ADMIN' ? 'admin-badge-admin' : ''}`}>
                        {account.role === 'ADMIN' ? 'مدیر' : 'کاربر'}
                      </span>
                    </td>
                    <td>
                      <div className="admin-status-stack">
                        <span className={`admin-badge ${account.enabled ? 'admin-badge-active' : 'admin-badge-danger'}`}>
                          {account.enabled ? 'فعال' : 'مسدود'}
                        </span>
                        <span className="admin-badge">
                          {account.emailVerified ? 'تاییدشده' : 'تاییدنشده'}
                        </span>
                      </div>
                    </td>
                    <td>{toPersianDigits(account.completedTaskCount)} / {toPersianDigits(account.taskCount)}</td>
                    <td>{toPersianDigits(account.activeSessionCount)}</td>
                    <td>{formatDateTime(account.createdAt)}</td>
                    <td>
                      <div className="admin-actions-row">
                        <button
                          type="button"
                          className="admin-action-btn"
                          disabled={isSelf || isBusy}
                          onClick={() => onToggleRole(account, nextRole)}
                        >
                          {account.role === 'ADMIN' ? 'تبدیل به کاربر' : 'ارتقا به مدیر'}
                        </button>
                        <button
                          type="button"
                          className={`admin-action-btn ${account.enabled ? 'admin-action-warn' : ''}`}
                          disabled={isSelf || isBusy}
                          onClick={() => onToggleEnabled(account, !account.enabled)}
                        >
                          {account.enabled ? 'مسدودکردن' : 'فعال‌سازی'}
                        </button>
                        {!account.emailVerified && (
                          <button
                            type="button"
                            className="admin-action-btn"
                            disabled={isBusy}
                            onClick={() => onVerifyEmail(account)}
                          >
                            تایید ایمیل
                          </button>
                        )}
                        {account.activeSessionCount > 0 && !isSelf && (
                          <button
                            type="button"
                            className="admin-action-btn"
                            disabled={isBusy}
                            onClick={() => onRevokeSessions(account)}
                          >
                            خروج اجباری
                          </button>
                        )}
                        <button
                          type="button"
                          className="admin-action-btn admin-action-danger"
                          disabled={isSelf || isBusy}
                          aria-label={`حذف کاربر ${account.username || account.email}`}
                          onClick={() => onDeleteUser(account)}
                        >
                          حذف
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function AdminTasksTab({
  tasks,
  statusFilter,
  priorityFilter,
  categoryFilter,
  pendingTaskId,
  onStatusFilter,
  onPriorityFilter,
  onCategoryFilter,
  onToggleTask,
  onDeleteTask,
}) {
  return (
    <section className="dashboard-card admin-panel-card" aria-labelledby="admin-tasks-heading">
      <div className="tasks-card-header">
        <div>
          <span className="section-kicker">نظارت بر کارها</span>
          <h2 id="admin-tasks-heading">همه‌ی کارهای کاربران ({toPersianDigits(tasks.length)})</h2>
        </div>
        <div className="admin-filters">
          <label className="sr-only" htmlFor="admin-task-status">فیلتر وضعیت کار</label>
          <select id="admin-task-status" value={statusFilter} onChange={(e) => onStatusFilter(e.target.value)}>
            <option value="all">همه‌ی وضعیت‌ها</option>
            <option value="pending">در انتظار</option>
            <option value="completed">انجام‌شده</option>
            <option value="overdue">عقب‌افتاده</option>
          </select>
          <label className="sr-only" htmlFor="admin-task-priority">فیلتر اولویت کار</label>
          <select id="admin-task-priority" value={priorityFilter} onChange={(e) => onPriorityFilter(e.target.value)}>
            <option value="all">همه‌ی اولویت‌ها</option>
            <option value="high">زیاد</option>
            <option value="medium">متوسط</option>
            <option value="low">کم</option>
          </select>
          <label className="sr-only" htmlFor="admin-task-category">فیلتر دسته‌بندی</label>
          <select id="admin-task-category" value={categoryFilter} onChange={(e) => onCategoryFilter(e.target.value)}>
            <option value="all">همه‌ی دسته‌ها</option>
            <option value="work">کاری</option>
            <option value="personal">شخصی</option>
            <option value="health">سلامتی</option>
          </select>
        </div>
      </div>

      {tasks.length === 0 ? (
        <p className="notification-empty">کاری با این فیلتر پیدا نشد.</p>
      ) : (
        <div className="admin-table-wrap">
          <table className="admin-table">
            <thead>
              <tr>
                <th>عنوان</th>
                <th>صاحب کار</th>
                <th>اولویت</th>
                <th>دسته</th>
                <th>موعد</th>
                <th>وضعیت</th>
                <th>عملیات</th>
              </tr>
            </thead>
            <tbody>
              {tasks.map((task) => {
                const priority = PRIORITIES[task.priority] ?? PRIORITIES.medium;
                const category = TASK_CATEGORIES[task.category] ?? TASK_CATEGORIES.work;
                const isBusy = pendingTaskId === task.id;

                return (
                  <tr key={task.id}>
                    <td>
                      <div className="admin-user-cell">
                        <strong>{task.title}</strong>
                        {task.description && <small>{task.description}</small>}
                      </div>
                    </td>
                    <td><bdi>{task.ownerUsername || task.ownerEmail}</bdi></td>
                    <td>
                      <span className={`priority-badge priority-${task.priority}`}>
                        {priority.label}
                      </span>
                    </td>
                    <td>{category.label}</td>
                    <td>
                      {toPersianDigits(String(task.dueDate))}
                      {task.dueTime ? ` · ${toPersianDigits(task.dueTime)}` : ''}
                    </td>
                    <td>
                      <span className={`admin-badge ${
                        task.completed ? 'admin-badge-active' : task.overdue ? 'admin-badge-danger' : ''
                      }`}>
                        {task.completed ? 'انجام‌شده' : task.overdue ? 'عقب‌افتاده' : 'در انتظار'}
                      </span>
                    </td>
                    <td>
                      <div className="admin-actions-row">
                        <button
                          type="button"
                          className="admin-action-btn"
                          disabled={isBusy}
                          onClick={() => onToggleTask(task)}
                        >
                          {task.completed ? 'بازگردانی' : 'تکمیل'}
                        </button>
                        <button
                          type="button"
                          className="admin-action-btn admin-action-danger"
                          disabled={isBusy}
                          aria-label={`حذف کار ${task.title}`}
                          onClick={() => onDeleteTask(task)}
                        >
                          حذف
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function AdminSessionsTab({ sessions, statusFilter, pendingSessionId, onStatusFilter, onRevokeSession }) {
  return (
    <section className="dashboard-card admin-panel-card" aria-labelledby="admin-sessions-heading">
      <div className="tasks-card-header">
        <div>
          <span className="section-kicker">امنیت نشست‌ها</span>
          <h2 id="admin-sessions-heading">نشست‌های ورود ({toPersianDigits(sessions.length)})</h2>
        </div>
        <div className="admin-filters">
          <label className="sr-only" htmlFor="admin-session-status">فیلتر وضعیت نشست</label>
          <select id="admin-session-status" value={statusFilter} onChange={(e) => onStatusFilter(e.target.value)}>
            <option value="active">فقط فعال‌ها</option>
            <option value="all">همه‌ی نشست‌ها</option>
          </select>
        </div>
      </div>

      {sessions.length === 0 ? (
        <p className="notification-empty">نشستی برای نمایش وجود ندارد.</p>
      ) : (
        <div className="admin-table-wrap">
          <table className="admin-table">
            <thead>
              <tr>
                <th>کاربر</th>
                <th>وضعیت</th>
                <th>نوع</th>
                <th>آخرین استفاده</th>
                <th>انقضا</th>
                <th>عملیات</th>
              </tr>
            </thead>
            <tbody>
              {sessions.map((session) => {
                const isBusy = pendingSessionId === session.id;
                return (
                  <tr key={session.id}>
                    <td>
                      <div className="admin-user-cell">
                        <strong><bdi>{session.ownerName}</bdi></strong>
                        <small><bdi>{session.ownerUsername ? `@${session.ownerUsername} · ` : ''}{session.ownerEmail}</bdi></small>
                      </div>
                    </td>
                    <td>
                      <span className={`admin-badge ${session.active ? 'admin-badge-active' : 'admin-badge-danger'}`}>
                        {session.active ? 'فعال' : session.revokedAt ? 'لغوشده' : 'منقضی'}
                      </span>
                    </td>
                    <td>{session.rememberMe ? 'طولانی‌مدت' : 'معمولی'}</td>
                    <td>{formatDateTime(session.lastUsedAt)}</td>
                    <td>{formatDateTime(session.expiresAt)}</td>
                    <td>
                      <button
                        type="button"
                        className="admin-action-btn admin-action-danger"
                        disabled={!session.active || isBusy}
                        onClick={() => onRevokeSession(session)}
                      >
                        {session.active ? 'لغو نشست' : 'غیرفعال'}
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default function AdminDashboard({
  user,
  accessToken,
  onSessionRefresh,
  onLogout,
  logoutPending,
  logoutError,
}) {
  const now = new Date();
  const displayName = user.fullName || user.username || user.email;
  const [activeTab, setActiveTab] = useState('overview');
  const [searchTerm, setSearchTerm] = useState('');
  const [notificationsOpen, setNotificationsOpen] = useState(false);

  const [roleFilter, setRoleFilter] = useState('all');
  const [userStatusFilter, setUserStatusFilter] = useState('all');
  const [taskStatusFilter, setTaskStatusFilter] = useState('all');
  const [taskPriorityFilter, setTaskPriorityFilter] = useState('all');
  const [taskCategoryFilter, setTaskCategoryFilter] = useState('all');
  const [sessionStatusFilter, setSessionStatusFilter] = useState('active');

  const [overview, setOverview] = useState({
    totalUsers: 0,
    activeUsers: 0,
    disabledUsers: 0,
    adminCount: 0,
    activeSessions: 0,
    totalTasks: 0,
    completedTasks: 0,
    pendingTasks: 0,
    overdueTasks: 0,
    completionRate: 0,
    recentUsersCount: 0,
    recentUsers: [],
    recentTasks: [],
  });
  const [users, setUsers] = useState([]);
  const [tasks, setTasks] = useState([]);
  const [sessions, setSessions] = useState([]);

  const [loading, setLoading] = useState(Boolean(accessToken));
  const [errorMessage, setErrorMessage] = useState('');
  const [refreshKey, setRefreshKey] = useState(0);
  const [pendingItemId, setPendingItemId] = useState(null);

  useEffect(() => {
    if (!accessToken) {
      setLoading(false);
      return undefined;
    }

    const controller = new AbortController();
    const requestOptions = { signal: controller.signal, onSession: onSessionRefresh };
    setLoading(true);
    setErrorMessage('');

    const loader = activeTab === 'overview'
      ? getAdminOverview(accessToken, requestOptions).then(setOverview)
      : activeTab === 'users'
        ? listAdminUsers(
            accessToken,
            { search: searchTerm, role: roleFilter, status: userStatusFilter },
            requestOptions,
          ).then((data) => setUsers(Array.isArray(data) ? data : []))
        : activeTab === 'tasks'
          ? listAdminTasks(
              accessToken,
              {
                search: searchTerm,
                status: taskStatusFilter,
                priority: taskPriorityFilter,
                category: taskCategoryFilter,
              },
              requestOptions,
            ).then((data) => setTasks(Array.isArray(data) ? data : []))
          : listAdminSessions(
              accessToken,
              { status: sessionStatusFilter, search: searchTerm },
              requestOptions,
            ).then((data) => setSessions(Array.isArray(data) ? data : []));

    loader
      .then(() => setLoading(false))
      .catch((error) => {
        if (error.name === 'AbortError') return;
        setErrorMessage(getAdminErrorMessage(error, 'بارگذاری اطلاعات مدیریت ناموفق بود.'));
        setLoading(false);
      });

    return () => controller.abort();
  }, [
    accessToken,
    activeTab,
    onSessionRefresh,
    refreshKey,
    roleFilter,
    searchTerm,
    sessionStatusFilter,
    taskCategoryFilter,
    taskPriorityFilter,
    taskStatusFilter,
    userStatusFilter,
  ]);

  async function runAdminMutation(itemId, action, fallbackMessage) {
    setPendingItemId(itemId);
    setErrorMessage('');
    try {
      await action();
      setRefreshKey((current) => current + 1);
    } catch (error) {
      setErrorMessage(getAdminErrorMessage(error, fallbackMessage));
    } finally {
      setPendingItemId(null);
    }
  }

  return (
    <div className="dashboard-page" dir="rtl">
      <Sidebar monthlyRate={overview.completionRate} activePage="admin" user={user} />

      <main className="dashboard-workspace">
        <TopBar
          tasks={[]}
          searchTerm={searchTerm}
          onSearch={setSearchTerm}
          notificationsOpen={notificationsOpen}
          onToggleNotifications={() => setNotificationsOpen((current) => !current)}
          displayName={displayName}
          user={user}
          onLogout={onLogout}
          logoutPending={logoutPending}
          searchPlaceholder="جست‌وجو در کاربران، کارها یا نشست‌ها..."
        />

        {logoutError && (
          <div className="form-notice form-notice-error dashboard-session-error" role="alert">
            {logoutError}
          </div>
        )}

        <div className="dashboard-content admin-content">
          <header className="dashboard-welcome admin-header">
            <div>
              <span className="welcome-overline">
                <i /> مدیریت متمرکز سیستم
              </span>
              <h1>پنل مدیریت دی‌میت</h1>
              <p>وضعیت کاربران، کارها و نشست‌های فعال را یک‌جا بررسی و مدیریت کنید.</p>
            </div>
            <time dateTime={now.toISOString().slice(0, 10)}>
              <span><DashboardIcon name="calendar" /></span>
              <div>
                <small>امروز</small>
                <strong>{FULL_DATE_FORMATTER.format(now)}</strong>
              </div>
            </time>
          </header>

          <div className="admin-tabs" role="tablist" aria-label="بخش‌های پنل مدیریت">
            {ADMIN_TABS.map((tab) => {
              const selected = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  className={`admin-tab-button ${selected ? 'admin-tab-button-active' : ''}`}
                  onClick={() => setActiveTab(tab.id)}
                >
                  <DashboardIcon name={tab.icon} />
                  {tab.label}
                </button>
              );
            })}
          </div>

          {errorMessage && (
            <div className="dashboard-tasks-error" role="alert">
              <span>{errorMessage}</span>
              <button
                className="dashboard-retry-button"
                type="button"
                onClick={() => setRefreshKey((current) => current + 1)}
              >
                تلاش مجدد
              </button>
            </div>
          )}

          {loading && (
            <div className="dashboard-tasks-status" role="status" aria-live="polite">
              در حال بارگذاری اطلاعات مدیریت…
            </div>
          )}

          {activeTab === 'overview' && (
            <AdminOverviewTab overview={overview} onSelectTab={setActiveTab} />
          )}

          {activeTab === 'users' && (
            <AdminUsersTab
              users={users}
              currentUserId={user.id}
              roleFilter={roleFilter}
              statusFilter={userStatusFilter}
              pendingUserId={pendingItemId}
              onRoleFilter={setRoleFilter}
              onStatusFilter={setUserStatusFilter}
              onToggleRole={(account, nextRole) => runAdminMutation(
                account.id,
                () => updateAdminUser(accessToken, account.id, { role: nextRole }, { onSession: onSessionRefresh }),
                'تغییر نقش کاربر انجام نشد.',
              )}
              onToggleEnabled={(account, nextEnabled) => runAdminMutation(
                account.id,
                () => updateAdminUser(accessToken, account.id, { enabled: nextEnabled }, { onSession: onSessionRefresh }),
                'تغییر وضعیت کاربر انجام نشد.',
              )}
              onVerifyEmail={(account) => runAdminMutation(
                account.id,
                () => updateAdminUser(accessToken, account.id, { emailVerified: true }, { onSession: onSessionRefresh }),
                'تایید ایمیل کاربر انجام نشد.',
              )}
              onRevokeSessions={(account) => runAdminMutation(
                account.id,
                () => revokeAdminUserSessions(accessToken, account.id, { onSession: onSessionRefresh }),
                'بستن نشست‌های کاربر انجام نشد.',
              )}
              onDeleteUser={(account) => runAdminMutation(
                account.id,
                () => deleteAdminUser(accessToken, account.id, { onSession: onSessionRefresh }),
                'حذف کاربر انجام نشد.',
              )}
            />
          )}

          {activeTab === 'tasks' && (
            <AdminTasksTab
              tasks={tasks}
              statusFilter={taskStatusFilter}
              priorityFilter={taskPriorityFilter}
              categoryFilter={taskCategoryFilter}
              pendingTaskId={pendingItemId}
              onStatusFilter={setTaskStatusFilter}
              onPriorityFilter={setTaskPriorityFilter}
              onCategoryFilter={setTaskCategoryFilter}
              onToggleTask={(task) => runAdminMutation(
                task.id,
                () => toggleAdminTask(accessToken, task.id, { onSession: onSessionRefresh }),
                'تغییر وضعیت کار انجام نشد.',
              )}
              onDeleteTask={(task) => runAdminMutation(
                task.id,
                () => deleteAdminTask(accessToken, task.id, { onSession: onSessionRefresh }),
                'حذف کار انجام نشد.',
              )}
            />
          )}

          {activeTab === 'sessions' && (
            <AdminSessionsTab
              sessions={sessions}
              statusFilter={sessionStatusFilter}
              pendingSessionId={pendingItemId}
              onStatusFilter={setSessionStatusFilter}
              onRevokeSession={(session) => runAdminMutation(
                session.id,
                () => revokeAdminSession(accessToken, session.id, { onSession: onSessionRefresh }),
                'لغو نشست انجام نشد.',
              )}
            />
          )}
        </div>
      </main>
    </div>
  );
}
