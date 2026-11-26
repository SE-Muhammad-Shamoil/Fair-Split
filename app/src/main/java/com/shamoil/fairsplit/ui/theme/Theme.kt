package com.shamoil.fairsplit.ui.theme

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
import com.shamoil.fairsplit.R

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
// Dusk: deeper, more saturated jewel tones that glow on the night-indigo background.
private val memberDark = listOf(
    Color(0xFF3A2C80) to Color(0xFFE6DEFF), // amethyst
    Color(0xFF0F4A3C) to Color(0xFFBDF5E0), // jade
    Color(0xFF6A2F1C) to Color(0xFFFFD9C7), // ember
    Color(0xFF5E450F) to Color(0xFFFFE9B0), // saffron
    Color(0xFF0F3F63) to Color(0xFFCDE9FF), // lagoon
    Color(0xFF6A2142) to Color(0xFFFFD3E4), // rose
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
    /** The floating + button and other "do something" highlights. */
    val fab: Color,
    val onFab: Color,
    /** A warm highlight for small touches (the name in the greeting). */
    val spark: Color,
    /**
     * Dusk only: tiles get a glowing edge in their ledger colour, and category icons get their own
     * colours. Light mode keeps its calmer look.
     */
    val vivid: Boolean,
    /** Edge colour per ledger kind, used when [vivid]. */
    val groupEdge: Color,
    val pairEdge: Color,
    val mineEdge: Color,
)

private val LightStatus = StatusColors(
    positive = Color(0xFF2E7D57), positiveBg = Color(0xFFDDF5E8),
    negative = Color(0xFFB4413C), negativeBg = Color(0xFFFDE3E1),
    warning = Color(0xFF8A5A0B), warningBg = Color(0xFFFFF0D2),
    members = memberLight,
    heroStart = Color(0xFF2A7C9B), heroEnd = Color(0xFF3FA58A), onHero = Color.White,
    pairBg = Color(0xFFF1E4FF), pairFg = Color(0xFF55288A),
    fab = Color(0xFFD5EEF7), onFab = Color(0xFF0B3A4B), spark = Color(0xFF22252A),
    vivid = false, groupEdge = Color.Transparent, pairEdge = Color.Transparent, mineEdge = Color.Transparent,
)
/** Dusk: a night-indigo sky with a violet-to-sunset hero, coral for actions, and a colour per ledger. */
private val DarkStatus = StatusColors(
    positive = Color(0xFF6EE7A8), positiveBg = Color(0xFF123A2A),
    negative = Color(0xFFFF9A8B), negativeBg = Color(0xFF4F1F24),
    warning = Color(0xFFFFCF70), warningBg = Color(0xFF43320F),
    members = memberDark,
    heroStart = Color(0xFF5B3FC4), heroEnd = Color(0xFFB4506E), onHero = Color(0xFFFFFFFF),
    pairBg = Color(0xFF2C2156), pairFg = Color(0xFFDCD0FF),
    fab = Color(0xFFFF8A65), onFab = Color(0xFF2B1206), spark = Color(0xFFFFB27A),
    vivid = true, groupEdge = Color(0xFF2BC4B0), pairEdge = Color(0xFFA98BFF), mineEdge = Color(0xFFF5B544),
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
    // Dusk. Primary is a soft violet; secondary (groups) teal; tertiary (personal) amber.
    primary = Color(0xFFB9A3FF),
    onPrimary = Color(0xFF24124F),
    primaryContainer = Color(0xFF33246E),
    onPrimaryContainer = Color(0xFFE6DDFF),
    secondary = Color(0xFF5EE0C8),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF0F3836),
    onSecondaryContainer = Color(0xFFA6F3E6),
    tertiary = Color(0xFFF5B544),
    onTertiary = Color(0xFF3A2400),
    tertiaryContainer = Color(0xFF3A2A0E),
    onTertiaryContainer = Color(0xFFFFE0A3),
    background = Color(0xFF13111F),
    onBackground = Color(0xFFF3F0FF),
    surface = Color(0xFF13111F),
    onSurface = Color(0xFFF3F0FF),
    surfaceVariant = Color(0xFF2A2540),
    onSurfaceVariant = Color(0xFFADA6CC),
    surfaceContainerLowest = Color(0xFF0E0C18),
    surfaceContainerLow = Color(0xFF18152A),
    surfaceContainer = Color(0xFF1D1A2E),
    surfaceContainerHigh = Color(0xFF26223A),
    surfaceContainerHighest = Color(0xFF2F2A46),
    outline = Color(0xFF6A6290),
    outlineVariant = Color(0xFF332D4A),
    error = Color(0xFFFF9A8B),
    onError = Color(0xFF4A0F10),
    errorContainer = Color(0xFF4F1F24),
    onErrorContainer = Color(0xFFFFDAD4),
    inverseSurface = Color(0xFFF3F0FF),
    inverseOnSurface = Color(0xFF1D1A2E),
    inversePrimary = Color(0xFF5B3FC4),
    surfaceTint = Color(0xFFB9A3FF),
    scrim = Color(0xFF000000),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(Radius.field),
    medium = RoundedCornerShape(Radius.card),
    large = RoundedCornerShape(Radius.hero),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun FairSplitTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalStatus provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, typography = AppType, content = content)
    }
}
