import clsx from 'clsx';
import { Eye, EyeOff } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { toast } from 'sonner';
import { Button, Field, Input, inputClass, inputOk, Modal, Toggle } from '../../components/ui';
import { api, ApiError } from '../../lib/api';
import { roleLabel } from '../../lib/format';
import type { Mandi, Role, User } from '../../lib/types';

interface Form {
  username: string;
  full_name: string;
  email: string;
  phone: string;
  role: Role;
  is_active: boolean;
  mandi_ids: number[];
  password: string;
}

type Errs = Partial<Record<keyof Form, string>>;

const empty: Form = { username: '', full_name: '', email: '', phone: '', role: 'trader', is_active: true, mandi_ids: [], password: '' };

function validate(f: Form, creating: boolean, adminMode: boolean): Errs {
  const e: Errs = {};
  if (creating && !/^[a-zA-Z0-9._-]{3,40}$/.test(f.username.trim()))
    e.username = '3–40 characters: letters, numbers, dot, dash or underscore';
  if (f.full_name.trim().replace(/\s+/g, ' ').length < 2) e.full_name = 'Full name is required';
  if (f.email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(f.email.trim())) e.email = 'Enter a valid email address';
  const ph = f.phone.replace(/[\s-]/g, '').replace(/^\+91/, '');
  if (ph && !/^[6-9]\d{9}$/.test(ph)) e.phone = 'Enter a valid 10-digit mobile number';
  if (creating || (adminMode && f.password)) {
    if (f.password.length < 8 || !/[A-Za-z]/.test(f.password) || !/\d/.test(f.password))
      e.password = 'At least 8 characters with letters and numbers';
  }
  if (adminMode && f.role !== 'admin' && f.mandi_ids.length === 0) e.mandi_ids = 'Select at least one mandi';
  return e;
}

/** Create (admin) or edit (admin: everything; self: name/email/phone) a profile. */
export function ProfileFormModal({
  open,
  onClose,
  user,
  adminMode,
  onSaved,
}: {
  open: boolean;
  onClose: () => void;
  user: User | null; // null = create
  adminMode: boolean;
  onSaved: (u: User) => void;
}) {
  const creating = !user;
  const [f, setF] = useState<Form>(empty);
  const [touched, setTouched] = useState(false);
  const [serverErr, setServerErr] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [showPw, setShowPw] = useState(false);
  const mandisQ = useQuery({ queryKey: ['mandis'], queryFn: () => api<Mandi[]>('/api/mandis'), enabled: open && adminMode });

  useEffect(() => {
    if (!open) return;
    setTouched(false);
    setServerErr(null);
    setShowPw(false);
    setF(
      user
        ? {
            username: user.username,
            full_name: user.full_name,
            email: user.email ?? '',
            phone: user.phone ?? '',
            role: user.role,
            is_active: user.is_active,
            mandi_ids: user.mandis.map((m) => m.id),
            password: '',
          }
        : { ...empty, mandi_ids: [] },
    );
  }, [open, user]);

  const errs = validate(f, creating, adminMode);
  const shown = touched ? errs : {};
  const set = <K extends keyof Form>(k: K, v: Form[K]) => setF((p) => ({ ...p, [k]: v }));

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setTouched(true);
    setServerErr(null);
    if (Object.keys(errs).length) return;
    setBusy(true);
    const body = {
      full_name: f.full_name,
      email: f.email.trim() || null,
      phone: f.phone.trim() || null,
      role: f.role,
      is_active: f.is_active,
      mandi_ids: f.mandi_ids,
    };
    try {
      const saved = creating
        ? await api<User>('/api/users', { method: 'POST', json: { ...body, username: f.username.trim(), password: f.password } })
        : await api<User>(`/api/users/${user!.id}`, {
            method: 'PUT',
            json: { ...body, version: user!.version, password: adminMode && f.password ? f.password : null },
          });
      toast.success(creating ? `Profile for ${saved.full_name} created` : 'Profile updated');
      onSaved(saved);
      onClose();
    } catch (e2) {
      setServerErr(e2 instanceof ApiError ? e2.message : 'Could not save profile');
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={creating ? 'Add Profile' : 'Edit Profile'}
      size="lg"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button variant="gradient" type="submit" form="profile-form" loading={busy}>
            {creating ? 'Create Profile' : 'Save Changes'}
          </Button>
        </>
      }
    >
      <form id="profile-form" onSubmit={submit} noValidate className="grid gap-4 sm:grid-cols-2">
        {serverErr && (
          <div role="alert" className="col-span-full rounded-xl bg-rose-50 px-4 py-3 text-sm font-medium text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">
            {serverErr}
          </div>
        )}
        <Field label="Full name" required error={shown.full_name} htmlFor="pf-name">
          <Input id="pf-name" value={f.full_name} maxLength={120} invalid={!!shown.full_name} onChange={(e) => set('full_name', e.target.value)} placeholder="e.g. Ravi Kumar" />
        </Field>
        <Field label="Username" required={creating} error={shown.username} htmlFor="pf-user" hint={creating ? 'Used to sign in. Cannot be changed later.' : 'Username cannot be changed.'}>
          <Input id="pf-user" value={f.username} disabled={!creating} autoCapitalize="none" maxLength={40} invalid={!!shown.username} onChange={(e) => set('username', e.target.value.toLowerCase())} placeholder="e.g. ravi.k" />
        </Field>
        <Field label="Mobile number" error={shown.phone} htmlFor="pf-phone">
          <Input id="pf-phone" inputMode="tel" value={f.phone} maxLength={16} invalid={!!shown.phone} onChange={(e) => set('phone', e.target.value)} placeholder="10-digit mobile" />
        </Field>
        <Field label="Email" error={shown.email} htmlFor="pf-email">
          <Input id="pf-email" type="email" value={f.email} maxLength={254} invalid={!!shown.email} onChange={(e) => set('email', e.target.value)} placeholder="name@example.com" />
        </Field>

        {adminMode && (
          <>
            <Field label="Role" required htmlFor="pf-role" hint={f.role === 'staff' ? 'Staff can view commodity settings but not change them.' : f.role === 'admin' ? 'Admins manage profiles and all mandis.' : 'Traders can manage commodity settings of their mandis.'}>
              <select id="pf-role" value={f.role} onChange={(e) => set('role', e.target.value as Role)} className={clsx(inputClass, inputOk)}>
                {(['admin', 'trader', 'staff'] as Role[]).map((r) => (
                  <option key={r} value={r}>{roleLabel[r]}</option>
                ))}
              </select>
            </Field>
            <Field label={creating ? 'Password' : 'Reset password'} required={creating} error={shown.password} htmlFor="pf-pw" hint={creating ? 'At least 8 characters with letters and numbers.' : 'Leave blank to keep the current password.'}>
              <div className="relative">
                <Input id="pf-pw" type={showPw ? 'text' : 'password'} autoComplete="new-password" value={f.password} maxLength={128} invalid={!!shown.password} onChange={(e) => set('password', e.target.value)} className="pr-11" />
                <button type="button" onClick={() => setShowPw((s) => !s)} aria-label={showPw ? 'Hide password' : 'Show password'} className="absolute right-2 top-1/2 -translate-y-1/2 rounded-lg p-1.5 text-ink-muted hover:text-ink">
                  {showPw ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </Field>
            <div className="col-span-full">
              <div className="mb-1.5 text-sm font-medium text-ink dark:text-slate-200">
                Mandi access{f.role !== 'admin' && <span className="ml-0.5 text-rose-500">*</span>}
                {f.role === 'admin' && <span className="ml-2 text-xs font-normal text-ink-muted">Admins can access every mandi</span>}
              </div>
              <div className="flex flex-wrap gap-2">
                {(mandisQ.data ?? []).map((m) => {
                  const on = f.mandi_ids.includes(m.id);
                  return (
                    <button
                      type="button"
                      key={m.id}
                      aria-pressed={on}
                      onClick={() => set('mandi_ids', on ? f.mandi_ids.filter((x) => x !== m.id) : [...f.mandi_ids, m.id])}
                      className={clsx(
                        'rounded-full border px-3.5 py-1.5 text-sm font-medium transition',
                        on
                          ? 'border-brand-400 bg-brand-50 text-brand-700 dark:border-brand-400/50 dark:bg-brand-500/15 dark:text-brand-200'
                          : 'border-slate-200 text-ink-soft hover:bg-slate-50 dark:border-panel-line dark:text-slate-300 dark:hover:bg-white/5',
                      )}
                    >
                      {m.name}
                    </button>
                  );
                })}
              </div>
              {shown.mandi_ids && <p className="mt-1.5 text-xs font-medium text-rose-600">{shown.mandi_ids}</p>}
            </div>
            <div className="col-span-full flex items-center justify-between rounded-xl bg-slate-50 px-4 py-3 dark:bg-white/5">
              <div>
                <div className="text-sm font-semibold text-ink dark:text-white">Active account</div>
                <div className="text-xs text-ink-muted">Inactive profiles cannot sign in on the website or the app.</div>
              </div>
              <Toggle checked={f.is_active} onChange={(v) => set('is_active', v)} label="Active account" />
            </div>
          </>
        )}
      </form>
    </Modal>
  );
}
