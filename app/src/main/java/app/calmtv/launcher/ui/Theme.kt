package app.calmtv.launcher.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calmtv.launcher.data.CardSize
import app.calmtv.launcher.data.ThemeId

data class Palette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val ring: Color,
    val isLight: Boolean,
) {
    /** Text on an accent-filled surface: dark on light accents, light on dark ones. */
    val onAccent: Color get() = if (accent.luminance() > 0.4f) Color(0xFF10181C) else Color(0xFFFFFFFF)
}

/*
 * Colours are built on Pantone's Color of the Year 2027, Aqua Splash (PANTONE 14-4812, screen ≈ #85CED1).
 * Hex values are screen approximations of the Pantone references.
 */
private val AquaSplash = Color(0xFF85CED1)
private val DeepAqua = Color(0xFF4FA3A5)
private val CloudDancer = Color(0xFFF0EEE9) // PANTONE 11-4201, Color of the Year 2026

private fun base(theme: ThemeId): Palette = when (theme) {
    ThemeId.NIGHT -> Palette(
        bg = Color(0xFF10181C), surface = Color(0xFF1A252A), surface2 = Color(0xFF24333A),
        text = Color(0xFFEEF6F7), muted = Color(0xFF9FB4B8), accent = AquaSplash,
        ring = AquaSplash, isLight = false,
    )
    ThemeId.OLED -> Palette(
        bg = Color(0xFF000000), surface = Color(0xFF10171A), surface2 = Color(0xFF1B262A),
        text = Color(0xFFFFFFFF), muted = Color(0xFF9AABAE), accent = AquaSplash,
        ring = AquaSplash, isLight = false,
    )
    ThemeId.MIST -> Palette(
        bg = Color(0xFFE9F2F3), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFD6E6E9),
        text = Color(0xFF0F1D20), muted = Color(0xFF4A5F63), accent = Color(0xFF2E8285),
        // Aqua Splash itself is too pale to see as a ring on white, so the light theme uses a deeper aqua.
        ring = Color(0xFF2E8285), isLight = true,
    )
    ThemeId.DUSK -> Palette(
        bg = Color(0xFF17161F), surface = Color(0xFF222030), surface2 = Color(0xFF2D2A3D),
        text = Color(0xFFEEEAF5), muted = Color(0xFFA9A3BB), accent = Color(0xFFB8A6E8),
        ring = Color(0xFFB8A6E8), isLight = false,
    )
    ThemeId.SAGE -> Palette(
        bg = Color(0xFF141A17), surface = Color(0xFF1D2621), surface2 = Color(0xFF27332C),
        text = Color(0xFFECF2EE), muted = Color(0xFFA2B3A9), accent = Color(0xFFA8CBB0),
        ring = Color(0xFFA8CBB0), isLight = false,
    )
    ThemeId.LAGOON -> Palette(
        bg = Color(0xFF0A2A2E), surface = Color(0xFF11393E), surface2 = Color(0xFF1A474D),
        text = Color(0xFFEFFAFA), muted = Color(0xFFA3C7C9), accent = AquaSplash,
        ring = Color(0xFFF4FBFB), isLight = false,
    )
}

/** Index 0 means "theme default". */
val AccentChoices: List<Pair<String, Color?>> = listOf(
    "Theme default" to null,
    "Aqua Splash · 14-4812" to AquaSplash,
    "Deep Aqua" to DeepAqua,
    "Cloud Dancer · 11-4201" to CloudDancer,
)

fun palette(theme: ThemeId, accentIndex: Int): Palette {
    val p = base(theme)
    val accent = AccentChoices.getOrNull(accentIndex)?.second ?: return p
    // On the light theme the focus ring stays dark so it is always visible; the accent tints progress bars.
    return p.copy(accent = accent, ring = if (p.isLight) p.ring else accent)
}

/** Sizes in dp for a 960×540 dp TV screen (1080p at xhdpi). */
data class Dims(
    val bigW: Dp,
    val bigH: Dp,
    val tileW: Dp,
    val tileH: Dp,
    val cardW: Dp,
    val cardH: Dp,
    val favW: Dp,
    /** Columns in the All apps grid. */
    val appColumns: Int,
)

fun dims(size: CardSize): Dims = when (size) {
    CardSize.SMALL -> Dims(bigW = 176.dp, bigH = 99.dp, tileW = 120.dp, tileH = 44.dp, cardW = 112.dp, cardH = 63.dp, favW = 128.dp, appColumns = 8)
    CardSize.MEDIUM -> Dims(bigW = 208.dp, bigH = 117.dp, tileW = 136.dp, tileH = 52.dp, cardW = 140.dp, cardH = 79.dp, favW = 160.dp, appColumns = 7)
    CardSize.LARGE -> Dims(bigW = 256.dp, bigH = 144.dp, tileW = 152.dp, tileH = 64.dp, cardW = 172.dp, cardH = 97.dp, favW = 200.dp, appColumns = 6)
}

val LocalPalette = staticCompositionLocalOf { palette(ThemeId.NIGHT, 0) }
val LocalDims = staticCompositionLocalOf { dims(CardSize.MEDIUM) }
val LocalAnimations = staticCompositionLocalOf { true }

/** False for everything behind an open panel, so the D-pad can't wander out of the panel. */
val LocalFocusEnabled = compositionLocalOf { true }

/** TV overscan-safe margins (Android TV guidelines: 48dp sides, 27dp top/bottom). */
val SideMargin = 48.dp
val TopMargin = 27.dp
