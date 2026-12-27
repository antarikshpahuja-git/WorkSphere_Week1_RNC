import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import {
  Eye,
  EyeOff,
  AlertCircle,
  ArrowRight,
  KanbanSquare,
  BarChart3,
  Layers,
  Loader2,
} from 'lucide-react';
import Logo from '../components/Logo';
import { useAuth } from '../context/AuthContext';
import { extractApiError } from '../services/api';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const { login, isAuthenticated, user } = useAuth();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [errors, setErrors] = useState({});
  const [touched, setTouched] = useState({});
  const [serverError, setServerError] = useState('');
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

  if (isAuthenticated && user?.dashboardPath) {
    return <Navigate to={user.dashboardPath} replace />;
  }

  const validate = (values) => {
    const next = {};
    if (!values.email.trim()) {
      next.email = 'Please enter your work email address.';
    } else if (!EMAIL_PATTERN.test(values.email.trim())) {
      next.email = 'Please enter a valid email address (e.g. name@company.com).';
    }

    if (!values.password) {
      next.password = 'Please enter your password.';
    }

    return next;
  };

  const handleBlur = (field) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    setErrors(validate({ email, password }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;

    const validationErrors = validate({ email, password });
    setTouched({ email: true, password: true });
    setErrors(validationErrors);
    setServerError('');

    if (Object.keys(validationErrors).length > 0) return;

    setSubmitting(true);
    try {
      const authenticatedUser = await login({ email, password });
      const requestedPath = location.state?.from?.pathname;
      const targetPath =
        requestedPath === '/kanban' ? '/kanban' : authenticatedUser.dashboardPath;
      navigate(targetPath, { replace: true });
    } catch (error) {
      const parsed = extractApiError(error);
      if (parsed.fieldErrors && Object.keys(parsed.fieldErrors).length > 0) {
        setErrors((prev) => ({ ...prev, ...parsed.fieldErrors }));
      }
      if (parsed.status === 401) {
        setServerError(parsed.message || 'Invalid email or password.');
      } else {
        setServerError(parsed.message || 'Unable to sign in right now. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 lg:grid lg:grid-cols-12 dark:bg-slate-950">
      {/* Left Branding Panel (desktop) */}
      <section className="relative hidden flex-col justify-between overflow-hidden bg-gradient-to-br from-indigo-950 via-indigo-900 to-slate-900 p-10 text-white lg:col-span-5 lg:flex xl:p-14">
        <div
          className="pointer-events-none absolute -top-24 -right-24 h-72 w-72 rounded-full bg-indigo-500/20 blur-3xl"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute -bottom-24 -left-24 h-72 w-72 rounded-full bg-violet-500/20 blur-3xl"
          aria-hidden="true"
        />

        <div className="relative z-10">
          <Logo variant="dark" size="lg" subtitle="Project & Task Management" />
        </div>

        <div className="relative z-10 my-10 space-y-8">
          <div className="space-y-4">
            <span className="inline-flex items-center rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-indigo-100 ring-1 ring-white/20">
              Project &amp; Team Management Platform
            </span>
            <h1 className="text-3xl leading-tight font-bold tracking-tight xl:text-4xl">
              Plan smarter. Align teams. Deliver every project on time.
            </h1>
            <p className="max-w-md text-sm leading-relaxed text-indigo-100/85">
              One cohesive workspace giving administrators, managers, and employees the
              focused dashboards and Kanban clarity they need.
            </p>
          </div>

          <ul className="space-y-3.5 text-sm text-indigo-100">
            <li className="flex items-center gap-3">
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-white/10 ring-1 ring-white/15">
                <Layers className="h-4 w-4 text-indigo-200" aria-hidden="true" />
              </span>
              <span>Role-oriented dashboards for Admin, Manager &amp; Employee</span>
            </li>
            <li className="flex items-center gap-3">
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-white/10 ring-1 ring-white/15">
                <KanbanSquare className="h-4 w-4 text-indigo-200" aria-hidden="true" />
              </span>
              <span>Visual three-column Kanban board with priority &amp; due dates</span>
            </li>
            <li className="flex items-center gap-3">
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-white/10 ring-1 ring-white/15">
                <BarChart3 className="h-4 w-4 text-indigo-200" aria-hidden="true" />
              </span>
              <span>Project progress, task tracking &amp; role-based access control</span>
            </li>
          </ul>

          {/* Platform Overview Card */}
          <div className="rounded-2xl border border-white/15 bg-white/10 p-5 backdrop-blur-sm">
            <p className="text-xs font-medium uppercase tracking-wider text-indigo-200">
              Platform Capabilities
            </p>
            <div className="mt-4 grid grid-cols-3 gap-4 divide-x divide-white/15">
              <div>
                <p className="text-lg font-bold">RBAC</p>
                <p className="mt-0.5 text-xs text-indigo-200">3 Workspace Roles</p>
              </div>
              <div className="pl-4">
                <p className="text-lg font-bold">Kanban</p>
                <p className="mt-0.5 text-xs text-indigo-200">3-Column Workflow</p>
              </div>
              <div className="pl-4">
                <p className="text-lg font-bold">JWT</p>
                <p className="mt-0.5 text-xs text-indigo-200">Verified Backend API</p>
              </div>
            </div>
          </div>
        </div>

        <p className="relative z-10 text-xs text-indigo-200/70">
          WorkSphere · Project &amp; Team Management Platform
        </p>
      </section>

      {/* Right Form Panel */}
      <main className="flex min-h-screen flex-col items-center justify-center px-4 py-10 sm:px-6 lg:col-span-7 lg:px-12">
        {/* Compact mobile brand header */}
        <div className="mb-8 flex justify-center lg:hidden">
          <Logo variant="light" size="lg" subtitle="Project & Task Management" />
        </div>

        <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8 dark:border-slate-800 dark:bg-slate-900">
          <div className="mb-6">
            <h2 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">Welcome back</h2>
            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Sign in with your work credentials to access your WorkSphere workspace.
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
            {/* Email Field */}
            <div>
              <label htmlFor="email" className="mb-1.5 block text-sm font-medium text-slate-700 dark:text-slate-300">
                Email Address
              </label>
              <input
                id="email"
                name="email"
                type="email"
                autoComplete="email"
                disabled={submitting}
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  if (serverError) setServerError('');
                  if (touched.email) {
                    setErrors(validate({ email: e.target.value, password }));
                  }
                }}
                onBlur={() => handleBlur('email')}
                placeholder="name@company.com"
                aria-invalid={Boolean(touched.email && errors.email)}
                aria-describedby={touched.email && errors.email ? 'email-error' : undefined}
                className={`block w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                  touched.email && errors.email
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500 dark:focus:ring-rose-500/20'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                }`}
              />
              {touched.email && errors.email && (
                <p id="email-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  {errors.email}
                </p>
              )}
            </div>

            {/* Password Field */}
            <div>
              <div className="mb-1.5 flex items-center justify-between gap-2">
                <label htmlFor="password" className="block text-sm font-medium text-slate-700 dark:text-slate-300">
                  Password
                </label>
                <Link
                  to="/forgot-password"
                  className="text-xs font-medium text-indigo-600 transition-colors hover:text-indigo-700 focus:underline focus:outline-none dark:text-indigo-400 dark:hover:text-indigo-300"
                >
                  Forgot Password?
                </Link>
              </div>
              <div className="relative">
                <input
                  id="password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  disabled={submitting}
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (serverError) setServerError('');
                    if (touched.password) {
                      setErrors(validate({ email, password: e.target.value }));
                    }
                  }}
                  onBlur={() => handleBlur('password')}
                  placeholder="Enter your password"
                  aria-invalid={Boolean(touched.password && errors.password)}
                  aria-describedby={touched.password && errors.password ? 'password-error' : undefined}
                  className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500 dark:bg-slate-800 dark:text-slate-100 dark:placeholder-slate-500 dark:disabled:bg-slate-800/40 dark:disabled:text-slate-500 ${
                    touched.password && errors.password
                      ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100 dark:border-rose-500 dark:focus:ring-rose-500/20'
                      : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100 dark:border-slate-700 dark:focus:ring-indigo-500/20'
                  }`}
                />
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none disabled:cursor-not-allowed dark:text-slate-500 dark:hover:text-slate-300 dark:focus:text-indigo-400"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {touched.password && errors.password && (
                <p id="password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  {errors.password}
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
                  <span>Signing in...</span>
                </>
              ) : (
                <>
                  <span>Sign In</span>
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </>
              )}
            </button>

            {submitting && slowWake && (
              <p className="text-center text-xs text-slate-500 dark:text-slate-400">
                Waking up the server — the first sign-in after idle may take up to a minute.
              </p>
            )}
          </form>

          <p className="mt-6 text-center text-xs text-slate-400 dark:text-slate-500">
            Secure access to your WorkSphere workspace.
          </p>
        </div>
      </main>
    </div>
  );
}
