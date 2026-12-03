import clsx from 'clsx';
import { Box, Building2, ChevronDown, Plus, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { useMe } from '../../auth/AuthContext';
import { useSession } from '../../auth/SessionContext';
import { Button, ConfirmDialog, EmptyState, ErrorState, Field, Input, Modal, PageLoader } from '../../components/ui';
import { api, ApiError } from '../../lib/api';
import { fmtNum } from '../../lib/format';
import type { Commodity, CommodityStats } from '../../lib/types';
import { CommodityEditor } from './CommodityEditor';

interface ListResp {
  items: Commodity[];
  stats: CommodityStats;
}

const STAT_CARDS = [
  { key: 'commodities', label: 'Commodities', border: 'border-l-[#6366f1]', num: 'text-ink dark:text-white' },
  { key: 'with_hsn', label: 'With HSN', border: 'border-l-[#22b45e]', num: 'text-[#22a356]' },
  { key: 'deduction_enabled', label: 'Deduction Enabled', border: 'border-l-[#8b5cf6]', num: 'text-[#7c3aed]' },
  { key: 'hamali_enabled', label: 'Hamali Enabled', border: 'border-l-[#e7a028]', num: 'text-[#d98b0b]' },
] as const;

function subtitle(c: Commodity) {
  const rate = c.rate_unit_kg != null ? `per ${fmtNum(c.rate_unit_kg)}kg` : 'Not set';
  return `Rate: ${rate} · Prefix: ${c.bill_prefix ?? 'Not set'}`;
}

function AddCommodityModal({ open, onClose, mandiId, onCreated }: {
  open: boolean;
  onClose: () => void;
  mandiId: number;
  onCreated: (c: Commodity) => void;
}) {
  const [name, setName] = useState('');
  const [err, setErr] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    if (open) {
      setName('');
      setErr(null);
    }
  }, [open]);
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const n = name.trim().replace(/\s+/g, ' ');
    if (!n) return setErr('Commodity name is required');
    if (n.length > 60) return setErr('Use at most 60 characters');
    setBusy(true);
    try {
      const c = await api<Commodity>('/api/commodities', { method: 'POST', json: { mandi_id: mandiId, name: n } });
      toast.success(`${c.name} added — now set its rate and charges`);
      onCreated(c);
      onClose();
    } catch (e2) {
      setErr(e2 instanceof ApiError ? e2.message : 'Could not add commodity');
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Add Commodity"
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button variant="gradient" type="submit" form="add-commodity" loading={busy}>
            {!busy && <Plus className="h-4 w-4" />} Add Commodity
          </Button>
        </>
      }
    >
      <form id="add-commodity" onSubmit={submit} noValidate>
        <Field label="Commodity name" required error={err} htmlFor="cname" hint="e.g. Chilli, Potato, Dry Chilli, Onion">
          <Input id="cname" value={name} maxLength={60} invalid={!!err} onChange={(e) => setName(e.target.value)} placeholder="Enter commodity name" />
        </Field>
      </form>
    </Modal>
  );
}

export default function CommoditiesPage() {
  const me = useMe();
  const { mandi, mandisLoading } = useSession();
  const qc = useQueryClient();
  const canEdit = me.role !== 'staff';
  const [expanded, setExpanded] = useState<number | null>(null);
  const [adding, setAdding] = useState(false);
  const [toDelete, setToDelete] = useState<Commodity | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [pendingCollapse, setPendingCollapse] = useState<number | null | undefined>(undefined);
  const dirtyRef = useRef(false);
  const qk = ['commodities', mandi?.id];

  const listQ = useQuery({
    queryKey: qk,
    queryFn: () => api<ListResp>(`/api/commodities?mandi_id=${mandi!.id}`),
    enabled: !!mandi,
  });

  useEffect(() => {
    setExpanded(null);
  }, [mandi?.id]);

  // The open commodity was deleted on another device → close it cleanly.
  useEffect(() => {
    if (expanded !== null && listQ.data && !listQ.data.items.some((c) => c.id === expanded)) {
      dirtyRef.current = false;
      setExpanded(null);
      toast.info('The commodity you had open was deleted on another device');
    }
  }, [listQ.data, expanded]);

  useEffect(() => {
    const warn =(e: BeforeUnloadEvent) => {
      if (dirtyRef.current) e.preventDefault();
    };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, []);

  const onDirty = useCallback((d: boolean) => {
    dirtyRef.current = d;
  }, []);

  const requestExpand = (id: number | null) => {
    if (dirtyRef.current && expanded !== null && id !== expanded) setPendingCollapse(id);
    else setExpanded(id);
  };

  const replaceInCache = (c: Commodity) =>
    qc.setQueryData<ListResp>(qk, (old) => {
      if (!old) return old;
      const items = old.items.map((x) => (x.id === c.id ? c : x));
      return {
        items,
        stats: {
          commodities: items.length,
          with_hsn: items.filter((x) => x.hsn_code).length,
          deduction_enabled: items.filter((x) => x.deduction_enabled).length,
          hamali_enabled: items.filter((x) => x.hamali_enabled).length,
        },
      };
    });

  const doDelete = async () => {
    if (!toDelete) return;
    setDeleting(true);
    try {
      await api(`/api/commodities/${toDelete.id}`, { method: 'DELETE' });
      toast.success(`${toDelete.name} deleted`);
      if (expanded === toDelete.id) {
        dirtyRef.current = false;
        setExpanded(null);
      }
      setToDelete(null);
      await qc.invalidateQueries({ queryKey: qk });
    } catch (e) {
      toast.error(e instanceof ApiError ? e.message : 'Could not delete');
    } finally {
      setDeleting(false);
    }
  };

  if (mandisLoading) return <PageLoader />;
  if (!mandi)
    return (
      <EmptyState
        icon={<Building2 className="h-6 w-6" />}
        title="No mandi selected"
        text={me.role === 'admin' ? 'Create a mandi from the “Select Mandi” menu at the top.' : 'Ask your administrator to give you access to a mandi.'}
      />
    );

  const data = listQ.data;
  const stats = data?.stats;

  return (
    <div className="animate-fade-in">
      <div className="mb-4 px-1">
        <h2 className="flex items-center gap-2.5 text-[19px] font-bold text-ink dark:text-white">
          <Box className="h-5 w-5 text-brand-500" /> Commodity Settings
        </h2>
        <p className="mt-0.5 text-[13.5px] text-ink-soft dark:text-slate-400">
          {stats ? `${stats.commodities} commodit${stats.commodities === 1 ? 'y' : 'ies'} configured` : 'Loading…'} · Rates, deductions &amp; charges
          <span className="hidden sm:inline"> · {mandi.name}</span>
        </p>
      </div>

      <div className="mb-4 grid grid-cols-2 gap-3 sm:gap-4 xl:grid-cols-4">
        {STAT_CARDS.map((s) => (
          <div
            key={s.key}
            className={clsx(
              'rounded-2xl border border-l-[3px] border-slate-100 bg-white px-4 py-3.5 shadow-card sm:px-5 dark:border-panel-line dark:bg-panel-dark',
              s.border,
            )}
          >
            <div className="text-[11px] font-semibold uppercase tracking-wide text-ink-soft dark:text-slate-400">{s.label}</div>
            <div className={clsx('mt-1 text-[26px] font-bold leading-none', s.num)}>{stats ? stats[s.key] : '–'}</div>
          </div>
        ))}
      </div>

      {canEdit && (
        <button
          onClick={() => setAdding(true)}
          className="mb-4 flex h-[54px] w-full items-center justify-center gap-2 rounded-2xl bg-brand-gradient text-[16px] font-semibold text-white shadow-lift transition hover:brightness-105 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-brand-200"
        >
          <Plus className="h-5 w-5" /> Add Commodity
        </button>
      )}

      {listQ.isLoading && <PageLoader />}
      {listQ.isError && <ErrorState message={(listQ.error as Error).message} onRetry={() => listQ.refetch()} />}
      {data && data.items.length === 0 && (
        <EmptyState
          icon={<Box className="h-6 w-6" />}
          title="No commodities yet"
          text={canEdit ? 'Add your first commodity to set its rate, deductions and charges.' : 'No commodities have been configured for this mandi.'}
        />
      )}

      <div className="space-y-3">
        {data?.items.map((c) => {
          const open = expanded === c.id;
          return (
            <div
              key={c.id}
              className={clsx(
                'rounded-2xl border border-slate-100 bg-white shadow-card transition dark:border-panel-line dark:bg-panel-dark',
                open && 'ring-1 ring-brand-100 dark:ring-brand-500/20',
              )}
            >
              <div className={clsx('flex items-center gap-3 px-3 py-3 sm:gap-4 sm:px-4 sm:py-4', open && 'border-b border-slate-100 dark:border-panel-line')}>
                <button
                  onClick={() => requestExpand(open ? null : c.id)}
                  aria-expanded={open}
                  aria-controls={`c${c.id}`}
                  className="flex min-w-0 flex-1 items-center gap-3 text-left sm:gap-4"
                >
                  <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-avatar-gradient text-[15px] font-bold text-white shadow-md">
                    {c.name.charAt(0).toUpperCase()}
                  </span>
                  <span className="min-w-0">
                    <span className="block truncate text-[15px] font-semibold text-ink dark:text-white">{c.name}</span>
                    <span className="block truncate text-[12.5px] text-ink-soft dark:text-slate-400">{subtitle(c)}</span>
                  </span>
                </button>
                {canEdit && (
                  <button
                    onClick={() => setToDelete(c)}
                    aria-label={`Delete ${c.name}`}
                    className="rounded-lg p-2 text-rose-500 transition hover:bg-rose-50 dark:hover:bg-rose-500/10"
                  >
                    <Trash2 className="h-[18px] w-[18px]" />
                  </button>
                )}
                <button
                  onClick={() => requestExpand(open ? null : c.id)}
                  aria-label={open ? `Collapse ${c.name}` : `Expand ${c.name}`}
                  className="rounded-lg p-2 text-ink-soft transition hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-white/5"
                >
                  <ChevronDown className={clsx('h-5 w-5 transition-transform', open && 'rotate-180')} />
                </button>
              </div>
              {open && (
                <CommodityEditor
                  key={c.id}
                  commodity={c}
                  canEdit={canEdit}
                  onDirtyChange={onDirty}
                  onSaved={replaceInCache}
                />
              )}
            </div>
          );
        })}
      </div>

      <AddCommodityModal
        open={adding}
        onClose={() => setAdding(false)}
        mandiId={mandi.id}
        onCreated={async (c) => {
          await qc.invalidateQueries({ queryKey: qk });
          dirtyRef.current = false;
          setExpanded(c.id);
          setTimeout(() => document.getElementById(`c${c.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 150);
        }}
      />
      <ConfirmDialog
        open={!!toDelete}
        title={`Delete ${toDelete?.name ?? ''}?`}
        message={
          <>
            This permanently removes <b>{toDelete?.name}</b> and all its rates, deduction rules and round-off bands from{' '}
            <b>{mandi.name}</b>. This cannot be undone.
          </>
        }
        onConfirm={doDelete}
        onClose={() => setToDelete(null)}
        loading={deleting}
      />
      <ConfirmDialog
        open={pendingCollapse !== undefined}
        title="Discard unsaved changes?"
        message="You have changes in this commodity that are not saved yet."
        confirmLabel="Discard changes"
        onConfirm={() => {
          dirtyRef.current = false;
          setExpanded(pendingCollapse ?? null);
          setPendingCollapse(undefined);
        }}
        onClose={() => setPendingCollapse(undefined)}
      />
    </div>
  );
}
