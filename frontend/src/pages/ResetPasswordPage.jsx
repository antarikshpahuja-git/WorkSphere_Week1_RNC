import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  RefreshCw,
} from 'lucide-react';
import Logo from '../components/Logo';
import {
  extractApiError,
  resetPasswordApi,
  validateResetTokenApi,
} from '../services/api';
import {
  MIN_PASSWORD_LENGTH,
  classifyResetError,
  classifyTokenCheckError,
  clearSensitiveResetState,
  createResetTokenCheckCoordinator,
  extractTokenFromSearch,
  stripTokenFromUrl,
  validateResetPasswordForm,
} from '../utils/passwordResetValidation';

const TERMINAL_TOKEN_KINDS = new Set(['used', 'expired', 'invalid']);

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  // Capture token once in component memory before stripping it from the address bar.
  // In React 18 StrictMode, render initializers run before effects, so the URL param
  // is still intact for both initial render passes.
  const [token, setToken] = useState(() => extractTokenFromSearch(searchParams.toString()));

  const [tokenState, setTokenState] = useState(() => (
    token
      ? { status: 'checking', title: '', message: '', needsNewLink: false, retryable: false }
      : {
          status: 'invalid',
          title: 'Invalid reset link',
          message: 'This password reset link is missing its token or appears incomplete. Request a fresh link to continue.',
          needsNewLink: true,
          retryable: false,
        }
  ));
  const [checkAttempt, setCheckAttempt] = useState(0);
  const tokenCoordinatorRef = useRef(null);
  if (!tokenCoordinatorRef.current) {
    tokenCoordinatorRef.current = createResetTokenCheckCoordinator(validateResetTokenApi);
  }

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

  // Immediately strip the token query parameter from the browser address bar.
  useEffect(() => {
    if (typeof window === 'undefined' || !window.history?.replaceState) {
      return;
    }
    const cleanUrl = stripTokenFromUrl(window.location);
    if (cleanUrl) {
      window.history.replaceState(window.history.state, '', cleanUrl);
    }
  }, []);

  // Validate token with the backend before displaying the password form.
  useEffect(() => {
    if (resetComplete || !token || tokenState.status !== 'checking') {
      return undefined;
    }

    let active = true;
    tokenCoordinatorRef.current
      .validate(token)
      .then(() => {
        if (!active) return;
        setTokenState({
          status: 'valid',
          title: '',
          message: '',
          needsNewLink: false,
          retryable: false,
        });
      })
      .catch((err) => {
        if (!active) return;
        const parsed = extractApiError(err);
        const failure = classifyTokenCheckError(parsed.status, parsed.message);
        if (TERMINAL_TOKEN_KINDS.has(failure.status)) {
          const cleared = clearSensitiveResetState();
          setToken(cleared.token);
          setNewPassword(cleared.newPassword);
          setConfirmPassword(cleared.confirmPassword);
          setShowNewPassword(cleared.showNewPassword);
          setShowConfirmPassword(cleared.showConfirmPassword);
          tokenCoordinatorRef.current.reset();
        }
        setTokenState(failure);
      });

    return () => {
      active = false;
    };
  }, [token, tokenState.status, checkAttempt, resetComplete]);

  useEffect(() => {
    const busy = submitting || tokenState.status === 'checking';
    if (!busy) {
      setSlowWake(false);
      return undefined;
    }
    const timer = setTimeout(() => setSlowWake(true), 4000);
    return () => clearTimeout(timer);
  }, [submitting, tokenState.status]);

  const clearSensitiveState = () => {
    const cleared = clearSensitiveResetState();
    setToken(cleared.token);
    setNewPassword(cleared.newPassword);
    setConfirmPassword(cleared.confirmPassword);
    setShowNewPassword(cleared.showNewPassword);
    setShowConfirmPassword(cleared.showConfirmPassword);
    tokenCoordinatorRef.current.reset();
  };

  const handleRetryValidation = () => {
    tokenCoordinatorRef.current.reset();
    setTokenState({
      status: 'checking',
      title: '',
      message: '',
      needsNewLink: false,
      retryable: false,
    });
    setCheckAttempt((prev) => prev + 1);
  };

  const validateCurrent = (overrides = {}) =>
    validateResetPasswordForm({
      token,
      newPassword,
      confirmPassword,
      ...overrides,
    });

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting || tokenState.status !== 'valid') return;

    const validationErrors = validateCurrent();
    setTouched({ newPassword: true, confirmPassword: true });
    setErrors(validationErrors);
    setServerError(null);

    if (Object.keys(validationErrors).length > 0) return;

    setSubmitting(true);
    try {
      await resetPasswordApi({ token, newPassword });
      clearSensitiveState();
      setErrors({});
      setTouched({});
      setResetComplete(true);
    } catch (err) {
      const parsed = extractApiError(err);
      if (parsed.fieldErrors?.newPassword) {
        setErrors((prev) => ({ ...prev, newPassword: parsed.fieldErrors.newPassword }));
      }
      const classified = classifyResetError(parsed.status, parsed.message);
      if (TERMINAL_TOKEN_KINDS.has(classified.kind)) {
        clearSensitiveState();
        setTokenState(classifyTokenCheckError(parsed.status, parsed.message));
        return;
      }
      setServerError(classified);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 py-10 sm:px-6 dark:bg-slate-950">
      <div className="mb-8 flex justify-center">
        <Logo variant="light" size="lg" subtitle="Project & Task Management" />
      </div>

      <main className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8 dark:border-slate-800 dark:bg-slate-900">
        {resetComplete ? (
          <div className="text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-600 ring-1 ring-emerald-200 dark:bg-emerald-500/15 dark:text-emerald-400 dark:ring-emerald-500/30">
              <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
              Password updated
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
              Your password has been reset successfully. For your security, any existing sessions have been signed out.
            </p>
            <div className="mt-6">
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none dark:focus:ring-offset-slate-900"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
            </div>
          </div>
        ) : tokenState.status === 'checking' ? (
          <div className="text-center" role="status" aria-live="polite">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600 ring-1 ring-indigo-100 dark:bg-indigo-500/15 dark:text-indigo-400 dark:ring-indigo-500/30">
              <Loader2 className="h-6 w-6 animate-spin" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
              Verifying reset link...
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-400">
              Please wait a moment while we confirm your password reset link is still valid.
            </p>
            {slowWake && (
              <p className="mt-4 text-xs text-slate-500 dark:text-slate-400">
                Waking up the server — the first request after idle may take up to a minute.
              </p>
            )}
          </div>
        ) : tokenState.status !== 'valid' ? (
          <div className="text-center" role="alert">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-rose-50 text-rose-600 ring-1 ring-rose-200 dark:bg-rose-500/15 dark:text-rose-400 dark:ring-rose-500/30">
              <AlertCircle className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
              {tokenState.title}
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-400">
              {tokenState.message}
            </p>
            <div className="mt-6 flex flex-col gap-2.5">
              {tokenState.retryable && token && (
                <button
                  type="button"
                  onClick={handleRetryValidation}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
                >
                  <RefreshCw className="h-4 w-4" aria-hidden="true" />
                  <span>Try Again</span>
                </button>
              )}
              {tokenState.needsNewLink && (
                <Link
                  to="/forgot-password"
                  className="inline-flex w-full items-center justify-center rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
                >
                  Request New Reset Link
                </Link>
              )}
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
            </div>
          </div>
        ) : (
          <>
            <div className="mb-6">
              <div className="mb-4 flex h-11 w-11 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600 ring-1 ring-indigo-100 dark:bg-indigo-500/15 dark:text-indigo-400 dark:ring-indigo-500/30">
                <KeyRound className="h-5 w-5" aria-hidden="true" />
              </div>
              <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
                Set a new password
              </h1>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Choose a strong password with at least {MIN_PASSWORD_LENGTH} characters.
              </p>
            </div>

            {serverError && (
              <div
                role="alert"
                className="mb-5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
              >
                <div className="flex items-start gap-2.5">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{serverError.message}</span>
                </div>
                {serverError.needsNewLink && (
                  <Link
                    to="/forgot-password"
                    className="mt-2 inline-block text-xs font-semibold text-rose-800 underline hover:text-rose-900 dark:text-rose-300 dark:hover:text-rose-200"
                  >
                    Request a new password reset link
                  </Link>
                )}
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate className="space-y-5">
              {/* New Password */}
              <div>
                <label htmlFor="new-password" className="mb-1.5 block text-sm font-medium text-slate-700 dark:text-slate-300">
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
                    className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                      touched.newPassword && errors.newPassword
                        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500 dark:focus:ring-rose-500/20'
                        : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                    }`}
                  />
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none disabled:cursor-not-allowed dark:text-slate-500 dark:hover:text-slate-300 dark:focus:text-indigo-400"
                    aria-label={showNewPassword ? 'Hide new password' : 'Show new password'}
                  >
                    {showNewPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {touched.newPassword && errors.newPassword && (
                  <p id="new-password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    {errors.newPassword}
                  </p>
                )}
              </div>

              {/* Confirm Password */}
              <div>
                <label htmlFor="confirm-password" className="mb-1.5 block text-sm font-medium text-slate-700 dark:text-slate-300">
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
                    className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                      touched.confirmPassword && errors.confirmPassword
                        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500 dark:focus:ring-rose-500/20'
                        : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                    }`}
                  />
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none disabled:cursor-not-allowed dark:text-slate-500 dark:hover:text-slate-300 dark:focus:text-indigo-400"
                    aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'}
                  >
                    {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {touched.confirmPassword && errors.confirmPassword && (
                  <p id="confirm-password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    {errors.confirmPassword}
                  </p>
                )}
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-indigo-400 dark:focus:ring-offset-slate-900"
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
                <p className="text-center text-xs text-slate-500 dark:text-slate-400">
                  Waking up the server — the first request after idle may take up to a minute.
                </p>
              )}
            </form>

            <div className="mt-6 text-center">
              <Link
                to="/login"
                className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 transition-colors hover:text-indigo-700 dark:text-indigo-400 dark:hover:text-indigo-300"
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
