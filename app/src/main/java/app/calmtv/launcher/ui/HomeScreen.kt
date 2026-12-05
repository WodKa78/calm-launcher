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
import androidx.compose.foundation.lazy.itemsIndexed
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
import app.calmtv.launcher.APP_COLUMNS
import app.calmtv.launcher.Area
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.RowContent
import app.calmtv.launcher.Screen
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.AppInfo
import app.calmtv.launcher.data.Packages
import app.calmtv.launcher.data.Program
import app.calmtv.launcher.data.RowSpec
import app.calmtv.launcher.data.UpdateState
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val listState = rememberLazyListState()
    // One focus handle per tile, so focus can follow a tile while it is being moved.
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val favs = ui.settings.favourites.mapNotNull { ui.appsByPkg[it] }
    val firstKey = favs.firstOrNull()?.let { tileKey(Area.FAVOURITES, it.pkg) }
        ?: ui.orderedApps.firstOrNull()?.let { tileKey(Area.APPS, it.pkg) }

    // Put focus on the first tile at start, after returning home and after closing a panel.
    LaunchedEffect(ui.focusHomeToken, ui.overlay == null, ui.apps.isNotEmpty()) {
        if (ui.overlay == null && ui.moving == null && firstKey != null) {
            delay(60)
            runCatching { requesters.getOrPut(firstKey) { FocusRequester() }.requestFocus() }
        }
    }
    // Keep focus on the tile being moved after every step.
    LaunchedEffect(ui.moving, ui.settings.appOrder, ui.settings.favourites) {
        val m = ui.moving ?: return@LaunchedEffect
        delay(80)
        runCatching { requesters[tileKey(m.area, m.pkg)]?.requestFocus() }
    }
    LaunchedEffect(ui.focusHomeToken) { listState.scrollToItem(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "top") { TopBar(ui, vm) }
        item(key = "favourites") { Favourites(ui, vm, favs, requesters) }
        item(key = "apps-header") { AppsHeader(ui, vm) }
        itemsIndexed(ui.orderedApps.chunked(APP_COLUMNS), key = { i, _ -> "apps-row-$i" }) { _, rowApps ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SideMargin),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                rowApps.forEach { app ->
                    val moving = ui.moving?.let { it.area == Area.APPS && it.pkg == app.pkg } == true
                    AppBannerTile(
                        app = app,
                        modifier = Modifier.weight(1f).moveKeys(moving, vm::moveBy, vm::endMove),
                        onClick = { vm.launchApp(app.pkg) },
                        onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.APPS)) },
                        focusRequester = requesters.getOrPut(tileKey(Area.APPS, app.pkg)) { FocusRequester() },
                        moving = moving,
                    )
                }
                repeat(APP_COLUMNS - rowApps.size) { Spacer(Modifier.weight(1f)) }
            }
        }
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
        when (val u = ui.update) {
            is UpdateState.Available -> {
                PillButton("Update to ${u.info.versionName}", onClick = { vm.installUpdate() }, selected = true)
                Spacer(Modifier.width(10.dp))
            }
            is UpdateState.Downloading -> {
                Txt("Updating… ${u.percent}%", size = 13.sp, color = p.muted)
                Spacer(Modifier.width(14.dp))
            }
            else -> Unit
        }
        PillButton("Themes", onClick = { vm.show(Screen.SETTINGS) }, icon = { PaletteIcon(it, 15.dp) })
        Spacer(Modifier.width(10.dp))
        PillButton("Android settings", onClick = { vm.openAndroidSettings() }, icon = { GearIcon(it, 15.dp) })
    }
}

fun tileKey(area: Area, pkg: String) = "${area.name}:$pkg"

@Composable
private fun Favourites(
    ui: UiState,
    vm: LauncherViewModel,
    favs: List<AppInfo>,
    requesters: MutableMap<String, FocusRequester>,
) {
    val d = LocalDims.current
    val p = LocalPalette.current
    val big = favs.take(2)
    val small = favs.drop(2)
    fun isMoving(pkg: String) = ui.moving?.let { it.area == Area.FAVOURITES && it.pkg == pkg } == true
    fun req(pkg: String) = requesters.getOrPut(tileKey(Area.FAVOURITES, pkg)) { FocusRequester() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Favourites", Modifier.padding(horizontal = SideMargin))
        if (favs.isEmpty()) {
            Txt(
                "No favourites yet. Hold OK on an app below and choose Add to favourites.",
                Modifier.padding(horizontal = SideMargin, vertical = 6.dp),
                size = 13.sp,
                color = p.muted,
            )
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(start = SideMargin).height(d.bigH + 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            big.forEach { app ->
                BigAppCard(
                    app,
                    onClick = { vm.launchApp(app.pkg) },
                    onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.FAVOURITES)) },
                    focusRequester = req(app.pkg),
                    moving = isMoving(app.pkg),
                    modifier = Modifier.moveKeys(isMoving(app.pkg), vm::moveBy, vm::endMove),
                )
            }
            if (small.isNotEmpty()) {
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
                            onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.FAVOURITES)) },
                            focusRequester = req(app.pkg),
                            moving = isMoving(app.pkg),
                            modifier = Modifier.moveKeys(isMoving(app.pkg), vm::moveBy, vm::endMove),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsHeader(ui: UiState, vm: LauncherViewModel) {
    val hiddenCount = ui.apps.count { it.pkg in ui.settings.hidden }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SideMargin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("Apps · hold OK to move, favourite or hide")
        Spacer(Modifier.weight(1f))
        if (ui.settings.appOrder.isNotEmpty()) PillButton("Sort A–Z", onClick = { vm.resetAppOrder() })
        if (hiddenCount > 0) PillButton("Hidden apps ($hiddenCount)", onClick = { vm.show(Screen.APPS) })
    }
}

@Composable
private fun BigAppCard(
    app: AppInfo,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val d = LocalDims.current
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(d.bigW, d.bigH),
        shape = RoundedCornerShape(14.dp),
        background = if (moving) p.accent else p.surface,
        focusRequester = focusRequester,
        focusScale = 1.05f,
    ) { _ ->
        if (app.banner != null && !moving) {
            Image(app.banner, contentDescription = app.label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                AppMark(app.label, app.icon, 44.dp)
                Txt(
                    if (moving) "◀  ${app.label}  ▶" else app.label,
                    size = 18.sp,
                    weight = FontWeight.SemiBold,
                    color = if (moving) p.onAccent else p.text,
                )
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
    moving: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val d = LocalDims.current
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(d.tileW, d.tileH),
        shape = RoundedCornerShape(12.dp),
        background = if (moving) p.accent else p.surface,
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
            Txt(label, size = 13.sp, weight = FontWeight.Medium, color = if (moving) p.onAccent else p.text)
        }
    }
}

@Composable
private fun ProgramRow(row: RowContent, ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val isYouTube = row.spec.pkg in Packages.YOUTUBE_SOURCES
    val source = when {
        row.spec.kind == RowSpec.Kind.PLAY_NEXT -> null
        row.spec.pkg in Packages.SMARTTUBE -> "YouTube via SmartTube"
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
                    if (isYouTube) "Waiting for this row's videos." else "This row is empty right now.",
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
