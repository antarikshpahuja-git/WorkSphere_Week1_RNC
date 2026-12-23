import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Eye,
  EyeOff,
  AlertCircle,
  Info,
  Shield,
  Users,
  CheckCircle2,
  ArrowRight,
  KanbanSquare,
  BarChart3,
  Layers,
} from 'lucide-react';
import Logo from '../components/Logo';
import { useAuth } from '../context/AuthContext';
import { ROLE_PROFILES } from '../data/mockData';

const ROLE_OPTIONS = [
  {
    key: 'ADMIN',
    label: 'Admin',
    hint: 'Users, roles & org overview',
    icon: Shield,
  },
  {
    key: 'MANAGER',
    label: 'Manager',
    hint: 'Projects & team performance',
    icon: Users,
  },
  {
    key: 'EMPLOYEE',
    label: 'Employee',
    hint: 'My tasks & deadlines',
    icon: CheckCircle2,
  },
];

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginPage() {
  const navigate = useNavigate();
  const { login } = useAuth();

  const [email, setEmail] = useState(ROLE_PROFILES.MANAGER.email);
  const [password, setPassword] = useState('demo1234');
  const [selectedRole, setSelectedRole] = useState('MANAGER');
  const [showPassword, setShowPassword] = useState(false);
  const [errors, setErrors] = useState({});
  const [touched, setTouched] = useState({});

  const validate = (values) => {
    const next = {};
    if (!values.email.trim()) {
      next.email = 'Please enter your work email address.';
    } else if (!EMAIL_PATTERN.test(values.email.trim())) {
      next.email = 'Please enter a valid email address (e.g. name@company.com).';
    }

    if (!values.password) {
      next.password = 'Please enter your password.';
    } else if (values.password.length < 6) {
      next.password = 'Password must be at least 6 characters long.';
    }

    return next;
  };

  const handleRoleChange = (roleKey) => {
    setSelectedRole(roleKey);
    setEmail(ROLE_PROFILES[roleKey].email);
    if (touched.email) {
      setErrors((prev) => ({ ...prev, email: undefined }));
    }
  };

  const handleBlur = (field) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    setErrors(validate({ email, password }));
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    const validationErrors = validate({ email, password });
    setTouched({ email: true, password: true });
    setErrors(validationErrors);

    if (Object.keys(validationErrors).length > 0) return;

    const sessionUser = login({ email, role: selectedRole });
    navigate(sessionUser.dashboardPath, { replace: true });
  };

  return (
    <div className="min-h-screen bg-slate-50 lg:grid lg:grid-cols-12">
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
              Week 1 Interactive Prototype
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
              <span>Real-time project health, team workload &amp; activity tracking</span>
            </li>
          </ul>

          {/* Mini Workspace Snapshot Card */}
          <div className="rounded-2xl border border-white/15 bg-white/10 p-5 backdrop-blur-sm">
            <p className="text-xs font-medium uppercase tracking-wider text-indigo-200">
              Sample Workspace Snapshot
            </p>
            <div className="mt-4 grid grid-cols-3 gap-4 divide-x divide-white/15">
              <div>
                <p className="text-2xl font-bold">12</p>
                <p className="mt-0.5 text-xs text-indigo-200">Active Projects</p>
              </div>
              <div className="pl-4">
                <p className="text-2xl font-bold">48</p>
                <p className="mt-0.5 text-xs text-indigo-200">Team Members</p>
              </div>
              <div className="pl-4">
                <p className="text-2xl font-bold">94%</p>
                <p className="mt-0.5 text-xs text-indigo-200">On-Time Rate</p>
              </div>
            </div>
          </div>
        </div>

        <p className="relative z-10 text-xs text-indigo-200/70">
          WorkSphere · Full-Stack Development Internship (Week 1)
        </p>
      </section>

      {/* Right Form Panel */}
      <main className="flex min-h-screen flex-col items-center justify-center px-4 py-10 sm:px-6 lg:col-span-7 lg:px-12">
        {/* Compact mobile brand header */}
        <div className="mb-8 flex justify-center lg:hidden">
          <Logo variant="light" size="lg" subtitle="Project & Task Management" />
        </div>

        <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
          <div className="mb-6">
            <h2 className="text-2xl font-bold tracking-tight text-slate-900">Welcome back</h2>
            <p className="mt-1 text-sm text-slate-500">
              Sign in to explore your WorkSphere role dashboard.
            </p>
          </div>

          {/* Prototype disclaimer banner */}
          <div
            role="note"
            className="mb-6 flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 p-3.5 text-xs leading-relaxed text-amber-800"
          >
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
            <div>
              <span className="font-semibold">Simulated Prototype Login:</span> Authentication is
              client-side only for the Week 1 demo. No real passwords or server tokens are
              verified or stored.
            </div>
          </div>

          <form onSubmit={handleSubmit} noValidate className="space-y-5">
            {/* Email Field */}
            <div>
              <label htmlFor="email" className="mb-1.5 block text-sm font-medium text-slate-700">
                Email Address
              </label>
              <input
                id="email"
                name="email"
                type="email"
                autoComplete="email"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  if (touched.email) {
                    setErrors(validate({ email: e.target.value, password }));
                  }
                }}
                onBlur={() => handleBlur('email')}
                placeholder="name@company.com"
                aria-invalid={Boolean(touched.email && errors.email)}
                aria-describedby={touched.email && errors.email ? 'email-error' : undefined}
                className={`block w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none ${
                  touched.email && errors.email
                    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                    : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                }`}
              />
              {touched.email && errors.email && (
                <p id="email-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  {errors.email}
                </p>
              )}
            </div>

            {/* Password Field */}
            <div>
              <label htmlFor="password" className="mb-1.5 block text-sm font-medium text-slate-700">
                Password
              </label>
              <div className="relative">
                <input
                  id="password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (touched.password) {
                      setErrors(validate({ email, password: e.target.value }));
                    }
                  }}
                  onBlur={() => handleBlur('password')}
                  placeholder="Enter at least 6 characters"
                  aria-invalid={Boolean(touched.password && errors.password)}
                  aria-describedby={touched.password && errors.password ? 'password-error' : undefined}
                  className={`block w-full rounded-lg border bg-white py-2.5 pr-11 pl-3.5 text-sm text-slate-900 placeholder-slate-400 transition-colors focus:ring-2 focus:outline-none ${
                    touched.password && errors.password
                      ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100'
                      : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100'
                  }`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-400 hover:text-slate-600 focus:text-indigo-600 focus:outline-none"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {touched.password && errors.password && (
                <p id="password-error" className="mt-1.5 flex items-center gap-1.5 text-xs font-medium text-rose-600">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  {errors.password}
                </p>
              )}
            </div>

            {/* Simulated Workspace Role Selector */}
            <fieldset>
              <legend className="mb-2 block text-sm font-medium text-slate-700">
                Select Workspace Role <span className="font-normal text-slate-400">(Demo)</span>
              </legend>
              <div className="grid grid-cols-3 gap-2">
                {ROLE_OPTIONS.map((option) => {
                  const Icon = option.icon;
                  const active = selectedRole === option.key;
                  return (
                    <button
                      key={option.key}
                      type="button"
                      onClick={() => handleRoleChange(option.key)}
                      aria-pressed={active}
                      className={`flex flex-col items-center gap-1 rounded-xl border p-2.5 text-center transition-colors ${
                        active
                          ? 'border-indigo-600 bg-indigo-50 text-indigo-700 ring-1 ring-indigo-600'
                          : 'border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50'
                      }`}
                    >
                      <Icon className={`h-4 w-4 ${active ? 'text-indigo-600' : 'text-slate-400'}`} aria-hidden="true" />
                      <span className="text-xs font-semibold">{option.label}</span>
                    </button>
                  );
                })}
              </div>
              <p className="mt-1.5 text-xs text-slate-500">
                {ROLE_OPTIONS.find((o) => o.key === selectedRole)?.hint}
              </p>
            </fieldset>

            <button
              type="submit"
              className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 focus:outline-none"
            >
              <span>Sign In as {ROLE_PROFILES[selectedRole].roleLabel}</span>
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </button>
          </form>

          <p className="mt-6 text-center text-xs text-slate-400">
            Production Spring Security + JWT authentication is planned for post-Week 1 phases.
          </p>
        </div>
      </main>
    </div>
  );
}
