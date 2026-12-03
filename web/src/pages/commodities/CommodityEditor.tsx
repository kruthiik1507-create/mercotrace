import clsx from 'clsx';
import { Calculator, Plus, RotateCcw, Save, Trash2, TriangleAlert } from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type InputHTMLAttributes } from 'react';
import { toast } from 'sonner';
import { Button, inputClass, inputErr, Toggle } from '../../components/ui';
import { api, ApiError } from '../../lib/api';
import { calculate } from '../../lib/calc';
import { fmtMoney, fmtNum, parseNum } from '../../lib/format';
import type { Commodity } from '../../lib/types';
import {
  DEFAULT_BANDS,
  fromServer,
  GST_RATES,
  hasErrors,
  key,
  signature,
  toCalcSettings,
  toPayload,
  validate,
  type Draft,
} from './draft';
import { FieldError, Section, SubLabel, tones, type Tone } from './Section';

function TInput({ tone, invalid, className, ...rest }: InputHTMLAttributes<HTMLInputElement> & { tone: Tone; invalid?: boolean }) {
  return (
    <input
      aria-invalid={invalid || undefined}
      className={clsx(inputClass, 'h-[46px]', invalid ? inputErr : tones[tone].input, className)}
      {...rest}
    />
  );
}

const q = (v: string) => {
  const n = parseNum(v);
  return n == null || Number.isNaN(n) ? '?' : fmtNum(n);
};

export function CommodityEditor({
  commodity,
  canEdit,
  onSaved,
  onDirtyChange,
}: {
  commodity: Commodity;
  canEdit: boolean;
  onSaved: (c: Commodity) => void;
  onDirtyChange: (dirty: boolean) => void;
}) {
  const [base, setBase] = useState<Commodity>(commodity);
  const [draft, setDraft] = useState<Draft>(() => fromServer(commodity));
  const [baseSig, setBaseSig] = useState(() => signature(fromServer(commodity)));
  const [showErrors, setShowErrors] = useState(false);
  const [saving, setSaving] = useState(false);
  const [conflict, setConflict] = useState<Commodity | null>(null);
  const [calcIn, setCalcIn] = useState({ weight: '36.38', rate: '1000', bags: '1' });
  const id = `c${commodity.id}`;

  const dirty = signature(draft) !== baseSig;
  const errors = useMemo(() => validate(draft), [draft]);
  const shown = showErrors ? errors : {};
  const dirtyRef = useRef(dirty);
  dirtyRef.current = dirty;

  useEffect(() => onDirtyChange(dirty), [dirty, onDirtyChange]);

  const adopt = (c: Commodity) => {
    const d = fromServer(c);
    setBase(c);
    setDraft(d);
    setBaseSig(signature(d));
    setConflict(null);
    setShowErrors(false);
  };

  // A newer version arrived from the server (another device saved).
  useEffect(() => {
    if (commodity.version === base.version) return;
    if (commodity.version < base.version) return;
    if (!dirtyRef.current) adopt(commodity);
    else setConflict(commodity);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [commodity.version]);

  const set = <K extends keyof Draft>(k: K, v: Draft[K]) => setDraft((d) => ({ ...d, [k]: v }));
  const numInput = (k: keyof Draft) => ({
    value: draft[k] as string,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => set(k, e.target.value.replace(',', '.') as never),
    inputMode: 'decimal' as const,
    disabled: !canEdit,
  });

  const save = async () => {
    setShowErrors(true);
    if (hasErrors(errors)) {
      toast.error('Please fix the highlighted fields');
      setTimeout(() => document.querySelector(`#${id} [aria-invalid="true"], #${id} [role="alert"]`)?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 50);
      return;
    }
    setSaving(true);
    try {
      const saved = await api<Commodity>(`/api/commodities/${base.id}`, {
        method: 'PUT',
        json: toPayload(draft, base.name, base.version),
      });
      adopt(saved);
      onSaved(saved);
      toast.success(`${saved.name} settings saved`);
    } catch (e) {
      if (e instanceof ApiError && e.status === 409 && /another device/i.test(e.message)) {
        const latest = await api<Commodity>(`/api/commodities/${base.id}`).catch(() => null);
        if (latest) setConflict(latest);
        toast.error(e.message);
      } else {
        toast.error(e instanceof ApiError ? e.message : 'Could not save settings');
      }
    } finally {
      setSaving(false);
    }
  };

  const discard = () => adopt(base);

  // ── Live previews ──
  const rulePreview = draft.rules.map(
    (r, i) => `Rule #${i + 1}: If ${q(r.min)} ≤ W ≤ ${q(r.max)} → Net = W − ${q(r.deduct)}kg`,
  );
  const settings = toCalcSettings(draft);
  const example = useMemo(() => {
    const sample = 36.38;
    const res = calculate({ ...settings, roundoff_enabled: true, deduction_enabled: draft.deduction }, sample, 0);
    if (!settings.roundoff_bands.length) return null;
    const dec = (res.net_weight_kg - Math.floor(res.net_weight_kg)).toFixed(2);
    const head = res.deducted_kg ? `EXAMPLE (AFTER ${fmtNum(res.deducted_kg)} KG DEDUCTION)` : 'EXAMPLE';
    const ded = res.deducted_kg ? `${sample} − ${fmtNum(res.deducted_kg)} = ${res.net_weight_kg.toFixed(2)} → ` : `${sample} → `;
    const tail = res.band_target == null ? 'no band matches' : `target ${res.band_target} = ${fmtNum(res.final_weight_kg)} kg`;
    return { head, line: `${ded}decimal ${dec} → ${tail}` };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [JSON.stringify(settings), draft.deduction]);

  const calc = useMemo(() => {
    const w = parseNum(calcIn.weight), r = parseNum(calcIn.rate), b = parseNum(calcIn.bags);
    if (w == null || Number.isNaN(w) || w <= 0 || r == null || Number.isNaN(r) || r < 0) return null;
    return calculate(settings, w, r, b != null && !Number.isNaN(b) && b >= 0 ? Math.floor(b) : 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [JSON.stringify(settings), calcIn]);

  const rowBtn = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-white shadow-sm transition hover:brightness-105 disabled:opacity-50';

  return (
    <div id={id} className="space-y-4 px-3 pb-4 pt-4 sm:px-4">
      {!canEdit && (
        <div className="rounded-xl bg-slate-50 px-4 py-2.5 text-sm text-ink-soft dark:bg-white/5 dark:text-slate-300">
          View only — staff accounts can view commodity settings but not change them.
        </div>
      )}
      {conflict && (
        <div role="alert" className="flex flex-col gap-3 rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-900 sm:flex-row sm:items-center dark:border-amber-400/30 dark:bg-amber-500/10 dark:text-amber-200">
          <TriangleAlert className="h-5 w-5 shrink-0" />
          <span className="flex-1">
            These settings were changed on another device while you were editing.
          </span>
          <div className="flex gap-2">
            <Button size="sm" variant="secondary" onClick={() => adopt(conflict)}>Load latest</Button>
            <Button
              size="sm"
              onClick={() => {
                setBase(conflict);
                setConflict(null);
                toast.info('Your edits are kept. Save to overwrite the other change.');
              }}
            >
              Keep mine
            </Button>
          </div>
        </div>
      )}

      {/* RATE PER UNIT */}
      <Section tone="blue" title="Rate per unit (kg)" required>
        <TInput tone="blue" placeholder="e.g., 90 for Rate per 90kg" aria-label="Rate per unit (kg)" invalid={!!shown.rate} {...numInput('rate')} />
        <FieldError>{shown.rate}</FieldError>
        <p className="mt-2 text-[12px] text-[#7d86a8] dark:text-blue-200/60">
          All financial calculations use this as denominator: Final Price = (Weight ÷ Unit) × Rate
        </p>
      </Section>

      {/* WEIGHT ALARM RANGE */}
      <Section tone="amber" title="Weight alarm range">
        <div className="grid grid-cols-2 gap-3">
          <div>
            <SubLabel tone="amber" htmlFor={`${id}-minw`}>Min Weight (kg)</SubLabel>
            <TInput id={`${id}-minw`} tone="amber" placeholder="e.g., 10" invalid={!!shown.minW} {...numInput('minW')} />
            <FieldError>{shown.minW}</FieldError>
          </div>
          <div>
            <SubLabel tone="amber" htmlFor={`${id}-maxw`}>Max Weight (kg)</SubLabel>
            <TInput id={`${id}-maxw`} tone="amber" placeholder="e.g., 500" invalid={!!shown.maxW} {...numInput('maxW')} />
            <FieldError>{shown.maxW}</FieldError>
          </div>
        </div>
        <div className={clsx('mt-3 flex items-start gap-2.5 rounded-xl px-3.5 py-2.5 text-[12.5px]', tones.amber.note)}>
          <TriangleAlert className="mt-0.5 h-4 w-4 shrink-0 text-[#e08a14]" />
          <span>Weight outside this range raises an outlier alert. Does <b>not</b> block the transaction.</span>
        </div>
      </Section>

      {/* PRICE FORMULA */}
      <Section tone="gray">
        <div className="text-[12.5px] font-medium text-ink-soft dark:text-slate-300">📐 Price Formula</div>
        <code className="mt-1 block font-mono text-[13.5px] text-ink dark:text-slate-100">
          Final Price = (Actual Weight ÷ {q(draft.rate)}) × Rate
        </code>
      </Section>

      {/* COMMISSION & USER FEE */}
      <Section tone="green" title="Commission & user fee">
        <div className="grid grid-cols-2 gap-3">
          <div>
            <SubLabel tone="green" htmlFor={`${id}-com`}>Commission %</SubLabel>
            <TInput id={`${id}-com`} tone="green" placeholder="0" invalid={!!shown.commission} {...numInput('commission')} />
            <FieldError>{shown.commission}</FieldError>
          </div>
          <div>
            <SubLabel tone="green" htmlFor={`${id}-fee`}>User Fee %</SubLabel>
            <TInput id={`${id}-fee`} tone="green" placeholder="0" invalid={!!shown.userFee} {...numInput('userFee')} />
            <FieldError>{shown.userFee}</FieldError>
          </div>
        </div>
      </Section>

      {/* GST */}
      <Section
        tone="slate"
        title="Is GST applicable to this commodity?"
        action={<Toggle checked={draft.gst} onChange={(v) => set('gst', v)} label="GST applicable" disabled={!canEdit} />}
        className="py-5"
      >
        {draft.gst && (
          <div className="grid grid-cols-2 gap-3">
            <div>
              <SubLabel tone="slate" htmlFor={`${id}-hsn`}>HSN Code</SubLabel>
              <TInput
                id={`${id}-hsn`}
                tone="slate"
                placeholder="e.g., 0904"
                inputMode="numeric"
                maxLength={8}
                value={draft.hsn}
                disabled={!canEdit}
                invalid={!!shown.hsn}
                onChange={(e) => set('hsn', e.target.value.replace(/\D/g, ''))}
              />
              <FieldError>{shown.hsn}</FieldError>
            </div>
            <div>
              <SubLabel tone="slate" htmlFor={`${id}-gstr`}>GST Rate %</SubLabel>
              <select
                id={`${id}-gstr`}
                value={draft.gstRate}
                disabled={!canEdit}
                aria-invalid={!!shown.gstRate || undefined}
                onChange={(e) => set('gstRate', e.target.value)}
                className={clsx(inputClass, 'h-[46px]', shown.gstRate ? inputErr : tones.slate.input)}
              >
                <option value="">Select rate</option>
                {GST_RATES.map((r) => (
                  <option key={r} value={String(r)}>{r}%</option>
                ))}
              </select>
              <FieldError>{shown.gstRate}</FieldError>
            </div>
          </div>
        )}
      </Section>

      {/* BILL PREFIX */}
      <Section tone="plain" title="Bill prefix">
        <TInput
          tone="plain"
          placeholder="e.g., ON, DC, PK"
          aria-label="Bill prefix"
          maxLength={6}
          value={draft.prefix}
          disabled={!canEdit}
          invalid={!!shown.prefix}
          onChange={(e) => set('prefix', e.target.value.toUpperCase().replace(/\s/g, ''))}
        />
        <FieldError>{shown.prefix}</FieldError>
        <p className="mt-2 text-[12px] text-ink-muted">Bill format: Prefix + Serial (e.g., PK123456)</p>
      </Section>

      {/* CALCULATION TYPE */}
      <Section tone="purple" title="Calculation type">
        <div className="divide-y divide-[#ece5fb] dark:divide-violet-400/15">
          <div className="flex items-center gap-4 pb-3">
            <div className="flex-1">
              <div className="text-[15px] font-semibold text-ink dark:text-white">Deduction</div>
              <div className={clsx('text-[12px]', tones.purple.sub)}>Subtract kg by weight slab (can combine with round-off)</div>
            </div>
            <Toggle
              checked={draft.deduction}
              disabled={!canEdit}
              label="Deduction"
              onChange={(v) =>
                setDraft((d) => ({
                  ...d,
                  deduction: v,
                  rules: v && d.rules.length === 0 ? [{ key: key(), min: '', max: '', deduct: '' }] : d.rules,
                }))
              }
            />
          </div>
          <div className="flex items-center gap-4 pt-3">
            <div className="flex-1">
              <div className="text-[15px] font-semibold text-ink dark:text-white">Round-off</div>
              <div className={clsx('text-[12px]', tones.purple.sub)}>
                Decimal bands from 0 to 1 (no gaps). Set round target per band (e.g. 0.5, 0.8, 1 = next whole kg). Applied after deduction when both are on.
              </div>
            </div>
            <Toggle
              checked={draft.roundoff}
              disabled={!canEdit}
              label="Round-off"
              onChange={(v) =>
                setDraft((d) => ({
                  ...d,
                  roundoff: v,
                  bands: v && d.bands.length === 0 ? DEFAULT_BANDS.map((b) => ({ ...b, key: key() })) : d.bands,
                }))
              }
            />
          </div>
        </div>
      </Section>

      {/* DEDUCTION RULES */}
      {draft.deduction && (
        <Section
          tone="orange"
          title="Deduction rules"
          subtitle="Define weight-range based deduction rules. Ranges must not overlap."
          action={
            canEdit && (
              <button
                type="button"
                aria-label="Add deduction rule"
                disabled={draft.rules.length >= 20}
                onClick={() => set('rules', [...draft.rules, { key: key(), min: '', max: '', deduct: '' }])}
                className={clsx(rowBtn, 'bg-[#f5a524]')}
              >
                <Plus className="h-5 w-5" />
              </button>
            )
          }
        >
          <div className="space-y-2.5">
            {draft.rules.map((r, i) => {
              const err = shown.ruleRows?.[r.key];
              const upd = (f: 'min' | 'max' | 'deduct', v: string) =>
                set('rules', draft.rules.map((x) => (x.key === r.key ? { ...x, [f]: v.replace(',', '.') } : x)));
              return (
                <div key={r.key}>
                  <div className="flex items-center gap-1.5 sm:gap-2.5">
                    <TInput tone="orange" placeholder="Min kg" aria-label={`Rule ${i + 1} min kg`} inputMode="decimal" value={r.min} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('min', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    <span className="text-ink-muted">–</span>
                    <TInput tone="orange" placeholder="Max kg" aria-label={`Rule ${i + 1} max kg`} inputMode="decimal" value={r.max} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('max', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    <span className="text-ink-muted">→</span>
                    <TInput tone="orange" placeholder="Deduct kg" aria-label={`Rule ${i + 1} deduct kg`} inputMode="decimal" value={r.deduct} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('deduct', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    {canEdit && (
                      <button
                        type="button"
                        aria-label={`Remove rule ${i + 1}`}
                        onClick={() => set('rules', draft.rules.filter((x) => x.key !== r.key))}
                        className="shrink-0 rounded-lg p-1.5 text-rose-500 transition hover:bg-rose-50 dark:hover:bg-rose-500/10"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                  <FieldError>{err}</FieldError>
                </div>
              );
            })}
            {draft.rules.length === 0 && <p className={clsx('text-sm', tones.orange.sub)}>No rules yet — tap + to add one.</p>}
          </div>
          <FieldError>{shown.rules}</FieldError>
          {rulePreview.length > 0 && (
            <div className={clsx('mt-3 rounded-xl px-3.5 py-2.5', tones.orange.note)}>
              <div className="text-[11px] font-semibold uppercase tracking-wide opacity-80">Rule preview</div>
              {rulePreview.map((l) => (
                <code key={l} className="block font-mono text-[12.5px]">{l}</code>
              ))}
            </div>
          )}
        </Section>
      )}

      {/* ROUND-OFF BANDS */}
      {draft.roundoff && (
        <Section
          tone="sky"
          title="Round-off decimal bands"
          subtitle="Bands cover 0 to 1 with no gaps (step 0.01). Target 0 = lower whole kg, 1 = next whole kg, 0.5 = half kg, etc."
          action={
            canEdit && (
              <button
                type="button"
                aria-label="Add round-off band"
                disabled={draft.bands.length >= 20}
                onClick={() => set('bands', [...draft.bands, { key: key(), from: '', to: '', target: '' }])}
                className={clsx(rowBtn, 'bg-[#5aaae8]')}
              >
                <Plus className="h-5 w-5" />
              </button>
            )
          }
        >
          <div className="space-y-2.5">
            {draft.bands.map((b, i) => {
              const err = shown.bandRows?.[b.key];
              const upd = (f: 'from' | 'to' | 'target', v: string) =>
                set('bands', draft.bands.map((x) => (x.key === b.key ? { ...x, [f]: v.replace(',', '.') } : x)));
              return (
                <div key={b.key}>
                  <div className="flex items-center gap-1.5 sm:gap-2.5">
                    <TInput tone="sky" placeholder="From" aria-label={`Band ${i + 1} from`} inputMode="decimal" value={b.from} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('from', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    <span className="text-ink-muted">–</span>
                    <TInput tone="sky" placeholder="To" aria-label={`Band ${i + 1} to`} inputMode="decimal" value={b.to} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('to', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    <span className="text-ink-muted">→</span>
                    <TInput tone="sky" placeholder="Target" aria-label={`Band ${i + 1} target`} inputMode="decimal" value={b.target} disabled={!canEdit} invalid={!!err} onChange={(e) => upd('target', e.target.value)} className="min-w-0 px-2.5 sm:px-3.5" />
                    {canEdit && (
                      <button
                        type="button"
                        aria-label={`Remove band ${i + 1}`}
                        onClick={() => set('bands', draft.bands.filter((x) => x.key !== b.key))}
                        className="shrink-0 rounded-lg p-1.5 text-rose-500 transition hover:bg-rose-50 dark:hover:bg-rose-500/10"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                  <FieldError>{err}</FieldError>
                </div>
              );
            })}
          </div>
          <FieldError>{shown.bands}</FieldError>
          {example && (
            <div className={clsx('mt-3 rounded-xl px-3.5 py-2.5', tones.sky.note)}>
              <div className="text-[11px] font-semibold uppercase tracking-wide opacity-80">{example.head}</div>
              <code className="block font-mono text-[12.5px]">{example.line}</code>
            </div>
          )}
        </Section>
      )}

      {/* HAMALI */}
      <Section
        tone="rose"
        title="Hamali / unloading charges (auto-calculated)"
        subtitle="Charged per bag on every bill for this commodity: Hamali = Number of bags × Rate per bag."
        action={<Toggle checked={draft.hamali} onChange={(v) => set('hamali', v)} label="Hamali enabled" disabled={!canEdit} />}
      >
        {draft.hamali && (
          <div className="max-w-sm">
            <SubLabel tone="rose" htmlFor={`${id}-ham`}>Rate per bag (₹)</SubLabel>
            <TInput id={`${id}-ham`} tone="rose" placeholder="e.g., 12" invalid={!!shown.hamaliRate} {...numInput('hamaliRate')} />
            <FieldError>{shown.hamaliRate}</FieldError>
          </div>
        )}
      </Section>

      {/* TEST CALCULATION */}
      <Section tone="slate" title={<span className="inline-flex items-center gap-1.5"><Calculator className="h-3.5 w-3.5" />Test calculation</span>} subtitle="Try these settings on a sample lot before saving. Nothing here is stored.">
        <div className="grid grid-cols-3 gap-2.5 sm:gap-3">
          {(
            [
              ['weight', 'Gross weight (kg)'],
              ['rate', `Rate (₹ per ${q(draft.rate)} kg)`],
              ['bags', 'Bags'],
            ] as const
          ).map(([f, label]) => (
            <div key={f}>
              <SubLabel tone="slate" htmlFor={`${id}-t-${f}`}>{label}</SubLabel>
              <TInput id={`${id}-t-${f}`} tone="slate" inputMode="decimal" value={calcIn[f]} onChange={(e) => setCalcIn((c) => ({ ...c, [f]: e.target.value }))} className="px-2.5 sm:px-3.5" />
            </div>
          ))}
        </div>
        {calc && (
          <dl className="mt-3 grid grid-cols-2 gap-x-6 gap-y-1.5 rounded-xl bg-white px-4 py-3 text-[13px] sm:grid-cols-3 dark:bg-white/5">
            {[
              ['Net weight', `${fmtNum(calc.final_weight_kg, 2)} kg`],
              ['Goods value', settings.rate_unit_kg ? fmtMoney(calc.goods_value) : 'Set rate first'],
              ['Commission', fmtMoney(calc.commission)],
              ['User fee', fmtMoney(calc.user_fee)],
              ['GST', draft.gst ? fmtMoney(calc.gst) : 'Not applicable'],
              ['Hamali', draft.hamali ? fmtMoney(calc.hamali) : 'Off'],
            ].map(([k2, v]) => (
              <div key={k2} className="flex justify-between gap-2 sm:block">
                <dt className="text-ink-muted">{k2}</dt>
                <dd className="font-semibold text-ink dark:text-white">{v}</dd>
              </div>
            ))}
            {calc.weight_outlier && (
              <div className="col-span-full mt-1 flex items-center gap-2 text-[12.5px] font-medium text-amber-700 dark:text-amber-300">
                <TriangleAlert className="h-4 w-4" /> Outlier alert: weight is outside the alarm range
              </div>
            )}
          </dl>
        )}
      </Section>

      {/* SAVE BAR */}
      {canEdit && (
        <div
          className={clsx(
                        'z-10 flex items-center gap-3 rounded-2xl border px-4 py-3 transition',
            dirty || conflict
              ? 'sticky bottom-3 border-brand-200 bg-white shadow-lg dark:border-brand-500/30 dark:bg-panel-dark'
              : 'border-slate-100 bg-white dark:border-panel-line dark:bg-panel-dark',
          )}
        >
          <span className="hidden flex-1 text-sm text-ink-soft sm:block dark:text-slate-300">
            {dirty ? 'You have unsaved changes' : 'All changes saved'}
          </span>
          <Button variant="secondary" onClick={discard} disabled={!dirty || saving} className="flex-1 sm:flex-none">
            <RotateCcw className="h-4 w-4" /> Discard
          </Button>
          <Button variant="gradient" onClick={save} loading={saving} disabled={!dirty && !conflict} className="flex-1 sm:flex-none">
            {!saving && <Save className="h-4 w-4" />} Save Changes
          </Button>
        </div>
      )}
    </div>
  );
}
