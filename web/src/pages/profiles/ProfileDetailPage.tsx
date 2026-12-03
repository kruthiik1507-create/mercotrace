import clsx from 'clsx';
import { ArrowLeft, Building2, Clock, KeyRound, Mail, Pencil, Phone, ShieldCheck, Trash2, UserRound } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { toast } from 'sonner';
import { useMe } from '../../auth/AuthContext';
import { Button, Card, ConfirmDialog, EmptyState, ErrorState, Field, Input, Modal, PageLoader } from '../../components/ui';
import { api, ApiError, updateCachedUser } from '../../lib/api';
import { fmtDateTime, initials, roleLabel } from '../../lib/format';
import type { User } from '../../lib/types';
import { ProfileFormModal } from './ProfileForm';
import { roleChip, StatusChip } from './ProfilesPage';

function ChangePasswordModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [cur, setCur] = useState('');
  const [pw, setPw] = useState('');
  const [pw2, setPw2] = useState('');
  const [err, setErr] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const er: Record<string, string> = {};
    if (!cur) er.cur = 'Enter your current password';
    if (pw.length < 8 || !/[A-Za-z]/.test(pw) || !/\d/.test(pw)) er.pw = 'At least 8 characters with letters and numbers';
    if (pw !== pw2) er.pw2 = 'Passwords do not match';
    setErr(er);
    if (Object.keys(er).length) return;
    setBusy(true);
    try {
      await api('/api/auth/change-password', { method: 'POST', json: { current_password: cur, new_password: pw } });
      toast.success('Password changed');
      setCur(''); setPw(''); setPw2('');
      onClose();
    } catch (e2) {
      setErr({ cur: e2 instanceof ApiError ? e2.message : 'Could not change password' });
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal open={open} onClose={onClose} title="Change password" size="sm"
      footer={<><Button variant="secondary" onClick={onClose}>Cancel</Button><Button type="submit" form="cpw" loading={busy}>Change password</Button></>}>
      <form id="cpw" onSubmit={submit} noValidate className="space-y-4">
        <Field label="Current password" error={err.cur} htmlFor="cpw-cur"><Input id="cpw-cur" type="password" autoComplete="current-password" value={cur} invalid={!!err.cur} onChange={(e) => setCur(e.target.value)} /></Field>
        <Field label="New password" error={err.pw} htmlFor="cpw-new"><Input id="cpw-new" type="password" autoComplete="new-password" value={pw} invalid={!!err.pw} onChange={(e) => setPw(e.target.value)} /></Field>
        <Field label="Confirm new password" error={err.pw2} htmlFor="cpw-new2"><Input id="cpw-new2" type="password" autoComplete="new-password" value={pw2} invalid={!!err.pw2} onChange={(e) => setPw2(e.target.value)} /></Field>
      </form>
    </Modal>
  );
}

function Row({ icon: Icon, label, children }: { icon: typeof Mail; label: string; children: React.ReactNode }) {
  return (
    <div className="flex items-start gap-3 py-3">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600 dark:bg-brand-500/10 dark:text-brand-300"><Icon className="h-4 w-4" /></span>
      <div className="min-w-0">
        <div className="text-xs font-medium text-ink-muted">{label}</div>
        <div className="break-words text-[15px] font-medium text-ink dark:text-slate-100">{children}</div>
      </div>
    </div>
  );
}

export default function ProfileDetailPage() {
  const { id } = useParams();
  const me = useMe();
  const nav = useNavigate();
  const qc = useQueryClient();
  const userId = id === 'me' ? me.id : Number(id);
  const isAdmin = me.role === 'admin';
  const isSelf = userId === me.id;
  const [editing, setEditing] = useState(false);
  const [pwOpen, setPwOpen] = useState(false);
  const [del, setDel] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const q = useQuery({ queryKey: ['user', userId], queryFn: () => api<User>(`/api/users/${userId}`), enabled: Number.isFinite(userId) });

  if (q.isLoading) return <PageLoader />;
  if (q.isError) {
    const e = q.error as ApiError;
    return e.status === 404 ? (
      <EmptyState icon={<UserRound className="h-6 w-6" />} title="Profile not found" text="It may have been deleted on another device." action={<Link to="/profiles"><Button variant="secondary">Back to profiles</Button></Link>} />
    ) : (
      <ErrorState message={e.message} onRetry={() => q.refetch()} />
    );
  }
  const u = q.data!;

  const doDelete = async () => {
    setDeleting(true);
    try {
      await api(`/api/users/${u.id}`, { method: 'DELETE' });
      toast.success(`${u.full_name} deleted`);
      qc.invalidateQueries({ queryKey: ['users'] });
      qc.removeQueries({ queryKey: ['user', u.id] });
      nav('/profiles', { replace: true });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : 'Could not delete profile');
      setDeleting(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl animate-fade-in">
      <Link to="/profiles" className="mb-4 inline-flex items-center gap-1.5 px-1 text-sm font-medium text-ink-soft hover:text-brand-600 dark:text-slate-400">
        <ArrowLeft className="h-4 w-4" /> All profiles
      </Link>

      <Card className="overflow-hidden">
        <div className="h-24 bg-brand-gradient sm:h-28" />
        <div className="px-5 pb-5 sm:px-6">
          <div className="-mt-10 flex flex-col gap-4 sm:-mt-12 sm:flex-row sm:items-end">
            <span className="flex h-20 w-20 items-center justify-center rounded-2xl bg-avatar-gradient text-2xl font-bold text-white shadow-lg ring-4 ring-white sm:h-24 sm:w-24 dark:ring-panel-dark">
              {initials(u.full_name)}
            </span>
            <div className="min-w-0 flex-1">
              <h2 className="truncate text-xl font-bold text-ink dark:text-white">{u.full_name}</h2>
              <div className="mt-1 flex flex-wrap items-center gap-2 text-sm text-ink-muted">
                <span>@{u.username}</span>
                <span className={clsx('rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1', roleChip[u.role])}>{roleLabel[u.role]}</span>
                <StatusChip active={u.is_active} />
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              {(isAdmin || isSelf) && (
                <Button variant="secondary" onClick={() => setEditing(true)}><Pencil className="h-4 w-4" /> Edit</Button>
              )}
              {isSelf && <Button variant="secondary" onClick={() => setPwOpen(true)}><KeyRound className="h-4 w-4" /> Change password</Button>}
              {isAdmin && !isSelf && <Button variant="danger" onClick={() => setDel(true)}><Trash2 className="h-4 w-4" /> Delete</Button>}
            </div>
          </div>
        </div>
      </Card>

      <div className="mt-4 grid gap-4 md:grid-cols-2">
        <Card className="px-5 py-2">
          <h3 className="pt-3 text-sm font-bold uppercase tracking-wide text-ink-soft dark:text-slate-400">Contact</h3>
          <div className="divide-y divide-slate-100 dark:divide-panel-line">
            <Row icon={Phone} label="Mobile">{u.phone ?? '—'}</Row>
            <Row icon={Mail} label="Email">{u.email ?? '—'}</Row>
          </div>
        </Card>
        <Card className="px-5 py-2">
          <h3 className="pt-3 text-sm font-bold uppercase tracking-wide text-ink-soft dark:text-slate-400">Access</h3>
          <div className="divide-y divide-slate-100 dark:divide-panel-line">
            <Row icon={ShieldCheck} label="Role">{roleLabel[u.role]}</Row>
            <Row icon={Building2} label="Mandis">{u.role === 'admin' ? 'All mandis' : u.mandis.map((m) => m.name).join(', ') || 'None assigned'}</Row>
            <Row icon={Clock} label="Last sign-in">{fmtDateTime(u.last_login_at)}</Row>
            <Row icon={UserRound} label="Profile created">{fmtDateTime(u.created_at)}</Row>
          </div>
        </Card>
      </div>

      <ProfileFormModal
        open={editing}
        user={u}
        adminMode={isAdmin}
        onClose={() => setEditing(false)}
        onSaved={(saved) => {
          qc.setQueryData(['user', saved.id], saved);
          qc.invalidateQueries({ queryKey: ['users'] });
          if (saved.id === me.id) updateCachedUser(saved);
        }}
      />
      <ChangePasswordModal open={pwOpen} onClose={() => setPwOpen(false)} />
      <ConfirmDialog
        open={del}
        title="Delete profile?"
        message={<>This permanently deletes <b>{u.full_name}</b> (@{u.username}). They will be signed out of the website and the app immediately.</>}
        onConfirm={doDelete}
        onClose={() => setDel(false)}
        loading={deleting}
      />
    </div>
  );
}
