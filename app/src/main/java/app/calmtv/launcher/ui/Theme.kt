package app.calmtv.launcher.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
    val glow: List<Color> = emptyList(),
    val direction: Int = 0,
) {
    // Avoid pale clock text on a light background when using a custom accent.
    val ambientInk: Color get() {
        val a = accent.luminance()
        val b = bg.luminance()
        return if ((maxOf(a,b) + 0.05f) / (minOf(a,b) + 0.05f) >= 4.5f) accent else text
    }

    /** Text on an accent-filled surface: dark on light accents, light on dark ones. */
    val onAccent: Color get() = if (accent.luminance() > 0.18f) Color.Black else Color(0xFFFFFFFF)
}

/*
 * Colours are built on Pantone's Color of the Year 2027, Aqua Splash (PANTONE 14-4812, screen ≈ #85CED1).
 * Hex values are screen approximations of the Pantone references.
 */
private val AquaSplash = Color(0xFF85CED1)
private val DeepAqua = Color(0xFF4FA3A5)
private val CloudDancer = Color(0xFFF0EEE9) // PANTONE 11-4201, Color of the Year 2026

private fun base(theme: ThemeId): Palette = when (theme) {
    ThemeId.GRAPHITE -> Palette(
        Color(0xFF151515), Color(0xFF242424), Color(0xFF383838),
        Color.White, Color(0xFFBDBDBD), Color(0xFFE0E0E0), Color.White, false,
    )
    ThemeId.CITRUS -> vibrant(0xFF211307, 0xFF42250E, 0xFF603319, 0xFFFFBF66,
        0xFFFF4100, 0xFFFF7800, 0xFFFFCD35)
    ThemeId.SCARLET -> vibrant(0xFF1E080F, 0xFF3C121C, 0xFF571D25, 0xFFFF9292,
        0xFFBC003D, 0xFFFF102A, 0xFFFF5834)
    ThemeId.BLOOM -> vibrant(0xFF200D22, 0xFF391635, 0xFF55204C, 0xFFFF9DCE,
        0xFF9D19D9, 0xFFFF1685, 0xFFFF62CE)
    ThemeId.SUNSET -> vibrant(0xFF200E18, 0xFF43172B, 0xFF5A2035, 0xFFFFB481,
        0xFFFF9000, 0xFFFF302B, 0xFFFF1390)
    ThemeId.AURORA -> vibrant(0xFF080E26, 0xFF151F40, 0xFF25335E, 0xFF74F5DB,
        0xFF884CFF, 0xFF2263FD, 0xFF00F6B8)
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

private fun vibrant(bg: Long, surface: Long, raised: Long, accent: Long,
                    start: Long, middle: Long, end: Long) = Palette(
    Color(bg), Color(surface), Color(raised), Color.White, Color(0xFFEDEAF0),
    Color(accent), Color.White, false, listOf(Color(start), Color(middle), Color(end)),
)

// Cache the brushes at the actual viewport size. Keep the brightest colour along
// the outside edge, with a darker centre for titles, metadata and remote focus.
fun Modifier.themeBackground(p: Palette): Modifier = drawWithCache {
    if (p.glow.isEmpty()) {
        onDrawBehind { drawRect(p.bg) }
    } else {
        val end = when (p.direction) {
            1 -> Offset(size.width, 0f)
            2 -> Offset(0f, size.height)
            3 -> Offset(size.width, size.height)
            else -> Offset(size.width, size.height * 0.4f)
        }
        val colours = Brush.linearGradient(p.glow, Offset.Zero, end)
        val horizon = Brush.verticalGradient(
            0f to p.bg.copy(alpha = 0.04f), 0.065f to p.bg.copy(alpha = 0.66f),
            0.40f to p.bg.copy(alpha = 0.90f), 0.85f to p.bg.copy(alpha = 0.84f),
            1f to p.bg.copy(alpha = 0.54f),
        )
        val shade = Brush.radialGradient(
            0f to p.bg.copy(alpha = 0.72f), 0.58f to p.bg.copy(alpha = 0.45f),
            0.88f to p.bg.copy(alpha = 0.08f), 1f to p.bg.copy(alpha = 0f),
            center = Offset(size.width * 0.44f, size.height * 0.65f),
            radius = size.width * 0.63f,
        )
        onDrawBehind {
            drawRect(colours)
            drawRect(horizon)
            drawRect(shade)
        }
    }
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

internal fun app.calmtv.launcher.data.Settings.isEvening(hour: Int): Boolean =
    autoTheme && (hour >= nightStartHour || hour < 7)
