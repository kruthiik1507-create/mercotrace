/**
 * Live calculation preview. Mirrors backend/app/calc.py step by step
 * (backend/tests/test_calc_parity.py checks both give identical results).
 * Works in integer hundredths to avoid floating-point drift.
 */
export interface CalcSettings {
  rate_unit_kg: number | null;
  min_weight_kg: number | null;
  max_weight_kg: number | null;
  commission_pct: number;
  user_fee_pct: number;
  gst_enabled: boolean;
  gst_rate_pct: number | null;
  deduction_enabled: boolean;
  roundoff_enabled: boolean;
  hamali_enabled: boolean;
  hamali_rate_per_bag: number | null;
  deduction_rules: { min_kg: number; max_kg: number; deduct_kg: number }[];
  roundoff_bands: { from_decimal: number; to_decimal: number; target: number }[];
}

export interface CalcResult {
  gross_weight_kg: number;
  deducted_kg: number;
  net_weight_kg: number;
  final_weight_kg: number;
  goods_value: number;
  commission: number;
  user_fee: number;
  gst: number;
  hamali: number;
  weight_outlier: boolean;
  rule_no: number | null;
  band_target: number | null;
}

const toH = (x: number) => Math.round(x * 100); // hundredths
const money = (x: number) => Math.round((x + Number.EPSILON) * 100) / 100;

export function calculate(c: CalcSettings, weightKg: number, rate: number, bags = 0): CalcResult {
  const wH = toH(weightKg);
  let deductedH = 0;
  let ruleNo: number | null = null;
  let netH = wH;

  if (c.deduction_enabled) {
    const rules = [...c.deduction_rules].sort((a, b) => a.min_kg - b.min_kg);
    // compare with 3-decimal precision like the DB
    const w3 = Math.round(weightKg * 100) * 10;
    for (let i = 0; i < rules.length; i++) {
      const r = rules[i];
      if (Math.round(r.min_kg * 1000) <= w3 && w3 <= Math.round(r.max_kg * 1000)) {
        deductedH = toH(r.deduct_kg);
        ruleNo = i + 1;
        break;
      }
    }
    netH = Math.max(wH - deductedH, 0);
  }

  let finalH = netH;
  let bandTarget: number | null = null;
  if (c.roundoff_enabled && c.roundoff_bands.length) {
    const wholeH = Math.floor(finalH / 100) * 100;
    const fracH = finalH - wholeH;
    for (const b of [...c.roundoff_bands].sort((a, b2) => a.from_decimal - b2.from_decimal)) {
      if (toH(b.from_decimal) <= fracH && fracH <= toH(b.to_decimal)) {
        finalH = wholeH + toH(b.target);
        bandTarget = b.target;
        break;
      }
    }
  }

  const final = finalH / 100;
  const value = c.rate_unit_kg ? (final / c.rate_unit_kg) * rate : 0;
  const commission = (value * (c.commission_pct || 0)) / 100;
  const userFee = (value * (c.user_fee_pct || 0)) / 100;
  const gst = c.gst_enabled && c.gst_rate_pct != null ? (value * c.gst_rate_pct) / 100 : 0;
  const hamali = c.hamali_enabled && c.hamali_rate_per_bag ? c.hamali_rate_per_bag * bags : 0;
  const w = wH / 100;
  const outlier =
    (c.min_weight_kg != null && w < c.min_weight_kg) || (c.max_weight_kg != null && w > c.max_weight_kg);

  return {
    gross_weight_kg: w,
    deducted_kg: deductedH / 100,
    net_weight_kg: netH / 100,
    final_weight_kg: final,
    goods_value: money(value),
    commission: money(commission),
    user_fee: money(userFee),
    gst: money(gst),
    hamali: money(hamali),
    weight_outlier: outlier,
    rule_no: ruleNo,
    band_target: bandTarget,
  };
}
