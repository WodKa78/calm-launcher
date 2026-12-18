package app.calmtv.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.calmtv.launcher.data.ThemeId
import app.calmtv.launcher.ui.AccentChoices
import app.calmtv.launcher.ui.palette
import app.calmtv.launcher.ui.isEvening
import app.calmtv.launcher.data.Settings
import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun oldPreferencesAndColourStops() {
        listOf("NIGHT", "OLED", "MIST", "LAGOON", "DUSK", "SAGE").forEach {
            assertEquals(it, ThemeId.valueOf(it).name)
        }
        for (id in listOf(ThemeId.CITRUS, ThemeId.SCARLET, ThemeId.BLOOM, ThemeId.SUNSET, ThemeId.AURORA)) {
            assertEquals(3, palette(id, 0).glow.distinct().size)
        }
        val grey = palette(ThemeId.GRAPHITE, 0)
        for (c in listOf(grey.bg, grey.surface, grey.surface2, grey.accent, grey.muted, grey.ring)) {
            assertTrue(c.red == c.green && c.green == c.blue)
        }
    }

    @Test fun scheduleBoundaries() {
        val settings = Settings(autoTheme = true, nightStartHour = 21)
        assertFalse(settings.isEvening(20))
        assertTrue(settings.isEvening(21))
        assertTrue(settings.isEvening(0))
        assertTrue(settings.isEvening(6))
        assertFalse(settings.isEvening(7))
        assertFalse(settings.copy(autoTheme = false).isEvening(23))
    }

    @Test fun foregroundContrast() {
        for (id in ThemeId.entries) for (i in AccentChoices.indices) {
            val p = palette(id, i)
            for (background in listOf(p.bg, p.surface, p.surface2)) {
                assertTrue(id.name, contrast(p.text, background) >= 4.5f)
            }
            assertTrue(id.name, contrast(p.accent, p.onAccent) >= 4.5f)
            assertTrue(id.name, contrast(p.ambientInk, p.bg) >= 4.5f)
        }
    }
}
