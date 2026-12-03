import clsx from 'clsx';
import { Activity, ArrowRight, Box, Building2, CheckCircle2, Monitor, Settings, Smartphone, UserRound, Users } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useMe } from '../auth/AuthContext';
import { useSession } from '../auth/SessionContext';
import { Card, ErrorState, PageLoader } from '../components/ui';
import { useIsDark } from '../hooks/useTheme';
import { api } from '../lib/api';
import { fmtDateTime, greeting, roleLabel, timeAgo } from '../lib/format';
import type { Dashboard } from '../lib/types';

const SUMMARY = [
  { key: 'commodities', label: 'Commodities', icon: Box, tint: 'bg-indigo-50 text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300' },
  { key: 'commodities_configured', label: 'Rate configured', icon: CheckCircle2, tint: 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-300' },
  { key: 'active_profiles', label: 'Active profiles', icon: Users, tint: 'bg-violet-50 text-violet-600 dark:bg-violet-500/15 dark:text-violet-300' },
  { key: 'changes_today', label: 'Changes today', icon: Activity, tint: 'bg-amber-50 text-amber-600 dark:bg-amber-500/15 dark:text-amber-300' },
] as const;

const QUICK = [
  { to: '/commodities', label: 'Commodity Settings', text: 'Rates, deductions & charges', icon: Settings },
  { to: '/profiles', label: 'Profiles', text: 'Traders & staff accounts', icon: Users },
  { to: '/profiles/me', label: 'My Profile', text: 'Your details & password', icon: UserRound },
];

function ChartTooltip({ active, payload, label }: { active?: boolean; payload?: { value: number }[]; label?: string }) {
  if (!active || !payload?.length) return null;
  return (
    <div className="rounded-xl border border-slate-100 bg-white px-3 py-2 text-xs shadow-lg dark:border-panel-line dark:bg-panel-dark">
      <div className="font-semibold text-ink dark:text-white">{label}</div>
      <div className="text-ink-soft dark:text-slate-300">{payload[0].value} change{payload[0].value === 1 ? '' : 's'}</div>
    </div>
  );
}

export default function DashboardPage() {
  const me = useMe();
  const { mandi } = useSession();
  const dark = useIsDark();
  const q = useQuery({
    queryKey: ['dashboard', mandi?.id ?? null],
    queryFn: () => api<Dashboard>(`/api/dashboard${mandi ? `?mandi_id=${mandi.id}` : ''}`),
  });

  if (q.isLoading) return <PageLoader />;
  if (q.isError) return <ErrorState message={(q.error as Error).message} onRetry={() => q.refetch()} />;
  const d = q.data!;
  const barColor = dark ? '#818cf8' : '#6366f1';
  const axis = dark ? '#8a8fa8' : '#8a8fa8';
  const grid = dark ? '#262a44' : '#eef0f5';
  const totalChanges = d.activity_by_day.reduce((s, x) => s + x.count, 0);
  const maxCfg = Math.max(1, d.totals.commodities);
  const totalProfiles = Math.max(1, d.totals.profiles);

  return (
    <div className="animate-fade-in space-y-4 sm:space-y-5">
      {/* Welcome */}
      <div className="grid gap-4 lg:grid-cols-[1.4fr_1fr]">
        <div className="relative overflow-hidden rounded-2xl bg-brand-gradient p-5 text-white shadow-lift sm:p-6">
          <div className="pointer-events-none absolute -right-10 -top-16 h-56 w-56 rounded-full bg-white/10" />
          <div className="pointer-events-none absolute -bottom-20 right-24 h-40 w-40 rounded-full bg-white/10" />
          <p className="text-sm text-white/80">{greeting()},</p>
          <h2 className="mt-0.5 text-2xl font-bold sm:text-[26px]">{me.full_name}</h2>
          <div className="mt-4 flex flex-wrap gap-2 text-[13px]">
            <span className="rounded-full bg-white/20 px-3 py-1 ring-1 ring-white/30">{roleLabel[me.role]}</span>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-white/20 px-3 py-1 ring-1 ring-white/30">
              <Building2 className="h-3.5 w-3.5" /> {d.mandi?.name ?? 'No mandi selected'}
            </span>
          </div>
          <p className="mt-4 text-[13px] text-white/75">Signed in {fmtDateTime(me.last_login_at)}</p>
        </div>
        <Card className="p-2">
          {QUICK.map((it) => (
            <Link key={it.to} to={it.to} className="group flex items-center gap-3 rounded-xl px-3 py-3 transition hover:bg-slate-50 dark:hover:bg-white/5">
              <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-brand-600 dark:bg-brand-500/10 dark:text-brand-300">
                <it.icon className="h-[18px] w-[18px]" />
              </span>
              <span className="flex-1">
                <span className="block text-[15px] font-semibold text-ink dark:text-white">{it.label}</span>
                <span className="block text-xs text-ink-muted">{it.text}</span>
              </span>
              <ArrowRight className="h-4 w-4 text-ink-muted transition group-hover:translate-x-0.5 group-hover:text-brand-500" />
            </Link>
          ))}
        </Card>
      </div>

      {/* Summary */}
      <div className="grid grid-cols-2 gap-3 sm:gap-4 xl:grid-cols-4">
        {SUMMARY.map((s) => (
          <Card key={s.key} className="flex items-center gap-3 p-4 sm:gap-4 sm:p-5">
            <span className={clsx('flex h-11 w-11 shrink-0 items-center justify-center rounded-xl', s.tint)}>
              <s.icon className="h-5 w-5" />
            </span>
            <div className="min-w-0">
              <div className="text-2xl font-bold leading-none text-ink dark:text-white">{d.totals[s.key] ?? 0}</div>
              <div className="mt-1 truncate text-xs font-medium text-ink-muted sm:text-[13px]">{s.label}</div>
            </div>
          </Card>
        ))}
      </div>

      {/* Activity chart + recent activity */}
      <div className="grid gap-4 lg:grid-cols-[1.6fr_1fr]">
        <Card className="p-4 sm:p-5">
          <div className="flex items-baseline justify-between gap-2">
            <h3 className="font-bold text-ink dark:text-white">Changes in the last 14 days</h3>
            <span className="text-xs text-ink-muted">{totalChanges} total</span>
          </div>
          <p className="text-xs text-ink-muted">Settings and profile changes from the website and the app</p>
          <div className="mt-4 h-56" role="img" aria-label={`Bar chart of daily changes, ${totalChanges} in total over 14 days`}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={d.activity_by_day} margin={{ top: 4, right: 4, bottom: 0, left: -24 }} barCategoryGap="28%">
                <CartesianGrid vertical={false} stroke={grid} />
                <XAxis dataKey="label" tick={{ fontSize: 11, fill: axis }} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={12} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: axis }} tickLine={false} axisLine={false} />
                <Tooltip content={<ChartTooltip />} cursor={{ fill: dark ? 'rgba(255,255,255,0.04)' : 'rgba(99,102,241,0.06)' }} />
                <Bar dataKey="count" fill={barColor} radius={[4, 4, 0, 0]} maxBarSize={22} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card className="flex flex-col p-4 sm:p-5">
          <h3 className="font-bold text-ink dark:text-white">Recent activity</h3>
          {d.recent_activity.length === 0 ? (
            <p className="mt-6 text-center text-sm text-ink-muted">No activity yet.</p>
          ) : (
            <ul className="mt-2 divide-y divide-slate-100 dark:divide-panel-line">
              {d.recent_activity.map((a) => {
                const Icon = a.client === 'android' ? Smartphone : Monitor;
                return (
                  <li key={a.id} className="flex items-start gap-3 py-2.5">
                    <span className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-ink-soft dark:bg-white/5 dark:text-slate-300" title={a.client === 'android' ? 'Android app' : 'Website'}>
                      <Icon className="h-4 w-4" />
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="text-[13.5px] font-medium text-ink dark:text-slate-100">{a.summary}</div>
                      <div className="text-xs text-ink-muted">
                        {a.user_name ?? 'Deleted user'} · {timeAgo(a.created_at)}
                      </div>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </Card>
      </div>

      {/* Configuration coverage + team */}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card className="p-4 sm:p-5">
          <h3 className="font-bold text-ink dark:text-white">Commodity configuration</h3>
          <p className="text-xs text-ink-muted">How many of {d.mandi?.name ?? 'this mandi'}’s {d.totals.commodities} commodities use each setting</p>
          <div className="mt-4 space-y-3">
            {d.commodity_config.map((c) => (
              <div key={c.key} title={`${c.count} of ${d.totals.commodities}`}>
                <div className="mb-1 flex justify-between text-[13px]">
                  <span className="font-medium text-ink dark:text-slate-200">{c.label}</span>
                  <span className="text-ink-soft dark:text-slate-400">{c.count} / {d.totals.commodities}</span>
                </div>
                <div className="h-2 rounded-full bg-slate-100 dark:bg-white/5">
                  <div className="h-2 rounded-full transition-all" style={{ width: `${(c.count / maxCfg) * 100}%`, background: barColor }} />
                </div>
              </div>
            ))}
          </div>
        </Card>
        <Card className="p-4 sm:p-5">
          <h3 className="font-bold text-ink dark:text-white">Team</h3>
          <p className="text-xs text-ink-muted">{d.totals.profiles} profiles · {d.totals.active_profiles} active</p>
          <div className="mt-4 space-y-3">
            {d.profiles_by_role.map((r) => (
              <div key={r.role}>
                <div className="mb-1 flex justify-between text-[13px]">
                  <span className="font-medium text-ink dark:text-slate-200">{roleLabel[r.role]}s</span>
                  <span className="text-ink-soft dark:text-slate-400">{r.count}</span>
                </div>
                <div className="h-2 rounded-full bg-slate-100 dark:bg-white/5">
                  <div className="h-2 rounded-full" style={{ width: `${(r.count / totalProfiles) * 100}%`, background: barColor }} />
                </div>
              </div>
            ))}
          </div>
          <Link to="/profiles" className="mt-5 inline-flex items-center gap-1 text-sm font-semibold text-brand-600 hover:underline dark:text-brand-300">
            Manage profiles <ArrowRight className="h-4 w-4" />
          </Link>
        </Card>
      </div>
    </div>
  );
}
