import { useQueryClient } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import * as apiLib from '../lib/api';
import type { User } from '../lib/types';

interface AuthState {
  status: 'loading' | 'authed' | 'anon';
  user: User | null;
  login: (u: string, p: string) => Promise<void>;
  logout: () => Promise<void>;
}

const Ctx = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const qc = useQueryClient();
  const [user, setUser] = useState<User | null>(null);
  const [status, setStatus] = useState<AuthState['status']>('loading');

  useEffect(() => {
    const off = apiLib.onAuthChange((u) => {
      setUser(u);
      setStatus(u ? 'authed' : 'anon');
      if (!u) qc.clear();
    });
    // Restore the session from the httpOnly refresh cookie (if any)
    apiLib.refreshSession().then((t) => {
      if (!t) setStatus('anon');
    });
    return () => {
      off();
    };
  }, [qc]);

  const login = useCallback(async (u: string, p: string) => {
    await apiLib.login(u, p);
  }, []);

  const logout = useCallback(async () => {
    await apiLib.logout();
  }, []);

  return <Ctx.Provider value={{ status, user, login, logout }}>{children}</Ctx.Provider>;
}

export function useAuth() {
  const v = useContext(Ctx);
  if (!v) throw new Error('useAuth outside AuthProvider');
  return v;
}

export function useMe(): User {
  const { user } = useAuth();
  if (!user) throw new Error('not signed in');
  return user;
}
