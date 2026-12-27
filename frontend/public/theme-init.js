/*
 * External pre-paint theme initializer (CSP-compatible under script-src 'self').
 * Applies the .dark class and color-scheme before React renders to prevent theme flashing.
 */
(function () {
  var STORAGE_KEY = 'worksphere_theme';
  var VALID = { LIGHT: true, DARK: true, SYSTEM: true };
  try {
    var raw = window.localStorage.getItem(STORAGE_KEY);
    var pref = raw && VALID[raw.toUpperCase()] ? raw.toUpperCase() : 'LIGHT';
    var prefersDark =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-color-scheme: dark)').matches;
    var isDark = pref === 'DARK' || (pref === 'SYSTEM' && prefersDark);
    var root = document.documentElement;
    if (isDark) {
      root.classList.add('dark');
      root.style.colorScheme = 'dark';
    } else {
      root.classList.remove('dark');
      root.style.colorScheme = 'light';
    }
  } catch (_err) {
    // Ignore storage/matchMedia failures and default safely to light theme
  }
})();
