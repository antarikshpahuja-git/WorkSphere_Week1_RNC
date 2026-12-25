import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  clearAccessToken,
  fetchCurrentUser,
  loginApi,
  logoutApi,
  restoreSessionOnce,
  setAuthFailureHandler,
} from '../services/api';
import { mapUserProfile } from '../utils/userMapper';

const AuthContext = createContext(null);

/**
 * Backend-driven authentication provider.
 * - Keeps JWT access tokens strictly in memory (inside services/api.js).
 * - Restores sessions on reload via single-flight refresh cookie rotation.
 * - Derives role and identity solely from the Spring Boot backend response.
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setAuthFailureHandler(() => {
      setUser(null);
    });
    return () => setAuthFailureHandler(null);
  }, []);

  useEffect(() => {
    let active = true;

    async function restoreSession() {
      try {
        const data = await restoreSessionOnce();
        if (!active) return;

        const mapped = mapUserProfile(data?.user);
        if (mapped) {
          setUser(mapped);
        } else {
          clearAccessToken();
          setUser(null);
        }
      } catch (error) {
        if (!active) return;
        if (error?.code !== 'AUTH_STATE_CHANGED') {
          clearAccessToken();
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
    const data = await loginApi({ email, password });
    const mapped = mapUserProfile(data?.user);

    if (!mapped) {
      clearAccessToken();
      throw new Error('Unable to determine account role from server response.');
    }

    setUser(mapped);
    return mapped;
  }, []);

  const logout = useCallback(async () => {
    try {
      await logoutApi();
    } catch {
      // Proceed with local sign-out even if server revocation request fails or session is already expired.
    } finally {
      clearAccessToken();
      setUser(null);
    }
  }, []);

  const refreshUser = useCallback(async () => {
    const profile = await fetchCurrentUser();
    const mapped = mapUserProfile(profile);
    if (!mapped) {
      clearAccessToken();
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
    }),
    [user, loading, login, logout, refreshUser]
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
