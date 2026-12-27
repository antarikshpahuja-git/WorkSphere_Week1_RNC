/**
 * Pure, framework-agnostic authentication session state and generation guards.
 * Serves as the single source of truth for the in-memory access token and the
 * monotonic authGeneration counter shared by services/api.js and AuthContext.
 */

export function createAuthCancelledError() {
  const err = new Error('Authentication state changed while refreshing session.');
  err.code = 'AUTH_STATE_CHANGED';
  return err;
}

export function createAuthSession() {
  let accessToken = null;
  let authGeneration = 0;
  let startupRestorePromise = null;

  function getAccessToken() {
    return accessToken;
  }

  function setAccessToken(token) {
    accessToken = token || null;
  }

  function clearAccessToken() {
    accessToken = null;
  }

  function getAuthGeneration() {
    return authGeneration;
  }

  function isCurrentGeneration(expectedGeneration) {
    return typeof expectedGeneration === 'number' && expectedGeneration === authGeneration;
  }

  function getStartupRestorePromise() {
    return startupRestorePromise;
  }

  function setStartupRestorePromise(promise) {
    startupRestorePromise = promise || null;
  }

  function clearStartupRestorePromise() {
    startupRestorePromise = null;
  }

  /**
   * Atomically invalidates the current authentication session:
   * advances authGeneration, clears any cached startup restore promise,
   * and clears the in-memory access token.
   */
  function invalidateAuthSession() {
    authGeneration += 1;
    startupRestorePromise = null;
    accessToken = null;
    return authGeneration;
  }

  /**
   * Commits a newly authenticated session only if authGeneration has not changed
   * since the login request started. Throws AUTH_STATE_CHANGED if superseded.
   */
  function commitLoginSession(generationAtStart, token) {
    if (generationAtStart !== authGeneration) {
      throw createAuthCancelledError();
    }
    authGeneration += 1;
    startupRestorePromise = null;
    accessToken = token || null;
    return authGeneration;
  }

  /**
   * Determines whether an asynchronous update may mutate AuthContext state
   * or trigger session-scoped cache invalidation.
   */
  function canApplySessionUpdate(expectedGeneration) {
    if (expectedGeneration !== undefined) {
      return isCurrentGeneration(expectedGeneration);
    }
    return Boolean(accessToken);
  }

  return {
    getAccessToken,
    setAccessToken,
    clearAccessToken,
    getAuthGeneration,
    isCurrentGeneration,
    getStartupRestorePromise,
    setStartupRestorePromise,
    clearStartupRestorePromise,
    invalidateAuthSession,
    commitLoginSession,
    canApplySessionUpdate,
  };
}
