/**
 * HTTP client.
 *  - The access token lives only in memory (never in localStorage).
 *  - The refresh token is an httpOnly cookie set by the server; JS cannot read it.
 *  - On a 401 the client refreshes once (single-flight) and retries the request.
 */
import type { TokenResponse, User } from './types';

export const API_BASE: string = (import.meta.env.VITE_API_URL as string | undefined)?.replace(/\/$/, '') ?? '';

/** Unique id of this browser tab. Sent with every write so the tab can recognise its own realtime echoes. */
export const CLIENT_ID = `web-${crypto.randomUUID?.() ?? Math.random().toString(36).slice(2)}`;

let accessToken: string | null = null;
let refreshing: Promise<TokenResponse | null> | null = null;
const authListeners = new Set<(user: User | null) => void>();

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public errors: { field: string | null; message: string }[] = [],
  ) {
    super(message);
  }
}

export function getAccessToken() {
  return accessToken;
}

export function onAuthChange(fn: (user: User | null) => void) {
  authListeners.add(fn);
  return () => authListeners.delete(fn);
}

function setSession(t: TokenResponse | null) {
  accessToken = t?.access_token ?? null;
  authListeners.forEach((fn) => fn(t?.user ?? null));
}

async function parseError(res: Response): Promise<ApiError> {
  let message = `Request failed (${res.status})`;
  let errors: ApiError['errors'] = [];
  try {
    const body = await res.json();
    if (typeof body.detail === 'string') message = body.detail;
    if (Array.isArray(body.errors)) errors = body.errors;
  } catch {
    /* not JSON */
  }
  if (res.status >= 500) message = 'The server had a problem. Please try again in a moment.';
  return new ApiError(res.status, message, errors);
}

async function doRefresh(): Promise<TokenResponse | null> {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const res = await fetch(`${API_BASE}/api/auth/refresh`, { method: 'POST', credentials: 'include' });
      if (res.ok) {
        const t = (await res.json()) as TokenResponse;
        setSession(t);
        return t;
      }
      if (res.status !== 401) break;
    } catch {
      return null; // offline – keep current state, caller decides
    }
    // Another tab may have just rotated the cookie; give it a moment and retry once.
    await new Promise((r) => setTimeout(r, 400));
  }
  setSession(null);
  return null;
}

export function refreshSession(): Promise<TokenResponse | null> {
  if (!refreshing) refreshing = doRefresh().finally(() => (refreshing = null));
  return refreshing;
}

export async function api<T>(path: string, init: RequestInit & { json?: unknown } = {}, retry = true): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('X-Client-Id', CLIENT_ID);
  headers.set('X-Client-Platform', 'web');
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`);
  let body = init.body;
  if (init.json !== undefined) {
    headers.set('Content-Type', 'application/json');
    body = JSON.stringify(init.json);
  }
  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, { ...init, headers, body, credentials: 'include' });
  } catch {
    throw new ApiError(0, 'Cannot reach the server. Check your internet connection.');
  }
  if (res.status === 401 && retry && !path.startsWith('/api/auth/')) {
    const t = await refreshSession();
    if (t) return api<T>(path, init, false);
  }
  if (!res.ok) throw await parseError(res);
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

export async function login(username: string, password: string): Promise<User> {
  const t = await api<TokenResponse>('/api/auth/login', {
    method: 'POST',
    json: { username, password, client: 'web' },
  });
  setSession(t);
  return t.user;
}

export async function logout() {
  try {
    await fetch(`${API_BASE}/api/auth/logout`, { method: 'POST', credentials: 'include' });
  } finally {
    setSession(null);
  }
}

export function updateCachedUser(user: User) {
  authListeners.forEach((fn) => fn(user));
}

export function wsUrl(): string {
  const base = API_BASE || window.location.origin;
  return base.replace(/^http/, 'ws') + `/ws?token=${encodeURIComponent(accessToken ?? '')}`;
}
