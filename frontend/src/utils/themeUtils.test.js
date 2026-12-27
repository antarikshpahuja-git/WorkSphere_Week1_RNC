import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DEFAULT_THEME_PREFERENCE,
  THEME_STORAGE_KEY,
  applyThemeToDocument,
  isValidThemePreference,
  normalizeThemePreference,
  readStoredTheme,
  removeStoredTheme,
  resolveAuthThemeTransition,
  resolveEffectiveTheme,
  writeStoredTheme,
} from './themeUtils.js';

function createMemoryStorage() {
  const map = new Map();
  return {
    getItem: (key) => (map.has(key) ? map.get(key) : null),
    setItem: (key, val) => map.set(key, String(val)),
    removeItem: (key) => map.delete(key),
  };
}

function createFakeRoot() {
  const classes = new Set();
  return {
    classList: {
      toggle: (name, force) => {
        if (force) classes.add(name);
        else classes.delete(name);
      },
      contains: (name) => classes.has(name),
    },
    style: { colorScheme: '' },
  };
}

test('isValidThemePreference and normalizeThemePreference validate allowed enum values', () => {
  assert.equal(isValidThemePreference('LIGHT'), true);
  assert.equal(isValidThemePreference('DARK'), true);
  assert.equal(isValidThemePreference('system'), true);
  assert.equal(isValidThemePreference('SEPIA'), false);
  assert.equal(isValidThemePreference(''), false);
  assert.equal(isValidThemePreference(null), false);

  assert.equal(normalizeThemePreference(' dark '), 'DARK');
  assert.equal(normalizeThemePreference('INVALID'), DEFAULT_THEME_PREFERENCE);
  assert.equal(normalizeThemePreference(undefined, 'SYSTEM'), 'SYSTEM');
});

test('resolveEffectiveTheme resolves LIGHT, DARK, and SYSTEM against OS preference', () => {
  assert.equal(resolveEffectiveTheme('LIGHT', true), 'light');
  assert.equal(resolveEffectiveTheme('DARK', false), 'dark');
  assert.equal(resolveEffectiveTheme('SYSTEM', true), 'dark');
  assert.equal(resolveEffectiveTheme('SYSTEM', false), 'light');
  assert.equal(resolveEffectiveTheme('UNKNOWN', true), 'light');
});

test('applyThemeToDocument toggles .dark class and color-scheme cleanly', () => {
  const root = createFakeRoot();

  applyThemeToDocument('dark', root);
  assert.equal(root.classList.contains('dark'), true);
  assert.equal(root.style.colorScheme, 'dark');

  applyThemeToDocument('light', root);
  assert.equal(root.classList.contains('dark'), false);
  assert.equal(root.style.colorScheme, 'light');
});

test('storage helpers safely read, write, validate, and clear localStorage', () => {
  const storage = createMemoryStorage();
  assert.equal(readStoredTheme(storage), null);

  writeStoredTheme(storage, 'DARK');
  assert.equal(storage.getItem(THEME_STORAGE_KEY), 'DARK');
  assert.equal(readStoredTheme(storage), 'DARK');

  storage.setItem(THEME_STORAGE_KEY, 'CORRUPTED');
  assert.equal(readStoredTheme(storage), null);

  removeStoredTheme(storage);
  assert.equal(readStoredTheme(storage), null);

  // Disabled / throwing storage must never crash
  const brokenStorage = {
    getItem: () => {
      throw new Error('blocked');
    },
    setItem: () => {
      throw new Error('blocked');
    },
    removeItem: () => {
      throw new Error('blocked');
    },
  };
  assert.equal(readStoredTheme(brokenStorage), null);
  assert.doesNotThrow(() => writeStoredTheme(brokenStorage, 'DARK'));
  assert.doesNotThrow(() => removeStoredTheme(brokenStorage));
});

test('resolveAuthThemeTransition prevents theme leakage across logout and account switching', () => {
  // While restoring session, keep pre-paint theme to prevent flash
  assert.deepEqual(
    resolveAuthThemeTransition({
      authLoading: true,
      previousUserId: null,
      nextUser: null,
      currentPreference: 'DARK',
    }),
    { action: 'keep', preference: 'DARK' }
  );

  // Login / session restore syncs authoritatively from backend user.themePreference
  assert.deepEqual(
    resolveAuthThemeTransition({
      authLoading: false,
      previousUserId: null,
      nextUser: { id: 1, themePreference: 'DARK' },
      currentPreference: 'LIGHT',
    }),
    { action: 'sync', preference: 'DARK' }
  );

  // Logout resets back to default LIGHT so next user cannot inherit previous DARK mode
  assert.deepEqual(
    resolveAuthThemeTransition({
      authLoading: false,
      previousUserId: 1,
      nextUser: null,
      currentPreference: 'DARK',
    }),
    { action: 'reset', preference: 'LIGHT' }
  );

  // Direct account switch from user 1 (DARK) to user 2 (LIGHT) overwrites with user 2's preference
  assert.deepEqual(
    resolveAuthThemeTransition({
      authLoading: false,
      previousUserId: 1,
      nextUser: { id: 2, themePreference: 'LIGHT' },
      currentPreference: 'DARK',
    }),
    { action: 'sync', preference: 'LIGHT' }
  );

  // Direct account switch to user 3 (SYSTEM) applies SYSTEM
  assert.deepEqual(
    resolveAuthThemeTransition({
      authLoading: false,
      previousUserId: 2,
      nextUser: { id: 3, themePreference: 'SYSTEM' },
      currentPreference: 'LIGHT',
    }),
    { action: 'sync', preference: 'SYSTEM' }
  );
});
