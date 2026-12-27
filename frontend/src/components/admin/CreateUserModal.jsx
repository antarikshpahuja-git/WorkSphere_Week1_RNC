import { useEffect, useState } from 'react';
import { X, AlertCircle, Eye, EyeOff, Loader2 } from 'lucide-react';
import { createAdminUser, extractApiError } from '../../services/api';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const INITIAL_FORM = {
  fullName: '',
  email: '',
  password: '',
  role: 'EMPLOYEE',
  jobTitle: '',
};

export default function CreateUserModal({ isOpen, onClose, onCreated }) {
  const [form, setForm] = useState(INITIAL_FORM);
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (isOpen) {
      setForm(INITIAL_FORM);
      setShowPassword(false);
      setFieldErrors({});
      setSubmitError('');
      setSubmitting(false);
    }
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !submitting) onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isOpen, submitting, onClose]);

  if (!isOpen) return null;

  const updateField = (key, value) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    if (fieldErrors[key]) {
      setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
    }
    if (submitError) setSubmitError('');
  };

  const validateClient = () => {
    const errors = {};
    const trimmedName = form.fullName.trim();
    const trimmedEmail = form.email.trim();
    const trimmedTitle = form.jobTitle.trim();

    if (!trimmedName) {
      errors.fullName = 'Full name is required.';
    } else if (trimmedName.length > 120) {
      errors.fullName = 'Full name must be 120 characters or fewer.';
    }

    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      errors.email = 'Please provide a valid email address.';
    } else if (trimmedEmail.length > 180) {
      errors.email = 'Email must be 180 characters or fewer.';
    }

    if (!form.password) {
      errors.password = 'Password is required.';
    } else if (form.password.length < 12 || form.password.length > 200) {
      errors.password = 'Password must be between 12 and 200 characters.';
    }

    if (!['ADMIN', 'MANAGER', 'EMPLOYEE'].includes(form.role)) {
      errors.role = 'Role is required (ADMIN, MANAGER, or EMPLOYEE).';
    }

    if (trimmedTitle.length > 100) {
      errors.jobTitle = 'Job title must be 100 characters or fewer.';
    }

    return errors;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;

    const clientErrors = validateClient();
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    try {
      const payload = {
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        password: form.password,
        role: form.role,
        jobTitle: form.jobTitle.trim() || null,
      };
      const created = await createAdminUser(payload);
      setForm(INITIAL_FORM);
      onCreated(created);
      onClose();
    } catch (error) {
      const parsed = extractApiError(error);
      setSubmitError(parsed.message);
      if (Object.keys(parsed.fieldErrors).length > 0) {
        setFieldErrors(parsed.fieldErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="create-user-title"
    >
      <div
        className="fixed inset-0 bg-slate-900/50 backdrop-blur-[1px] dark:bg-black/70"
        onClick={() => !submitting && onClose()}
        aria-hidden="true"
      />

      <div className="relative z-10 w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl dark:border-slate-800 dark:bg-slate-900">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4 dark:border-slate-800">
          <div>
            <h2 id="create-user-title" className="text-lg font-semibold text-slate-900 dark:text-slate-100">
              Create User Account
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Provision a new user account via POST /api/admin/users
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50 dark:text-slate-500 dark:hover:bg-slate-800 dark:hover:text-slate-300"
            aria-label="Close create user dialog"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-4 px-6 py-5">
          {submitError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <div>
            <label htmlFor="new-user-name" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Full Name <span className="text-rose-500">*</span>
            </label>
            <input
              id="new-user-name"
              type="text"
              value={form.fullName}
              onChange={(e) => updateField('fullName', e.target.value)}
              disabled={submitting}
              maxLength={120}
              placeholder="e.g. Neha Verma"
              className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.fullName
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.fullName && (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.fullName}</p>
            )}
          </div>

          <div>
            <label htmlFor="new-user-email" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Work Email <span className="text-rose-500">*</span>
            </label>
            <input
              id="new-user-email"
              type="email"
              value={form.email}
              onChange={(e) => updateField('email', e.target.value)}
              disabled={submitting}
              maxLength={180}
              placeholder="name@company.com"
              className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                fieldErrors.email
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
              }`}
            />
            {fieldErrors.email && (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.email}</p>
            )}
          </div>

          <div>
            <label htmlFor="new-user-password" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
              Initial Password <span className="text-rose-500">*</span>
            </label>
            <div className="relative">
              <input
                id="new-user-password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="new-password"
                value={form.password}
                onChange={(e) => updateField('password', e.target.value)}
                disabled={submitting}
                maxLength={200}
                placeholder="Minimum 12 characters"
                className={`block w-full rounded-lg border bg-white py-2 pr-10 pl-3 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.password
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                disabled={submitting}
                className="absolute inset-y-0 right-0 flex w-9 items-center justify-center text-slate-400 hover:text-slate-600 dark:text-slate-500 dark:hover:text-slate-300"
                aria-label={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            {fieldErrors.password ? (
              <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.password}</p>
            ) : (
              <p className="mt-1 text-[11px] text-slate-400 dark:text-slate-500">
                12–200 characters. Stored hashed with BCrypt on the backend.
              </p>
            )}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="new-user-role" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Role <span className="text-rose-500">*</span>
              </label>
              <select
                id="new-user-role"
                value={form.role}
                onChange={(e) => updateField('role', e.target.value)}
                disabled={submitting}
                className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.role
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              >
                <option value="EMPLOYEE">Employee</option>
                <option value="MANAGER">Manager</option>
                <option value="ADMIN">Admin</option>
              </select>
              {fieldErrors.role && (
                <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.role}</p>
              )}
            </div>

            <div>
              <label htmlFor="new-user-title" className="mb-1 block text-xs font-semibold text-slate-700 dark:text-slate-200">
                Job Title <span className="font-normal text-slate-400 dark:text-slate-500">(optional)</span>
              </label>
              <input
                id="new-user-title"
                type="text"
                value={form.jobTitle}
                onChange={(e) => updateField('jobTitle', e.target.value)}
                disabled={submitting}
                maxLength={100}
                placeholder="e.g. Backend Engineer"
                className={`block w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 placeholder-slate-400 focus:ring-2 focus:outline-none disabled:bg-slate-50 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  fieldErrors.jobTitle
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500/60 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              />
              {fieldErrors.jobTitle && (
                <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">{fieldErrors.jobTitle}</p>
              )}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4 dark:border-slate-800">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700 disabled:cursor-not-allowed disabled:bg-indigo-400 dark:disabled:bg-indigo-500/30 dark:disabled:text-slate-400"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              <span>{submitting ? 'Creating...' : 'Create User'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
