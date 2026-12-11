import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, Outlet, Route, Routes } from 'react-router-dom';
import AdminDashboard from './AdminDashboard.jsx';
import { login, logout, refreshSession, signup, updatePreferences } from './auth.js';
import Dashboard from './Dashboard.jsx';

const THEME_STORAGE_KEY = 'daymate_theme';
const DEFAULT_THEME = 'classic';

function normalizeTheme(rawTheme) {
  return rawTheme === 'icpc' ? 'icpc' : DEFAULT_THEME;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const USERNAME_PATTERN = /^[\p{L}\p{M}\p{N}_.-]+$/u;
const usernameValidation = 'نام کاربری باید بین ۲ تا ۱۰۰ نویسه باشد و فقط شامل حرف، عدد، نقطه، زیرخط یا خط تیره باشد.';
const passwordLimit = 'رمز عبور نباید بیشتر از ۷۲ بایت باشد.';
const invalidEmail = 'یک ایمیل معتبر وارد کنید.';
const fieldMessages = {
  username: usernameValidation,
  email: invalidEmail,
  identifier: 'یک ایمیل یا نام کاربری معتبر وارد کنید.',
  password: 'طول رمز عبور را بررسی کنید.',
};
const requestMessages = {
  invalid_credentials: 'ایمیل، نام کاربری یا رمز عبور نادرست است.',
  account_disabled: 'این حساب کاربری مسدود شده است.',
  rate_limited: 'تعداد تلاش‌ها زیاد است. کمی بعد دوباره تلاش کنید.',
  network_error: 'ارتباط با سرور برقرار نشد. دوباره تلاش کنید.',
};

const pageContent = {
  login: {
    eyebrow: 'مدیریت روز، ساده‌تر از همیشه',
    title: 'خوش آمدید',
    description: 'برای دیدن کارهای امروز، وارد حساب خود شوید.',
    submit: 'ورود به دی‌میت',
    question: 'هنوز حساب کاربری ندارید؟',
    switchLabel: 'ساخت حساب',
    switchTo: '/signup',
  },
  signup: {
    eyebrow: 'یک قدم تا روزهای منظم‌تر',
    title: 'حساب خود را بسازید',
    description: 'کمتر از یک دقیقه تا شروع برنامه‌ریزی روزانه فاصله دارید.',
    submit: 'ساخت حساب کاربری',
    question: 'قبلاً ثبت‌نام کرده‌اید؟',
    switchLabel: 'وارد شوید',
    switchTo: '/login',
  },
};

function LogoMark() {
  return (
    <svg viewBox="0 0 44 44" aria-hidden="true">
      <rect width="44" height="44" rx="14" fill="currentColor" />
      <path
        d="M13.5 22.5 19 28l11.5-12"
        fill="none"
        stroke="white"
        strokeLinecap="round"
        strokeLinejoin="round"
        strokeWidth="3.5"
      />
    </svg>
  );
}

function UserIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M20 21a8 8 0 0 0-16 0M12 13a5 5 0 1 0 0-10 5 5 0 0 0 0 10Z" />
    </svg>
  );
}

function MailIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z" />
      <path d="m22 7-10 7L2 7" />
    </svg>
  );
}

function LockIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <rect x="3" y="10" width="18" height="11" rx="3" />
      <path d="M7 10V7a5 5 0 0 1 10 0v3" />
    </svg>
  );
}

function EyeIcon({ hidden }) {
  return hidden ? (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="m3 3 18 18M10.6 10.7a2 2 0 0 0 2.7 2.7M9.9 4.2A11.8 11.8 0 0 1 12 4c5.5 0 9.5 5 10 8a11.9 11.9 0 0 1-2 4.2M6.2 6.2C3.9 7.7 2.4 10 2 12c.5 3 4.5 8 10 8 1.5 0 2.9-.4 4.1-1" />
    </svg>
  ) : (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M2 12c.5-3 4.5-8 10-8s9.5 5 10 8c-.5 3-4.5 8-10 8S2.5 15 2 12Z" />
      <circle cx="12" cy="12" r="3" />
    </svg>
  );
}

function ArrowIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M19 12H5m6-6-6 6 6 6" />
    </svg>
  );
}

function FieldError({ id, message }) {
  if (!message) return null;

  return (
    <span className="field-error" id={id} role="alert">
      {message}
    </span>
  );
}

function VisualPanel() {
  return (
    <aside className="visual-panel" aria-label="معرفی دی‌میت">
      <div className="orb orb-one" />
      <div className="orb orb-two" />

      <div className="brand">
        <span className="brand-mark">
          <LogoMark />
        </span>
        <span className="brand-name">دی‌میت</span>
      </div>

      <div className="visual-copy">
        <span className="visual-kicker">
          <i />
          همراه روزهای پربار شما
        </span>
        <h2>
          کارها را بنویسید،
          <strong>ذهنتان را آزاد کنید.</strong>
        </h2>
        <p>همه‌ی برنامه‌های روزانه در یک جای ساده، روشن و همیشه در دسترس.</p>
      </div>

      <div className="day-card" aria-hidden="true">
        <div className="day-card-header">
          <div>
            <span>برنامه‌ی امروز</span>
            <strong>سه‌شنبه، ۱۴ آبان</strong>
          </div>
          <div className="progress-ring">
            <span>۶۰٪</span>
          </div>
        </div>

        <div className="progress-track">
          <span />
        </div>

        <div className="task-list">
          <div className="task-row task-done">
            <span className="task-check">✓</span>
            <span>مرور برنامه‌ی هفتگی</span>
            <small>۰۸:۳۰</small>
          </div>
          <div className="task-row">
            <span className="task-check" />
            <span>جلسه با تیم طراحی</span>
            <small>۱۰:۳۰</small>
          </div>
          <div className="task-row">
            <span className="task-check" />
            <span>سی دقیقه مطالعه</span>
            <small>۱۸:۰۰</small>
          </div>
        </div>
      </div>

      <div className="floating-note" aria-hidden="true">
        <span>✓</span>
        <p>
          عالی پیش می‌روید
          <small>۳ کار از ۵ کار انجام شده</small>
        </p>
      </div>
    </aside>
  );
}

function AuthPage({ mode, onAuthenticated, theme, onToggleTheme }) {
  const isSignup = mode === 'signup';
  const content = pageContent[mode];
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [errors, setErrors] = useState({});
  const [notice, setNotice] = useState('');
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const pendingRequest = useRef(null);

  useEffect(() => () => pendingRequest.current?.abort(), []);

  function clearFeedback(event) {
    const fieldName = event.target.name;

    setNotice('');
    setFormError('');
    if (fieldName && errors[fieldName]) {
      setErrors((current) => ({ ...current, [fieldName]: '' }));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (pendingRequest.current) return;

    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    const username = values.username?.trim();
    const email = values.email?.trim();
    const identifier = values.identifier?.trim();
    const { password } = values;
    const nextErrors = {};

    if (isSignup && !username) {
      nextErrors.username = 'وارد کردن نام کاربری الزامی است.';
    } else if (isSignup && (username.length < 2 || username.length > 100 || !USERNAME_PATTERN.test(username))) {
      nextErrors.username = usernameValidation;
    }

    if (!isSignup && !identifier) {
      nextErrors.identifier = 'وارد کردن ایمیل یا نام کاربری الزامی است.';
    } else if (!isSignup && identifier.length > 320) {
      nextErrors.identifier = fieldMessages.identifier;
    }

    if (isSignup && !email) {
      nextErrors.email = 'وارد کردن ایمیل الزامی است.';
    } else if (isSignup && (email.length > 320 || !EMAIL_PATTERN.test(email))) {
      nextErrors.email = invalidEmail;
    }

    if (!password?.trim()) {
      nextErrors.password = 'وارد کردن رمز عبور الزامی است.';
    } else if (isSignup && password.length < 8) {
      nextErrors.password = 'رمز عبور باید دست‌کم ۸ نویسه داشته باشد.';
    } else if (new TextEncoder().encode(password).length > 72) {
      nextErrors.password = passwordLimit;
    }

    if (isSignup && values.terms !== 'accepted') {
      nextErrors.terms = 'برای ادامه، قوانین استفاده و حریم خصوصی را بپذیرید.';
    }

    setErrors(nextErrors);
    setNotice('');
    setFormError('');

    const firstInvalidField = Object.keys(nextErrors)[0];
    if (firstInvalidField) {
      form.elements[firstInvalidField]?.focus();
      return;
    }

    const controller = new AbortController();
    const options = { signal: controller.signal };
    pendingRequest.current = controller;
    setSubmitting(true);

    try {
      const result = isSignup
        ? await signup({ username, email, password }, options)
        : await login({ identifier, password, rememberMe: values.remember === 'yes' }, options);
      if (!controller.signal.aborted) onAuthenticated(result);
    } catch (error) {
      if (controller.signal.aborted) return;

      const fieldErrors = {};
      if (error.code === 'email_in_use') {
        fieldErrors.email = 'این ایمیل قبلاً ثبت شده است.';
      } else if (error.code === 'username_in_use') {
        fieldErrors.username = 'این نام کاربری قبلاً ثبت شده است.';
      } else if (error.code === 'validation_failed') {
        for (const field of Object.keys(fieldMessages)) {
          if (error.fieldErrors[field]) fieldErrors[field] = fieldMessages[field];
        }
      }

      const firstError = Object.keys(fieldErrors)[0];
      if (firstError) {
        setErrors(fieldErrors);
        form.elements[firstError]?.focus();
      } else {
        setFormError(requestMessages[error.code] ?? 'درخواست انجام نشد. دوباره تلاش کنید.');
      }
    } finally {
      if (!controller.signal.aborted) {
        pendingRequest.current = null;
        setSubmitting(false);
      }
    }
  }

  return (
    <div className="auth-page" dir="rtl">
      <div className="auth-shell">
        <main className="form-panel">
          <div className="mobile-brand">
            <span className="brand-mark">
              <LogoMark />
            </span>
            <span className="brand-name">دی‌میت</span>
          </div>

          <div className="form-content">
            <div className="auth-theme-bar">
              <button
                type="button"
                className="auth-theme-toggle"
                onClick={onToggleTheme}
                aria-label="تغییر تم ظاهری"
              >
                {theme === 'icpc' ? 'تم فعال: سبک ICPC (تغییر به کلاسیک)' : 'تم فعال: کلاسیک (تغییر به ICPC)'}
              </button>
            </div>
            <header className="form-heading">
              <span className="form-eyebrow">{content.eyebrow}</span>
              <h1>{content.title}</h1>
              <p>{content.description}</p>
            </header>

            <form className="auth-form" onSubmit={handleSubmit} onChange={clearFeedback} aria-busy={submitting} noValidate>
              {isSignup && (
                <div className="form-field">
                  <label htmlFor="username">
                    نام کاربری
                    <span aria-hidden="true">*</span>
                  </label>
                  <div className={`input-shell ${errors.username ? 'input-error' : ''}`}>
                    <span className="field-icon">
                      <UserIcon />
                    </span>
                    <input
                      id="username"
                      name="username"
                      type="text"
                      autoComplete="username"
                      placeholder="برای نمونه: sara_ahmadi"
                      dir="ltr"
                      aria-invalid={Boolean(errors.username)}
                      aria-describedby={errors.username ? 'username-error' : undefined}
                    />
                  </div>
                  <FieldError id="username-error" message={errors.username} />
                </div>
              )}

              {isSignup ? (
                <div className="form-field">
                  <label htmlFor="email">
                    ایمیل
                    <span aria-hidden="true">*</span>
                  </label>
                  <div className={`input-shell ${errors.email ? 'input-error' : ''}`}>
                    <span className="field-icon">
                      <MailIcon />
                    </span>
                    <input
                      id="email"
                      name="email"
                      type="email"
                      inputMode="email"
                      autoComplete="email"
                      placeholder="name@example.com"
                      dir="ltr"
                      aria-invalid={Boolean(errors.email)}
                      aria-describedby={errors.email ? 'email-error' : undefined}
                    />
                  </div>
                  <FieldError id="email-error" message={errors.email} />
                </div>
              ) : (
                <div className="form-field">
                  <label htmlFor="identifier">
                    ایمیل یا نام کاربری
                    <span aria-hidden="true">*</span>
                  </label>
                  <div className={`input-shell ${errors.identifier ? 'input-error' : ''}`}>
                    <span className="field-icon">
                      <UserIcon />
                    </span>
                    <input
                      id="identifier"
                      name="identifier"
                      type="text"
                      autoComplete="username"
                      placeholder="ایمیل یا نام کاربری"
                      dir="ltr"
                      aria-invalid={Boolean(errors.identifier)}
                      aria-describedby={errors.identifier ? 'identifier-error' : undefined}
                    />
                  </div>
                  <FieldError id="identifier-error" message={errors.identifier} />
                </div>
              )}

              <div className="form-field">
                <div className="label-row">
                  <label htmlFor="password">
                    رمز عبور
                    <span aria-hidden="true">*</span>
                  </label>
                  {!isSignup && (
                    <button
                      className="text-button forgot-button"
                      type="button"
                      onClick={() => {
                        setErrors({});
                        setFormError('');
                        setNotice('بازیابی رمز عبور در مرحله‌ی بعد فعال می‌شود.');
                      }}
                    >
                      رمز عبور را فراموش کرده‌اید؟
                    </button>
                  )}
                </div>
                <div className={`input-shell ${errors.password ? 'input-error' : ''}`}>
                  <span className="field-icon">
                    <LockIcon />
                  </span>
                  <input
                    id="password"
                    name="password"
                    type={passwordVisible ? 'text' : 'password'}
                    autoComplete={isSignup ? 'new-password' : 'current-password'}
                    placeholder={isSignup ? 'حداقل ۸ نویسه' : 'رمز عبور شما'}
                    dir="ltr"
                    aria-invalid={Boolean(errors.password)}
                    aria-describedby={errors.password ? 'password-error' : undefined}
                  />
                  <button
                    className="visibility-button"
                    type="button"
                    onClick={() => setPasswordVisible((current) => !current)}
                    aria-label={passwordVisible ? 'پنهان کردن رمز عبور' : 'نمایش رمز عبور'}
                    aria-pressed={passwordVisible}
                  >
                    <EyeIcon hidden={passwordVisible} />
                  </button>
                </div>
                <FieldError id="password-error" message={errors.password} />
              </div>

              {isSignup ? (
                <div className="terms-field">
                  <label className="check-label">
                    <input name="terms" type="checkbox" value="accepted" />
                    <span className="custom-check" aria-hidden="true">✓</span>
                    <span>قوانین استفاده و حریم خصوصی را می‌پذیرم.</span>
                  </label>
                  <FieldError id="terms-error" message={errors.terms} />
                </div>
              ) : (
                <label className="check-label remember-label">
                  <input name="remember" type="checkbox" value="yes" />
                  <span className="custom-check" aria-hidden="true">✓</span>
                  <span>مرا به خاطر بسپار</span>
                </label>
              )}

              {notice && (
                <div className="form-notice" role="status">
                  <span>✓</span>
                  {notice}
                </div>
              )}

              {formError && (
                <div className="form-notice form-notice-error" role="alert">
                  <span aria-hidden="true">!</span>
                  {formError}
                </div>
              )}

              <button className="submit-button" type="submit" disabled={submitting}>
                <span>{submitting ? 'در حال ارسال…' : content.submit}</span>
                {submitting ? <span className="button-spinner" aria-hidden="true" /> : <ArrowIcon />}
              </button>
            </form>

            <p className="switch-copy">
              {content.question}
              <Link to={content.switchTo}>{content.switchLabel}</Link>
            </p>
          </div>

          <p className="form-footer">یک روز خوب، از یک برنامه‌ی روشن شروع می‌شود.</p>
        </main>

        <VisualPanel />
      </div>
    </div>
  );
}

export default function App() {
  const [session, setSession] = useState(undefined);
  const [logoutPending, setLogoutPending] = useState(false);
  const [logoutError, setLogoutError] = useState('');
  const [theme, setTheme] = useState(() => {
    try {
      return normalizeTheme(window.localStorage.getItem(THEME_STORAGE_KEY));
    } catch {
      return DEFAULT_THEME;
    }
  });

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    const themeColorMeta = document.querySelector('meta[name="theme-color"]');
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', theme === 'icpc' ? '#facc15' : '#173f36');
    }
    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, theme);
    } catch {
      // Ignore storage access errors in restricted environments.
    }
  }, [theme]);

  useEffect(() => {
    if (session?.user?.theme) {
      setTheme(normalizeTheme(session.user.theme));
    }
  }, [session?.user?.theme]);

  useEffect(() => {
    let active = true;
    refreshSession().then(
      (result) => { if (active) setSession(result); },
      () => { if (active) setSession(null); },
    );
    return () => { active = false; };
  }, []);

  async function handleThemeChange(nextTheme) {
    const normalized = normalizeTheme(nextTheme);
    const previousTheme = theme;
    setTheme(normalized);

    if (!session?.accessToken) {
      return;
    }

    try {
      const updatedUser = await updatePreferences(
        session.accessToken,
        { theme: normalized },
        { onSession: setSession },
      );
      setSession((current) => (current ? { ...current, user: updatedUser } : current));
    } catch (error) {
      setTheme(previousTheme);
      throw error;
    }
  }

  async function handleLogout() {
    setLogoutPending(true);
    setLogoutError('');
    try {
      await logout(session.accessToken);
      setSession(null);
    } catch {
      setLogoutError('خروج از حساب انجام نشد. دوباره تلاش کنید.');
    } finally {
      setLogoutPending(false);
    }
  }

  if (session === undefined) {
    return (
      <main className="session-page" dir="rtl">
        <div className="session-card" role="status">
          <span className="session-spinner" aria-hidden="true" />
          <h1>در حال بررسی ورود…</h1>
        </div>
      </main>
    );
  }

  const dashboardProps = {
    user: session?.user,
    accessToken: session?.accessToken,
    theme,
    onThemeChange: handleThemeChange,
    onSessionRefresh: setSession,
    onLogout: handleLogout,
    logoutPending,
    logoutError,
  };

  const toggleAuthTheme = () => setTheme((current) => (current === 'icpc' ? 'classic' : 'icpc'));

  return (
    <Routes>
      <Route element={session ? <Navigate to="/dashboard" replace /> : <Outlet />}>
        <Route
          path="/login"
          element={<AuthPage key="login" mode="login" onAuthenticated={setSession} theme={theme} onToggleTheme={toggleAuthTheme} />}
        />
        <Route
          path="/signup"
          element={<AuthPage key="signup" mode="signup" onAuthenticated={setSession} theme={theme} onToggleTheme={toggleAuthTheme} />}
        />
      </Route>
      <Route element={session ? <Outlet /> : <Navigate to="/login" replace />}>
        <Route path="/dashboard" element={<Dashboard {...dashboardProps} />} />
        <Route path="/tasks" element={<Dashboard page="tasks" {...dashboardProps} />} />
        <Route path="/calendar" element={<Dashboard page="calendar" {...dashboardProps} />} />
        <Route path="/statistics" element={<Dashboard page="statistics" {...dashboardProps} />} />
        <Route path="/settings" element={<Dashboard page="settings" {...dashboardProps} />} />
        <Route
          path="/admin"
          element={session?.user?.role === 'ADMIN'
            ? <AdminDashboard {...dashboardProps} />
            : <Navigate to="/dashboard" replace />}
        />
      </Route>
      <Route path="*" element={<Navigate to={session ? '/dashboard' : '/login'} replace />} />
    </Routes>
  );
}
