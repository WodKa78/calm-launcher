package app.calmtv.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch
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
    val scope = rememberCoroutineScope()
    // One focus handle per tile, so focus can follow a tile while it is being moved.
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val design = LocalPersonal.current
    val groups = ui.orderedApps.filter { it.pkg in design.folders }.groupBy { design.folders.getValue(it.pkg) }
    val favs = ui.settings.favourites.mapNotNull { ui.appsByPkg[it] }
    if (design.simple) {
        val switcher = remember { FocusRequester() }
        LaunchedEffect(ui.focusHomeToken) { delay(60); runCatching { switcher.requestFocus() } }
        Column(Modifier.fillMaxSize().padding(top=TopMargin),verticalArrangement=Arrangement.spacedBy(24.dp)) {
            PillButton("Profiles · " + ui.settings.profile,{vm.show(Screen.PROFILES)},
                Modifier.padding(start=SideMargin),focusRequester=switcher)
            SectionLabel("Favourites",Modifier.padding(horizontal=SideMargin))
            if (favs.isEmpty()) Txt("Turn off Simple Home in Profiles to add favourites.",Modifier.padding(start=SideMargin))
            LazyRow(contentPadding=PaddingValues(horizontal=SideMargin,vertical=16.dp),
                horizontalArrangement=Arrangement.spacedBy(design.spacing.dp)) {
                items(favs,key={it.pkg}) { app ->
                    AppBannerTile(app=app, modifier=Modifier.width(170.dp), onClick={ vm.launchApp(app.pkg) },
                        onLongClick={},focusRequester=null)
                }
            }
        }
        return
    }
    val firstKey = favs.firstOrNull()?.let { tileKey(Area.FAVOURITES, it.pkg) } ?: ALL_APPS_KEY
    var restore by remember(ui.focusHomeToken) { mutableStateOf<FocusRequester?>(null) }

    // Put focus on the first tile at start, after returning home and after closing a panel.
    LaunchedEffect(ui.focusHomeToken, ui.overlay == null, ui.apps.isNotEmpty()) {
        if (ui.overlay == null && ui.moving == null && firstKey != null) {
            delay(60)
            val previous = restore
            restore = null
            if (previous != null && runCatching { previous.requestFocus() }.isSuccess) return@LaunchedEffect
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "top") { TopBar(ui, vm) }
        if (design.widget.isNotBlank() || design.weather.isNotBlank()) item(key="widgets") { HomeWidgets() }
        item(key = "favourites") {
            // Entering the favourites row (e.g. pressing Up from a row below) scrolls to the very top,
            // so the clock, the buttons and the whole favourites row are on screen in one move.
            Box(Modifier.onFocusChanged { if (it.hasFocus) scope.launch { listState.animateScrollToItem(0) } }) {
                Favourites(ui, vm, favs, requesters)
            }
        }
        groups.forEach { (name,apps) ->
            item(key="group-$name") {
                Column {
                    SectionLabel(name,Modifier.padding(horizontal=SideMargin))
                    LazyRow(contentPadding=PaddingValues(horizontal=SideMargin,vertical=16.dp),
                        horizontalArrangement=Arrangement.spacedBy(design.spacing.dp)) {
                        items(apps,key={it.pkg}) { app ->
                            AppBannerTile(app=app, modifier=Modifier.width(144.dp), onClick={ vm.launchApp(app.pkg) },
                                onLongClick={vm.openOverlay(Overlay.AppMenu(app.pkg))},focusRequester=null)
                        }
                    }
                }
            }
        }
        items(ui.rows, key = { it.spec.key }) { row -> ProgramRow(row, ui, vm) { restore = it } }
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
        if (vm.access.preview) Txt("CALM LAB",size=14.sp,color=p.accent,weight=FontWeight.Bold)
        else Txt(date, size = 13.sp, color = p.muted)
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
        // Another app is playing in the background: say so, and offer to jump to it.
        if (ui.playing) {
            val pkg = ui.playingApp
            val label = pkg?.let { ui.appsByPkg[it]?.label }
            if (pkg != null && label != null) {
                PillButton("♪ Playing in ${label}", onClick = { vm.launchApp(pkg) })
            } else {
                PillButton("♪ Playing in the background", onClick = { vm.openAllApps(pickFavourites = false) })
            }
            Spacer(Modifier.width(10.dp))
        }
        if (ui.pro) {
            PillButton("Profiles",{vm.show(Screen.PROFILES)})
            Spacer(Modifier.width(10.dp))
        }
        PillButton("Search", onClick = { vm.openSearch() })
        Spacer(Modifier.width(10.dp))
        PillButton("Rows", onClick = { vm.show(Screen.ROWS) })
        Spacer(Modifier.width(10.dp))
        PillButton("Themes", onClick = { vm.show(Screen.THEMES) }, icon = { PaletteIcon(it, 15.dp) })
        Spacer(Modifier.width(10.dp))
        PillButton("Settings", onClick = { vm.show(Screen.SETTINGS) }, icon = { GearIcon(it, 15.dp) })
    }
}

fun tileKey(area: Area, pkg: String) = "${area.name}:$pkg"

const val ALL_APPS_KEY = "all-apps"

/** Row 1: only the apps you picked, in your order, then All apps. */
@Composable
private fun Favourites(
    ui: UiState,
    vm: LauncherViewModel,
    favs: List<AppInfo>,
    requesters: MutableMap<String, FocusRequester>,
) {
    val d = LocalDims.current
    fun isMoving(pkg: String) = ui.moving?.let { it.area == Area.FAVOURITES && it.pkg == pkg } == true
    fun req(key: String) = requesters.getOrPut(key) { FocusRequester() }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(
            if (favs.isEmpty()) "Favourites · choose yours in All apps" else "Favourites",
            Modifier.padding(horizontal = SideMargin),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = SideMargin, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(favs, key = { it.pkg }) { app ->
                val moving = isMoving(app.pkg)
                AppBannerTile(
                    app = app,
                    modifier = Modifier.width(d.favW).moveKeys(moving, vm::moveBy, vm::endMove),
                    onClick = { vm.launchApp(app.pkg) },
                    onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.FAVOURITES)) },
                    focusRequester = req(tileKey(Area.FAVOURITES, app.pkg)),
                    moving = moving,
                )
            }
            item(key = ALL_APPS_KEY) {
                val p = LocalPalette.current
                FocusCard(
                    onClick = { vm.openAllApps(pickFavourites = favs.isEmpty()) },
                    modifier = Modifier.size(d.favW, d.favW * 9f / 16f),
                    shape = RoundedCornerShape(10.dp),
                    focusRequester = req(ALL_APPS_KEY),
                ) { _ ->
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        if (favs.isEmpty()) PlusIcon(p.text, 22.dp) else GridIcon(p.text, 20.dp)
                        Txt(if (favs.isEmpty()) "Choose favourites" else "All apps", size = 13.sp, weight = FontWeight.Medium)
                    }
                }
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
private fun ProgramRow(row: RowContent, ui: UiState, vm: LauncherViewModel, rememberFocus: (FocusRequester) -> Unit) {
    val p = LocalPalette.current
    val isYouTube = row.spec.pkg in Packages.YOUTUBE_SOURCES
    val source = when {
        row.spec.kind == RowSpec.Kind.PLAY_NEXT -> null
        row.spec.kind == RowSpec.Kind.WATCH_LATER -> null
        row.spec.kind == RowSpec.Kind.KODI -> if (row.combined) null else "Kodi"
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
                    when {
                        row.combined -> "Nothing to resume. Check Kodi and TV row access in settings."
                        row.spec.kind == RowSpec.Kind.WATCH_LATER -> "Nothing saved yet. Hold OK on a video and choose Watch later."
                        row.spec.kind == RowSpec.Kind.KODI -> "Nothing in progress, or Kodi can't be reached. See Settings → Kodi."
                        isYouTube -> "Waiting for this row's videos."
                        else -> "This row is empty right now."
                    },
                    size = 13.sp,
                    color = p.muted,
                )
                if (isYouTube) PillButton("Ask again", onClick = { vm.nudgeRow(row.spec.pkg) })
                PillButton("Why is it empty?", onClick = { vm.openDiagnostics() })
                PillButton("Remove row", onClick = { vm.removeRow(row.spec.key) })
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = SideMargin, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(LocalPersonal.current.spacing.dp),
            ) {
                items(row.programs) { program ->
                    val handle = remember { FocusRequester() }
                    ProgramCard(
                        program, handle,
                        source = if (row.combined) ui.appsByPkg[program.pkg] else null,
                        onClick = { vm.openProgram(program) },
                        onLongClick = { rememberFocus(handle); vm.openOverlay(Overlay.RowMenu(row.spec.key, program)) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProgramCard(program: Program, handle: FocusRequester, source: app.calmtv.launcher.data.AppInfo?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val d = LocalDims.current
    val p = LocalPalette.current
    val design = LocalPersonal.current
    val width = (if (program.wide) d.cardW else d.cardH) * (design.scale / 100f)
    val height = (if (program.wide) d.cardH else d.cardH * 1.5f) * (design.scale / 100f)
    var focused by remember { mutableStateOf(false) }
    // When focused, scroll so the whole card is visible: picture, title and info line, not just the picture.
    val wholeCard = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        if (focused) {
            delay(30) // after the list's own scroll to the picture
            wholeCard.bringIntoView()
        }
    }
    // Room between card and text so the focus ring never covers the title.
    Column(
        Modifier.width(width).bringIntoViewRequester(wholeCard),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FocusCard(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.size(width, height),
            focusRequester = handle,
            shape = RoundedCornerShape(design.radius.dp),
            background = p.surface2,
            onFocusChange = { focused = it },
        ) { _ ->
            AsyncImage(
                model = program.imageUri,
                contentDescription = program.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            // Unfocused cards are slightly dimmed (not blurred, so text on thumbnails stays readable);
            // the focused card shows at full brightness.
            if (!focused) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (p.isLight) 0.12f else 0.22f)))
            }
            source?.let {
                Box(Modifier.align(Alignment.TopStart).padding(6.dp)
                    .background(Color(0xD9000000), RoundedCornerShape(6.dp)).padding(4.dp)) {
                    AppMark(it.label, it.icon, 22.dp)
                }
            }
            // Runtime in the corner, like YouTube ("12:34", "1:02:45").
            formatRuntime(program.durationMs)?.let { runtime ->
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 8.dp)
                        .background(Color(0xD9000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Txt(runtime, size = 11.sp, weight = FontWeight.SemiBold, color = Color.White)
                }
            }
            if (program.durationMs > 0 && program.positionMs > 0) {
                val frac = (program.positionMs.toFloat() / program.durationMs).coerceIn(0f, 1f)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x40FFFFFF)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(3.dp).background(p.accent))
            }
        }
        Spacer(Modifier.height(RingWidth + RingGap + 2.dp))
        // The focused card's title scrolls so the whole subject can be read.
        Txt(
            program.title,
            Modifier.fillMaxWidth().then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
            size = 12.sp,
            weight = FontWeight.Medium,
        )
        // Posting time first so it's always visible, then the channel.
        val meta = listOfNotNull(program.postedAgo, program.channel).joinToString(" · ")
        if (meta.isNotEmpty()) {
            Txt(
                meta,
                Modifier.fillMaxWidth().then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
                size = 11.sp,
                color = p.muted,
            )
        }
    }
}

/** "12:34" or "1:02:45"; null when the app gave no length. */
private fun formatRuntime(ms: Long): String? {
    if (ms < 1000) return null
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
