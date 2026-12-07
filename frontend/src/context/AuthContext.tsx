import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { api, refreshSession, registerAuthCallbacks, setAccessToken } from '../lib/apiClient';
import type { AuthResponse, LoginRequest, RegisterRequest, UserResponse } from '../types/api';

interface AuthContextValue {
  user: UserResponse | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  login: (credentials: LoginRequest) => Promise<AuthResponse>;
  register: (payload: RegisterRequest) => Promise<AuthResponse>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<UserResponse | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<UserResponse | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [isInitializing, setIsInitializing] = useState(true);
  const refreshTimerRef = useRef<number | null>(null);

  const clearScheduledRefresh = useCallback(() => {
    if (refreshTimerRef.current !== null) {
      window.clearTimeout(refreshTimerRef.current);
      refreshTimerRef.current = null;
    }
  }, []);

  const applySession = useCallback(
    (session: AuthResponse) => {
      setAccessToken(session.accessToken);
      setToken(session.accessToken);
      setUser(session.user);

      clearScheduledRefresh();
      // Refresh proactively ~60 seconds before expiry (or at half-lifetime for short TTLs).
      const leadSeconds = session.expiresIn > 90 ? 60 : Math.floor(session.expiresIn / 2);
      const delayMs = Math.max(5_000, (session.expiresIn - leadSeconds) * 1000);
      refreshTimerRef.current = window.setTimeout(() => {
        void refreshSession();
      }, delayMs);
    },
    [clearScheduledRefresh],
  );

  const clearSession = useCallback(() => {
    clearScheduledRefresh();
    setAccessToken(null);
    setToken(null);
    setUser(null);
    queryClient.clear();
  }, [clearScheduledRefresh, queryClient]);

  useEffect(() => {
    const unregister = registerAuthCallbacks({
      onRefreshed: applySession,
      onCleared: clearSession,
    });
    return () => {
      unregister();
      clearScheduledRefresh();
    };
  }, [applySession, clearScheduledRefresh, clearSession]);

  useEffect(() => {
    let cancelled = false;

    async function restore() {
      const session = await refreshSession();
      if (cancelled) {
        return;
      }
      if (session) {
        applySession(session);
      } else {
        setAccessToken(null);
        setToken(null);
        setUser(null);
      }
      setIsInitializing(false);
    }

    void restore();
    return () => {
      cancelled = true;
    };
  }, [applySession]);

  const login = useCallback(
    async (credentials: LoginRequest) => {
      const session = await api.auth.login(credentials);
      queryClient.clear();
      applySession(session);
      return session;
    },
    [applySession, queryClient],
  );

  const register = useCallback(
    async (payload: RegisterRequest) => {
      const session = await api.auth.register(payload);
      queryClient.clear();
      applySession(session);
      return session;
    },
    [applySession, queryClient],
  );

  const logout = useCallback(async () => {
    try {
      await api.auth.logout();
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const refreshUser = useCallback(async () => {
    try {
      const fresh = await api.auth.me();
      setUser(fresh);
      return fresh;
    } catch {
      return null;
    }
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      accessToken: token,
      isAuthenticated: Boolean(user && token),
      isInitializing,
      login,
      register,
      logout,
      refreshUser,
    }),
    [user, token, isInitializing, login, register, logout, refreshUser],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
