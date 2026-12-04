package com.mercotrace.app.ui.commodity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mercotrace.app.data.Commodity
import com.mercotrace.app.domain.BandRow
import com.mercotrace.app.domain.Draft
import com.mercotrace.app.domain.GST_RATES
import com.mercotrace.app.domain.RuleRow
import com.mercotrace.app.domain.calculate
import com.mercotrace.app.domain.defaultBands
import com.mercotrace.app.domain.fmt
import com.mercotrace.app.domain.parseNum
import com.mercotrace.app.ui.components.AppCard
import com.mercotrace.app.ui.components.AppField
import com.mercotrace.app.ui.components.Avatar
import com.mercotrace.app.ui.components.BrandSwitch
import com.mercotrace.app.ui.components.ConfirmDialog
import com.mercotrace.app.ui.components.Dot
import com.mercotrace.app.ui.components.EmptyState
import com.mercotrace.app.ui.components.ErrorBox
import com.mercotrace.app.ui.components.ErrorText
import com.mercotrace.app.ui.components.GradientButton
import com.mercotrace.app.ui.components.Loading
import com.mercotrace.app.ui.components.SecondaryButton
import com.mercotrace.app.ui.session
import com.mercotrace.app.ui.sessionViewModel
import com.mercotrace.app.ui.theme.LocalExtra
import com.mercotrace.app.ui.theme.Tone
import com.mercotrace.app.ui.theme.Tones
import java.text.NumberFormat
import java.util.Locale

private fun q(v: String): String {
    val n = parseNum(v)
    return if (n == null || n.isNaN()) "?" else fmt(n)
}

private val inr = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

fun subtitleOf(c: Commodity): String {
    val rate = c.rateUnitKg?.let { "per ${fmt(it)}kg" } ?: "Not set"
    return "Rate: $rate · Prefix: ${c.billPrefix ?: "Not set"}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommoditiesScreen() {
    val vm = sessionViewModel { CommodityViewModel(it) }
    val ui by vm.ui.collectAsState()
    val s = session()
    val user by s.user.collectAsState()
    val canEdit = user?.role != "staff"
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Commodity?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var pendingSwitch by remember { mutableStateOf<Pair<Boolean, Commodity?>?>(null) } // (wants, target) when dirty
    val listState = rememberLazyListState()
    val x = LocalExtra.current

    fun requestOpen(c: Commodity?) {
        val ed = ui.editor
        if (ed != null && ed.dirty && ed.base.id != c?.id) pendingSwitch = true to c
        else if (c == null || ed?.base?.id == c.id) vm.close() else vm.open(c)
    }

    if (ui.mandiId == null && !ui.loading) {
        Box(Modifier.padding(16.dp)) {
            EmptyState(Icons.Outlined.Apartment, "No mandi selected", if (user?.isAdmin == true) "Create a mandi on the website, then select it here." else "Ask your administrator to give you access to a mandi.")
        }
        return
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = { vm.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = if (ui.editor != null && canEdit) 96.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(Modifier.padding(horizontal = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Inventory2, null, tint = Color(0xFF6366F1), modifier = Modifier.size(20.dp))
                            Text("Commodity Settings", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = x.text, modifier = Modifier.padding(start = 8.dp))
                        }
                        val n = ui.stats?.commodities
                        Text(
                            (if (n == null) "Loading…" else "$n ${if (n == 1) "commodity" else "commodities"} configured") + " · Rates, deductions & charges",
                            fontSize = 13.sp, color = x.textSoft, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                item {
                    val st = ui.stats
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard("COMMODITIES", st?.commodities, Color(0xFF6366F1), x.text, Modifier.weight(1f))
                            StatCard("WITH HSN", st?.withHsn, Color(0xFF22B45E), Color(0xFF22A356), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard("DEDUCTION ENABLED", st?.deductionEnabled, Color(0xFF8B5CF6), Color(0xFF7C3AED), Modifier.weight(1f))
                            StatCard("HAMALI ENABLED", st?.hamaliEnabled, Color(0xFFE7A028), Color(0xFFD98B0B), Modifier.weight(1f))
                        }
                    }
                }
                if (canEdit) item {
                    GradientButton("Add Commodity", onClick = { adding = true }, icon = Icons.Outlined.Add, modifier = Modifier.fillMaxWidth(), height = 54.dp)
                }
                when {
                    ui.loading -> item { Loading() }
                    ui.error != null && ui.items.isEmpty() -> item { ErrorBox(ui.error!!, onRetry = { vm.load() }) }
                    ui.items.isEmpty() -> item {
                        EmptyState(Icons.Outlined.Inventory2, "No commodities yet", if (canEdit) "Add your first commodity to set its rate, deductions and charges." else "No commodities have been configured for this mandi.")
                    }
                }
                items(ui.items, key = { it.id }) { c ->
                    val open = ui.editor?.base?.id == c.id
                    AppCard(Modifier.fillMaxWidth()) {
                        Column {
                            Row(
                                Modifier.fillMaxWidth().clickable { requestOpen(c) }.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(c.name.take(1).uppercase(), size = 44.dp, square = true)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = x.text, maxLines = 1)
                                    Text(subtitleOf(c), fontSize = 12.sp, color = x.textSoft, maxLines = 1)
                                }
                                if (canEdit) IconButton(onClick = { toDelete = c }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete ${c.name}", tint = Color(0xFFF43F5E))
                                }
                                IconButton(onClick = { requestOpen(c) }) {
                                    Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (open) "Collapse" else "Expand", tint = x.textSoft)
                                }
                            }
                            AnimatedVisibility(open) {
                                val ed = ui.editor
                                if (ed != null && open) {
                                    Column {
                                        HorizontalDivider(color = x.line)
                                        CommodityEditor(ed, canEdit, vm)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky save bar
        val ed = ui.editor
        if (ed != null && canEdit) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)
                    .clip(RoundedCornerShape(18.dp)).background(x.card).border(1.dp, if (ed.dirty) Color(0x556366F1) else x.line, RoundedCornerShape(18.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton("Discard", onClick = { vm.discard() }, icon = Icons.Outlined.Replay, enabled = ed.dirty && !ed.saving, modifier = Modifier.weight(1f))
                GradientButton("Save", onClick = { vm.save() }, icon = Icons.Outlined.Save, loading = ed.saving, enabled = ed.dirty || ed.conflict != null, modifier = Modifier.weight(1.4f), height = 46.dp)
            }
        }
    }

    if (adding) AddCommodityDialog(onDismiss = { adding = false }, onAdd = { name, cb -> vm.add(name) { err -> cb(err); if (err == null) adding = false } })

    toDelete?.let { c ->
        ConfirmDialog(
            title = "Delete ${c.name}?",
            message = "This permanently removes ${c.name} and all its rates, deduction rules and round-off bands. This cannot be undone.",
            loading = deleting,
            onConfirm = { deleting = true; vm.delete(c) { deleting = false; toDelete = null } },
            onDismiss = { toDelete = null },
        )
    }

    pendingSwitch?.let { (_, target) ->
        ConfirmDialog(
            title = "Discard unsaved changes?",
            message = "You have changes in this commodity that are not saved yet.",
            confirmLabel = "Discard changes",
            onConfirm = { pendingSwitch = null; if (target == null) vm.close() else vm.open(target) },
            onDismiss = { pendingSwitch = null },
        )
    }
}

@Composable
private fun StatCard(label: String, value: Int?, accent: Color, numColor: Color, modifier: Modifier) {
    val x = LocalExtra.current
    Row(modifier.height(IntrinsicSize.Min).clip(RoundedCornerShape(16.dp)).background(x.card).border(1.dp, x.line, RoundedCornerShape(16.dp))) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = x.textSoft, maxLines = 1)
            Text(value?.toString() ?: "–", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = numColor)
        }
    }
}

@Composable
private fun AddCommodityDialog(onDismiss: () -> Unit, onAdd: (String, (String?) -> Unit) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Add Commodity", fontWeight = FontWeight.Bold) },
        text = {
            AppField(name, { name = it.take(60); err = null }, label = "Commodity name *", placeholder = "e.g. Chilli, Potato, Onion", error = err)
        },
        confirmButton = {
            Button(onClick = {
                busy = true
                onAdd(name) { e -> busy = false; err = e }
            }, enabled = !busy) { Text("Add Commodity") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

// ───────────────────────── Editor ─────────────────────────

@Composable
private fun Section(tone: Tone, title: String? = null, required: Boolean = false, subtitle: String? = null, action: (@Composable () -> Unit)? = null, plain: Boolean = false, content: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (plain) Modifier else Modifier.clip(RoundedCornerShape(16.dp)).background(tone.bg).border(1.dp, tone.border, RoundedCornerShape(16.dp)).padding(14.dp)),
    ) {
        if (title != null || action != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(tone.dot)
                        Text(
                            buildAnnotatedString {
                                append(title.uppercase())
                                if (required) withStyle(SpanStyle(color = Color(0xFFF43F5E))) { append("  *") }
                            },
                            color = tone.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    if (subtitle != null) Text(subtitle, color = tone.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                }
                action?.invoke()
            }
            Box(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
private fun Note(tone: Tone, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(tone.note).padding(horizontal = 12.dp, vertical = 9.dp)) { content() }
}

@Composable
private fun AddRowButton(color: Color, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = if (enabled) 1f else 0.5f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Add, label, tint = Color.White) }
}

@Composable
private fun CommodityEditor(ed: Editor, canEdit: Boolean, vm: CommodityViewModel) {
    val x = LocalExtra.current
    val d = ed.draft
    val e = ed.errors
    val dark = x.dark
    val blue = Tones.blue(dark); val amber = Tones.amber(dark); val gray = Tones.gray(dark); val green = Tones.green(dark)
    val slate = Tones.slate(dark); val purple = Tones.purple(dark); val orange = Tones.orange(dark); val sky = Tones.sky(dark); val rose = Tones.rose(dark)
    fun num(v: String) = v.replace(',', '.')

    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!canEdit) {
            Text("View only — staff accounts can view commodity settings but not change them.", fontSize = 13.sp, color = x.textSoft,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(x.line).padding(12.dp))
        }
        ed.conflict?.let {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF3C7)).border(1.dp, Color(0xFFFCD34D), RoundedCornerShape(12.dp)).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFF92400E))
                    Text("These settings were changed on another device while you were editing.", color = Color(0xFF78350F), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Load latest", onClick = { vm.loadLatest() }, modifier = Modifier.weight(1f))
                    GradientButton("Keep mine", onClick = { vm.keepMine() }, modifier = Modifier.weight(1f), height = 46.dp)
                }
            }
        }

        // RATE PER UNIT
        Section(blue, "Rate per unit (kg)", required = true) {
            AppField(d.rate, { v -> vm.edit { it.copy(rate = num(v)) } }, placeholder = "e.g., 90 for Rate per 90kg", tone = blue, numeric = true, enabled = canEdit, error = e["rate"])
            Text("All financial calculations use this as denominator: Final Price = (Weight ÷ Unit) × Rate", fontSize = 11.5.sp, color = blue.sub, modifier = Modifier.padding(top = 8.dp))
        }

        // WEIGHT ALARM RANGE
        Section(amber, "Weight alarm range") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppField(d.minW, { v -> vm.edit { it.copy(minW = num(v)) } }, label = "Min Weight (kg)", placeholder = "e.g., 10", tone = amber, numeric = true, enabled = canEdit, error = e["minW"], modifier = Modifier.weight(1f))
                AppField(d.maxW, { v -> vm.edit { it.copy(maxW = num(v)) } }, label = "Max Weight (kg)", placeholder = "e.g., 500", tone = amber, numeric = true, enabled = canEdit, error = e["maxW"], modifier = Modifier.weight(1f))
            }
            Note(amber) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFE08A14), modifier = Modifier.size(16.dp))
                    Text(buildAnnotatedString {
                        append("Weight outside this range raises an outlier alert. Does ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("not") }
                        append(" block the transaction.")
                    }, fontSize = 12.sp, color = amber.noteText, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        // PRICE FORMULA
        Section(gray) {
            Text("📐 Price Formula", fontSize = 12.sp, color = x.textSoft)
            Text("Final Price = (Actual Weight ÷ ${q(d.rate)}) × Rate", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = x.text, modifier = Modifier.padding(top = 3.dp))
        }

        // COMMISSION & USER FEE
        Section(green, "Commission & user fee") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppField(d.commission, { v -> vm.edit { it.copy(commission = num(v)) } }, label = "Commission %", placeholder = "0", tone = green, numeric = true, enabled = canEdit, error = e["commission"], modifier = Modifier.weight(1f))
                AppField(d.userFee, { v -> vm.edit { it.copy(userFee = num(v)) } }, label = "User Fee %", placeholder = "0", tone = green, numeric = true, enabled = canEdit, error = e["userFee"], modifier = Modifier.weight(1f))
            }
        }

        // GST
        Section(slate, "Is GST applicable to this commodity?", action = { BrandSwitch(d.gst, { v -> vm.edit { it.copy(gst = v) } }, enabled = canEdit) }) {
            if (d.gst) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppField(d.hsn, { v -> vm.edit { it.copy(hsn = v.filter(Char::isDigit).take(8)) } }, label = "HSN Code", placeholder = "e.g., 0904", tone = slate, keyboardType = KeyboardType.Number, enabled = canEdit, error = e["hsn"], modifier = Modifier.weight(1f))
                    GstRatePicker(d.gstRate, canEdit, e["gstRate"], slate, Modifier.weight(1f)) { v -> vm.edit { it.copy(gstRate = v) } }
                }
            }
        }

        // BILL PREFIX
        Section(blue, "Bill prefix", plain = true) {
            AppField(d.prefix, { v -> vm.edit { it.copy(prefix = v.uppercase().filter { ch -> !ch.isWhitespace() }.take(6)) } }, placeholder = "e.g., ON, DC, PK", enabled = canEdit, error = e["prefix"])
            Text("Bill format: Prefix + Serial (e.g., PK123456)", fontSize = 11.5.sp, color = x.textMuted, modifier = Modifier.padding(top = 6.dp))
        }

        // CALCULATION TYPE
        Section(purple, "Calculation type") {
            ToggleRow("Deduction", "Subtract kg by weight slab (can combine with round-off)", d.deduction, canEdit, purple) { v ->
                vm.edit { it.copy(deduction = v, rules = if (v && it.rules.isEmpty()) listOf(RuleRow()) else it.rules) }
            }
            HorizontalDivider(color = purple.border, modifier = Modifier.padding(vertical = 10.dp))
            ToggleRow("Round-off", "Decimal bands from 0 to 1 (no gaps). Set round target per band (e.g. 0.5, 0.8, 1 = next whole kg). Applied after deduction when both are on.", d.roundoff, canEdit, purple) { v ->
                vm.edit { it.copy(roundoff = v, bands = if (v && it.bands.isEmpty()) defaultBands() else it.bands) }
            }
        }

        // DEDUCTION RULES
        if (d.deduction) {
            Section(
                orange, "Deduction rules", subtitle = "Define weight-range based deduction rules. Ranges must not overlap.",
                action = { if (canEdit) AddRowButton(Color(0xFFF5A524), "Add deduction rule", d.rules.size < 20) { vm.edit { it.copy(rules = it.rules + RuleRow()) } } },
            ) {
                d.rules.forEachIndexed { i, r ->
                    TripleRow(
                        a = r.min, b = r.max, c = r.deduct, ph = Triple("Min kg", "Max kg", "Deduct kg"), tone = orange, enabled = canEdit,
                        error = e.ruleRows[r.key],
                        onA = { v -> vm.edit { dd -> dd.copy(rules = dd.rules.map { if (it.key == r.key) it.copy(min = num(v)) else it }) } },
                        onB = { v -> vm.edit { dd -> dd.copy(rules = dd.rules.map { if (it.key == r.key) it.copy(max = num(v)) else it }) } },
                        onC = { v -> vm.edit { dd -> dd.copy(rules = dd.rules.map { if (it.key == r.key) it.copy(deduct = num(v)) else it }) } },
                        onRemove = { vm.edit { dd -> dd.copy(rules = dd.rules.filter { it.key != r.key }) } },
                        removeLabel = "Remove rule ${i + 1}",
                    )
                }
                e["rules"]?.let { ErrorText(it) }
                if (d.rules.isNotEmpty()) Note(orange) {
                    Column {
                        Text("RULE PREVIEW", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = orange.noteText)
                        d.rules.forEachIndexed { i, r ->
                            Text("Rule #${i + 1}: If ${q(r.min)} ≤ W ≤ ${q(r.max)} → Net = W − ${q(r.deduct)}kg", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = orange.noteText)
                        }
                    }
                }
            }
        }

        // ROUND-OFF BANDS
        if (d.roundoff) {
            Section(
                sky, "Round-off decimal bands", subtitle = "Bands cover 0 to 1 with no gaps (step 0.01). Target 0 = lower whole kg, 1 = next whole kg, 0.5 = half kg, etc.",
                action = { if (canEdit) AddRowButton(Color(0xFF5AAAE8), "Add round-off band", d.bands.size < 20) { vm.edit { it.copy(bands = it.bands + BandRow()) } } },
            ) {
                d.bands.forEachIndexed { i, b ->
                    TripleRow(
                        a = b.from, b = b.to, c = b.target, ph = Triple("From", "To", "Target"), tone = sky, enabled = canEdit,
                        error = e.bandRows[b.key],
                        onA = { v -> vm.edit { dd -> dd.copy(bands = dd.bands.map { if (it.key == b.key) it.copy(from = num(v)) else it }) } },
                        onB = { v -> vm.edit { dd -> dd.copy(bands = dd.bands.map { if (it.key == b.key) it.copy(to = num(v)) else it }) } },
                        onC = { v -> vm.edit { dd -> dd.copy(bands = dd.bands.map { if (it.key == b.key) it.copy(target = num(v)) else it }) } },
                        onRemove = { vm.edit { dd -> dd.copy(bands = dd.bands.filter { it.key != b.key }) } },
                        removeLabel = "Remove band ${i + 1}",
                    )
                }
                e["bands"]?.let { ErrorText(it) }
                RoundoffExample(d, sky)
            }
        }

        // HAMALI
        Section(
            rose, "Hamali / unloading charges (auto-calculated)",
            subtitle = "Charged per bag on every bill for this commodity: Hamali = Number of bags × Rate per bag.",
            action = { BrandSwitch(d.hamali, { v -> vm.edit { it.copy(hamali = v) } }, enabled = canEdit) },
        ) {
            if (d.hamali) AppField(d.hamaliRate, { v -> vm.edit { it.copy(hamaliRate = num(v)) } }, label = "Rate per bag (₹)", placeholder = "e.g., 12", tone = rose, numeric = true, enabled = canEdit, error = e["hamaliRate"])
        }

        TestCalculation(d, slate)
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, enabled: Boolean, tone: Tone, onChange: (Boolean) -> Unit) {
    val x = LocalExtra.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = x.text)
            Text(sub, fontSize = 12.sp, color = tone.sub)
        }
        BrandSwitch(checked, onChange, enabled)
    }
}

@Composable
private fun TripleRow(
    a: String, b: String, c: String, ph: Triple<String, String, String>, tone: Tone, enabled: Boolean, error: String?,
    onA: (String) -> Unit, onB: (String) -> Unit, onC: (String) -> Unit, onRemove: () -> Unit, removeLabel: String,
) {
    val x = LocalExtra.current
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppField(a, onA, placeholder = ph.first, tone = tone, numeric = true, enabled = enabled, modifier = Modifier.weight(1f))
            Text("–", color = x.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
            AppField(b, onB, placeholder = ph.second, tone = tone, numeric = true, enabled = enabled, modifier = Modifier.weight(1f))
            Text("→", color = x.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
            AppField(c, onC, placeholder = ph.third, tone = tone, numeric = true, enabled = enabled, modifier = Modifier.weight(1f))
            if (enabled) IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.DeleteOutline, removeLabel, tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
            }
        }
        if (error != null) ErrorText(error)
    }
}

@Composable
private fun GstRatePicker(value: String, enabled: Boolean, error: String?, tone: Tone, modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val x = LocalExtra.current
    Column(modifier) {
        Text("GST Rate %", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tone.sub, modifier = Modifier.padding(bottom = 4.dp))
        Box {
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(x.input)
                    .border(1.dp, if (error != null) Color(0xFFE11D48) else tone.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled) { open = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val label = value.toDoubleOrNull()?.let { "${it.toInt()}%" } ?: "Select rate"
                Text(label, color = if (value.isEmpty()) x.textMuted else x.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ExpandMore, null, tint = x.textMuted)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                GST_RATES.forEach { r ->
                    DropdownMenuItem(text = { Text("$r%") }, onClick = { onPick(r.toString()); open = false })
                }
            }
        }
        if (error != null) ErrorText(error)
    }
}

@Composable
private fun RoundoffExample(d: Draft, tone: Tone) {
    val sample = 36.38
    val res = calculate(d.copy(roundoff = true), sample, 0.0, 0)
    val hasBands = d.bands.any { parseNum(it.from) != null && parseNum(it.to) != null && parseNum(it.target) != null }
    if (!hasBands) return
    val dec = String.format(Locale.US, "%.2f", res.netKg - kotlin.math.floor(res.netKg))
    val head = if (res.deductedKg > 0) "EXAMPLE (AFTER ${fmt(res.deductedKg)} KG DEDUCTION)" else "EXAMPLE"
    val ded = if (res.deductedKg > 0) "$sample − ${fmt(res.deductedKg)} = ${String.format(Locale.US, "%.2f", res.netKg)} → " else "$sample → "
    val tail = res.bandTarget?.let { "target ${fmt(it)} = ${fmt(res.finalKg)} kg" } ?: "no band matches"
    Note(tone) {
        Column {
            Text(head, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = tone.noteText)
            Text("${ded}decimal $dec → $tail", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = tone.noteText)
        }
    }
}

@Composable
private fun TestCalculation(d: Draft, tone: Tone) {
    val x = LocalExtra.current
    var w by rememberSaveable { mutableStateOf("36.38") }
    var r by rememberSaveable { mutableStateOf("1000") }
    var b by rememberSaveable { mutableStateOf("1") }
    Section(tone, "Test calculation", subtitle = "Try these settings on a sample lot before saving. Nothing here is stored.", action = {
        Icon(Icons.Outlined.Calculate, null, tint = tone.label)
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppField(w, { w = it }, label = "Weight (kg)", tone = tone, numeric = true, modifier = Modifier.weight(1f))
            AppField(r, { r = it }, label = "Rate (₹/${q(d.rate)}kg)", tone = tone, numeric = true, modifier = Modifier.weight(1f))
            AppField(b, { b = it }, label = "Bags", tone = tone, keyboardType = KeyboardType.Number, modifier = Modifier.weight(0.7f))
        }
        val wn = parseNum(w); val rn = parseNum(r); val bn = parseNum(b)
        if (wn != null && !wn.isNaN() && wn > 0 && rn != null && !rn.isNaN() && rn >= 0) {
            val res = calculate(d, wn, rn, if (bn != null && !bn.isNaN() && bn >= 0) bn.toInt() else 0)
            val hasRate = parseNum(d.rate)?.let { !it.isNaN() && it > 0 } == true
            Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(x.card).padding(12.dp)) {
                listOf(
                    "Net weight" to "${fmt(res.finalKg)} kg",
                    "Goods value" to if (hasRate) inr.format(res.goodsValue) else "Set rate first",
                    "Commission" to inr.format(res.commission),
                    "User fee" to inr.format(res.userFee),
                    "GST" to if (d.gst) inr.format(res.gst) else "Not applicable",
                    "Hamali" to if (d.hamali) inr.format(res.hamali) else "Off",
                ).forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text(k, fontSize = 13.sp, color = x.textMuted, modifier = Modifier.weight(1f))
                        Text(v, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = x.text)
                    }
                }
                if (res.outlier) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                    Text("Outlier alert: weight is outside the alarm range", fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
