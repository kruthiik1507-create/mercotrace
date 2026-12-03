import clsx from 'clsx';
import {
  Building2,
  Check,
  ChevronDown,
  ChevronLeft,
  Home,
  LogOut,
  Menu,
  Moon,
  Plus,
  RefreshCw,
  Settings,
  Sun,
  User as UserIcon,
  Users,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { useAuth, useMe } from '../auth/AuthContext';
import { useSession } from '../auth/SessionContext';
import { useClickOutside, useTheme } from '../hooks/useTheme';
import { api, ApiError } from '../lib/api';
import { initials, roleLabel } from '../lib/format';
import type { Mandi } from '../lib/types';
import { APP_NAME, APP_VERSION, LogoMark } from './Logo';
import { Button, Input } from './ui';

const NAV = [
  {
    section: 'Main',
    items: [
      { to: '/', label: 'Home', icon: Home, end: true },
      { to: '/profiles', label: 'Profiles', icon: Users },
    ],
  },
  { section: 'Operations', items: [{ to: '/commodities', label: 'Commodity Settings', icon: Settings }] },
];

const TITLES: [RegExp, string][] = [
  [/^\/$/, 'Dashboard'],
  [/^\/commodities/, 'Commodity Settings'],
  [/^\/profiles\/me/, 'My Profile'],
  [/^\/profiles\/\d+/, 'Profile Details'],
  [/^\/profiles/, 'Profiles'],
];

function Sidebar({ collapsed, onCollapse, onNavigate, mobile }: {
  collapsed: boolean;
  onCollapse?: () => void;
  onNavigate?: () => void;
  mobile?: boolean;
}) {
  const { logout } = useAuth();
  return (
    <aside
      className={clsx(
        'flex h-full flex-col bg-sidebar-gradient text-white transition-[width] duration-200',
        collapsed ? 'w-[84px]' : 'w-[246px]',
      )}
    >
      <div className="relative flex h-[72px] items-center gap-3 border-b border-white/15 px-4">
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/20 ring-1 ring-white/30">
          <LogoMark className="w-6 text-white" />
        </div>
        {!collapsed && (
          <div className="min-w-0 leading-tight">
            <div className="truncate text-[15px] font-bold">{APP_NAME}</div>
            <div className="truncate text-[11px] text-white/70">Smart Mandi Platform</div>
          </div>
        )}
        {mobile ? (
          <button onClick={onNavigate} aria-label="Close menu" className="ml-auto rounded-full bg-white/20 p-2 ring-1 ring-white/30">
            <X className="h-4 w-4" />
          </button>
        ) : (
          <button
            onClick={onCollapse}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className={clsx(
              'flex h-9 w-9 items-center justify-center rounded-full bg-white/20 ring-1 ring-white/30 transition hover:bg-white/30',
              collapsed ? 'absolute -right-4 top-5 bg-[#7a7cf2]' : 'ml-auto',
            )}
          >
            <ChevronLeft className={clsx('h-4 w-4 transition', collapsed && 'rotate-180')} />
          </button>
        )}
      </div>

      <nav className="flex-1 overflow-y-auto px-3 py-3">
        {NAV.map((g) => (
          <div key={g.section} className="mb-2">
            {!collapsed && (
              <div className="px-3 pb-2 pt-3 text-[11px] font-semibold uppercase tracking-wider text-white/60">{g.section}</div>
            )}
            {collapsed && <div className="mx-3 my-3 border-t border-white/15" />}
            {g.items.map((it) => (
              <NavLink
                key={it.to}
                to={it.to}
                end={it.end}
                onClick={onNavigate}
                title={collapsed ? it.label : undefined}
                className={({ isActive }) =>
                  clsx(
                    'group mb-1 flex items-center gap-3 rounded-xl px-2.5 py-2 text-[14px] transition',
                    isActive
                      ? 'bg-white/25 font-semibold text-white shadow-sm ring-1 ring-white/40'
                      : 'text-white/85 hover:bg-white/10',
                    collapsed && 'justify-center',
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-white/15">
                      <it.icon className="h-4 w-4" />
                    </span>
                    {!collapsed && <span className="flex-1 truncate">{it.label}</span>}
                    {!collapsed && isActive && <span className="h-1.5 w-1.5 rounded-full bg-white" />}
                  </>
                )}
              </NavLink>
            ))}
          </div>
        ))}
      </nav>

      <div className="border-t border-white/15 p-3">
        <button
          onClick={logout}
          className={clsx(
            'flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-[14px] text-white/85 transition hover:bg-white/10',
            collapsed && 'justify-center',
          )}
          title="Sign out"
        >
          <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white/15">
            <LogOut className="h-4 w-4" />
          </span>
          {!collapsed && 'Sign out'}
        </button>
      </div>
    </aside>
  );
}

function MandiPicker() {
  const me = useMe();
  const qc = useQueryClient();
  const { mandis, mandi, setMandiId } = useSession();
  const [open, setOpen] = useState(false);
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState('');
  const [err, setErr] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const close = useCallback(() => {
    setOpen(false);
    setAdding(false);
    setErr(null);
  }, []);
  useClickOutside(ref, close, open);

  const add = async (e: FormEvent) => {
    e.preventDefault();
    if (name.trim().length < 2) return setErr('Enter at least 2 characters');
    setBusy(true);
    try {
      const m = await api<Mandi>('/api/mandis', { method: 'POST', json: { name } });
      await qc.invalidateQueries({ queryKey: ['mandis'] });
      setMandiId(m.id);
      toast.success(`Mandi “${m.name}” created`);
      setName('');
      close();
    } catch (e2) {
      setErr(e2 instanceof ApiError ? e2.message : 'Could not create mandi');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="listbox"
        aria-expanded={open}
        className="flex h-10 items-center gap-2 rounded-xl bg-brand-gradient px-3 text-sm font-semibold text-white shadow-lift transition hover:brightness-105 sm:px-4"
      >
        <Building2 className="h-4 w-4" />
        <span className="hidden max-w-[140px] truncate sm:inline">{mandi ? mandi.name : 'Select Mandi'}</span>
        <ChevronDown className="hidden h-3.5 w-3.5 opacity-80 sm:block" />
      </button>
      {open && (
        <div className="absolute right-0 z-40 mt-2 w-72 animate-fade-in rounded-2xl border border-slate-100 bg-white p-2 shadow-xl dark:border-panel-line dark:bg-panel-dark">
          <div className="px-3 pb-1 pt-2 text-[11px] font-semibold uppercase tracking-wider text-ink-muted">Select Mandi</div>
          <ul role="listbox" className="max-h-64 overflow-y-auto">
            {mandis.length === 0 && <li className="px-3 py-2 text-sm text-ink-muted">No mandi assigned to you yet.</li>}
            {mandis.map((m) => (
              <li key={m.id}>
                <button
                  role="option"
                  aria-selected={m.id === mandi?.id}
                  onClick={() => {
                    setMandiId(m.id);
                    close();
                  }}
                  className="flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm hover:bg-slate-50 dark:hover:bg-white/5"
                >
                  <Building2 className="h-4 w-4 text-brand-500" />
                  <span className="flex-1 truncate font-medium text-ink dark:text-slate-100">{m.name}</span>
                  {m.id === mandi?.id && <Check className="h-4 w-4 text-brand-600" />}
                </button>
              </li>
            ))}
          </ul>
          {me.role === 'admin' &&
            (adding ? (
              <form onSubmit={add} className="mt-1 border-t border-slate-100 p-2 dark:border-panel-line">
                <Input autoFocus placeholder="New mandi name" value={name} onChange={(e) => setName(e.target.value)} invalid={!!err} maxLength={80} />
                {err && <p className="mt-1 text-xs text-rose-600">{err}</p>}
                <div className="mt-2 flex gap-2">
                  <Button type="button" size="sm" variant="secondary" onClick={() => setAdding(false)} className="flex-1">
                    Cancel
                  </Button>
                  <Button type="submit" size="sm" loading={busy} className="flex-1">
                    Create
                  </Button>
                </div>
              </form>
            ) : (
              <button
                onClick={() => setAdding(true)}
                className="mt-1 flex w-full items-center gap-2 rounded-xl border-t border-slate-100 px-3 py-2.5 text-sm font-semibold text-brand-600 hover:bg-brand-50 dark:border-panel-line dark:text-brand-300 dark:hover:bg-white/5"
              >
                <Plus className="h-4 w-4" /> Add mandi
              </button>
            ))}
        </div>
      )}
    </div>
  );
}

function UserMenu() {
  const me = useMe();
  const { logout } = useAuth();
  const nav = useNavigate();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  useClickOutside(ref, () => setOpen(false), open);
  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="menu"
        aria-expanded={open}
        className="flex h-11 items-center gap-2.5 rounded-xl border border-slate-100 bg-white pl-1.5 pr-1.5 shadow-sm transition hover:bg-slate-50 sm:pr-3 dark:border-panel-line dark:bg-panel-dark dark:hover:bg-white/5"
      >
        <span className="flex h-8 w-8 items-center justify-center rounded-full bg-avatar-gradient text-[11px] font-bold text-white">
          {initials(me.full_name)}
        </span>
        <span className="hidden text-left leading-tight sm:block">
          <span className="block max-w-[120px] truncate text-[13px] font-bold text-ink dark:text-white">{me.full_name}</span>
          <span className="block text-[11px] text-ink-muted">{roleLabel[me.role]} Account</span>
        </span>
      </button>
      {open && (
        <div role="menu" className="absolute right-0 z-40 mt-2 w-56 animate-fade-in rounded-2xl border border-slate-100 bg-white p-2 shadow-xl dark:border-panel-line dark:bg-panel-dark">
          <div className="px-3 py-2">
            <div className="truncate text-sm font-bold text-ink dark:text-white">{me.full_name}</div>
            <div className="truncate text-xs text-ink-muted">@{me.username}</div>
          </div>
          <button
            role="menuitem"
            onClick={() => {
              setOpen(false);
              nav('/profiles/me');
            }}
            className="flex w-full items-center gap-2 rounded-xl px-3 py-2.5 text-sm text-ink hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-white/5"
          >
            <UserIcon className="h-4 w-4" /> My profile
          </button>
          <button
            role="menuitem"
            onClick={logout}
            className="flex w-full items-center gap-2 rounded-xl px-3 py-2.5 text-sm text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-500/10"
          >
            <LogOut className="h-4 w-4" /> Sign out
          </button>
        </div>
      )}
    </div>
  );
}

export function Layout() {
  const loc = useLocation();
  const { dark, toggle } = useTheme();
  const { realtime, refreshAll } = useSession();
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem('mt-sidebar') === 'collapsed');
  const [drawer, setDrawer] = useState(false);
  const [spinning, setSpinning] = useState(false);
  const title = TITLES.find(([re]) => re.test(loc.pathname))?.[1] ?? '';

  useEffect(() => setDrawer(false), [loc.pathname]);
  useEffect(() => {
    document.title = `${title} · ${APP_NAME}`;
  }, [title]);

  const doRefresh = async () => {
    setSpinning(true);
    await refreshAll();
    setTimeout(() => setSpinning(false), 400);
  };

  const statusText = realtime === 'live' ? 'Live sync on' : realtime === 'connecting' ? 'Connecting…' : 'Offline – reconnecting';

  return (
    <div className="min-h-screen bg-canvas text-ink dark:bg-canvas-dark dark:text-slate-100">
      {/* Desktop sidebar */}
      <div className="fixed inset-y-0 left-0 z-30 hidden lg:block">
        <Sidebar
          collapsed={collapsed}
          onCollapse={() => {
            setCollapsed((c) => {
              localStorage.setItem('mt-sidebar', c ? 'open' : 'collapsed');
              return !c;
            });
          }}
        />
      </div>
      {/* Mobile drawer */}
      {drawer && (
        <div className="fixed inset-0 z-50 lg:hidden">
          <div className="absolute inset-0 bg-[#141734]/50" onClick={() => setDrawer(false)} />
          <div className="absolute inset-y-0 left-0 animate-fade-in shadow-2xl">
            <Sidebar collapsed={false} mobile onNavigate={() => setDrawer(false)} />
          </div>
        </div>
      )}

      <div className={clsx('transition-[padding] duration-200', collapsed ? 'lg:pl-[84px]' : 'lg:pl-[246px]')}>
        <header className="sticky top-0 z-20 flex h-[60px] items-center gap-2 border-b border-slate-100 bg-white/95 px-3 backdrop-blur sm:h-[64px] sm:gap-3 sm:px-6 dark:border-panel-line dark:bg-panel-dark/95">
          <button
            onClick={() => setDrawer(true)}
            aria-label="Open menu"
            className="rounded-xl p-2 text-ink-soft hover:bg-slate-100 lg:hidden dark:text-slate-300 dark:hover:bg-white/5"
          >
            <Menu className="h-5 w-5" />
          </button>
          <span className="hidden h-1.5 w-1.5 rounded-full bg-brand-400 sm:block" />
          <h1 className="min-w-0 flex-1 truncate text-[17px] font-bold text-ink sm:text-lg dark:text-white">{title}</h1>

          <span className="hidden rounded-full border border-brand-300 px-2.5 py-0.5 text-[11px] font-semibold text-brand-600 md:inline dark:border-brand-500/40 dark:text-brand-300">
            v{APP_VERSION}
          </span>
          <button
            onClick={doRefresh}
            title={`${statusText} – click to refresh`}
            aria-label={`Refresh data. ${statusText}`}
            className="relative hidden h-9 w-9 items-center justify-center rounded-full border border-brand-200 text-brand-500 transition hover:bg-brand-50 sm:flex dark:border-brand-500/30 dark:hover:bg-white/5"
          >
            <RefreshCw className={clsx('h-4 w-4', spinning && 'animate-spin')} />
            <span
              className={clsx(
                'absolute -right-0.5 -top-0.5 h-2.5 w-2.5 rounded-full ring-2 ring-white dark:ring-panel-dark',
                realtime === 'live' ? 'bg-emerald-500' : realtime === 'connecting' ? 'bg-amber-400' : 'bg-rose-500',
              )}
            />
          </button>
          <MandiPicker />
          <button
            onClick={toggle}
            aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'}
            className="flex h-10 w-10 items-center justify-center rounded-xl text-ink-soft transition hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-white/5"
          >
            {dark ? <Sun className="h-[18px] w-[18px]" /> : <Moon className="h-[18px] w-[18px]" />}
          </button>
          <UserMenu />
        </header>

        {realtime === 'offline' && (
          <div className="border-b border-amber-200 bg-amber-50 px-4 py-2 text-center text-xs font-medium text-amber-800 dark:border-amber-500/20 dark:bg-amber-500/10 dark:text-amber-300">
            Connection lost. Changes from other devices will appear when it reconnects.
            <button onClick={doRefresh} className="ml-2 underline">Retry now</button>
          </div>
        )}

        <main className="mx-auto w-full max-w-[1400px] px-3 py-4 sm:px-6 sm:py-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
