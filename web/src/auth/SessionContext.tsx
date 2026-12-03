/**
 * Everything that exists only while signed in: the selected mandi and the realtime connection.
 */
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { toast } from 'sonner';
import { api, CLIENT_ID, updateCachedUser } from '../lib/api';
import { RealtimeClient, type RealtimeStatus } from '../lib/realtime';
import type { Mandi, RealtimeEvent, User } from '../lib/types';
import { useMe } from './AuthContext';

interface SessionState {
  mandis: Mandi[];
  mandisLoading: boolean;
  mandi: Mandi | null;
  setMandiId: (id: number) => void;
  realtime: RealtimeStatus;
  refreshAll: () => Promise<void>;
}

const Ctx = createContext<SessionState | null>(null);

const where = (origin: string | null) =>
  origin?.startsWith('android') ? 'the Android app' : origin?.startsWith('web') ? 'another browser' : 'another device';

export function SessionProvider({ children }: { children: ReactNode }) {
  const me = useMe();
  const qc = useQueryClient();
  const meRef = useRef(me);
  meRef.current = me;
  const storageKey = `mt-mandi-${me.id}`;

  const mandisQ = useQuery({ queryKey: ['mandis'], queryFn: () => api<Mandi[]>('/api/mandis') });
  const [mandiId, setMandiIdState] = useState<number | null>(() => {
    try {
      return Number(localStorage.getItem(storageKey)) || null;
    } catch {
      return null;
    }
  });
  const mandis = useMemo(() => mandisQ.data ?? [], [mandisQ.data]);
  const mandi = mandis.find((m) => m.id === mandiId) ?? mandis[0] ?? null;

  const setMandiId = useCallback(
    (id: number) => {
      setMandiIdState(id);
      try {
        localStorage.setItem(storageKey, String(id));
      } catch {
        /* storage unavailable */
      }
    },
    [storageKey],
  );

  const [realtime, setRealtime] = useState<RealtimeStatus>('connecting');

  const refreshAll = useCallback(async () => {
    try {
      const fresh = await api<User>('/api/auth/me');
      updateCachedUser(fresh);
    } catch {
      /* handled by api layer */
    }
    await qc.invalidateQueries();
  }, [qc]);

  useEffect(() => {
    const onEvent = async (e: RealtimeEvent) => {
      const mine = e.origin === CLIENT_ID;
      if (e.entity === 'commodity') {
        if (!mine) {
          await qc.invalidateQueries({ queryKey: ['commodities', e.mandi_id] });
          toast.info(`Commodity settings ${e.type.split('.')[1]} from ${where(e.origin)}`, { duration: 2500 });
        }
        qc.invalidateQueries({ queryKey: ['dashboard'] });
      } else if (e.entity === 'user') {
        if (!mine) {
          qc.invalidateQueries({ queryKey: ['users'] });
          if (e.entity_id != null) qc.invalidateQueries({ queryKey: ['user', e.entity_id] });
          toast.info(`Profile ${e.type.split('.')[1]} from ${where(e.origin)}`, { duration: 2500 });
        }
        qc.invalidateQueries({ queryKey: ['dashboard'] });
        if (e.entity_id === meRef.current.id && e.type === 'user.updated') {
          try {
            updateCachedUser(await api<User>('/api/auth/me'));
            qc.invalidateQueries({ queryKey: ['mandis'] });
          } catch {
            /* account disabled → api layer logs out */
          }
        }
      } else if (e.entity === 'mandi') {
        qc.invalidateQueries({ queryKey: ['mandis'] });
      }
    };
    const client = new RealtimeClient({
      onEvent,
      onResync: () => {
        qc.invalidateQueries();
      },
      onStatus: setRealtime,
    });
    client.start();
    return () => client.stop();
  }, [qc]);

  return (
    <Ctx.Provider
      value={{ mandis, mandisLoading: mandisQ.isLoading, mandi, setMandiId, realtime, refreshAll }}
    >
      {children}
    </Ctx.Provider>
  );
}

export function useSession() {
  const v = useContext(Ctx);
  if (!v) throw new Error('useSession outside SessionProvider');
  return v;
}
