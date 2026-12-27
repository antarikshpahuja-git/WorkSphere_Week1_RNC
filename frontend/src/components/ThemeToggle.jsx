import { Loader2, Moon, Sun } from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

/**
 * Compact icon-only LIGHT / DARK theme toggle button.
 * - Shows Sun when LIGHT mode is active (clicking switches to DARK).
 * - Shows Moon when DARK mode is active (clicking switches to LIGHT).
 * - Synchronizes cleanly with ThemeContext and backend persistence.
 */
export default function ThemeToggle() {
  const { isDark, saving, themeError, setThemePreference, clearThemeError } = useTheme();
  const nextTheme = isDark ? 'LIGHT' : 'DARK';
  const label = isDark ? 'Switch to light mode' : 'Switch to dark mode';

  return (
    <div className="relative flex items-center">
      <button
        type="button"
        onClick={() => setThemePreference(nextTheme)}
        disabled={saving}
        aria-label={label}
        aria-pressed={isDark}
        title={label}
        className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 transition-colors hover:bg-slate-50 hover:text-slate-900 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-1 focus:outline-none disabled:cursor-not-allowed disabled:opacity-60 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700 dark:hover:text-slate-100 dark:focus:ring-offset-slate-900"
      >
        {saving ? (
          <Loader2 className="h-4 w-4 animate-spin text-indigo-600 dark:text-indigo-400" aria-hidden="true" />
        ) : isDark ? (
          <Moon className="h-4 w-4" aria-hidden="true" />
        ) : (
          <Sun className="h-4 w-4" aria-hidden="true" />
        )}
      </button>

      {themeError && (
        <div
          role="alert"
          className="absolute top-full right-0 z-40 mt-2 w-64 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-medium text-rose-700 shadow-lg dark:border-rose-500/30 dark:bg-rose-950 dark:text-rose-200"
        >
          <p>{themeError}</p>
          <button
            type="button"
            onClick={clearThemeError}
            className="mt-1 text-[11px] font-semibold underline hover:opacity-80"
          >
            Dismiss
          </button>
        </div>
      )}
    </div>
  );
}
