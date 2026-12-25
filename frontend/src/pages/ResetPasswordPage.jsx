import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
} from 'lucide-react';
import Logo from '../components/Logo';
import { extractApiError, resetPasswordApi } from '../services/api';
import {
  MIN_PASSWORD_LENGTH,
  classifyResetError,
  validateResetPasswordForm,
} from '../utils/passwordResetValidation';

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  // Capture token in state on mount so it stays available across React StrictMode double-mounts
  const [token] = useState(() => (searchParams.get('token') || '').trim());

  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [errors, setErrors] = useState({});
  const [touched, setTouched] = useState({});
  const [serverError, setServerError] = useState(null);
  const [resetComplete, setResetComplete] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [slowWake, setSlowWake] = useState(false);

  useEffect(() => {
    if (!submitting) {
      setSlowWake(false);
      return undefined;
    }
    const timer = setTimeout(() => setSlowWake(true), 4000);
    return () => clearTimeout(timer);
  }, [submitting]);

  const validateCurrent = (overrides = {}) =>
    validateResetPasswordForm({
      token,
      newPassword,
      confirmPassword,
      ...overrides,
    });

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;

    const validationErrors = validateCurrent();
    setTouched({ newPassword: true, confirmPassword: true });
    setErrors(validationErrors);
    setServerError(null);

    if (Object.keys(validationErrors).length > 0) return;

    setSubmitting(true);
    try {
      await resetPasswordApi({ token, newPassword });
      setNewPassword('');
      setConfirmPassword('');
      setResetComplete(true);
    } catch (err) {
      const parsed = extractApiError(err);
      if (parsed.fieldErrors?.newPassword) {
        setErrors((prev) => ({ ...prev, newPassword: parsed.fieldErrors.newPassword }));
      }
      setServerError(classifyResetError(parsed.status, parsed.message));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 py-10 sm:px-6">
      <div className="mb-8 flex justify-center">
        <Logo variant="light" size="lg" subtitle="Project & Task Management" />
      </div>

      <main className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        {resetComplete ? (
          <div className="text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-600 ring-1 ring-emerald-200">
              <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
              Password updated
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600">
              Your password has been reset successfully. For your security, any existing sessions have been signed out.
            </p>
            <div className="mt-6">
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
            </div>
          </div>
        ) : !token ? (
          <div className="text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-rose-50 text-rose-600 ring-1 ring-rose-200">
              <AlertCircle className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
              Invalid reset link
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600">
              This password reset link is missing its token or appears incomplete. Request a fresh link to continue.
            </p>
            <div className="mt-6 flex flex-col gap-2.5">
              <Link
                to="/forgot-password"
                className="inline-flex w-full items-center justify-center rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
              >
                Request New Reset Link
              </Link>
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
            </div>
          </div>
        ) : (
          <>
            <div className="mb-6">
              <div className="mb-4 flex h-11 w-11 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600 ring-1 ring-indigo-100">
                <KeyRound className="h-5 w-5" aria-hidden="true" />
              </div>
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Set a new password
              </h1>
              <p className="mt-1 text-sm text-slate-500">
                Choose a strong password with at least {MIN_PASSWORD_LENGTH} characters.
              </p>
            </div>

            {serverError && (
              <div
                role="alert"
                className="mb-5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm text-rose-700"
              >
                <div className="flex items-start gap-2.5">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{serverError.message}</span>
                </div>
                {serverError.needsNewLink && (
                  <Link
                    to="/forgot-password"
                    className="mt-2 inline-block text-xs font-semibold text-rose-800 underline hover:text-rose-900"
                  >
                    Request a new password reset link
                  </Link>
                )}
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate className="space-y-5">
              {/* New Password */}
              <div>
                <label htmlFor="new-password" className="mb-1.5 block text-sm font-medium text-slate-700">
                  New Password
                </label>
                <div className="relative">
                  <input
                    id="new-password"
                    name="newPassword"
                    type={showNewPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    disabled={submitting}
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      if (serverError) setServerError(null);
                      if (touched.newPassword || touched.confirmPassword) {
                        setErrors(validateCurrent({ newPassword: e.target.value }));
                      }
                    }}
                    onBlur={() => {
                      setTouched((prev) => ({ ...prev, newPassword: true }));
                      setErrors(validateCurrent());
                    }}
                    placeholder={`Minimum ${MIN_PASSWORD_LENGTH} characters`}
                    aria-invalid={Boolean(touched.newPassword && errors.newPassword)}
                    aria-describedby={touched.newPassword && errors.newPassword ? 'new-password-error' : undefined}
                    className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 ${
                      touched.newPassword && errors.newPassword
                        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                        : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                    }`}
                  />
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none disabled:cursor-not-allowed"
                    aria-label={showNewPassword ? 'Hide new password' : 'Show new password'}
                  >
                    {showNewPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {touched.newPassword && errors.newPassword && (
                  <p id="new-password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    {errors.newPassword}
                  </p>
                )}
              </div>

              {/* Confirm Password */}
              <div>
                <label htmlFor="confirm-password" className="mb-1.5 block text-sm font-medium text-slate-700">
                  Confirm Password
                </label>
                <div className="relative">
                  <input
                    id="confirm-password"
                    name="confirmPassword"
                    type={showConfirmPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    disabled={submitting}
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      if (serverError) setServerError(null);
                      if (touched.confirmPassword) {
                        setErrors(validateCurrent({ confirmPassword: e.target.value }));
                      }
                    }}
                    onBlur={() => {
                      setTouched((prev) => ({ ...prev, confirmPassword: true }));
                      setErrors(validateCurrent());
                    }}
                    placeholder="Re-enter your new password"
                    aria-invalid={Boolean(touched.confirmPassword && errors.confirmPassword)}
                    aria-describedby={touched.confirmPassword && errors.confirmPassword ? 'confirm-password-error' : undefined}
                    className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 ${
                      touched.confirmPassword && errors.confirmPassword
                        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                        : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                    }`}
                  />
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none disabled:cursor-not-allowed"
                    aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                  >
                    {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {touched.confirmPassword && errors.confirmPassword && (
                  <p id="confirm-password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    {errors.confirmPassword}
                  </p>
                )}
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-indigo-400"
              >
                {submitting ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    <span>Updating password...</span>
                  </>
                ) : (
                  <span>Reset Password</span>
                )}
              </button>

              {submitting && slowWake && (
                <p className="text-center text-xs text-slate-500">
                  Waking up the server — the first request after idle may take up to a minute.
                </p>
              )}
            </form>

            <div className="mt-6 text-center">
              <Link
                to="/login"
                className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 transition-colors hover:text-indigo-700"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
            </div>
          </>
        )}
      </main>
    </div>
  );
}
