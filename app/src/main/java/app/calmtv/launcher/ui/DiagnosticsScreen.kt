package app.calmtv.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.Packages
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** Shows exactly what the launcher can read from Android's TV database, to find out why a row is empty. */
@Composable
fun DiagnosticsScreen(ui: UiState, vm: LauncherViewModel, requestPermission: () -> Unit) {
    val p = LocalPalette.current
    val d = ui.diagnostics
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { first.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row {
                Txt("Row diagnostics", size = 24.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                PillButton("Refresh", onClick = { vm.refreshDiagnostics() }, focusRequester = first)
                Spacer(Modifier.width(10.dp))
                PillButton("Ask YouTube to publish", onClick = {
                    vm.nudgeYouTube(force = true)
                    vm.refreshDiagnostics()
                })
                if (d != null && !d.permission) {
                    Spacer(Modifier.width(10.dp))
                    PillButton("Allow access", onClick = requestPermission)
                }
            }
        }
        // Live state of the "still playing" chip on the home screen.
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Txt("Background playback (the ♪ chip)", size = 15.sp, weight = FontWeight.SemiBold)
                Line("Audio playing right now", if (ui.playing) "yes" else "no")
                Line("App remembered as playing", ui.playingApp ?: "none")
                Line("Home button service", if (ui.homeOverrideOn) "enabled" else "disabled")
                Txt(
                    "Play a video, press Home, then check this screen: audio should say yes within a few seconds.",
                    size = 12.sp, color = p.muted, maxLines = 3,
                )
            }
        }
        if (d == null) {
            item { Txt("Reading the TV database…", size = 14.sp, color = p.muted) }
            return@LazyColumn
        }

        val youtube = d.channels.filter { it.pkg == Packages.YOUTUBE }
        val verdict = when {
            !d.permission -> "Permission to read TV rows is NOT granted. Choose Allow access, or run: adb shell pm grant app.calmtv.launcher android.permission.READ_TV_LISTINGS"
            d.error != null -> "The TV database returned an error (see below)."
            d.youtubeVersion == null -> "The YouTube app is not installed."
            youtube.isEmpty() && d.channels.isEmpty() -> "No app has published any row that this launcher may read."
            youtube.isEmpty() && d.channels.any { it.pkg in Packages.SMARTTUBE } ->
                "The YouTube app publishes no readable row, but SmartTube's YouTube rows are readable. Add them with Add a row; they open in your chosen player."
            youtube.isEmpty() -> "Other apps' rows are visible, but YouTube has not published a readable row."
            youtube.all { it.programs == 0 } -> "YouTube's row exists but has no videos in it yet."
            else -> "YouTube's row is readable and has videos. If the home row is still empty, remove it and add it again."
        }

        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Txt(verdict, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 4)
                Line("Permission READ_TV_LISTINGS", if (d.permission) "granted" else "NOT granted")
                Line("YouTube app", d.youtubeVersion ?: "not installed")
                Line("YouTube publish receivers", d.youtubeReceivers.toString())
                Line(
                    "Last asked YouTube to publish",
                    if (ui.lastNudgeAt == 0L) "never" else DateFormat.getTimeInstance().format(Date(ui.lastNudgeAt)),
                )
                Line("TizenTube", d.tizenTubeVersion ?: "not installed")
                Line(
                    "Stock Android TV home",
                    when (d.stockLauncherEnabled) { true -> "enabled"; false -> "disabled"; null -> "not found" },
                )
                Line("Rows readable (all apps)", d.channels.size.toString())
                Line("Cards readable (all rows)", d.previewProgramsTotal.toString())
                Line("Play Next entries", d.playNext.toString())
                if (d.error != null) Line("Last error", d.error)
            }
        }
        item { SectionLabel("Every row this launcher can read", Modifier.padding(top = 8.dp)) }
        if (d.channels.isEmpty()) {
            item { Txt("None.", size = 14.sp, color = p.muted) }
        }
        items(d.channels, key = { it.id }) { ch ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Txt("${ch.name}  ·  ${ch.pkg}", size = 14.sp, weight = FontWeight.Medium)
                Txt(
                    "type ${ch.type ?: "?"} · cards ${ch.programs} · browsable ${ch.browsable ?: "?"} · searchable ${ch.searchable ?: "?"} · id ${ch.id}",
                    size = 12.sp,
                    color = p.muted,
                )
                ch.sample?.let { Txt(it, size = 12.sp, color = p.muted, maxLines = 3) }
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth()) {
        Txt(label, Modifier.width(260.dp), size = 13.sp, color = p.muted)
        Txt(value, size = 13.sp, maxLines = 3)
    }
}
