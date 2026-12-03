/**
 * Editable draft of a commodity (all inputs kept as strings) + client-side validation that
 * mirrors the server rules in backend/app/schemas.py (the server re-validates everything).
 */
import { parseNum } from '../../lib/format';
import type { Commodity } from '../../lib/types';
import type { CalcSettings } from '../../lib/calc';

export const GST_RATES = [0, 5, 12, 18, 28];
export const DEFAULT_BANDS = [
  { from: '0', to: '0.5', target: '0' },
  { from: '0.51', to: '1', target: '1' },
];

let k = 0;
export const key = () => `r${++k}`;

export interface RuleRow { key: string; min: string; max: string; deduct: string }
export interface BandRow { key: string; from: string; to: string; target: string }

export interface Draft {
  rate: string;
  minW: string;
  maxW: string;
  commission: string;
  userFee: string;
  gst: boolean;
  hsn: string;
  gstRate: string;
  prefix: string;
  deduction: boolean;
  roundoff: boolean;
  hamali: boolean;
  hamaliRate: string;
  rules: RuleRow[];
  bands: BandRow[];
}

const s = (n: number | null | undefined) => (n == null ? '' : String(n));

export function fromServer(c: Commodity): Draft {
  return {
    rate: s(c.rate_unit_kg),
    minW: s(c.min_weight_kg),
    maxW: s(c.max_weight_kg),
    commission: s(c.commission_pct),
    userFee: s(c.user_fee_pct),
    gst: c.gst_enabled,
    hsn: c.hsn_code ?? '',
    gstRate: s(c.gst_rate_pct),
    prefix: c.bill_prefix ?? '',
    deduction: c.deduction_enabled,
    roundoff: c.roundoff_enabled,
    hamali: c.hamali_enabled,
    hamaliRate: s(c.hamali_rate_per_bag),
    rules: c.deduction_rules.length
      ? c.deduction_rules.map((r) => ({ key: key(), min: s(r.min_kg), max: s(r.max_kg), deduct: s(r.deduct_kg) }))
      : c.deduction_enabled
        ? [{ key: key(), min: '', max: '', deduct: '' }]
        : [],
    bands: c.roundoff_bands.map((b) => ({ key: key(), from: s(b.from_decimal), to: s(b.to_decimal), target: s(b.target) })),
  };
}

/** Comparable form (ignores row keys) for dirty checking. */
export function signature(d: Draft) {
  return JSON.stringify({
    ...d,
    rules: d.rules.map(({ min, max, deduct }) => [min, max, deduct]),
    bands: d.bands.map(({ from, to, target }) => [from, to, target]),
  });
}

export type Errors = Partial<Record<
  'rate' | 'minW' | 'maxW' | 'commission' | 'userFee' | 'hsn' | 'gstRate' | 'prefix' | 'hamaliRate' | 'rules' | 'bands',
  string
>> & { ruleRows?: Record<string, string>; bandRows?: Record<string, string> };

const isBlankRule = (r: RuleRow) => !r.min.trim() && !r.max.trim() && !r.deduct.trim();
const h = (x: number) => Math.round(x * 100);
const twoDp = (x: number) => Math.abs(x * 100 - Math.round(x * 100)) < 1e-9;

export function validate(d: Draft): Errors {
  const e: Errors = {};
  const num = (v: string, field: keyof Errors, label: string, opts: { required?: boolean; min?: number; max?: number; gt?: number }) => {
    const n = parseNum(v);
    if (n === null) {
      if (opts.required) e[field] = `${label} is required` as never;
      return null;
    }
    if (Number.isNaN(n)) return (e[field] = 'Enter a valid number' as never), null;
    if (opts.gt !== undefined && !(n > opts.gt)) return (e[field] = `${label} must be greater than ${opts.gt}` as never), null;
    if (opts.min !== undefined && n < opts.min) return (e[field] = `${label} cannot be less than ${opts.min}` as never), null;
    if (opts.max !== undefined && n > opts.max) return (e[field] = `${label} cannot be more than ${opts.max}` as never), null;
    return n;
  };

  num(d.rate, 'rate', 'Rate per unit', { required: true, gt: 0, max: 10000 });
  const minW = num(d.minW, 'minW', 'Min weight', { min: 0, max: 1_000_000 });
  const maxW = num(d.maxW, 'maxW', 'Max weight', { min: 0, max: 1_000_000 });
  if (minW != null && maxW != null && minW >= maxW) e.maxW = 'Max weight must be greater than min weight';
  num(d.commission, 'commission', 'Commission %', { required: true, min: 0, max: 100 });
  num(d.userFee, 'userFee', 'User fee %', { required: true, min: 0, max: 100 });

  if (d.gst) {
    if (!/^(\d{4}|\d{6}|\d{8})$/.test(d.hsn.trim())) e.hsn = 'HSN code must be 4, 6 or 8 digits';
    if (d.gstRate === '' || !GST_RATES.includes(Number(d.gstRate))) e.gstRate = 'Select a GST rate';
  }
  if (d.prefix.trim() && !/^[A-Za-z0-9]{1,6}$/.test(d.prefix.trim()))
    e.prefix = 'Use 1–6 letters or digits (e.g. DC, PK)';
  if (d.hamali) num(d.hamaliRate, 'hamaliRate', 'Hamali rate per bag', { required: true, gt: 0, max: 100000 });

  // Deduction rules
  const rows: Record<string, string> = {};
  const parsed: { key: string; min: number; max: number }[] = [];
  const rules = d.rules.filter((r) => !isBlankRule(r));
  for (const r of d.rules) {
    if (isBlankRule(r)) {
      if (d.deduction && d.rules.length > 1) rows[r.key] = 'Fill in this rule or remove it';
      continue;
    }
    const mn = parseNum(r.min), mx = parseNum(r.max), dd = parseNum(r.deduct);
    if (mn === null || mx === null || dd === null) rows[r.key] = 'Fill in Min, Max and Deduct kg';
    else if ([mn, mx, dd].some(Number.isNaN)) rows[r.key] = 'Enter valid numbers';
    else if (mn < 0) rows[r.key] = 'Min kg cannot be negative';
    else if (mx <= mn) rows[r.key] = 'Max kg must be greater than Min kg';
    else if (dd <= 0) rows[r.key] = 'Deduct kg must be greater than 0';
    else if (dd >= mx) rows[r.key] = 'Deduct kg must be less than Max kg';
    else parsed.push({ key: r.key, min: mn, max: mx });
  }
  parsed.sort((a, b) => a.min - b.min);
  for (let i = 1; i < parsed.length; i++) {
    if (parsed[i].min <= parsed[i - 1].max) rows[parsed[i].key] = 'This range overlaps another rule';
  }
  if (d.deduction && rules.length === 0) e.rules = 'Add at least one deduction rule, or turn Deduction off';
  if (Object.keys(rows).length) e.ruleRows = rows;

  // Round-off bands
  const brows: Record<string, string> = {};
  const bands: { key: string; from: number; to: number }[] = [];
  for (const b of d.bands) {
    const f = parseNum(b.from), t = parseNum(b.to), g = parseNum(b.target);
    if (f === null || t === null || g === null) brows[b.key] = 'Fill in from, to and target';
    else if ([f, t, g].some(Number.isNaN)) brows[b.key] = 'Enter valid numbers';
    else if ([f, t, g].some((x) => x < 0 || x > 1)) brows[b.key] = 'Values must be between 0 and 1';
    else if (![f, t, g].every(twoDp)) brows[b.key] = 'Use steps of 0.01';
    else if (f > t) brows[b.key] = "'From' must not exceed 'to'";
    else bands.push({ key: b.key, from: f, to: t });
  }
  if (d.roundoff && d.bands.length === 0) e.bands = 'Add round-off bands covering 0 to 1, or turn Round-off off';
  if (!Object.keys(brows).length && bands.length) {
    bands.sort((a, b) => a.from - b.from);
    if (h(bands[0].from) !== 0) e.bands = 'Bands must start at 0';
    else if (h(bands[bands.length - 1].to) !== 100) e.bands = 'Bands must end at 1';
    else
      for (let i = 1; i < bands.length; i++) {
        const expect = h(bands[i - 1].to) + 1;
        if (h(bands[i].from) !== expect) {
          e.bands = `No gaps or overlaps allowed: after ${bands[i - 1].to} the next band must start at ${(expect / 100).toFixed(2)}`;
          break;
        }
      }
  }
  if (Object.keys(brows).length) e.bandRows = brows;
  return e;
}

export const hasErrors = (e: Errors) => Object.keys(e).length > 0;

/** Request body for PUT /api/commodities/{id}. Only call when validate() returned no errors. */
export function toPayload(d: Draft, name: string, version: number) {
  const n = (v: string) => (v.trim() === '' ? null : Number(v));
  return {
    version,
    name,
    rate_unit_kg: n(d.rate),
    min_weight_kg: n(d.minW),
    max_weight_kg: n(d.maxW),
    commission_pct: n(d.commission) ?? 0,
    user_fee_pct: n(d.userFee) ?? 0,
    gst_enabled: d.gst,
    hsn_code: d.gst ? d.hsn.trim() : null,
    gst_rate_pct: d.gst ? n(d.gstRate) : null,
    bill_prefix: d.prefix.trim() ? d.prefix.trim().toUpperCase() : null,
    deduction_enabled: d.deduction,
    roundoff_enabled: d.roundoff,
    hamali_enabled: d.hamali,
    hamali_rate_per_bag: d.hamali ? n(d.hamaliRate) : null,
    deduction_rules: d.rules
      .filter((r) => !isBlankRule(r))
      .map((r) => ({ min_kg: Number(r.min), max_kg: Number(r.max), deduct_kg: Number(r.deduct) })),
    roundoff_bands: d.bands.map((b) => ({ from_decimal: Number(b.from), to_decimal: Number(b.to), target: Number(b.target) })),
  };
}

/** Settings for the live calculator, tolerant of half-typed values. */
export function toCalcSettings(d: Draft): CalcSettings {
  const n = (v: string) => {
    const x = parseNum(v);
    return x == null || Number.isNaN(x) ? null : x;
  };
  return {
    rate_unit_kg: n(d.rate),
    min_weight_kg: n(d.minW),
    max_weight_kg: n(d.maxW),
    commission_pct: n(d.commission) ?? 0,
    user_fee_pct: n(d.userFee) ?? 0,
    gst_enabled: d.gst,
    gst_rate_pct: n(d.gstRate),
    deduction_enabled: d.deduction,
    roundoff_enabled: d.roundoff,
    hamali_enabled: d.hamali,
    hamali_rate_per_bag: n(d.hamaliRate),
    deduction_rules: d.rules
      .map((r) => ({ min_kg: n(r.min), max_kg: n(r.max), deduct_kg: n(r.deduct) }))
      .filter((r): r is { min_kg: number; max_kg: number; deduct_kg: number } =>
        r.min_kg != null && r.max_kg != null && r.deduct_kg != null),
    roundoff_bands: d.bands
      .map((b) => ({ from_decimal: n(b.from), to_decimal: n(b.to), target: n(b.target) }))
      .filter((b): b is { from_decimal: number; to_decimal: number; target: number } =>
        b.from_decimal != null && b.to_decimal != null && b.target != null),
  };
}
