package com.mercotrace.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mercotrace.app.ui.theme.AvatarGradient
import com.mercotrace.app.ui.theme.BrandGradient
import com.mercotrace.app.ui.theme.Danger
import com.mercotrace.app.ui.theme.LocalExtra
import com.mercotrace.app.ui.theme.Tone

/** Twin-peak logo mark (same as the web favicon). */
@Composable
fun LogoMark(modifier: Modifier = Modifier, color: Color = Color.White) {
    Box(modifier.drawBehind {
        val w = size.width
        val hgt = size.height
        val sx = w / 48f
        val sy = hgt / 32f
        val p = Path().apply {
            moveTo(3 * sx, 28 * sy); lineTo(17 * sx, 8 * sy); lineTo(25 * sx, 19 * sy); lineTo(31 * sx, 11 * sy); lineTo(45 * sx, 28 * sy); close()
            moveTo(11 * sx, 28 * sy); lineTo(17 * sx, 20 * sy); lineTo(23 * sx, 28 * sy)
        }
        drawPath(p, color, style = Stroke(width = 3.4f * sx, join = StrokeJoin.Round))
    })
}

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val x = LocalExtra.current
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(x.card)
            .border(1.dp, x.line, RoundedCornerShape(18.dp)),
    ) { content() }
}

@Composable
fun Avatar(text: String, size: Dp = 40.dp, square: Boolean = false) {
    Box(
        Modifier.size(size).clip(if (square) RoundedCornerShape(12.dp) else CircleShape).background(AvatarGradient),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.34f).sp) }
}

fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "?"
    val a = parts.first().first().toString()
    val b = if (parts.size > 1) parts.last().first().toString() else ""
    return (a + b).uppercase()
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, loading: Boolean = false, enabled: Boolean = true, height: Dp = 52.dp) {
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(BrandGradient)
            .clickable(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(text, color = Color.White.copy(alpha = if (enabled) 1f else 0.7f), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color? = null) {
    val x = LocalExtra.current
    Box(
        modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(x.card)
            .border(1.dp, x.line, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val c = (color ?: x.text).copy(alpha = if (enabled) 1f else 0.45f)
            if (icon != null) Icon(icon, null, tint = c, modifier = Modifier.size(18.dp))
            Text(text, color = c, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

/** Text field used across the app. [tone] gives the coloured border used in Commodity Settings. */
@Composable
fun AppField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    error: String? = null,
    tone: Tone? = null,
    enabled: Boolean = true,
    numeric: Boolean = false,
    keyboardType: KeyboardType? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
) {
    val x = LocalExtra.current
    Column(modifier) {
        if (label != null) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tone?.sub ?: x.textSoft, modifier = Modifier.padding(bottom = 4.dp))
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            isError = error != null,
            placeholder = { Text(placeholder, color = x.textMuted, fontSize = 15.sp) },
            leadingIcon = leading,
            trailingIcon = trailing,
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType ?: if (numeric) KeyboardType.Decimal else KeyboardType.Text),
            shape = RoundedCornerShape(12.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = x.text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = x.input,
                unfocusedContainerColor = x.input,
                disabledContainerColor = x.input,
                errorContainerColor = x.input,
                unfocusedBorderColor = tone?.border ?: x.line,
                focusedBorderColor = tone?.dot ?: MaterialThemeBrand(),
                disabledBorderColor = x.line,
                disabledTextColor = x.textSoft,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) ErrorText(error)
    }
}

@Composable
private fun MaterialThemeBrand() = androidx.compose.material3.MaterialTheme.colorScheme.primary

@Composable
fun ErrorText(text: String) {
    Text(text, color = Danger, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun BrandSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = Color(0xFF8156E6),
            checkedThumbColor = Color.White,
            checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = Color(0xFFE2E8F0),
            uncheckedThumbColor = Color.White,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    loading: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Danger)) {
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !loading) { Text("Cancel") } },
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, action: (@Composable () -> Unit)? = null) {
    val x = LocalExtra.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, x.line, RoundedCornerShape(18.dp)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x1A6366F1)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color(0xFF6366F1))
        }
        Spacer(Modifier.height(10.dp))
        Text(title, fontWeight = FontWeight.Bold, color = x.text)
        Text(text, fontSize = 13.sp, color = x.textMuted, modifier = Modifier.padding(top = 4.dp))
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x1AE11D48)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, color = Danger, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (onRetry != null) TextButton(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
fun Chip(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 2.dp),
    )
}

fun roleLabel(role: String) = when (role) {
    "admin" -> "Administrator"; "trader" -> "Trader"; "staff" -> "Trader Staff"; else -> role
}

@Composable
fun RoleChip(role: String) {
    val (bg, fg) = when (role) {
        "admin" -> Color(0x1F8B5CF6) to Color(0xFF7C3AED)
        "trader" -> Color(0x1F3B82F6) to Color(0xFF2563EB)
        else -> Color(0x1F64748B) to Color(0xFF475569)
    }
    Chip(roleLabel(role), bg, fg)
}

@Composable
fun Dot(color: Color, size: Dp = 7.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

/** Small bar chart drawn on a Canvas (single series). */
@Composable
fun BarChart(values: List<Int>, labels: List<String>, color: Color, modifier: Modifier = Modifier) {
    val x = LocalExtra.current
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(150.dp).drawBehind {
                val n = values.size.coerceAtLeast(1)
                val slot = size.width / n
                val bw = (slot * 0.6f).coerceAtMost(22.dp.toPx())
                for (i in 0..3) {
                    val y = size.height * i / 3f
                    drawLine(x.line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                values.forEachIndexed { i, v ->
                    if (v > 0) {
                        val hh = size.height * v / max
                        val left = slot * i + (slot - bw) / 2
                        drawRoundRect(
                            color,
                            topLeft = Offset(left, size.height - hh),
                            size = androidx.compose.ui.geometry.Size(bw, hh),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val idx = listOf(0, labels.size / 2, labels.size - 1).filter { it in labels.indices }.distinct()
            idx.forEach { Text(labels[it], fontSize = 11.sp, color = x.textMuted) }
        }
    }
}
