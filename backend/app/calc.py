"""Canonical commodity calculation. The web (src/lib/calc.ts) and Android
(domain/Calc.kt) previews implement exactly the same steps, and tests/test_calc.py
checks the web version against this one.

Steps
1. Gross weight W.
2. Deduction (if enabled): find the rule with min ≤ W ≤ max; net = W − deduct (never below 0).
3. Round-off (if enabled): take the decimal part of the net weight (2 decimals), find the band
   from ≤ decimal ≤ to, and replace the decimal part with the band's target
   (0 = lower whole kg, 1 = next whole kg, 0.5 = half kg …).
4. Goods value = (final weight ÷ rate unit) × rate.
5. Commission, user fee and GST are percentages of the goods value; Hamali = bags × rate per bag.
6. Weight alarm: an outlier flag when W is outside [min weight, max weight]. Never blocks.
"""
from decimal import ROUND_FLOOR, ROUND_HALF_UP, Decimal


def _d(x) -> Decimal:
    return Decimal(str(x))


def _money(x: Decimal) -> float:
    return float(x.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP))


def calculate(c, weight_kg: float, rate: float, bags: int = 0) -> dict:
    w = _d(weight_kg).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)
    steps: list[str] = []
    deducted = Decimal(0)
    rule_no = None

    net = w
    if c.deduction_enabled:
        for i, r in enumerate(c.deduction_rules, start=1):
            if _d(r.min_kg) <= w <= _d(r.max_kg):
                deducted = _d(r.deduct_kg)
                rule_no = i
                break
        net = max(w - deducted, Decimal(0))
        if rule_no:
            steps.append(f"Rule #{rule_no}: {w} − {deducted.normalize():f} = {net} kg")
        else:
            steps.append("No deduction rule matches this weight")

    final = net.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)
    if c.roundoff_enabled and c.roundoff_bands:
        whole = final.to_integral_value(rounding=ROUND_FLOOR)
        frac = final - whole
        for b in c.roundoff_bands:
            if _d(b.from_decimal) <= frac <= _d(b.to_decimal):
                final = whole + _d(b.target)
                steps.append(f"Decimal {frac} → target {_d(b.target).normalize():f} = {final.normalize():f} kg")
                break

    unit = _d(c.rate_unit_kg) if c.rate_unit_kg else None
    value = (final / unit * _d(rate)) if unit else Decimal(0)
    commission = value * _d(c.commission_pct) / 100
    user_fee = value * _d(c.user_fee_pct) / 100
    gst = value * _d(c.gst_rate_pct) / 100 if c.gst_enabled and c.gst_rate_pct is not None else Decimal(0)
    hamali = _d(c.hamali_rate_per_bag) * bags if c.hamali_enabled and c.hamali_rate_per_bag else Decimal(0)

    outlier = False
    if c.min_weight_kg is not None and w < _d(c.min_weight_kg):
        outlier = True
    if c.max_weight_kg is not None and w > _d(c.max_weight_kg):
        outlier = True

    return {
        "gross_weight_kg": float(w),
        "deducted_kg": float(deducted),
        "net_weight_kg": float(net),
        "final_weight_kg": float(final),
        "goods_value": _money(value),
        "commission": _money(commission),
        "user_fee": _money(user_fee),
        "gst": _money(gst),
        "hamali": _money(hamali),
        "weight_outlier": outlier,
        "steps": steps,
    }
