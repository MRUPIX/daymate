import { useEffect, useState } from 'react';
import {
  Link,
  Navigate,
  Route,
  Routes,
  useLocation,
  useNavigate,
} from 'react-router-dom';
import {
  ApiError,
  clearStoredAuth,
  getCurrentUser,
  login,
  readStoredAuth,
  signup,
  storeAccessToken,
} from './auth.js';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const serverFieldMessages = {
  fullName: 'نام و نام خانوادگی باید بین ۲ تا ۱۰۰ نویسه باشد.',
  email: 'یک ایمیل معتبر وارد کنید.',
  password: 'رمز عبور باید بین ۸ تا ۷۲ نویسه باشد.',
};

function localizeApiError(error) {
  if (!(error instanceof ApiError)) {
    return {
      fieldErrors: {},
      message: 'خطایی پیش آمد. لطفاً دوباره تلاش کنید.',
    };
  }

  if (error.code === 'email_in_use') {
    return {
      fieldErrors: { email: 'قبلاً حسابی با این ایمیل ساخته شده است.' },
      message: '',
    };
  }

  if (error.code === 'invalid_credentials') {
    return {
      fieldErrors: {},
      message: 'ایمیل یا رمز عبور صحیح نیست.',
    };
  }

  if (error.code === 'validation_failed') {
    return {
      fieldErrors: Object.fromEntries(
        Object.keys(error.fieldErrors).map((field) => [
          field,
          serverFieldMessages[field] ?? 'مقدار این بخش معتبر نیست.',
        ]),
      ),
      message: '',
    };
  }

  if (error.code === 'network_error') {
    return {
      fieldErrors: {},
      message: 'ارتباط با سرور برقرار نشد. اتصال خود را بررسی و دوباره تلاش کنید.',
    };
  }

  return {
    fieldErrors: {},
    message: 'انجام درخواست ممکن نشد. لطفاً چند لحظه‌ی دیگر دوباره تلاش کنید.',
  };
}

const pageContent = {
  login: {
    eyebrow: 'مدیریت روز، ساده‌تر از همیشه',
    title: 'دوباره خوش آمدید',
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

function AuthPage({ mode, onAuthenticated }) {
  const isSignup = mode === 'signup';
  const content = pageContent[mode];
  const location = useLocation();
  const navigate = useNavigate();
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [confirmVisible, setConfirmVisible] = useState(false);
  const [errors, setErrors] = useState({});
  const [feedback, setFeedback] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  function clearFeedback(event) {
    const fieldName = event.target.name;

    setFeedback(null);
    if (fieldName && errors[fieldName]) {
      setErrors((current) => ({ ...current, [fieldName]: '' }));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();

    if (submitting) return;

    const form = event.currentTarget;
    const values = Object.fromEntries(new FormData(form));
    const nextErrors = {};

    if (isSignup && values.fullName.trim().length < 2) {
      nextErrors.fullName = 'لطفاً نام و نام خانوادگی خود را وارد کنید.';
    }

    const normalizedEmail = values.email?.trim();

    if (!normalizedEmail) {
      nextErrors.email = 'وارد کردن ایمیل الزامی است.';
    } else if (!EMAIL_PATTERN.test(normalizedEmail)) {
      nextErrors.email = 'یک ایمیل معتبر وارد کنید.';
    }

    if (!values.password) {
      nextErrors.password = 'وارد کردن رمز عبور الزامی است.';
    } else if (isSignup && values.password.length < 8) {
      nextErrors.password = 'رمز عبور باید دست‌کم ۸ نویسه داشته باشد.';
    }

    if (isSignup && values.confirmPassword !== values.password) {
      nextErrors.confirmPassword = 'تکرار رمز عبور با رمز عبور یکسان نیست.';
    }

    if (isSignup && values.terms !== 'accepted') {
      nextErrors.terms = 'برای ادامه، قوانین استفاده و حریم خصوصی را بپذیرید.';
    }

    setErrors(nextErrors);
    setFeedback(null);

    const firstInvalidField = Object.keys(nextErrors)[0];
    if (firstInvalidField) {
      form.elements[firstInvalidField]?.focus();
      return;
    }

    setSubmitting(true);

    try {
      const authResponse = isSignup
        ? await signup({
            fullName: values.fullName.trim(),
            email: normalizedEmail,
            password: values.password,
          })
        : await login({
            email: normalizedEmail,
            password: values.password,
          });

      onAuthenticated(authResponse, {
        persistent: !isSignup && values.remember === 'yes',
      });

      const requestedLocation = location.state?.from;
      const destination = requestedLocation?.pathname
        ? `${requestedLocation.pathname}${requestedLocation.search ?? ''}${requestedLocation.hash ?? ''}`
        : '/app';
      navigate(destination, { replace: true });
    } catch (error) {
      const localizedError = localizeApiError(error);
      setErrors(localizedError.fieldErrors);

      if (localizedError.message) {
        setFeedback({ type: 'error', message: localizedError.message });
      }

      const firstInvalidField = Object.keys(localizedError.fieldErrors)[0];
      if (firstInvalidField) {
        form.elements[firstInvalidField]?.focus();
      }
    } finally {
      setSubmitting(false);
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
            <header className="form-heading">
              <span className="form-eyebrow">{content.eyebrow}</span>
              <h1>{content.title}</h1>
              <p>{content.description}</p>
            </header>

            <form className="auth-form" onSubmit={handleSubmit} onChange={clearFeedback} noValidate>
              {isSignup && (
                <div className="form-field">
                  <label htmlFor="fullName">
                    نام و نام خانوادگی
                    <span aria-hidden="true">*</span>
                  </label>
                  <div className={`input-shell ${errors.fullName ? 'input-error' : ''}`}>
                    <span className="field-icon">
                      <UserIcon />
                    </span>
                    <input
                      id="fullName"
                      name="fullName"
                      type="text"
                      autoComplete="name"
                      maxLength={100}
                      placeholder="برای نمونه: سارا احمدی"
                      aria-invalid={Boolean(errors.fullName)}
                      aria-describedby={errors.fullName ? 'fullName-error' : undefined}
                    />
                  </div>
                  <FieldError id="fullName-error" message={errors.fullName} />
                </div>
              )}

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
                    maxLength={320}
                    placeholder="name@example.com"
                    dir="ltr"
                    aria-invalid={Boolean(errors.email)}
                    aria-describedby={errors.email ? 'email-error' : undefined}
                  />
                </div>
                <FieldError id="email-error" message={errors.email} />
              </div>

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
                        setFeedback({
                          type: 'info',
                          message: 'بازیابی رمز عبور هنوز فعال نشده است.',
                        });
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
                    maxLength={72}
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

              {isSignup && (
                <div className="form-field">
                  <label htmlFor="confirmPassword">
                    تکرار رمز عبور
                    <span aria-hidden="true">*</span>
                  </label>
                  <div className={`input-shell ${errors.confirmPassword ? 'input-error' : ''}`}>
                    <span className="field-icon">
                      <LockIcon />
                    </span>
                    <input
                      id="confirmPassword"
                      name="confirmPassword"
                      type={confirmVisible ? 'text' : 'password'}
                      autoComplete="new-password"
                      maxLength={72}
                      placeholder="رمز عبور را دوباره وارد کنید"
                      dir="ltr"
                      aria-invalid={Boolean(errors.confirmPassword)}
                      aria-describedby={errors.confirmPassword ? 'confirmPassword-error' : undefined}
                    />
                    <button
                      className="visibility-button"
                      type="button"
                      onClick={() => setConfirmVisible((current) => !current)}
                      aria-label={confirmVisible ? 'پنهان کردن تکرار رمز عبور' : 'نمایش تکرار رمز عبور'}
                      aria-pressed={confirmVisible}
                    >
                      <EyeIcon hidden={confirmVisible} />
                    </button>
                  </div>
                  <FieldError id="confirmPassword-error" message={errors.confirmPassword} />
                </div>
              )}

              {isSignup ? (
                <div className="terms-field">
                  <label className="check-label">
                    <input
                      name="terms"
                      type="checkbox"
                      value="accepted"
                      aria-invalid={Boolean(errors.terms)}
                      aria-describedby={errors.terms ? 'terms-error' : undefined}
                    />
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

              {feedback && (
                <div
                  className={`form-notice ${feedback.type === 'error' ? 'form-notice-error' : ''}`}
                  role={feedback.type === 'error' ? 'alert' : 'status'}
                >
                  <span>{feedback.type === 'error' ? '!' : '✓'}</span>
                  {feedback.message}
                </div>
              )}

              <button
                className="submit-button"
                type="submit"
                disabled={submitting}
                aria-busy={submitting}
              >
                <span>
                  {submitting
                    ? isSignup
                      ? 'در حال ساخت حساب…'
                      : 'در حال ورود…'
                    : content.submit}
                </span>
                {submitting ? <i className="button-spinner" aria-hidden="true" /> : <ArrowIcon />}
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

function SessionScreen({ error, onRetry, onUseAnotherAccount }) {
  return (
    <div className="session-page" dir="rtl">
      <div className="session-card" role={error ? 'alert' : 'status'}>
        <span className="session-logo">
          <LogoMark />
        </span>
        {error ? (
          <>
            <h1>اتصال به حساب ممکن نشد</h1>
            <p>در حال حاضر نمی‌توانیم نشست شما را بررسی کنیم. لطفاً دوباره تلاش کنید.</p>
            <div className="session-actions">
              <button className="submit-button" type="button" onClick={onRetry}>
                تلاش دوباره
              </button>
              <button className="secondary-button" type="button" onClick={onUseAnotherAccount}>
                ورود با حساب دیگر
              </button>
            </div>
          </>
        ) : (
          <>
            <i className="session-spinner" aria-hidden="true" />
            <h1>در حال بررسی حساب شما</h1>
            <p>چند لحظه صبر کنید…</p>
          </>
        )}
      </div>
    </div>
  );
}

function AccountPage({ user, onSignOut }) {
  const displayName = user.fullName?.trim() || 'دوست دی‌میت';
  const joinedAt = user.createdAt
    ? new Intl.DateTimeFormat('fa-IR', { dateStyle: 'long' }).format(new Date(user.createdAt))
    : '—';

  return (
    <div className="account-page" dir="rtl">
      <header className="account-header">
        <div className="account-brand">
          <span className="brand-mark">
            <LogoMark />
          </span>
          <span className="brand-name">دی‌میت</span>
        </div>
        <button className="secondary-button" type="button" onClick={onSignOut}>
          خروج از حساب
        </button>
      </header>

      <main className="account-card">
        <span className="account-status">
          <i aria-hidden="true">✓</i>
          ورود موفق
        </span>
        <h1>خوش آمدید، {displayName}</h1>
        <p>حساب شما آماده است و حالا می‌توانید برنامه‌ریزی روزانه را شروع کنید.</p>

        <dl className="account-details">
          <div>
            <dt>نام و نام خانوادگی</dt>
            <dd>{displayName}</dd>
          </div>
          <div>
            <dt>ایمیل</dt>
            <dd dir="ltr">{user.email}</dd>
          </div>
          <div>
            <dt>تاریخ عضویت</dt>
            <dd>{joinedAt}</dd>
          </div>
        </dl>
      </main>
    </div>
  );
}

function RequireAuth({ authenticated, children }) {
  const location = useLocation();

  if (!authenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  return children;
}

function GuestOnly({ authenticated, children }) {
  if (authenticated) {
    return <Navigate to="/app" replace />;
  }

  return children;
}

export default function App() {
  const [storedAuth] = useState(() => readStoredAuth());
  const [restoreAttempt, setRestoreAttempt] = useState(0);
  const [authState, setAuthState] = useState(() =>
    storedAuth
      ? { status: 'loading', user: null, token: storedAuth.token }
      : { status: 'anonymous', user: null, token: null },
  );

  useEffect(() => {
    if (!storedAuth) return undefined;

    const controller = new AbortController();
    let cancelled = false;
    setAuthState({ status: 'loading', user: null, token: storedAuth.token });

    getCurrentUser(storedAuth.token, { signal: controller.signal })
      .then((user) => {
        if (!cancelled) {
          setAuthState({ status: 'authenticated', user, token: storedAuth.token });
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') return;

        if (error instanceof ApiError && error.status === 401) {
          clearStoredAuth();
          setAuthState({ status: 'anonymous', user: null, token: null });
          return;
        }

        setAuthState({ status: 'error', user: null, token: storedAuth.token });
      });

    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [restoreAttempt, storedAuth]);

  function handleAuthenticated(authResponse, { persistent }) {
    storeAccessToken(authResponse.accessToken, persistent);
    setAuthState({
      status: 'authenticated',
      user: authResponse.user,
      token: authResponse.accessToken,
    });
  }

  function handleSignOut() {
    clearStoredAuth();
    setAuthState({ status: 'anonymous', user: null, token: null });
  }

  if (authState.status === 'loading') {
    return <SessionScreen />;
  }

  if (authState.status === 'error') {
    return (
      <SessionScreen
        error
        onRetry={() => setRestoreAttempt((attempt) => attempt + 1)}
        onUseAnotherAccount={handleSignOut}
      />
    );
  }

  const authenticated = authState.status === 'authenticated';

  return (
    <Routes>
      <Route
        path="/login"
        element={(
          <GuestOnly authenticated={authenticated}>
            <AuthPage key="login" mode="login" onAuthenticated={handleAuthenticated} />
          </GuestOnly>
        )}
      />
      <Route
        path="/signup"
        element={(
          <GuestOnly authenticated={authenticated}>
            <AuthPage key="signup" mode="signup" onAuthenticated={handleAuthenticated} />
          </GuestOnly>
        )}
      />
      <Route
        path="/app"
        element={(
          <RequireAuth authenticated={authenticated}>
            <AccountPage user={authState.user} onSignOut={handleSignOut} />
          </RequireAuth>
        )}
      />
      <Route path="/" element={<Navigate to={authenticated ? '/app' : '/login'} replace />} />
      <Route path="*" element={<Navigate to={authenticated ? '/app' : '/login'} replace />} />
    </Routes>
  );
}
