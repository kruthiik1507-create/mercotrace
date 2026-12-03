/**
 * WebSocket client with automatic reconnection.
 *  - exponential back-off with jitter (1s → 30s), immediate retry when the browser comes back online
 *  - heartbeat: if nothing is heard for 65s the socket is treated as dead and reopened
 *  - close code 4401 → refresh the access token, then reconnect; 4403 → account disabled, log out
 *  - de-duplicates events by id
 *  - after every (re)connect, `onResync` fires so the app re-fetches anything missed while offline
 */
import { getAccessToken, logout, refreshSession, wsUrl } from './api';
import type { RealtimeEvent } from './types';

export type RealtimeStatus = 'connecting' | 'live' | 'offline';

interface Handlers {
  onEvent: (e: RealtimeEvent) => void;
  onResync: () => void;
  onStatus: (s: RealtimeStatus) => void;
}

export class RealtimeClient {
  private ws: WebSocket | null = null;
  private attempt = 0;
  private timer: number | undefined;
  private watchdog: number | undefined;
  private pinger: number | undefined;
  private lastMessage = 0;
  private stopped = false;
  private connectedOnce = false;
  private seen: string[] = [];
  private seenSet = new Set<string>();

  constructor(private h: Handlers) {
    window.addEventListener('online', this.kick);
    document.addEventListener('visibilitychange', this.onVisible);
  }

  start() {
    this.stopped = false;
    this.open();
  }

  stop() {
    this.stopped = true;
    window.removeEventListener('online', this.kick);
    document.removeEventListener('visibilitychange', this.onVisible);
    this.clearTimers();
    this.ws?.close(1000, 'bye');
    this.ws = null;
  }

  private kick = () => {
    if (this.stopped) return;
    if (!this.ws || this.ws.readyState > WebSocket.OPEN) {
      this.attempt = 0;
      window.clearTimeout(this.timer);
      this.open();
    }
  };

  private onVisible = () => {
    if (document.visibilityState === 'visible') this.kick();
  };

  private clearTimers() {
    window.clearTimeout(this.timer);
    window.clearInterval(this.watchdog);
    window.clearInterval(this.pinger);
  }

  private open() {
    if (this.stopped) return;
    if (!getAccessToken()) {
      this.scheduleReconnect();
      return;
    }
    this.h.onStatus('connecting');
    const ws = new WebSocket(wsUrl());
    this.ws = ws;

    ws.onopen = () => {
      this.attempt = 0;
      this.lastMessage = Date.now();
      this.h.onStatus('live');
      if (this.connectedOnce) this.h.onResync();
      this.connectedOnce = true;
      this.pinger = window.setInterval(() => ws.readyState === WebSocket.OPEN && ws.send('ping'), 30_000);
      this.watchdog = window.setInterval(() => {
        if (Date.now() - this.lastMessage > 65_000) ws.close(4000, 'heartbeat timeout');
      }, 10_000);
    };

    ws.onmessage = (msg) => {
      this.lastMessage = Date.now();
      let data: RealtimeEvent | { type: string };
      try {
        data = JSON.parse(msg.data);
      } catch {
        return;
      }
      if (!('id' in data)) return; // hello / ping / pong
      if (this.seenSet.has(data.id)) return;
      this.seenSet.add(data.id);
      this.seen.push(data.id);
      if (this.seen.length > 500) this.seenSet.delete(this.seen.shift()!);
      this.h.onEvent(data);
    };

    ws.onclose = async (ev) => {
      window.clearInterval(this.watchdog);
      window.clearInterval(this.pinger);
      if (this.ws !== ws || this.stopped) return;
      this.h.onStatus('offline');
      if (ev.code === 4403) {
        await logout();
        return;
      }
      if (ev.code === 4401) {
        const t = await refreshSession();
        if (!t) return; // session over → app shows login
        this.attempt = 0;
        this.open();
        return;
      }
      this.scheduleReconnect();
    };
  }

  private scheduleReconnect() {
    if (this.stopped) return;
    const base = Math.min(30_000, 1000 * 2 ** this.attempt);
    const delay = base / 2 + Math.random() * (base / 2);
    this.attempt++;
    window.clearTimeout(this.timer);
    this.timer = window.setTimeout(() => this.open(), delay);
  }
}
