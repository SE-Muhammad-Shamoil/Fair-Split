package com.shamoil.hamarakhata.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shamoil.hamarakhata.R

/** The one place for spacing. Every screen uses these, never raw dp for gaps. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Bottom padding so the last list item clears a floating action button. */
    val fabClearance = 96.dp
}

/** Corner radii. Soft everywhere: nothing in the app is sharper than [field]. */
object Radius {
    val field = 16.dp
    val card = 24.dp
    val hero = 28.dp
}

// ---------- type: Nunito, a rounded face, for everything ----------

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) = Font(
    R.font.nunito, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

@OptIn(ExperimentalTextApi::class)
val Nunito = FontFamily(nunito(400), nunito(500), nunito(600), nunito(700), nunito(800))

private fun TextStyle.n(weight: FontWeight, letterSpacing: Float? = null) =
    copy(fontFamily = Nunito, fontWeight = weight).let { if (letterSpacing != null) it.copy(letterSpacing = letterSpacing.sp) else it }

private val base = Typography()
private val AppType = Typography(
    displayLarge = base.displayLarge.n(FontWeight.ExtraBold),
    displayMedium = base.displayMedium.n(FontWeight.ExtraBold),
    displaySmall = base.displaySmall.n(FontWeight.ExtraBold),
    headlineLarge = base.headlineLarge.n(FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.n(FontWeight.ExtraBold),
    headlineSmall = base.headlineSmall.n(FontWeight.Bold),
    titleLarge = base.titleLarge.n(FontWeight.Bold),
    titleMedium = base.titleMedium.n(FontWeight.Bold),
    titleSmall = base.titleSmall.n(FontWeight.Bold),
    bodyLarge = base.bodyLarge.n(FontWeight.Medium, 0.2f),
    bodyMedium = base.bodyMedium.n(FontWeight.Medium, 0.2f),
    bodySmall = base.bodySmall.n(FontWeight.Medium, 0.2f),
    labelLarge = base.labelLarge.n(FontWeight.Bold),
    labelMedium = base.labelMedium.n(FontWeight.Bold),
    labelSmall = base.labelSmall.n(FontWeight.Bold),
)

// ---------- colour ----------

/** Member colours: (fill, text on it). Pastels in light, deep tones in dark. */
private val memberLight = listOf(
    Color(0xFFE4DEFF) to Color(0xFF3F3590), // lavender
    Color(0xFFCFF2E4) to Color(0xFF0E5440), // mint
    Color(0xFFFFE0D1) to Color(0xFF7A3416), // peach
    Color(0xFFFFEDC2) to Color(0xFF6B4A05), // butter
    Color(0xFFD3EBFA) to Color(0xFF0D4A70), // sky
    Color(0xFFFADCE8) to Color(0xFF7A2848), // rose
)
private val memberDark = listOf(
    Color(0xFF3B3570) to Color(0xFFE4DEFF),
    Color(0xFF1C4A3B) to Color(0xFFCFF2E4),
    Color(0xFF5C3020) to Color(0xFFFFE0D1),
    Color(0xFF574215) to Color(0xFFFFEDC2),
    Color(0xFF1A425C) to Color(0xFFD3EBFA),
    Color(0xFF5A2840) to Color(0xFFFADCE8),
)

/** Status colours and soft tile tints that the Material scheme has no slot for. */
@Immutable
data class StatusColors(
    val positive: Color,
    val positiveBg: Color,
    val negative: Color,
    val negativeBg: Color,
    val warning: Color,
    val warningBg: Color,
    val members: List<Pair<Color, Color>>,
    /** Two stops for the hero card gradient. */
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    /** 1-on-1 ledgers: a lilac no member avatar uses. */
    val pairBg: Color,
    val pairFg: Color,
)

private val LightStatus = StatusColors(
    positive = Color(0xFF2E7D57), positiveBg = Color(0xFFDDF5E8),
    negative = Color(0xFFB4413C), negativeBg = Color(0xFFFDE3E1),
    warning = Color(0xFF8A5A0B), warningBg = Color(0xFFFFF0D2),
    members = memberLight,
    heroStart = Color(0xFF2A7C9B), heroEnd = Color(0xFF3FA58A), onHero = Color.White,
    pairBg = Color(0xFFF1E4FF), pairFg = Color(0xFF55288A),
)
private val DarkStatus = StatusColors(
    positive = Color(0xFF8EDBB0), positiveBg = Color(0xFF1E4434),
    negative = Color(0xFFFFA9A3), negativeBg = Color(0xFF552725),
    warning = Color(0xFFFFD48A), warningBg = Color(0xFF4D3A16),
    members = memberDark,
    heroStart = Color(0xFF1F5A70), heroEnd = Color(0xFF26705E), onHero = Color(0xFFF2FAFD),
    pairBg = Color(0xFF41285E), pairFg = Color(0xFFF0E1FF),
)

val LocalStatus = staticCompositionLocalOf { LightStatus }

private val Light = lightColorScheme(
    primary = Color(0xFF26718D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EEF7),
    onPrimaryContainer = Color(0xFF0B3A4B),
    secondary = Color(0xFF2F7D62),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F3E6),
    onSecondaryContainer = Color(0xFF0F3D2C),
    tertiary = Color(0xFFA0522D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6D8),
    onTertiaryContainer = Color(0xFF5A2A10),
    background = Color(0xFFF6F4EF),
    onBackground = Color(0xFF22252A),
    surface = Color(0xFFF6F4EF),
    onSurface = Color(0xFF22252A),
    surfaceVariant = Color(0xFFEDE9E2),
    onSurfaceVariant = Color(0xFF666B72),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0EDE7),
    surfaceContainerHighest = Color(0xFFEAE6DF),
    outline = Color(0xFFB9B5AD),
    outlineVariant = Color(0xFFE6E1D9),
    error = Color(0xFFB4413C),
    errorContainer = Color(0xFFFDE3E1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8ED0E7),
    onPrimary = Color(0xFF00384A),
    primaryContainer = Color(0xFF1E4B5C),
    onPrimaryContainer = Color(0xFFD2F0FA),
    secondary = Color(0xFF8ED9B8),
    onSecondary = Color(0xFF003826),
    secondaryContainer = Color(0xFF1F4A3B),
    onSecondaryContainer = Color(0xFFD1F6E4),
    tertiary = Color(0xFFFFB693),
    onTertiary = Color(0xFF552005),
    tertiaryContainer = Color(0xFF5A3420),
    onTertiaryContainer = Color(0xFFFFDCC8),
    background = Color(0xFF16181B),
    onBackground = Color(0xFFECEAE6),
    surface = Color(0xFF16181B),
    onSurface = Color(0xFFECEAE6),
    surfaceVariant = Color(0xFF2A2E33),
    onSurfaceVariant = Color(0xFFA9AEB5),
    surfaceContainerLowest = Color(0xFF111316),
    surfaceContainerLow = Color(0xFF1B1E21),
    surfaceContainer = Color(0xFF202327),
    surfaceContainerHigh = Color(0xFF282B30),
    surfaceContainerHighest = Color(0xFF30343A),
    outline = Color(0xFF5D636B),
    outlineVariant = Color(0xFF33383E),
    error = Color(0xFFFFA9A3),
    errorContainer = Color(0xFF552725),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(Radius.field),
    medium = RoundedCornerShape(Radius.card),
    large = RoundedCornerShape(Radius.hero),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HamaraTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalStatus provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, typography = AppType, content = content)
    }
}
