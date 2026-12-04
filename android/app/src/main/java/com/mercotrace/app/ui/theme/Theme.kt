package com.mercotrace.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Colours sampled from the website / reference screenshots
val Brand = Color(0xFF6366F1)
val BrandDeep = Color(0xFF5B5BD6)
val Ink = Color(0xFF1F2340)
val InkSoft = Color(0xFF5B6078)
val InkMuted = Color(0xFF8A8FA8)
val Canvas = Color(0xFFF6F7FB)
val CanvasDark = Color(0xFF0E1020)
val PanelDark = Color(0xFF171A2E)
val LineDark = Color(0xFF262A44)
val Danger = Color(0xFFE11D48)
val Success = Color(0xFF16A34A)

val BrandGradient = Brush.horizontalGradient(listOf(Color(0xFF5B8DEF), Color(0xFF7B6CF0), Color(0xFF8B4FE0)))
val SidebarGradient = Brush.verticalGradient(listOf(Color(0xFF6B93F1), Color(0xFF7A7CF2), Color(0xFF8A5EF0)))
val AvatarGradient = Brush.linearGradient(listOf(Color(0xFF6B8CF3), Color(0xFF7C5CF0)))
val LoginGradient = Brush.linearGradient(listOf(Color(0xFF3B3A96), Color(0xFF5A55C8), Color(0xFF6A3FB0)))

@Immutable
data class ExtraColors(
    val card: Color,
    val line: Color,
    val text: Color,
    val textSoft: Color,
    val textMuted: Color,
    val canvas: Color,
    val input: Color,
    val dark: Boolean,
)

val LocalExtra = staticCompositionLocalOf {
    ExtraColors(Color.White, Color(0xFFEEF0F5), Ink, InkSoft, InkMuted, Canvas, Color.White, false)
}

private val LightScheme = lightColorScheme(
    primary = Brand, onPrimary = Color.White, secondary = Color(0xFF8B5CF6),
    background = Canvas, surface = Color.White, onSurface = Ink, onBackground = Ink,
    surfaceVariant = Color(0xFFF1F3F8), onSurfaceVariant = InkSoft, error = Danger, outline = Color(0xFFE2E5EE),
)
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF818CF8), onPrimary = Color.White, secondary = Color(0xFFA78BFA),
    background = CanvasDark, surface = PanelDark, onSurface = Color(0xFFE6E8F2), onBackground = Color(0xFFE6E8F2),
    surfaceVariant = Color(0xFF1E2238), onSurfaceVariant = Color(0xFFB4B8CC), error = Color(0xFFFB7185), outline = LineDark,
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun MercotraceTheme(darkPref: Boolean?, content: @Composable () -> Unit) {
    val dark = darkPref ?: isSystemInDarkTheme()
    val extra = if (dark) ExtraColors(PanelDark, LineDark, Color(0xFFE6E8F2), Color(0xFFB4B8CC), InkMuted, CanvasDark, Color(0xFF11142A), true)
    else ExtraColors(Color.White, Color(0xFFEEF0F5), Ink, InkSoft, InkMuted, Canvas, Color.White, false)
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = AppTypography, content = content)
    }
}

/** Section tones for the Commodity Settings card (same as the website). */
@Immutable
data class Tone(val bg: Color, val border: Color, val label: Color, val dot: Color, val sub: Color, val note: Color, val noteText: Color)

object Tones {
    fun blue(d: Boolean) = if (!d) Tone(Color(0xFFF1F5FF), Color(0xFFDBE5FD), Color(0xFF3D63DD), Color(0xFF4F7BF0), Color(0xFF6B7BB5), Color(0xFFE3EBFF), Color(0xFF3D55A8))
    else Tone(Color(0x123B82F6), Color(0x333B82F6), Color(0xFF93C5FD), Color(0xFF4F7BF0), Color(0xB3BFDBFE), Color(0x1A3B82F6), Color(0xFFBFDBFE))
    fun amber(d: Boolean) = if (!d) Tone(Color(0xFFFFF8EE), Color(0xFFFBE3B4), Color(0xFFB4610D), Color(0xFFF0A12B), Color(0xFFC08A3E), Color(0xFFFDF0CD), Color(0xFF8A5A12))
    else Tone(Color(0x12F59E0B), Color(0x33F59E0B), Color(0xFFFCD34D), Color(0xFFF0A12B), Color(0xB3FDE68A), Color(0x1AF59E0B), Color(0xFFFDE68A))
    fun gray(d: Boolean) = if (!d) Tone(Color(0xFFF4F5F8), Color(0xFFE8EAF0), Color(0xFF4B5068), Color(0xFF6B7088), InkMuted, Color.White, InkSoft)
    else Tone(Color(0x0AFFFFFF), LineDark, Color(0xFFCBD5E1), Color(0xFF6B7088), InkMuted, Color(0x0DFFFFFF), Color(0xFFCBD5E1))
    fun green(d: Boolean) = if (!d) Tone(Color(0xFFF2FBF5), Color(0xFFD3F0DC), Color(0xFF1F8A4C), Color(0xFF2FB36A), Color(0xFF5AA77B), Color(0xFFDFF5E7), Color(0xFF1F6B40))
    else Tone(Color(0x1210B981), Color(0x3310B981), Color(0xFF6EE7B7), Color(0xFF2FB36A), Color(0xB3A7F3D0), Color(0x1A10B981), Color(0xFFA7F3D0))
    fun slate(d: Boolean) = if (!d) Tone(Color(0xFFF8F9FB), Color(0xFFECEEF3), Color(0xFF3F4460), Color(0xFF5D6280), InkMuted, Color.White, InkSoft)
    else Tone(Color(0x08FFFFFF), LineDark, Color(0xFFE2E8F0), Color(0xFF5D6280), InkMuted, Color(0x0DFFFFFF), Color(0xFFCBD5E1))
    fun purple(d: Boolean) = if (!d) Tone(Color(0xFFF8F5FF), Color(0xFFEBE3FD), Color(0xFF7A3FE0), Color(0xFF8B5CF6), Color(0xFF9B7FD8), Color(0xFFEFE8FF), Color(0xFF5B32A8))
    else Tone(Color(0x128B5CF6), Color(0x338B5CF6), Color(0xFFC4B5FD), Color(0xFF8B5CF6), Color(0xB3DDD6FE), Color(0x1A8B5CF6), Color(0xFFDDD6FE))
    fun orange(d: Boolean) = if (!d) Tone(Color(0xFFFFF7EE), Color(0xFFFBDCAE), Color(0xFFC2570C), Color(0xFFF39A1F), Color(0xFFC79052), Color(0xFFFDEFD4), Color(0xFF9A5A12))
    else Tone(Color(0x12F97316), Color(0x33F97316), Color(0xFFFDBA74), Color(0xFFF39A1F), Color(0xB3FED7AA), Color(0x1AF97316), Color(0xFFFED7AA))
    fun sky(d: Boolean) = if (!d) Tone(Color(0xFFF1F8FE), Color(0xFFD6EAFB), Color(0xFF1E78C2), Color(0xFF3D9BE6), Color(0xFF6A9CC8), Color(0xFFE2F0FC), Color(0xFF2A6596))
    else Tone(Color(0x120EA5E9), Color(0x330EA5E9), Color(0xFF7DD3FC), Color(0xFF3D9BE6), Color(0xB3BAE6FD), Color(0x1A0EA5E9), Color(0xFFBAE6FD))
    fun rose(d: Boolean) = if (!d) Tone(Color(0xFFFFF4F6), Color(0xFFFBD9E1), Color(0xFFD03A62), Color(0xFFEC5B82), Color(0xFFD27F97), Color(0xFFFDE3EA), Color(0xFF9D2F4E))
    else Tone(Color(0x12F43F5E), Color(0x33F43F5E), Color(0xFFFDA4AF), Color(0xFFEC5B82), Color(0xB3FECDD3), Color(0x1AF43F5E), Color(0xFFFECDD3))
}
