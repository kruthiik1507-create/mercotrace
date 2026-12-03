import clsx from 'clsx';
import { ChevronRight, Pencil, Search, Trash2, UserPlus, Users } from 'lucide-react';
import { useEffect, useState } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { toast } from 'sonner';
import { useMe } from '../../auth/AuthContext';
import { Button, Card, ConfirmDialog, EmptyState, ErrorState, inputClass, inputOk, PageLoader } from '../../components/ui';
import { api, ApiError } from '../../lib/api';
import { initials, roleLabel, timeAgo } from '../../lib/format';
import type { Role, User } from '../../lib/types';
import { ProfileFormModal } from './ProfileForm';

export const roleChip: Record<Role, string> = {
  admin: 'bg-violet-50 text-violet-700 ring-violet-200 dark:bg-violet-500/15 dark:text-violet-200 dark:ring-violet-400/30',
  trader: 'bg-blue-50 text-blue-700 ring-blue-200 dark:bg-blue-500/15 dark:text-blue-200 dark:ring-blue-400/30',
  staff: 'bg-slate-100 text-slate-700 ring-slate-200 dark:bg-white/10 dark:text-slate-200 dark:ring-white/15',
};

export function StatusChip({ active }: { active: boolean }) {
  return (
    <span className={clsx('inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold', active ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-500/15 dark:text-emerald-300' : 'bg-rose-50 text-rose-700 dark:bg-rose-500/15 dark:text-rose-300')}>
      <span className={clsx('h-1.5 w-1.5 rounded-full', active ? 'bg-emerald-500' : 'bg-rose-500')} />
      {active ? 'Active' : 'Inactive'}
    </span>
  );
}

export default function ProfilesPage() {
  const me = useMe();
  const isAdmin = me.role === 'admin';
  const nav = useNavigate();
  const qc = useQueryClient();
  const [search, setSearch] = useState('');
  const [debounced, setDebounced] = useState('');
  const [role, setRole] = useState<'' | Role>('');
  const [status, setStatus] = useState<'' | 'active' | 'inactive'>('');
  const [form, setForm] = useState<{ open: boolean; user: User | null }>({ open: false, user: null });
  const [toDelete, setToDelete] = useState<User | null>(null);
  const [deleting, setDeleting] = useState(false);

  useEffect(() => {
    const t = setTimeout(() => setDebounced(search.trim()), 250);
    return () => clearTimeout(t);
  }, [search]);

  const params = new URLSearchParams();
  if (debounced) params.set('search', debounced);
  if (role) params.set('role', role);
  if (status) params.set('status', status);
  const q = useQuery({
    queryKey: ['users', debounced, role, status],
    queryFn: () => api<{ items: User[]; total: number }>(`/api/users?${params}`),
    placeholderData: keepPreviousData,
  });

  const doDelete = async () => {
    if (!toDelete) return;
    setDeleting(true);
    try {
      await api(`/api/users/${toDelete.id}`, { method: 'DELETE' });
      toast.success(`${toDelete.full_name} deleted`);
      setToDelete(null);
      qc.invalidateQueries({ queryKey: ['users'] });
      qc.invalidateQueries({ queryKey: ['dashboard'] });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : 'Could not delete profile');
    } finally {
      setDeleting(false);
    }
  };

  const items = q.data?.items ?? [];
  const filtered = !!(debounced || role || status);

  return (
    <div className="animate-fade-in">
      <div className="mb-4 flex flex-col gap-3 px-1 sm:flex-row sm:items-end">
        <div className="flex-1">
          <h2 className="flex items-center gap-2.5 text-[19px] font-bold text-ink dark:text-white">
            <Users className="h-5 w-5 text-brand-500" /> Profiles
          </h2>
          <p className="mt-0.5 text-[13.5px] text-ink-soft dark:text-slate-400">
            Traders and staff who can sign in to the website and the Android app
          </p>
        </div>
        {isAdmin && (
          <Button variant="gradient" onClick={() => setForm({ open: true, user: null })}>
            <UserPlus className="h-4 w-4" /> Add Profile
          </Button>
        )}
      </div>

      <Card className="mb-4 p-3 sm:p-4">
        <div className="grid gap-3 sm:grid-cols-[1fr_180px_180px]">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-muted" />
            <input
              type="search"
              aria-label="Search profiles"
              placeholder="Search by name, username, phone or email"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className={clsx(inputClass, inputOk, 'pl-10')}
            />
          </div>
          <select aria-label="Filter by role" value={role} onChange={(e) => setRole(e.target.value as Role | '')} className={clsx(inputClass, inputOk)}>
            <option value="">All roles</option>
            <option value="admin">Administrator</option>
            <option value="trader">Trader</option>
            <option value="staff">Trader Staff</option>
          </select>
          <select aria-label="Filter by status" value={status} onChange={(e) => setStatus(e.target.value as '' | 'active' | 'inactive')} className={clsx(inputClass, inputOk)}>
            <option value="">All statuses</option>
            <option value="active">Active</option>
            <option value="inactive">Inactive</option>
          </select>
        </div>
      </Card>

      {q.isLoading && <PageLoader />}
      {q.isError && <ErrorState message={(q.error as Error).message} onRetry={() => q.refetch()} />}
      {q.data && items.length === 0 && (
        <EmptyState
          icon={<Users className="h-6 w-6" />}
          title={filtered ? 'No matching profiles' : 'No profiles yet'}
          text={filtered ? 'Try a different search or clear the filters.' : 'Add traders and staff so they can sign in.'}
          action={filtered ? <Button variant="secondary" onClick={() => { setSearch(''); setRole(''); setStatus(''); }}>Clear filters</Button> : undefined}
        />
      )}

      {items.length > 0 && (
        <Card className="overflow-hidden">
          <div className="border-b border-slate-100 px-4 py-2.5 text-xs font-medium text-ink-muted dark:border-panel-line">
            {q.data!.total} profile{q.data!.total === 1 ? '' : 's'}
          </div>
          {/* Desktop table */}
          <table className="hidden w-full text-left text-sm md:table">
            <thead className="bg-slate-50/70 text-[11px] uppercase tracking-wide text-ink-muted dark:bg-white/[0.03]">
              <tr>
                <th className="px-4 py-3 font-semibold">Name</th>
                <th className="px-4 py-3 font-semibold">Role</th>
                <th className="px-4 py-3 font-semibold">Contact</th>
                <th className="px-4 py-3 font-semibold">Mandis</th>
                <th className="px-4 py-3 font-semibold">Status</th>
                <th className="px-4 py-3 font-semibold">Last sign-in</th>
                <th className="px-4 py-3"><span className="sr-only">Actions</span></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-panel-line">
              {items.map((u) => (
                <tr key={u.id} onClick={() => nav(`/profiles/${u.id}`)} className="cursor-pointer transition hover:bg-slate-50/70 dark:hover:bg-white/[0.03]">
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-3">
                      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-avatar-gradient text-xs font-bold text-white">{initials(u.full_name)}</span>
                      <div className="min-w-0">
                        <div className="truncate font-semibold text-ink dark:text-white">
                          {u.full_name} {u.id === me.id && <span className="ml-1 text-xs font-medium text-brand-500">(you)</span>}
                        </div>
                        <div className="truncate text-xs text-ink-muted">@{u.username}</div>
                      </div>
                    </div>
                  </td>
                  <td className="px-4 py-3"><span className={clsx('rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1', roleChip[u.role])}>{roleLabel[u.role]}</span></td>
                  <td className="px-4 py-3 text-ink-soft dark:text-slate-300">
                    <div>{u.phone ?? '—'}</div>
                    <div className="max-w-[200px] truncate text-xs text-ink-muted">{u.email ?? ''}</div>
                  </td>
                  <td className="max-w-[180px] truncate px-4 py-3 text-ink-soft dark:text-slate-300">
                    {u.role === 'admin' ? 'All mandis' : u.mandis.map((m) => m.name).join(', ') || '—'}
                  </td>
                  <td className="px-4 py-3"><StatusChip active={u.is_active} /></td>
                  <td className="px-4 py-3 text-ink-muted">{u.last_login_at ? timeAgo(u.last_login_at) : 'Never'}</td>
                  <td className="px-4 py-3" onClick={(e) => e.stopPropagation()}>
                    {isAdmin && (
                      <div className="flex justify-end gap-1">
                        <button onClick={() => setForm({ open: true, user: u })} aria-label={`Edit ${u.full_name}`} className="rounded-lg p-2 text-ink-soft hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-white/5">
                          <Pencil className="h-4 w-4" />
                        </button>
                        {u.id !== me.id && (
                          <button onClick={() => setToDelete(u)} aria-label={`Delete ${u.full_name}`} className="rounded-lg p-2 text-rose-500 hover:bg-rose-50 dark:hover:bg-rose-500/10">
                            <Trash2 className="h-4 w-4" />
                          </button>
                        )}
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {/* Mobile list */}
          <ul className="divide-y divide-slate-100 md:hidden dark:divide-panel-line">
            {items.map((u) => (
              <li key={u.id}>
                <button onClick={() => nav(`/profiles/${u.id}`)} className="flex w-full items-center gap-3 px-4 py-3 text-left active:bg-slate-50 dark:active:bg-white/5">
                  <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-avatar-gradient text-xs font-bold text-white">{initials(u.full_name)}</span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-semibold text-ink dark:text-white">{u.full_name}{u.id === me.id && <span className="ml-1 text-xs font-medium text-brand-500">(you)</span>}</span>
                    <span className="mt-0.5 flex items-center gap-2 text-xs text-ink-muted">
                      <span className={clsx('rounded-full px-2 py-px font-semibold ring-1', roleChip[u.role])}>{roleLabel[u.role]}</span>
                      {!u.is_active && <span className="font-semibold text-rose-600">Inactive</span>}
                      <span className="truncate">@{u.username}</span>
                    </span>
                  </span>
                  <ChevronRight className="h-4 w-4 text-ink-muted" />
                </button>
              </li>
            ))}
          </ul>
        </Card>
      )}

      <ProfileFormModal
        open={form.open}
        user={form.user}
        adminMode={isAdmin}
        onClose={() => setForm({ open: false, user: null })}
        onSaved={(u) => {
          qc.invalidateQueries({ queryKey: ['users'] });
          qc.setQueryData(['user', u.id], u);
          qc.invalidateQueries({ queryKey: ['dashboard'] });
        }}
      />
      <ConfirmDialog
        open={!!toDelete}
        title="Delete profile?"
        message={<>This permanently deletes <b>{toDelete?.full_name}</b> (@{toDelete?.username}). They will be signed out of the website and the app immediately.</>}
        onConfirm={doDelete}
        onClose={() => setToDelete(null)}
        loading={deleting}
      />
    </div>
  );
}
