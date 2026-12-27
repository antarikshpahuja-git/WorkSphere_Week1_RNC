import { Component } from 'react';
import { AlertTriangle, RefreshCw, LogIn } from 'lucide-react';
import Logo from './Logo';

/**
 * Top-level React ErrorBoundary preventing blank screens on unexpected UI crashes.
 * Intentionally hides internal error details and stack traces from users.
 */
export default class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false };
  }

  static getDerivedStateFromError() {
    return { hasError: true };
  }

  componentDidCatch() {
    // Error details intentionally withheld from rendered UI; avoid leaking internal traces.
  }

  handleReload = () => {
    window.location.reload();
  };

  handleGoToLogin = () => {
    this.setState({ hasError: false });
    window.location.assign('/login');
  };

  render() {
    if (!this.state.hasError) {
      return this.props.children;
    }

    return (
      <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 py-12 dark:bg-slate-950">
        <div className="mb-8">
          <Logo variant="light" size="lg" subtitle="Project & Task Management" />
        </div>

        <div
          role="alert"
          className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm dark:border-slate-800 dark:bg-slate-900"
        >
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-amber-50 text-amber-600 ring-1 ring-amber-200 dark:bg-amber-500/15 dark:text-amber-400 dark:ring-amber-500/30">
            <AlertTriangle className="h-6 w-6" aria-hidden="true" />
          </div>

          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
            Something went wrong
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-slate-500 dark:text-slate-400">
            WorkSphere encountered an unexpected display error. Your saved work on the
            server is safe. Reload the page to continue.
          </p>

          <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
            <button
              type="button"
              onClick={this.handleReload}
              className="inline-flex items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
            >
              <RefreshCw className="h-4 w-4" aria-hidden="true" />
              <span>Reload Page</span>
            </button>
            <button
              type="button"
              onClick={this.handleGoToLogin}
              className="inline-flex items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
              <LogIn className="h-4 w-4" aria-hidden="true" />
              <span>Go to Sign In</span>
            </button>
          </div>
        </div>
      </div>
    );
  }
}
