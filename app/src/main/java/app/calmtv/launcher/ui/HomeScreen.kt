package app.calmtv.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.RowContent
import app.calmtv.launcher.Screen
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.AppInfo
import app.calmtv.launcher.data.Packages
import app.calmtv.launcher.data.Program
import app.calmtv.launcher.data.RowSpec
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val firstFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    // Put focus on the first favourite at start, after returning home and after closing a panel.
    LaunchedEffect(ui.focusHomeToken, ui.overlay == null, ui.apps.isNotEmpty()) {
        if (ui.overlay == null) {
            delay(60)
            runCatching { firstFocus.requestFocus() }
        }
    }
    LaunchedEffect(ui.focusHomeToken) { listState.scrollToItem(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "top") { TopBar(ui, vm) }
        item(key = "favourites") { Favourites(ui, vm, firstFocus) }
        items(ui.rows, key = { it.spec.key }) { row -> ProgramRow(row, ui, vm) }
        item(key = "add") {
            Box(Modifier.padding(start = SideMargin, top = 4.dp)) {
                FocusCard(
                    onClick = { vm.openOverlay(Overlay.AddRow) },
                    modifier = Modifier
                        .height(40.dp)
                        .border(1.5.dp, p.surface2, RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp),
                    background = Color.Transparent,
                    focusedBackground = p.surface,
                    focusScale = 1.04f,
                ) { _ ->
                    Row(
                        Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlusIcon(p.muted, 14.dp)
                        Txt("Add a row", size = 13.sp, weight = FontWeight.Medium, color = p.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(((60 - now.second) * 1000L).coerceAtLeast(1000L))
        }
    }
    val time = now.format(DateTimeFormatter.ofPattern(if (ui.settings.clock24) "HH:mm" else "h:mm a", Locale.getDefault()))
    val date = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))

    Row(
        Modifier.fillMaxWidth().padding(horizontal = SideMargin).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(time, size = 26.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.width(12.dp))
        Txt(date, size = 13.sp, color = p.muted)
        Spacer(Modifier.weight(1f))
        PillButton("Themes", onClick = { vm.show(Screen.SETTINGS) }, icon = { PaletteIcon(it, 15.dp) })
        Spacer(Modifier.width(10.dp))
        PillButton("Android settings", onClick = { vm.openAndroidSettings() }, icon = { GearIcon(it, 15.dp) })
    }
}

@Composable
private fun Favourites(ui: UiState, vm: LauncherViewModel, firstFocus: FocusRequester) {
    val d = LocalDims.current
    val favs = ui.settings.favourites.mapNotNull { ui.appsByPkg[it] }
    val big = favs.take(2)
    val small = favs.drop(2)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Favourites", Modifier.padding(horizontal = SideMargin))
        Row(
            Modifier.fillMaxWidth().padding(start = SideMargin).height(d.bigH + 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            big.forEachIndexed { i, app ->
                BigAppCard(
                    app,
                    onClick = { vm.launchApp(app.pkg) },
                    onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg)) },
                    focusRequester = if (i == 0) firstFocus else null,
                )
            }
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(start = 2.dp, end = SideMargin, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(small, key = { it.pkg }) { app ->
                    SmallAppTile(
                        label = app.label,
                        icon = app.icon,
                        onClick = { vm.launchApp(app.pkg) },
                        onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg)) },
                    )
                }
                item(key = "all-apps") {
                    SmallAppTile(
                        label = "All apps",
                        icon = null,
                        onClick = { vm.show(Screen.APPS) },
                        focusRequester = if (big.isEmpty()) firstFocus else null,
                        glyph = { GridIcon(it, 16.dp) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BigAppCard(app: AppInfo, onClick: () -> Unit, onLongClick: () -> Unit, focusRequester: FocusRequester?) {
    val d = LocalDims.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.size(d.bigW, d.bigH),
        shape = RoundedCornerShape(14.dp),
        focusRequester = focusRequester,
        focusScale = 1.05f,
    ) { _ ->
        if (app.banner != null) {
            Image(app.banner, contentDescription = app.label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                AppMark(app.label, app.icon, 44.dp)
                Txt(app.label, size = 18.sp, weight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun SmallAppTile(
    label: String,
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    glyph: (@Composable (Color) -> Unit)? = null,
) {
    val d = LocalDims.current
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.size(d.tileW, d.tileH),
        shape = RoundedCornerShape(12.dp),
        focusRequester = focusRequester,
    ) { _ ->
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (glyph != null) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(p.surface2), contentAlignment = Alignment.Center) {
                    glyph(p.text)
                }
            } else {
                AppMark(label, icon, 30.dp)
            }
            Txt(label, size = 13.sp, weight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ProgramRow(row: RowContent, ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val isYouTube = row.spec.pkg == Packages.YOUTUBE
    val source = when {
        row.spec.kind == RowSpec.Kind.PLAY_NEXT -> null
        else -> ui.appsByPkg[row.spec.pkg]?.label
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SideMargin), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(listOfNotNull(row.spec.title, source).joinToString(" · "))
            Spacer(Modifier.weight(1f))
            if (isYouTube) {
                val player = if (ui.settings.openInTizenTube && ui.tizenTubeInstalled) "TizenTube" else "YouTube"
                Txt("Opens in $player", size = 11.sp, color = p.muted)
            }
        }
        if (row.programs.isEmpty()) {
            Row(
                Modifier.padding(start = SideMargin, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Txt(
                    if (isYouTube) "Waiting for YouTube to publish this row." else "This row is empty right now.",
                    size = 13.sp,
                    color = p.muted,
                )
                if (isYouTube) PillButton("Ask YouTube again", onClick = { vm.nudgeYouTube(force = true) })
                PillButton("Why is it empty?", onClick = { vm.openDiagnostics() })
                PillButton("Remove row", onClick = { vm.removeRow(row.spec.key) })
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = SideMargin, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(row.programs) { program ->
                    ProgramCard(
                        program,
                        onClick = { vm.openProgram(program) },
                        onLongClick = { vm.openOverlay(Overlay.RowMenu(row.spec.key, program)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgramCard(program: Program, onClick: () -> Unit, onLongClick: () -> Unit) {
    val d = LocalDims.current
    val p = LocalPalette.current
    val width = if (program.wide) d.cardW else d.cardH
    val height = if (program.wide) d.cardH else d.cardH * 1.5f
    Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FocusCard(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.size(width, height),
            shape = RoundedCornerShape(10.dp),
            background = p.surface2,
        ) { _ ->
            AsyncImage(
                model = program.imageUri,
                contentDescription = program.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (program.durationMs > 0 && program.positionMs > 0) {
                val frac = (program.positionMs.toFloat() / program.durationMs).coerceIn(0f, 1f)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x40FFFFFF)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(3.dp).background(p.accent))
            }
        }
        Txt(program.title, size = 12.sp, weight = FontWeight.Medium)
        program.subtitle?.let { Txt(it, size = 11.sp, color = p.muted) }
    }
}
