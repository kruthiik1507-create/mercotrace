package com.mercotrace.app.domain

import com.mercotrace.app.data.Commodity
import com.mercotrace.app.data.CommodityUpdate
import com.mercotrace.app.data.DeductionRule
import com.mercotrace.app.data.RoundoffBand
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/* Same rules and calculation as the website (web/src/pages/commodities/draft.ts, web/src/lib/calc.ts)
 * and the server (backend/app/schemas.py, backend/app/calc.py). */

private val keys = AtomicLong()
fun newKey() = "r" + keys.incrementAndGet()

val GST_RATES = listOf(0, 5, 12, 18, 28)

data class RuleRow(val key: String = newKey(), val min: String = "", val max: String = "", val deduct: String = "") {
    val isBlank get() = min.isBlank() && max.isBlank() && deduct.isBlank()
}

data class BandRow(val key: String = newKey(), val from: String = "", val to: String = "", val target: String = "")

fun defaultBands() = listOf(BandRow(from = "0", to = "0.5", target = "0"), BandRow(from = "0.51", to = "1", target = "1"))

data class Draft(
    val rate: String = "",
    val minW: String = "",
    val maxW: String = "",
    val commission: String = "0",
    val userFee: String = "0",
    val gst: Boolean = false,
    val hsn: String = "",
    val gstRate: String = "",
    val prefix: String = "",
    val deduction: Boolean = false,
    val roundoff: Boolean = false,
    val hamali: Boolean = false,
    val hamaliRate: String = "",
    val rules: List<RuleRow> = emptyList(),
    val bands: List<BandRow> = emptyList(),
) {
    /** Comparable form ignoring row keys, for "unsaved changes" detection. */
    fun signature(): String = listOf(
        rate, minW, maxW, commission, userFee, gst, hsn, gstRate, prefix, deduction, roundoff, hamali, hamaliRate,
        rules.map { listOf(it.min, it.max, it.deduct) }, bands.map { listOf(it.from, it.to, it.target) },
    ).toString()
}

fun fmt(n: Double?): String {
    if (n == null) return ""
    return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString()
}

fun Commodity.toDraft() = Draft(
    rate = fmt(rateUnitKg),
    minW = fmt(minWeightKg),
    maxW = fmt(maxWeightKg),
    commission = fmt(commissionPct),
    userFee = fmt(userFeePct),
    gst = gstEnabled,
    hsn = hsnCode ?: "",
    gstRate = gstRatePct?.let { fmt(it) } ?: "",
    prefix = billPrefix ?: "",
    deduction = deductionEnabled,
    roundoff = roundoffEnabled,
    hamali = hamaliEnabled,
    hamaliRate = fmt(hamaliRatePerBag),
    rules = if (deductionRules.isNotEmpty()) deductionRules.map { RuleRow(min = fmt(it.minKg), max = fmt(it.maxKg), deduct = fmt(it.deductKg)) }
    else if (deductionEnabled) listOf(RuleRow()) else emptyList(),
    bands = roundoffBands.map { BandRow(from = fmt(it.fromDecimal), to = fmt(it.toDecimal), target = fmt(it.target)) },
)

/** null = blank, NaN = not a number. */
fun parseNum(v: String): Double? {
    val t = v.trim().replace(',', '.')
    if (t.isEmpty()) return null
    if (!Regex("""^-?\d*\.?\d+$|^-?\d+\.$""").matches(t)) return Double.NaN
    return t.toDouble()
}

data class Errors(
    val fields: Map<String, String> = emptyMap(),
    val ruleRows: Map<String, String> = emptyMap(),
    val bandRows: Map<String, String> = emptyMap(),
) {
    val isEmpty get() = fields.isEmpty() && ruleRows.isEmpty() && bandRows.isEmpty()
    operator fun get(field: String) = fields[field]
}

private data class RangeP(val key: String, val min: Double, val max: Double)

private fun h(x: Double) = (x * 100).roundToLong()
private fun twoDp(x: Double) = abs(x * 100 - Math.round(x * 100)) < 1e-9
private fun Double.g() = fmt(this)

fun validate(d: Draft): Errors {
    val e = mutableMapOf<String, String>()
    fun num(v: String, field: String, label: String, required: Boolean = false, min: Double? = null, max: Double? = null, gt: Double? = null): Double? {
        val n = parseNum(v)
        if (n == null) {
            if (required) e[field] = "$label is required"
            return null
        }
        if (n.isNaN()) { e[field] = "Enter a valid number"; return null }
        if (gt != null && n <= gt) { e[field] = "$label must be greater than ${gt.g()}"; return null }
        if (min != null && n < min) { e[field] = "$label cannot be less than ${min.g()}"; return null }
        if (max != null && n > max) { e[field] = "$label cannot be more than ${max.g()}"; return null }
        return n
    }

    num(d.rate, "rate", "Rate per unit", required = true, gt = 0.0, max = 10000.0)
    val minW = num(d.minW, "minW", "Min weight", min = 0.0, max = 1_000_000.0)
    val maxW = num(d.maxW, "maxW", "Max weight", min = 0.0, max = 1_000_000.0)
    if (minW != null && maxW != null && minW >= maxW) e["maxW"] = "Max weight must be greater than min weight"
    num(d.commission, "commission", "Commission %", required = true, min = 0.0, max = 100.0)
    num(d.userFee, "userFee", "User fee %", required = true, min = 0.0, max = 100.0)
    if (d.gst) {
        if (!Regex("""^(\d{4}|\d{6}|\d{8})$""").matches(d.hsn.trim())) e["hsn"] = "HSN code must be 4, 6 or 8 digits"
        val gr = d.gstRate.toDoubleOrNull()
        if (gr == null || !GST_RATES.contains(gr.toInt())) e["gstRate"] = "Select a GST rate"
    }
    if (d.prefix.isNotBlank() && !Regex("^[A-Za-z0-9]{1,6}$").matches(d.prefix.trim())) e["prefix"] = "Use 1–6 letters or digits (e.g. DC, PK)"
    if (d.hamali) num(d.hamaliRate, "hamaliRate", "Hamali rate per bag", required = true, gt = 0.0, max = 100000.0)

    // Deduction rules
    val rows = mutableMapOf<String, String>()
    val parsed = mutableListOf<RangeP>()
    for (r in d.rules) {
        if (r.isBlank) {
            if (d.deduction && d.rules.size > 1) rows[r.key] = "Fill in this rule or remove it"
            continue
        }
        val mn = parseNum(r.min); val mx = parseNum(r.max); val dd = parseNum(r.deduct)
        when {
            mn == null || mx == null || dd == null -> rows[r.key] = "Fill in Min, Max and Deduct kg"
            mn.isNaN() || mx.isNaN() || dd.isNaN() -> rows[r.key] = "Enter valid numbers"
            mn < 0 -> rows[r.key] = "Min kg cannot be negative"
            mx <= mn -> rows[r.key] = "Max kg must be greater than Min kg"
            dd <= 0 -> rows[r.key] = "Deduct kg must be greater than 0"
            dd >= mx -> rows[r.key] = "Deduct kg must be less than Max kg"
            else -> parsed += RangeP(r.key, mn, mx)
        }
    }
    parsed.sortBy { it.min }
    for (i in 1 until parsed.size) if (parsed[i].min <= parsed[i - 1].max) rows[parsed[i].key] = "This range overlaps another rule"
    if (d.deduction && d.rules.none { !it.isBlank }) e["rules"] = "Add at least one deduction rule, or turn Deduction off"

    // Round-off bands
    val brows = mutableMapOf<String, String>()
    val bands = mutableListOf<RangeP>()
    for (b in d.bands) {
        val f = parseNum(b.from); val t = parseNum(b.to); val g = parseNum(b.target)
        when {
            f == null || t == null || g == null -> brows[b.key] = "Fill in from, to and target"
            f.isNaN() || t.isNaN() || g.isNaN() -> brows[b.key] = "Enter valid numbers"
            listOf(f, t, g).any { it < 0 || it > 1 } -> brows[b.key] = "Values must be between 0 and 1"
            !listOf(f, t, g).all(::twoDp) -> brows[b.key] = "Use steps of 0.01"
            f > t -> brows[b.key] = "'From' must not exceed 'to'"
            else -> bands += RangeP(b.key, f, t)
        }
    }
    if (d.roundoff && d.bands.isEmpty()) e["bands"] = "Add round-off bands covering 0 to 1, or turn Round-off off"
    if (brows.isEmpty() && bands.isNotEmpty()) {
        bands.sortBy { it.min }
        if (h(bands.first().min) != 0L) e["bands"] = "Bands must start at 0"
        else if (h(bands.last().max) != 100L) e["bands"] = "Bands must end at 1"
        else for (i in 1 until bands.size) {
            val expect = h(bands[i - 1].max) + 1
            if (h(bands[i].min) != expect) {
                e["bands"] = "No gaps or overlaps allowed: after ${bands[i - 1].max.g()} the next band must start at ${String.format(java.util.Locale.US, "%.2f", expect / 100.0)}"
                break
            }
        }
    }
    return Errors(e, rows, brows)
}

fun Draft.toUpdate(name: String, version: Int): CommodityUpdate {
    fun n(v: String) = parseNum(v)?.takeIf { !it.isNaN() }
    return CommodityUpdate(
        version = version,
        name = name,
        rateUnitKg = n(rate),
        minWeightKg = n(minW),
        maxWeightKg = n(maxW),
        commissionPct = n(commission) ?: 0.0,
        userFeePct = n(userFee) ?: 0.0,
        gstEnabled = gst,
        hsnCode = if (gst) hsn.trim() else null,
        gstRatePct = if (gst) n(gstRate) else null,
        billPrefix = prefix.trim().uppercase().ifEmpty { null },
        deductionEnabled = deduction,
        roundoffEnabled = roundoff,
        hamaliEnabled = hamali,
        hamaliRatePerBag = if (hamali) n(hamaliRate) else null,
        deductionRules = rules.filter { !it.isBlank }.map { DeductionRule(n(it.min) ?: 0.0, n(it.max) ?: 0.0, n(it.deduct) ?: 0.0) },
        roundoffBands = bands.map { RoundoffBand(n(it.from) ?: 0.0, n(it.to) ?: 0.0, n(it.target) ?: 0.0) },
    )
}

// ───────── Calculation (preview) ─────────
data class CalcResult(
    val grossKg: Double, val deductedKg: Double, val netKg: Double, val finalKg: Double,
    val goodsValue: Double, val commission: Double, val userFee: Double, val gst: Double, val hamali: Double,
    val outlier: Boolean, val ruleNo: Int?, val bandTarget: Double?,
)

private fun money(x: Double) = BigDecimal.valueOf(x).setScale(2, RoundingMode.HALF_UP).toDouble()

fun calculate(d: Draft, weightKg: Double, rate: Double, bags: Int): CalcResult {
    fun n(v: String) = parseNum(v)?.takeIf { !it.isNaN() }
    val wH = (weightKg * 100).roundToLong()
    var deductedH = 0L
    var ruleNo: Int? = null
    var netH = wH
    if (d.deduction) {
        val rules = d.rules.mapNotNull { r ->
            val a = n(r.min); val b = n(r.max); val c = n(r.deduct)
            if (a != null && b != null && c != null) Triple(a, b, c) else null
        }.sortedBy { it.first }
        val w3 = wH * 10
        for ((i, r) in rules.withIndex()) {
            if ((r.first * 1000).roundToLong() <= w3 && w3 <= (r.second * 1000).roundToLong()) {
                deductedH = (r.third * 100).roundToLong(); ruleNo = i + 1; break
            }
        }
        netH = maxOf(wH - deductedH, 0L)
    }
    var finalH = netH
    var bandTarget: Double? = null
    if (d.roundoff) {
        val bands = d.bands.mapNotNull { b ->
            val a = n(b.from); val c = n(b.to); val t = n(b.target)
            if (a != null && c != null && t != null) Triple(a, c, t) else null
        }.sortedBy { it.first }
        val wholeH = floor(finalH / 100.0).toLong() * 100
        val fracH = finalH - wholeH
        for (b in bands) {
            if (h(b.first) <= fracH && fracH <= h(b.second)) {
                finalH = wholeH + h(b.third); bandTarget = b.third; break
            }
        }
    }
    val final = finalH / 100.0
    val unit = n(d.rate)
    val value = if (unit != null && unit > 0) final / unit * rate else 0.0
    val w = wH / 100.0
    val minW = n(d.minW); val maxW = n(d.maxW)
    return CalcResult(
        grossKg = w, deductedKg = deductedH / 100.0, netKg = netH / 100.0, finalKg = final,
        goodsValue = money(value),
        commission = money(value * (n(d.commission) ?: 0.0) / 100),
        userFee = money(value * (n(d.userFee) ?: 0.0) / 100),
        gst = if (d.gst) money(value * (n(d.gstRate) ?: 0.0) / 100) else 0.0,
        hamali = if (d.hamali) money((n(d.hamaliRate) ?: 0.0) * bags) else 0.0,
        outlier = (minW != null && w < minW) || (maxW != null && w > maxW),
        ruleNo = ruleNo, bandTarget = bandTarget,
    )
}
