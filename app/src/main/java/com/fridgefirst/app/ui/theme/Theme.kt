package com.fridgefirst.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import com.fridgefirst.app.R
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.data.ThemeMode

// A fresher, lighter green than classic Material green: friendlier next to the pastel cards.
val Green900 = Color(0xFF1E6B3C)
val Green700 = Color(0xFF2FA05C)
val Green500 = Color(0xFF43A047)
val Green300 = Color(0xFF81C784)
val Orange = Color(0xFFEF8A17)
val Red = Color(0xFFE53935)

/** Extra palette beyond Material: soft card tints used throughout the FridgeFirst design. */
@Immutable
data class FFColors(
    val background: Color,
    val card: Color,
    val mint: Color,
    val mintStrong: Color,
    val warnBg: Color,
    val warn: Color,
    val dangerBg: Color,
    val danger: Color,
    val text: Color,
    val subtext: Color,
    val outline: Color,
    val fridgeBody: Color,
    val fridgeShelf: Color,
    // Candy pastels for icon bubbles, stickers and the background blobs.
    val peach: Color,
    val butter: Color,
    val pink: Color,
    val lavender: Color,
    val sky: Color,
)

val LightFF = FFColors(
    background = Color(0xFFFBFAF2), card = Color.White, mint = Color(0xFFE2F5E5), mintStrong = Color(0xFFC6EBCD),
    warnBg = Color(0xFFFFF1DA), warn = Orange, dangerBg = Color(0xFFFFE6E8), danger = Color(0xFFE8505B),
    text = Color(0xFF263328), subtext = Color(0xFF7A867B), outline = Color(0xFFEEEDE3),
    fridgeBody = Color(0xFFE9EDEF), fridgeShelf = Color(0xFFC9D3D8),
    peach = Color(0xFFFFE6D6), butter = Color(0xFFFFF2C2), pink = Color(0xFFFFE1EA), lavender = Color(0xFFECE5FF), sky = Color(0xFFDDF0FD),
)

val DarkFF = FFColors(
    background = Color(0xFF111712), card = Color(0xFF1B231C), mint = Color(0xFF1F3322), mintStrong = Color(0xFF2B4A30),
    warnBg = Color(0xFF3A2C17), warn = Color(0xFFFFB04D), dangerBg = Color(0xFF3B1E1E), danger = Color(0xFFFF6B66),
    text = Color(0xFFE6EEE4), subtext = Color(0xFF9DAE9F), outline = Color(0xFF2C392E),
    fridgeBody = Color(0xFF2A3236), fridgeShelf = Color(0xFF475359),
    peach = Color(0xFF3D2C22), butter = Color(0xFF3A3420), pink = Color(0xFF3D2630), lavender = Color(0xFF2E2840), sky = Color(0xFF1F3240),
)

val LocalFF = staticCompositionLocalOf { LightFF }

object FF {
    val colors: FFColors @Composable get() = LocalFF.current
}

@Composable
fun statusColors(s: FreshStatus): Pair<Color, Color> = when (s) {
    FreshStatus.EXPIRED -> FF.colors.dangerBg to FF.colors.danger
    FreshStatus.EXPIRING -> FF.colors.warnBg to FF.colors.warn
    FreshStatus.FRESH -> FF.colors.mint to MaterialTheme.colorScheme.primary
}

/** Nunito: a rounded, friendly typeface (variable font, one file for every weight). */
@OptIn(ExperimentalTextApi::class)
private fun nunito(w: FontWeight) = Font(R.font.nunito, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))

@OptIn(ExperimentalTextApi::class)
val Nunito = FontFamily(
    nunito(FontWeight.Normal), nunito(FontWeight.Medium), nunito(FontWeight.SemiBold),
    nunito(FontWeight.Bold), nunito(FontWeight.ExtraBold), nunito(FontWeight.Black),
)

private fun st(w: FontWeight, size: Int, ls: Double = 0.0) =
    TextStyle(fontFamily = Nunito, fontWeight = w, fontSize = size.sp, letterSpacing = ls.sp)

private val AppTypography = Typography(
    displaySmall = st(FontWeight.Black, 36),
    headlineLarge = st(FontWeight.Black, 34, -0.3),
    headlineMedium = st(FontWeight.ExtraBold, 26),
    headlineSmall = st(FontWeight.ExtraBold, 22),
    titleLarge = st(FontWeight.ExtraBold, 20),
    titleMedium = st(FontWeight.Bold, 16),
    titleSmall = st(FontWeight.Bold, 14),
    bodyLarge = st(FontWeight.Medium, 16),
    bodyMedium = st(FontWeight.Medium, 14),
    bodySmall = st(FontWeight.Medium, 12),
    labelLarge = st(FontWeight.Bold, 14),
    labelMedium = st(FontWeight.SemiBold, 12),
    labelSmall = st(FontWeight.SemiBold, 11),
)

/** Extra-round corners everywhere (cards, dialogs, sheets, text fields). */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun FridgeFirstTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val ff = if (dark) DarkFF else LightFF
    val scheme = if (dark) darkColorScheme(
        primary = Green500, onPrimary = Color.White, primaryContainer = Color(0xFF2B4A30),
        onPrimaryContainer = Color(0xFFCFE8C4), secondary = Green300,
        background = ff.background, surface = ff.card, onBackground = ff.text, onSurface = ff.text,
        surfaceVariant = Color(0xFF243026), onSurfaceVariant = ff.subtext, outline = ff.outline, error = ff.danger,
    ) else lightColorScheme(
        primary = Green700, onPrimary = Color.White, primaryContainer = Color(0xFFCFE8C4),
        onPrimaryContainer = Green900, secondary = Green500,
        background = ff.background, surface = ff.card, onBackground = ff.text, onSurface = ff.text,
        surfaceVariant = Color(0xFFEEF4EA), onSurfaceVariant = ff.subtext, outline = ff.outline, error = ff.danger,
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerLow = Color(0xFFF9FBF7),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalFF provides ff) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
