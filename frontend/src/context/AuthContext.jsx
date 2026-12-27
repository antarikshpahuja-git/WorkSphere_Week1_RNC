import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  canApplySessionUpdate,
  fetchCurrentUser,
  getAuthGeneration,
  invalidateAuthSession,
  loginApi,
  logoutApi,
  restoreSessionOnce,
  setAuthFailureHandler,
} from '../services/api';
import { createAuthCancelledError } from '../utils/authSession';
import { clearAvatarCache } from '../utils/avatarCache';
import { mapUserProfile } from '../utils/userMapper';

const AuthContext = createContext(null);

/**
 * Backend-driven authentication provider.
 * - Keeps JWT access tokens strictly in memory (inside services/api.js).
 * - Restores sessions on reload via single-flight refresh cookie rotation.
 * - Guards all asynchronous auth/profile state mutations with api.js authGeneration.
 * - Derives role and identity solely from the Spring Boot backend response.
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setAuthFailureHandler(() => {
      clearAvatarCache();
      setUser(null);
    });
    return () => setAuthFailureHandler(null);
  }, []);

  useEffect(() => {
    let active = true;
    const generationAtStart = getAuthGeneration();

    async function restoreSession() {
      try {
        const data = await restoreSessionOnce();
        if (!active || generationAtStart !== getAuthGeneration()) return;

        const mapped = mapUserProfile(data?.user);
        if (mapped) {
          setUser(mapped);
        } else {
          invalidateAuthSession();
          setUser(null);
        }
      } catch (error) {
        if (!active || generationAtStart !== getAuthGeneration()) return;
        if (error?.code !== 'AUTH_STATE_CHANGED') {
          invalidateAuthSession();
          setUser(null);
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }

    restoreSession();

    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async ({ email, password }) => {
    const generationBeforeLogin = getAuthGeneration();
    const expectedGeneration = generationBeforeLogin + 1;
    const data = await loginApi({ email, password });

    // Discard if logout, auth failure, or another login superseded this session before we resumed.
    if (getAuthGeneration() !== expectedGeneration) {
      throw createAuthCancelledError();
    }

    const mapped = mapUserProfile(data?.user);
    if (!mapped) {
      if (getAuthGeneration() === expectedGeneration) {
        invalidateAuthSession();
      }
      throw new Error('Unable to determine account role from server response.');
    }

    setUser(mapped);
    return mapped;
  }, []);

  const logout = useCallback(async () => {
    // logoutApi() synchronously increments authGeneration and clears accessToken before awaiting HTTP.
    const logoutRequest = logoutApi();
    clearAvatarCache();
    setUser(null);
    try {
      await logoutRequest;
    } catch {
      // Proceed with local sign-out even if server revocation request fails or session is already expired.
    }
  }, []);

  const updateUser = useCallback((backendProfile, expectedGeneration) => {
    if (!canApplySessionUpdate(expectedGeneration)) {
      return null;
    }
    const mapped = mapUserProfile(backendProfile);
    if (!mapped) return null;
    setUser(mapped);
    return mapped;
  }, []);

  const refreshUser = useCallback(async () => {
    const generationAtStart = getAuthGeneration();
    const profile = await fetchCurrentUser();
    if (generationAtStart !== getAuthGeneration()) {
      return null;
    }

    const mapped = mapUserProfile(profile);
    if (!mapped) {
      invalidateAuthSession();
      clearAvatarCache();
      setUser(null);
      return null;
    }
    setUser(mapped);
    return mapped;
  }, []);

  const value = useMemo(
    () => ({
      user,
      isAuthenticated: Boolean(user),
      loading,
      login,
      logout,
      refreshUser,
      updateUser,
      getSessionVersion: getAuthGeneration,
    }),
    [user, loading, login, logout, refreshUser, updateUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return ctx;
}
