package app.calmtv.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.Area
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.Packages
import app.calmtv.launcher.data.RowSpec
import kotlinx.coroutines.delay

private val Scrim = Color(0xB3000000)

@Composable
private fun rememberInitialFocus(): FocusRequester {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { fr.requestFocus() }
    }
    return fr
}

/** Right-side panel listing the rows other apps publish. Rows appear on the home screen only when picked here. */
@Composable
fun AddRowPanel(ui: UiState, vm: LauncherViewModel, requestPermission: () -> Unit) {
    val p = LocalPalette.current
    val first = rememberInitialFocus()
    val added = ui.settings.rows.map { it.key }.toSet()
    val playNextKey = RowSpec(RowSpec.Kind.PLAY_NEXT, "android", "play_next", "Play Next").key
    val youtubeChannels = ui.available.count { it.pkg == Packages.YOUTUBE }
    val smartTubeChannels = ui.available.count { it.pkg in Packages.SMARTTUBE }

    Box(Modifier.fillMaxSize().background(Scrim), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.width(400.dp).fillMaxHeight().background(p.surface).padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Txt("Add more rows", size = 21.sp, weight = FontWeight.SemiBold)
                PillButton("Done", onClick = { vm.closeOverlay() })
            }
            Txt("Press OK to add or remove rows. Changes are saved immediately.",
                size = 12.sp, color = p.muted, maxLines = 2)
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "watch-later") {
                    PickRow(
                        title = "Watch later",
                        source = "Videos you saved · ${ui.settings.watchLater.size}",
                        mark = { AppMark("W", null, 30.dp) },
                        isAdded = ui.settings.rows.any { it.kind == RowSpec.Kind.WATCH_LATER },
                        onClick = { vm.toggleWatchLaterRow() },
                        focusRequester = first,
                    )
                }
                item(key = "kodi") {
                    PickRow(
                        title = "Continue watching",
                        source = "Kodi · movies and episodes you started",
                        mark = { AppMark("Kodi", ui.appsByPkg[Packages.KODI]?.icon, 30.dp) },
                        isAdded = ui.settings.rows.any { it.kind == RowSpec.Kind.KODI },
                        onClick = { vm.toggleKodiRow() },
                        focusRequester = null,
                    )
                }
                if (!ui.hasTvPermission) {
                    item(key = "permission") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Txt("Allow TV access for Play Next and rows shared by other apps.",
                                size = 13.sp, maxLines = 3)
                            PillButton("Allow access", onClick = requestPermission)
                            Txt("If no prompt appears, run once from a computer:\nadb shell pm grant app.calmtv.launcher android.permission.READ_TV_LISTINGS",
                                size = 11.sp, color = p.muted, maxLines = 4)
                        }
                    }
                } else {
                    item(key = "play-next") {
                        PickRow(
                            title = "Play Next",
                            source = "Android · videos you started",
                            mark = { AppMark("▶", null, 30.dp) },
                            isAdded = playNextKey in added,
                            onClick = { vm.togglePlayNextRow() },
                            focusRequester = null,
                        )
                    }
                    item(key = "refresh") {
                        PillButton("Refresh app rows", onClick = { vm.refreshAvailable() })
                    }
                    if (youtubeChannels == 0 && smartTubeChannels > 0) {
                        item(key = "yt-via-smarttube") {
                            Txt(
                                "The YouTube app publishes no readable row on this device. SmartTube's rows below carry your YouTube recommendations and subscriptions, and open in your chosen player.",
                                size = 12.sp,
                                color = p.muted,
                                maxLines = 4,
                            )
                        }
                    } else if (youtubeChannels == 0 && ui.youtubeInstalled) {
                        item(key = "yt-missing") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Txt(
                                    "YouTube hasn't published a row yet. The launcher just asked it to; this usually takes a few seconds. Opening YouTube once also helps.",
                                    size = 12.sp,
                                    color = p.muted,
                                    maxLines = 4,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    PillButton("Ask YouTube again", onClick = { vm.nudgeYouTube(force = true); vm.refreshAvailable() })
                                    PillButton("Diagnostics", onClick = { vm.openDiagnostics() })
                                }
                            }
                        }
                    }
                    items(ui.available, key = { "${it.pkg}|${it.key}|${it.id}" }) { ch ->
                        val spec = RowSpec(RowSpec.Kind.CHANNEL, ch.pkg, ch.key, ch.name)
                        val app = ui.appsByPkg[ch.pkg]
                        PickRow(
                            title = ch.name,
                            source = if (ch.pkg in Packages.SMARTTUBE) "YouTube via SmartTube" else app?.label ?: ch.pkg,
                            mark = { AppMark(app?.label ?: ch.name, app?.icon, 30.dp) },
                            isAdded = spec.key in added,
                            onClick = { vm.toggleChannelRow(ch) },
                            focusRequester = null,
                        )
                    }
                }
            }
            if (ui.hasTvPermission) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt("For YouTube rows, open videos in", size = 12.sp, color = p.muted)
                    Segmented(listOf("YouTube", "TizenTube"), if (ui.settings.openInTizenTube) 1 else 0) {
                        vm.setOpenInTizenTube(it == 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickRow(
    title: String,
    source: String,
    mark: @Composable () -> Unit,
    isAdded: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester?,
) {
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(10.dp),
        background = p.surface2,
        focusRequester = focusRequester,
        focusScale = 1.02f,
    ) { _ ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            mark()
            Column(Modifier.weight(1f)) {
                Txt(title, size = 14.sp, weight = FontWeight.Medium)
                Txt(source, size = 11.sp, color = p.muted)
            }
            Txt(
                if (isAdded) "Added ✓" else "Add",
                size = 12.sp,
                weight = FontWeight.SemiBold,
                color = if (isAdded) p.accent else p.muted,
            )
        }
    }
}

/** Small centred list of actions. */
@Composable
private fun ActionMenu(title: String, actions: List<Pair<String, () -> Unit>>) {
    val p = LocalPalette.current
    val first = rememberInitialFocus()
    Box(Modifier.fillMaxSize().background(Scrim), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(280.dp).clip(RoundedCornerShape(16.dp)).background(p.surface).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionLabel(title, Modifier.padding(start = 10.dp, top = 6.dp, bottom = 4.dp))
            actions.forEachIndexed { i, (label, action) ->
                FocusCard(
                    onClick = action,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    background = Color.Transparent,
                    focusedBackground = p.surface2,
                    focusRequester = if (i == 0) first else null,
                    focusScale = 1.02f,
                ) { _ ->
                    Txt(label, Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp), size = 14.sp)
                }
            }
        }
    }
}

@Composable
fun AppMenu(pkg: String, area: Area, ui: UiState, vm: LauncherViewModel) {
    val app = ui.appsByPkg[pkg]
    val s = ui.settings
    val isFav = pkg in s.favourites
    val isHidden = pkg in s.hidden
    val actions = buildList<Pair<String, () -> Unit>> {
        add("Open" to { vm.closeOverlay(); vm.launchApp(pkg) })
        add((if (isFav) "Remove from favourites" else "Add to favourites") to { vm.toggleFavourite(pkg); vm.closeOverlay() })
        if (area == Area.FAVOURITES && isFav && s.favourites.size > 1) add("Move in favourites" to { vm.startMove(pkg, Area.FAVOURITES) })
        add((if (isHidden) "Show in launcher" else "Hide from launcher") to { vm.toggleHidden(pkg); vm.closeOverlay() })
        add("App info" to { vm.openAppInfo(pkg) })
    }
    ActionMenu(app?.label ?: pkg, actions)
}

@Composable
fun RowMenu(overlay: Overlay.RowMenu, ui: UiState, vm: LauncherViewModel) {
    val spec = ui.settings.rows.firstOrNull { it.key == overlay.rowKey }
    val program = overlay.program
    val i = ui.settings.rows.indexOfFirst { it.key == overlay.rowKey }
    val actions = buildList<Pair<String, () -> Unit>> {
        if (program != null && program.kodiRef != null) {
            add("Resume in Kodi" to { vm.closeOverlay(); vm.openProgram(program) })
        } else if (program != null) {
            add("Open" to { vm.closeOverlay(); vm.openProgram(program) })
            if (spec?.kind == RowSpec.Kind.WATCH_LATER || vm.isSavedForLater(program)) {
                add("Remove from Watch later" to { vm.removeFromLater(program) })
            } else {
                add("Watch later" to { vm.saveForLater(program) })
            }
            if (program.pkg in Packages.YOUTUBE_SOURCES) {
                add("Mark completed" to { vm.complete(program) })
                if (ui.pro) program.channel?.let { ch -> add("Mute for 7 days" to {
                    vm.personal { it.copy(mute = it.mute + (ch to (System.currentTimeMillis() + 604800000L))) }
                    vm.closeOverlay()
                }) }
                if (ui.tizenTubeInstalled) add("Open in TizenTube" to { vm.openProgramInTizenTube(program) })
                add("Open in YouTube" to { vm.openProgramInYouTube(program) })
                program.channel?.let { ch -> add("Don't show $ch" to { vm.hideChannel(ch) }) }
            }
        }
        if (i > 0) add("Move row up" to { vm.moveRow(overlay.rowKey, -1) })
        if (i in 0 until ui.settings.rows.lastIndex) add("Move row down" to { vm.moveRow(overlay.rowKey, +1) })
        if (spec != null) add("Remove row" to { vm.removeRow(overlay.rowKey) })
    }
    ActionMenu(spec?.title ?: "Row", actions)
}
