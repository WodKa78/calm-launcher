package app.calmtv.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.Screen

@Composable
fun LauncherApp(vm: LauncherViewModel, requestPermission: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val pal = palette(ui.settings.theme, ui.settings.accent)

    CompositionLocalProvider(
        LocalPalette provides pal,
        LocalDims provides dims(ui.settings.cardSize),
        LocalAnimations provides ui.settings.animations,
    ) {
        // Back: close a panel, then leave All apps / Themes. On the home screen Back does nothing.
        BackHandler(enabled = true) {
            when {
                ui.overlay != null -> vm.closeOverlay()
                ui.screen != Screen.HOME -> vm.goHome()
            }
        }

        Box(Modifier.fillMaxSize().background(pal.bg)) {
            CompositionLocalProvider(LocalFocusEnabled provides (ui.overlay == null)) {
                when (ui.screen) {
                    Screen.HOME -> HomeScreen(ui, vm)
                    Screen.APPS -> AllAppsScreen(ui, vm)
                    Screen.SETTINGS -> SettingsScreen(ui, vm)
                    Screen.DIAGNOSTICS -> DiagnosticsScreen(ui, vm, requestPermission)
                }
            }
            when (val o = ui.overlay) {
                null -> Unit
                Overlay.AddRow -> AddRowPanel(ui, vm, requestPermission)
                is Overlay.AppMenu -> AppMenu(o.pkg, ui, vm)
                is Overlay.RowMenu -> RowMenu(o, ui, vm)
            }
        }
    }
}
