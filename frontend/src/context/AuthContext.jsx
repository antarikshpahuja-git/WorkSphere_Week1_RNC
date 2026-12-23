import { createContext, useContext, useState } from 'react';
import { ROLE_PROFILES } from '../data/mockData';

const STORAGE_KEY = 'worksphere_demo_session';

const AuthContext = createContext(null);

function loadInitialSession() {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (parsed && parsed.role && ROLE_PROFILES[parsed.role]) {
      return parsed;
    }
    return null;
  } catch {
    return null;
  }
}

/**
 * Simulated client-side session provider for the Week 1 prototype.
 * IMPORTANT: This does NOT verify credentials against a server or issue real tokens.
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(loadInitialSession);

  const login = ({ email, role }) => {
    const baseProfile = ROLE_PROFILES[role] || ROLE_PROFILES.MANAGER;
    const sessionUser = {
      ...baseProfile,
      email: email?.trim() || baseProfile.email,
      isSimulated: true,
      signedInAt: new Date().toISOString(),
    };
    setUser(sessionUser);
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(sessionUser));
    return sessionUser;
  };

  const switchRole = (role) => {
    const nextProfile = ROLE_PROFILES[role];
    if (!nextProfile) return null;
    const updatedUser = {
      ...nextProfile,
      email: user?.email && user.email !== ROLE_PROFILES[user.role]?.email
        ? user.email
        : nextProfile.email,
      isSimulated: true,
      signedInAt: new Date().toISOString(),
    };
    setUser(updatedUser);
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(updatedUser));
    return updatedUser;
  };

  const logout = () => {
    setUser(null);
    sessionStorage.removeItem(STORAGE_KEY);
  };

  return (
    <AuthContext.Provider value={{ user, isAuthenticated: Boolean(user), login, switchRole, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return ctx;
}
