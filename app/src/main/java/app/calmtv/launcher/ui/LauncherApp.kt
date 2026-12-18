package app.calmtv.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.LocalTime
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.Screen
import app.calmtv.launcher.data.CardSize

/**
 * How lists scroll to the focused card. Android TV's default moves the list on every focus change to keep
 * the focused card at a fixed spot; together with the card growing on focus that made the screen twitch.
 * Here the list only scrolls when the focused card isn't already on screen, and then just enough to show it
 * with some room around it.
 */
@OptIn(ExperimentalFoundationApi::class)
private val CalmScrolling = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val tolerance = containerSize * 0.01f // only the focus zoom may stick out a little
        val room = containerSize * 0.10f
        val end = offset + size
        return when {
            offset >= -tolerance && end <= containerSize + tolerance -> 0f
            size >= containerSize -> offset
            offset < 0f -> offset - room
            else -> end - containerSize + room
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherApp(
    vm: LauncherViewModel,
    promptText: TextPrompt,
    requestPermission: () -> Unit,
    makeDefault: () -> Unit,
    openAccessibilitySettings: () -> Unit,
    ambientActive: Boolean,
    activateAmbient: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Day & night: the evening theme from the chosen hour until 07:00.
    val hour by produceState(LocalTime.now().hour) {
        while (true) {
            value = LocalTime.now().hour
            delay(60_000)
        }
    }
    val s = ui.settings
    val night = s.autoTheme && (hour >= s.nightStartHour || hour < 7)
    val pal = palette(if (night) s.nightTheme else s.theme, s.accent)

    CompositionLocalProvider(
        LocalBringIntoViewSpec provides CalmScrolling,
        LocalPalette provides pal,
        // The size setting only changes the favourites row; everything else stays at Medium.
        LocalDims provides dims(CardSize.MEDIUM).copy(favW = dims(ui.settings.cardSize).favW),
        LocalAnimations provides (s.animations && !s.economy),
    ) {
        // Back: close a panel, then leave All apps / Themes. On the home screen Back does nothing.
        BackHandler(enabled = true) {
            when {
                ui.overlay != null -> vm.closeOverlay()
                ui.moving != null -> vm.endMove()
                ui.screen != Screen.HOME -> vm.goHome()
            }
        }

        Box(Modifier.fillMaxSize().themeBackground(pal)) {
            CompositionLocalProvider(LocalFocusEnabled provides (ui.overlay == null)) {
                when (ui.screen) {
                    Screen.HOME -> HomeScreen(ui, vm)
                    Screen.APPS -> AllAppsScreen(ui, vm)
                    Screen.THEMES -> ThemesScreen(ui, vm, night)
                    Screen.ROWS -> RowsScreen(ui, vm)
                    Screen.SETTINGS -> SettingsScreen(ui, vm, makeDefault, openAccessibilitySettings, promptText, activateAmbient)
                    Screen.DIAGNOSTICS -> DiagnosticsScreen(ui, vm, requestPermission)
                }
            }
            ui.moving?.let { m ->
                val name = ui.appsByPkg[m.pkg]?.label ?: m.pkg
                MoveHint(name, Modifier.align(Alignment.BottomCenter))
            }
            if (ambientActive && ui.overlay == null) Ambient(ui)
            when (val o = ui.overlay) {
                null -> Unit
                Overlay.AddRow -> AddRowPanel(ui, vm, requestPermission)
                is Overlay.AppMenu -> AppMenu(o.pkg, o.area, ui, vm)
                is Overlay.RowMenu -> RowMenu(o, ui, vm)
            }
        }
    }
}

@Composable
private fun MoveHint(appName: String, modifier: Modifier) {
    val p = LocalPalette.current
    Box(
        modifier
            .padding(bottom = 24.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(p.accent)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Txt("Moving $appName · arrows to move · OK when done", size = 13.sp, weight = FontWeight.SemiBold, color = p.onAccent)
    }
}

@Composable
private fun Ambient(ui: app.calmtv.launcher.UiState) {
    val now by produceState(LocalTime.now()) {
        while (true) { value = LocalTime.now(); delay(1000L) }
    }
    val points = listOf(Alignment.TopStart, Alignment.BottomEnd, Alignment.TopEnd, Alignment.BottomStart)
    val format = java.time.format.DateTimeFormatter.ofPattern(if (ui.settings.clock24) "HH:mm" else "h:mm a")
    val ink = androidx.compose.ui.graphics.Color(0xffacbac9)
    val wallpaper = androidx.compose.ui.graphics.Brush.linearGradient(listOf(
        androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color(0xff101d28),
        androidx.compose.ui.graphics.Color.Black))
    Box(Modifier.fillMaxSize().background(wallpaper).padding(64.dp),
        contentAlignment = points[now.minute % points.size]) {
        Txt(now.format(format), size = 56.sp, color = ink)
    }
}
