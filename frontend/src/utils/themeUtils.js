/**
 * Pure, framework-agnostic theme preference utilities.
 * Matches backend ThemePreference enum: LIGHT, DARK, SYSTEM.
 */

export const THEME_STORAGE_KEY = 'worksphere_theme';
export const DEFAULT_THEME_PREFERENCE = 'LIGHT';
export const THEME_PREFERENCES = ['LIGHT', 'DARK', 'SYSTEM'];

const THEME_PREFERENCE_SET = new Set(THEME_PREFERENCES);

export function isValidThemePreference(value) {
  return typeof value === 'string' && THEME_PREFERENCE_SET.has(value.trim().toUpperCase());
}

export function normalizeThemePreference(value, fallback = DEFAULT_THEME_PREFERENCE) {
  if (typeof value !== 'string') {
    return fallback;
  }
  const normalized = value.trim().toUpperCase();
  return THEME_PREFERENCE_SET.has(normalized) ? normalized : fallback;
}

/**
 * Resolves the effective rendered color scheme ('light' | 'dark')
 * from a stored preference and the current OS dark-mode flag.
 */
export function resolveEffectiveTheme(preference, systemPrefersDark = false) {
  const normalized = normalizeThemePreference(preference);
  if (normalized === 'DARK') {
    return 'dark';
  }
  if (normalized === 'SYSTEM') {
    return systemPrefersDark ? 'dark' : 'light';
  }
  return 'light';
}

export function applyThemeToDocument(effectiveTheme, rootElement) {
  if (!rootElement) return;
  const isDark = effectiveTheme === 'dark';
  rootElement.classList.toggle('dark', isDark);
  if (rootElement.style) {
    rootElement.style.colorScheme = isDark ? 'dark' : 'light';
  }
}

export function readStoredTheme(storage) {
  if (!storage || typeof storage.getItem !== 'function') {
    return null;
  }
  try {
    const raw = storage.getItem(THEME_STORAGE_KEY);
    return isValidThemePreference(raw) ? raw.trim().toUpperCase() : null;
  } catch {
    return null;
  }
}

export function writeStoredTheme(storage, preference) {
  if (!storage || typeof storage.setItem !== 'function') {
    return;
  }
  try {
    storage.setItem(THEME_STORAGE_KEY, normalizeThemePreference(preference));
  } catch {
    // Ignore storage quota / privacy-mode errors
  }
}

export function removeStoredTheme(storage) {
  if (!storage || typeof storage.removeItem !== 'function') {
    return;
  }
  try {
    storage.removeItem(THEME_STORAGE_KEY);
  } catch {
    // Ignore storage errors
  }
}

/**
 * Computes the next theme state when auth state changes, preventing one user's
 * theme preference from leaking into another user's session on logout or switch.
 */
export function resolveAuthThemeTransition({
  authLoading,
  previousUserId,
  nextUser,
  currentPreference,
}) {
  if (authLoading) {
    return { action: 'keep', preference: normalizeThemePreference(currentPreference) };
  }

  const nextUserId = nextUser?.id ?? null;

  if (nextUserId !== null) {
    if (previousUserId !== nextUserId) {
      return {
        action: 'sync',
        preference: normalizeThemePreference(nextUser.themePreference, DEFAULT_THEME_PREFERENCE),
      };
    }
    return { action: 'keep', preference: normalizeThemePreference(currentPreference) };
  }

  if (previousUserId !== null) {
    return { action: 'reset', preference: DEFAULT_THEME_PREFERENCE };
  }

  return { action: 'keep', preference: normalizeThemePreference(currentPreference) };
}
