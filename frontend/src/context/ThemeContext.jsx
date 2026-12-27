import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useAuth } from './AuthContext';
import { extractApiError, updateThemePreferenceApi } from '../services/api';
import {
  DEFAULT_THEME_PREFERENCE,
  applyThemeToDocument,
  normalizeThemePreference,
  readStoredTheme,
  removeStoredTheme,
  resolveAuthThemeTransition,
  resolveEffectiveTheme,
  writeStoredTheme,
} from '../utils/themeUtils';

const ThemeContext = createContext(null);

function getSystemPrefersDark() {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return false;
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches;
}

function getSafeStorage() {
  return typeof window !== 'undefined' ? window.localStorage : null;
}

/**
 * Application-wide theme provider supporting LIGHT, DARK, and SYSTEM.
 * - Uses localStorage purely as a pre-paint bootstrap cache to prevent flashing.
 * - Authoritatively syncs from AuthContext.user.themePreference on login, refresh,
 *   session restoration, and account switching.
 * - Clears stored preference and resets state on logout to prevent cross-account leakage.
 * - Rolls back optimistic changes if PATCH /api/profile/preferences fails.
 */
export function ThemeProvider({ children }) {
  const { user, loading: authLoading, updateUser, getSessionVersion } = useAuth();

  const [themePreference, setThemePreferenceState] = useState(
    () => readStoredTheme(getSafeStorage()) || DEFAULT_THEME_PREFERENCE
  );
  const [systemPrefersDark, setSystemPrefersDark] = useState(getSystemPrefersDark);
  const [saving, setSaving] = useState(false);
  const [themeError, setThemeError] = useState('');

  const prevUserIdRef = useRef(null);
  const requestSeqRef = useRef(0);
  const activeUserIdRef = useRef(null);

  const resolvedTheme = resolveEffectiveTheme(themePreference, systemPrefersDark);

  // Keep OS preference listener active so SYSTEM reacts immediately to OS theme changes
  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return undefined;
    }
    const mediaQuery = window.matchMedia('(prefers-color-scheme: dark)');
    const handleChange = (event) => {
      setSystemPrefersDark(Boolean(event.matches));
    };
    setSystemPrefersDark(Boolean(mediaQuery.matches));

    if (typeof mediaQuery.addEventListener === 'function') {
      mediaQuery.addEventListener('change', handleChange);
      return () => mediaQuery.removeEventListener('change', handleChange);
    }
    mediaQuery.addListener(handleChange);
    return () => mediaQuery.removeListener(handleChange);
  }, []);

  // Apply resolved theme class and color-scheme to <html>
  useEffect(() => {
    if (typeof document !== 'undefined') {
      applyThemeToDocument(resolvedTheme, document.documentElement);
    }
  }, [resolvedTheme]);

  // Synchronize strictly with authenticated user identity transitions (login / restore / switch / logout)
  useEffect(() => {
    const nextUserId = user?.id ?? null;
    activeUserIdRef.current = nextUserId;

    const transition = resolveAuthThemeTransition({
      authLoading,
      previousUserId: prevUserIdRef.current,
      nextUser: user,
      currentPreference: themePreference,
    });

    if (transition.action === 'sync') {
      // Cancel any in-flight save belonging to a previous session
      requestSeqRef.current += 1;
      setSaving(false);
      setThemeError('');
      setThemePreferenceState(transition.preference);
      writeStoredTheme(getSafeStorage(), transition.preference);
      prevUserIdRef.current = nextUserId;
    } else if (transition.action === 'reset') {
      // Clear local cache on logout/auth-failure so the next user never inherits this theme
      requestSeqRef.current += 1;
      setSaving(false);
      setThemeError('');
      setThemePreferenceState(transition.preference);
      removeStoredTheme(getSafeStorage());
      prevUserIdRef.current = null;
    }
  }, [authLoading, user]);

  // Also follow same-user backend profile refreshes (e.g., refreshUser() returning a changed preference)
  useEffect(() => {
    if (authLoading || !user?.id || saving) return;
    if (prevUserIdRef.current !== user.id) return;
    if (!user.themePreference) return;

    const backendPref = normalizeThemePreference(user.themePreference, DEFAULT_THEME_PREFERENCE);
    if (backendPref !== themePreference) {
      setThemePreferenceState(backendPref);
      writeStoredTheme(getSafeStorage(), backendPref);
    }
  }, [authLoading, user?.id, user?.themePreference, saving]);

  const setThemePreference = useCallback(
    async (rawNextPreference) => {
      const nextPreference = normalizeThemePreference(rawNextPreference, DEFAULT_THEME_PREFERENCE);
      if (nextPreference === themePreference && !themeError) {
        return;
      }

      const previousPreference = themePreference;
      const targetUserId = user?.id ?? null;
      const storage = getSafeStorage();
      setThemeError('');

      // Guest / unauthenticated mode: apply locally only
      if (!targetUserId) {
        setThemePreferenceState(nextPreference);
        writeStoredTheme(storage, nextPreference);
        return;
      }

      const requestId = ++requestSeqRef.current;
      const sessionVersion = getSessionVersion();
      setSaving(true);
      setThemePreferenceState(nextPreference);
      writeStoredTheme(storage, nextPreference);

      try {
        const updatedProfile = await updateThemePreferenceApi(nextPreference);
        // Ignore stale responses if the user logged out or switched accounts mid-request
        if (
          sessionVersion !== getSessionVersion() ||
          requestId !== requestSeqRef.current ||
          activeUserIdRef.current !== targetUserId
        ) {
          return;
        }
        const persisted = normalizeThemePreference(
          updatedProfile?.themePreference ?? nextPreference,
          DEFAULT_THEME_PREFERENCE
        );
        setThemePreferenceState(persisted);
        writeStoredTheme(storage, persisted);
        updateUser(updatedProfile, sessionVersion);
      } catch (err) {
        if (
          sessionVersion !== getSessionVersion() ||
          requestId !== requestSeqRef.current ||
          activeUserIdRef.current !== targetUserId
        ) {
          return;
        }
        // Roll back frontend and local cache so UI never drifts from persisted backend state
        setThemePreferenceState(previousPreference);
        writeStoredTheme(storage, previousPreference);
        setThemeError(extractApiError(err).message || 'Unable to save theme preference.');
      } finally {
        if (sessionVersion === getSessionVersion() && requestId === requestSeqRef.current) {
          setSaving(false);
        }
      }
    },
    [themePreference, themeError, user?.id, updateUser, getSessionVersion]
  );

  const clearThemeError = useCallback(() => {
    setThemeError('');
  }, []);

  const value = useMemo(
    () => ({
      themePreference,
      resolvedTheme,
      isDark: resolvedTheme === 'dark',
      saving,
      themeError,
      setThemePreference,
      clearThemeError,
    }),
    [themePreference, resolvedTheme, saving, themeError, setThemePreference, clearThemeError]
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useTheme() {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    throw new Error('useTheme must be used inside a ThemeProvider');
  }
  return ctx;
}
