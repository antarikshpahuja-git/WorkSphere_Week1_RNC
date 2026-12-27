import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Loader2,
  Mail,
  Send,
} from 'lucide-react';
import Logo from '../components/Logo';
import { extractApiError, forgotPasswordApi } from '../services/api';
import { validateForgotPasswordEmail } from '../utils/passwordResetValidation';

const DEFAULT_SUCCESS_MESSAGE =
  'If an account with that email exists, password reset instructions have been sent.';

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [error, setError] = useState('');
  const [touched, setTouched] = useState(false);
  const [serverError, setServerError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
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

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;

    const validationError = validateForgotPasswordEmail(email);
    setTouched(true);
    setError(validationError);
    setServerError('');

    if (validationError) return;

    setSubmitting(true);
    try {
      const data = await forgotPasswordApi(email);
      setSuccessMessage(data?.message || DEFAULT_SUCCESS_MESSAGE);
    } catch (err) {
      const parsed = extractApiError(err);
      if (parsed.fieldErrors?.email) {
        setError(parsed.fieldErrors.email);
      }
      setServerError(parsed.message || 'Unable to process your request right now. Please try again.');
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
        {successMessage ? (
          <div className="text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-600 ring-1 ring-emerald-200 dark:bg-emerald-500/15 dark:text-emerald-400 dark:ring-emerald-500/30">
              <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
              Check your email
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-300">
              {successMessage}
            </p>
            <p className="mt-3 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
              Reset links expire after 15 minutes and can only be used once.
            </p>

            <div className="mt-6 flex flex-col gap-2.5">
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none dark:focus:ring-offset-slate-900"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>Back to Sign In</span>
              </Link>
              <button
                type="button"
                onClick={() => {
                  setSuccessMessage('');
                  setEmail('');
                  setTouched(false);
                  setError('');
                }}
                className="inline-flex w-full items-center justify-center rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
              >
                Use a different email
              </button>
            </div>
          </div>
        ) : (
          <>
            <div className="mb-6">
              <div className="mb-4 flex h-11 w-11 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600 ring-1 ring-indigo-100 dark:bg-indigo-500/15 dark:text-indigo-400 dark:ring-indigo-500/30">
                <Mail className="h-5 w-5" aria-hidden="true" />
              </div>
              <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
                Forgot your password?
              </h1>
              <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                Enter your registered work email and we&apos;ll send you a secure reset link if an account exists.
              </p>
            </div>

            {serverError && (
              <div
                role="alert"
                className="mb-5 flex items-start gap-2.5 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm text-rose-700 dark:border-rose-500/30 dark:bg-rose-500/15 dark:text-rose-300"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{serverError}</span>
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate className="space-y-5">
              <div>
                <label htmlFor="forgot-email" className="mb-1.5 block text-sm font-medium text-slate-700 dark:text-slate-300">
                  Email Address
                </label>
                <input
                  id="forgot-email"
                  name="email"
                  type="email"
                  autoComplete="email"
                  disabled={submitting}
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    if (serverError) setServerError('');
                    if (touched) setError(validateForgotPasswordEmail(e.target.value));
                  }}
                  onBlur={() => {
                    setTouched(true);
                    setError(validateForgotPasswordEmail(email));
                  }}
                  placeholder="name@company.com"
                  aria-invalid={Boolean(touched && error)}
                  aria-describedby={touched && error ? 'forgot-email-error' : undefined}
                  className={`block w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                    touched && error
                      ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500 dark:focus:ring-rose-500/20'
                      : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                  }`}
                />
                {touched && error && (
                  <p id="forgot-email-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                    {error}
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
                    <span>Sending link...</span>
                  </>
                ) : (
                  <>
                    <span>Send Reset Link</span>
                    <Send className="h-4 w-4" aria-hidden="true" />
                  </>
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
