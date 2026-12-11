import { useState } from 'react';
import { createTask, createTaskFromPrompt, parseTaskPrompt } from './tasks.js';

const SAMPLE_PROMPTS = [
  'فردا ساعت ۴ امتحان دارم',
  'امروز ساعت ۱۸ پیاده‌روی در پارک',
  'پس‌فردا ۱۴:۳۰ جلسه فوری با تیم طراحی',
];

const PERSIAN_DIGITS = '۰۱۲۳۴۵۶۷۸۹';

const FULL_DATE_FORMATTER = new Intl.DateTimeFormat('fa-IR', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
});

function toPersianDigits(value) {
  return String(value).replace(/\d/g, (digit) => PERSIAN_DIGITS[Number(digit)]);
}

function formatDueDateLabel(dueDate) {
  if (!dueDate) return 'امروز';
  const [year, month, day] = String(dueDate).split('-').map(Number);
  if (!year || !month || !day) return String(dueDate);
  return FULL_DATE_FORMATTER.format(new Date(year, month - 1, day, 12, 0, 0, 0));
}

export default function PromptTaskComposer({ accessToken, onSessionRefresh, onTaskCreated }) {
  const [prompt, setPrompt] = useState('');
  const [preview, setPreview] = useState(null);
  const [busyMode, setBusyMode] = useState('');
  const [errorMessage, setErrorMessage] = useState('');
  const [createdBanner, setCreatedBanner] = useState('');

  async function handleDirectCreate(event) {
    event.preventDefault();
    if (busyMode) return;

    const trimmed = prompt.trim();
    if (!trimmed) {
      setErrorMessage('لطفاً متن درخواست را بنویسید، مثلاً: فردا ساعت ۴ امتحان دارم');
      return;
    }

    setBusyMode('create');
    setErrorMessage('');
    setCreatedBanner('');
    try {
      const created = await createTaskFromPrompt(accessToken, trimmed, { onSession: onSessionRefresh });
      onTaskCreated(created);
      setPrompt('');
      setPreview(null);
      setCreatedBanner(
        `کار «${created.title}» برای ${formatDueDateLabel(created.dueDate)}`
        + `${created.dueTime ? ` ساعت ${toPersianDigits(created.dueTime)}` : ''} ساخته شد.`,
      );
    } catch (error) {
      setErrorMessage(error.message || 'ساخت کار از روی پرامپت انجام نشد.');
    } finally {
      setBusyMode('');
    }
  }

  async function handlePreview() {
    if (busyMode) return;

    const trimmed = prompt.trim();
    if (!trimmed) {
      setErrorMessage('لطفاً ابتدا متن درخواست را وارد کنید.');
      return;
    }

    setBusyMode('preview');
    setErrorMessage('');
    setCreatedBanner('');
    try {
      const draft = await parseTaskPrompt(accessToken, trimmed, { onSession: onSessionRefresh });
      setPreview({
        title: draft.title ?? trimmed,
        description: draft.description ?? '',
        dueDate: draft.dueDate ?? '',
        dueTime: draft.dueTime ?? '',
        priority: draft.priority ?? 'medium',
        category: draft.category ?? 'work',
        schedule: draft.schedule ?? 'today',
        parserSource: draft.parserSource ?? 'rules',
      });
    } catch (error) {
      setErrorMessage(error.message || 'تحلیل متن پرامپت ناموفق بود.');
    } finally {
      setBusyMode('');
    }
  }

  async function handleConfirmPreview(event) {
    event.preventDefault();
    if (busyMode || !preview) return;

    const title = preview.title.trim();
    if (!title) {
      setErrorMessage('عنوان کار نمی‌تواند خالی باشد.');
      return;
    }

    setBusyMode('confirm');
    setErrorMessage('');
    try {
      const created = await createTask(
        accessToken,
        {
          title,
          description: preview.description.trim(),
          priority: preview.priority,
          category: preview.category,
          dueDate: preview.dueDate || undefined,
          dueTime: preview.dueTime || undefined,
          schedule: preview.schedule,
        },
        { onSession: onSessionRefresh },
      );
      onTaskCreated(created);
      setPrompt('');
      setPreview(null);
      setCreatedBanner(
        `کار «${created.title}» برای ${formatDueDateLabel(created.dueDate)}`
        + `${created.dueTime ? ` ساعت ${toPersianDigits(created.dueTime)}` : ''} ذخیره شد.`,
      );
    } catch (error) {
      setErrorMessage(error.message || 'ذخیره‌ی کار ناموفق بود.');
    } finally {
      setBusyMode('');
    }
  }

  return (
    <section className="dashboard-card prompt-composer-card" aria-labelledby="prompt-composer-title">
      <div className="prompt-composer-header">
        <div>
          <span className="section-kicker">دستیار سریع ثبت کار</span>
          <h2 id="prompt-composer-title">ساخت کار با پرامپت</h2>
        </div>
        <span className="prompt-composer-badge">تشخیص خودکار تاریخ، ساعت و اولویت</span>
      </div>

      <form className="prompt-composer-form" onSubmit={handleDirectCreate}>
        <label className="sr-only" htmlFor="prompt-task-input">متن دستور برای ساخت کار</label>
        <input
          id="prompt-task-input"
          aria-label="متن دستور برای ساخت کار"
          type="text"
          maxLength={1000}
          value={prompt}
          onChange={(event) => {
            setPrompt(event.target.value);
            setErrorMessage('');
          }}
          placeholder="مثلاً: فردا ساعت ۴ امتحان دارم"
          disabled={Boolean(busyMode)}
        />
        <div className="prompt-composer-actions">
          <button
            type="button"
            className="prompt-preview-button"
            disabled={Boolean(busyMode)}
            onClick={handlePreview}
          >
            {busyMode === 'preview' ? 'در حال تحلیل…' : 'پیش‌نمایش'}
          </button>
          <button
            type="submit"
            className="prompt-submit-button"
            disabled={Boolean(busyMode)}
          >
            {busyMode === 'create' ? 'در حال ثبت…' : 'ساخت کار با پرامپت'}
          </button>
        </div>
      </form>

      <div className="prompt-composer-samples" aria-label="نمونه پرامپت‌ها">
        <small>نمونه:</small>
        {SAMPLE_PROMPTS.map((sample) => (
          <button
            key={sample}
            type="button"
            className="prompt-sample-chip"
            disabled={Boolean(busyMode)}
            onClick={() => {
              setPrompt(sample);
              setErrorMessage('');
            }}
          >
            {sample}
          </button>
        ))}
      </div>

      {errorMessage && (
        <div className="form-notice form-notice-error" role="alert">
          {errorMessage}
        </div>
      )}

      {createdBanner && (
        <div className="prompt-success-notice" role="status" aria-live="polite">
          {createdBanner}
        </div>
      )}

      {preview && (
        <form className="prompt-preview-box" onSubmit={handleConfirmPreview} aria-label="پیش‌نمایش کار استخراج‌شده">
          <div className="prompt-preview-head">
            <strong>پیش‌نمایش و ویرایش قبل از ذخیره</strong>
            <span>{preview.parserSource === 'ai' ? 'تحلیل هوشمند AI' : 'تحلیلگر هوشمند متن'}</span>
          </div>

          <div className="prompt-preview-grid">
            <label>
              عنوان کار
              <input
                type="text"
                value={preview.title}
                onChange={(event) => setPreview((current) => ({ ...current, title: event.target.value }))}
              />
            </label>
            <label>
              تاریخ
              <input
                type="date"
                value={preview.dueDate}
                onChange={(event) => setPreview((current) => ({ ...current, dueDate: event.target.value }))}
              />
            </label>
            <label>
              ساعت
              <input
                type="time"
                value={preview.dueTime}
                onChange={(event) => setPreview((current) => ({ ...current, dueTime: event.target.value }))}
              />
            </label>
            <label>
              اولویت
              <select
                value={preview.priority}
                onChange={(event) => setPreview((current) => ({ ...current, priority: event.target.value }))}
              >
                <option value="high">زیاد</option>
                <option value="medium">متوسط</option>
                <option value="low">کم</option>
              </select>
            </label>
            <label>
              دسته‌بندی
              <select
                value={preview.category}
                onChange={(event) => setPreview((current) => ({ ...current, category: event.target.value }))}
              >
                <option value="work">کاری</option>
                <option value="personal">شخصی</option>
                <option value="health">سلامتی</option>
              </select>
            </label>
            <label>
              توضیح
              <input
                type="text"
                value={preview.description}
                onChange={(event) => setPreview((current) => ({ ...current, description: event.target.value }))}
              />
            </label>
          </div>

          <div className="prompt-preview-actions">
            <button
              type="button"
              className="modal-cancel-button"
              disabled={Boolean(busyMode)}
              onClick={() => setPreview(null)}
            >
              انصراف
            </button>
            <button
              type="submit"
              className="modal-submit-button"
              disabled={Boolean(busyMode)}
            >
              {busyMode === 'confirm' ? 'در حال ذخیره…' : 'تایید و ذخیره'}
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
