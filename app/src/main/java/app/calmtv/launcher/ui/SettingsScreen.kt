package app.calmtv.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.CardSize
import app.calmtv.launcher.data.UpdateState
import app.calmtv.launcher.data.ThemeId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable
fun SettingsScreen(
    ui: UiState,
    vm: LauncherViewModel,
    makeDefault: () -> Unit,
    openAccessibilitySettings: () -> Unit,
    promptText: TextPrompt,
    activateAmbient: () -> Unit,
) {
    val p = LocalPalette.current
    val s = ui.settings
    var page by remember { mutableStateOf("General") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { first.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Settings", size = 24.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                PillButton("Row diagnostics", onClick = { vm.openDiagnostics() }, focusRequester = first)
                Spacer(Modifier.width(10.dp))
                PillButton("Android settings", onClick = { vm.openAndroidSettings() }, icon = { GearIcon(it, 15.dp) })
            }
        }

        item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            PillButton(if(ui.pro) "Premium Studio" else "Premium",{ vm.show(app.calmtv.launcher.Screen.STUDIO) })
            if(ui.pro) PillButton("Profiles · "+s.profile,{vm.show(app.calmtv.launcher.Screen.PROFILES)})
            Txt("Calm "+ui.versionName,Modifier.align(Alignment.CenterVertically),size=12.sp)
        } }
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                listOf("General","Home & backup","Media","Device").forEach { label ->
                    PillButton(label,{ page=label },selected=label==page)
                }
            }
        }
        when(page) {
        "General" ->

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow("Clock", listOf("12-hour", "24-hour"), if (s.clock24) 1 else 0) { vm.setClock24(it == 1) }
                SettingRow("Favourites size", CardSize.entries.map { it.label }, s.cardSize.ordinal) {
                    vm.setCardSize(CardSize.entries[it])
                }
                SettingRow("Animations", listOf("Off", "Subtle"), if (s.animations) 1 else 0) { vm.setAnimations(it == 1) }
                SettingRow(
                    "Open YouTube videos in",
                    listOf("YouTube", "TizenTube"),
                    if (s.openInTizenTube) 1 else 0,
                    note = if (!ui.tizenTubeInstalled) "TizenTube is not installed, so YouTube is used." else null,
                ) { vm.setOpenInTizenTube(it == 1) }
            }
        }

        "Media" -> {
            item { RowsSection(ui, vm) }
            item { KodiSection(ui, vm, promptText) }
        }
        "Device" -> {
            if (vm.access.preview) item {
                Txt("Calm Lab runs as a TV app. Home opens your usual launcher. Return through Apps. For TV rows, grant access in Row diagnostics.",
                    size=14.sp,maxLines=4)
            } else item { DefaultLauncherSection(ui, vm, makeDefault, openAccessibilitySettings) }
            if (app.calmtv.launcher.BuildConfig.CHANNEL == "direct") item { UpdatesSection(ui, vm) }
        }
        else -> homeSettings(ui, vm, activateAmbient)
        }
    }
}

@Composable
private fun DefaultLauncherSection(
    ui: UiState,
    vm: LauncherViewModel,
    makeDefault: () -> Unit,
    openAccessibilitySettings: () -> Unit,
) {
    val p = LocalPalette.current
    val status = when {
        ui.isDefaultHome -> "Calm Launcher is your default home screen."
        ui.homeOverrideOn && ui.competingHomeButtons.isEmpty() -> "The Home button opens Calm Launcher."
        ui.otherDefaultHome != null -> "${ui.otherDefaultHome.second} is still the default home app."
        else -> "The Home button doesn't open Calm Launcher yet."
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Default launcher")
        Txt(
            status,
            size = 14.sp,
            weight = FontWeight.SemiBold,
            color = if (ui.isDefaultHome || (ui.homeOverrideOn && ui.competingHomeButtons.isEmpty())) p.accent else p.text,
        )
        if (ui.competingHomeButtons.isNotEmpty()) {
            Txt(
                "${ui.competingHomeButtons.joinToString()} also catches the Home button and gets it first. " +
                    "Turn its Home button option off (in its own settings, or under Accessibility).",
                size = 13.sp,
                color = p.text,
                maxLines = 3,
            )
        }
        ui.otherDefaultHome?.let { (pkg, name) ->
            Row(
                Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(12.dp))
                    .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Txt("Release $name as home app", size = 14.sp, weight = FontWeight.Medium)
                    Txt(
                        "Opens $name's app info: choose Clear defaults. Then press Home and pick Calm Launcher → Always.",
                        size = 12.sp,
                        color = p.muted,
                        maxLines = 3,
                    )
                }
                PillButton("Open $name info", onClick = { vm.openAppInfo(pkg) })
            }
        }
        Row(
            Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(12.dp))
                .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Txt("Make default home app", size = 14.sp, weight = FontWeight.Medium)
                Txt(
                    ui.defaultLauncherNote ?: "Uses Android's own setting, where this TV has one.",
                    size = 12.sp,
                    color = p.muted,
                    maxLines = 3,
                )
            }
            if (ui.isDefaultHome) Txt("Done ✓", size = 13.sp, color = p.accent)
            else PillButton("Make default", onClick = makeDefault, selected = true)
        }
        if (app.calmtv.launcher.BuildConfig.CHANNEL == "direct") Row(
            Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(12.dp)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Txt("Home button opens Calm Launcher (Shield)", size = 14.sp, weight = FontWeight.Medium)
                Txt(
                    if (ui.homeOverrideOn) "On. Also brings Calm Launcher back if another home screen opens by itself (e.g. after an update)."
                    else "No computer needed: in Accessibility, open \"Calm Launcher · Home button\" and turn it on.",
                    size = 12.sp,
                    color = p.muted,
                    maxLines = 3,
                )
            }
            PillButton(if (ui.homeOverrideOn) "Settings" else "Turn on", onClick = openAccessibilitySettings, selected = !ui.homeOverrideOn)
        }
    }
}

@Composable
private fun UpdatesSection(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val u = ui.update
    val status = when (u) {
        UpdateState.Idle -> "Checks automatically twice a day."
        UpdateState.Checking -> "Checking GitHub…"
        UpdateState.UpToDate -> "You have the latest version."
        is UpdateState.Available -> "Version ${u.info.versionName} is available."
        is UpdateState.NeedsPermission -> "Allow Calm Launcher to install apps (Install unknown apps), then come back."
        is UpdateState.Downloading -> "Downloading ${u.info.versionName}… ${u.percent}%"
        UpdateState.Installing -> "Opening Android's installer…"
        is UpdateState.Failed -> u.message
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Updates", Modifier.padding(top = 8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .background(p.surface, RoundedCornerShape(12.dp))
                .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Txt("Calm Launcher ${ui.versionName}", size = 14.sp, weight = FontWeight.Medium)
                Txt(status, size = 12.sp, color = p.muted, maxLines = 3)
            }
            // Always the same button (only its label changes), so focus stays here while it works.
            val (label, action) = when (u) {
                is UpdateState.Available -> "Install ${u.info.versionName}" to { vm.installUpdate() }
                is UpdateState.NeedsPermission -> "Open setting" to { vm.installUpdate() }
                UpdateState.Checking -> "Checking…" to {}
                is UpdateState.Downloading -> "${u.percent}%" to {}
                UpdateState.Installing -> "Installing…" to {}
                else -> "Check for updates" to { vm.checkForUpdate() }
            }
            PillButton(
                label,
                onClick = action,
                selected = u is UpdateState.Available || u is UpdateState.NeedsPermission,
                modifier = Modifier.widthIn(min = 150.dp),
            )
        }
    }
}

@Composable
fun ThemesScreen(ui: UiState, vm: LauncherViewModel, night: Boolean) {
    val s = ui.settings
    val p = LocalPalette.current
    var evening by remember(s.autoTheme) { mutableStateOf(night) }
    val choice = if (evening) s.nightTheme else s.theme
    val first = remember { FocusRequester() }
    val initial = remember { choice }
    val gallery = rememberLazyListState()
    var scheduleFocused by remember { mutableStateOf(false) }
    var timeFocused by remember { mutableStateOf(false) }
    LaunchedEffect(scheduleFocused, timeFocused, s.autoTheme) {
        if (scheduleFocused || timeFocused) {
            // Let the time selector finish expanding before aligning the final item.
            androidx.compose.runtime.withFrameNanos { }
            gallery.scrollToItem((gallery.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { first.requestFocus() }
    }
    LazyColumn(
        state = gallery,
        modifier = Modifier.fillMaxSize().padding(bottom = 32.dp),
        contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = TopMargin, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt("Themes", size = 24.sp, weight = FontWeight.SemiBold)
                if (s.autoTheme) {
                    Segmented(listOf("Day", "Evening"), if (evening) 1 else 0) { evening = it == 1 }
                }
                Spacer(Modifier.weight(1f))
                Txt("Active · " + (if (night) s.nightTheme else s.theme).label, size = 13.sp, color = p.text)
                PillButton("Done", onClick = { vm.goHome() })
            }
        }
        ThemeId.entries.chunked(4).forEachIndexed { index, themes ->
            item(key = "themes-$index") {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    themes.forEach { theme ->
                        ThemeCard(
                            theme = theme,
                            selected = choice == theme,
                            onClick = { if (evening) vm.setNightTheme(theme) else vm.setTheme(theme) },
                            modifier = Modifier.weight(1f),
                            focusRequester = if (initial == theme) first else null,
                            accentIndex = s.accent,
                        )
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Accent")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccentChoices.forEachIndexed { i, (name, color) ->
                        val swatch = color ?: palette(choice, 0).accent
                        FocusCard(
                            onClick = { vm.setAccent(i) },
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            background = swatch,
                            focusScale = 1.15f,
                        ) { _ ->
                            if (s.accent == i) {
                                Box(
                                    Modifier.align(Alignment.Center).size(10.dp).clip(CircleShape)
                                        .background(if (swatch.luminance() > 0.18f) Color(0xFF10181C) else Color.White),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Txt(AccentChoices.getOrNull(s.accent)?.first ?: "", size = 12.sp, color = p.muted)
                }
            }
        }

        item(key = "schedule") {
            Column(Modifier.onFocusChanged { scheduleFocused = it.hasFocus }.focusGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Day & night")
                SettingRow("Switch theme by time of day", listOf("Off", "On"), if (s.autoTheme) 1 else 0,
                    note = "Evening ends at 07:00.") { vm.setAutoTheme(it == 1) }
                if (s.autoTheme) {
                    val hours = (18..22).toList()
                    Column(Modifier.fillMaxWidth().onFocusChanged { timeFocused = it.hasFocus }.focusGroup()
                        .background(p.surface, RoundedCornerShape(12.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt("Evening starts", size = 14.sp, weight = FontWeight.Medium)
                        Segmented(hours.map { "%02d:00".format(it) }, hours.indexOf(s.nightStartHour).coerceAtLeast(0)) {
                            vm.setNightStartHour(hours[it])
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    theme: ThemeId,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    focusRequester: FocusRequester?,
    accentIndex: Int,
) {
    val p = LocalPalette.current
    val t = palette(theme, accentIndex)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(66.dp),
            shape = RoundedCornerShape(12.dp),
            background = t.bg,
            focusRequester = focusRequester,
            focusScale = 1.05f,
        ) { _ ->
            Column(Modifier.fillMaxSize().then(if (t.glow.isEmpty()) Modifier else Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(t.glow))).padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(t.text))
                Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface2))
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface2))
                    Box(Modifier.weight(0.8f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface))
                }
                Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { idx ->
                        Box(
                            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp))
                                .background(if (idx == 0) t.accent else t.surface),
                        )
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(12.dp).clip(CircleShape).background(t.accent),
                )
            }
        }
        Txt(if (selected) "✓ " + theme.label else theme.label, size = 14.sp, weight = FontWeight.SemiBold)
        Txt(theme.description, size = 11.sp, color = p.muted)
    }
}

@Composable
private fun SettingRow(
    label: String,
    options: List<String>,
    selected: Int,
    note: String? = null,
    onSelect: (Int) -> Unit,
) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(p.surface, RoundedCornerShape(12.dp))
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).widthIn(min = 120.dp)) {
            Txt(label, size = 14.sp, weight = FontWeight.Medium)
            if (note != null) Txt(note, size = 11.sp, color = p.muted)
        }
        Segmented(options, selected, onSelect)
    }
}

@Composable
private fun RowsSection(ui: UiState, vm: LauncherViewModel) {
    val s = ui.settings
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("YouTube rows", Modifier.padding(top = 8.dp))
        SettingRow("Hide Shorts", listOf("Off", "On"), if (s.hideShorts) 1 else 0, note = "Videos of a minute or less, or tagged #shorts") {
            vm.setHideShorts(it == 1)
        }
        SettingRow(
            "Hide opened videos",
            listOf("Off", "On"),
            if (s.hideWatched) 1 else 0,
            note = "Videos you opened from Calm Launcher · ${s.watched.size} remembered",
        ) { vm.setHideWatched(it == 1) }
        if (s.watched.isNotEmpty()) {
            PillButton("Clear local viewing history (${s.watched.size})", onClick = { vm.clearWatched() })
        }
        if (s.hiddenChannels.isEmpty()) {
            Txt(
                "Hidden channels: none. Hold OK on a video and choose \"Don't show …\" to hide a channel.",
                size = 12.sp,
                color = p.muted,
                maxLines = 2,
            )
        } else {
            Txt("Hidden channels · press one to show it again", size = 12.sp, color = p.muted)
            s.hiddenChannels.sorted().chunked(3).forEach { rowNames ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    rowNames.forEach { name -> PillButton("Show $name", onClick = { vm.showChannel(name) }) }
                }
            }
        }
    }
}

@Composable
private fun KodiSection(ui: UiState, vm: LauncherViewModel, promptText: TextPrompt) {
    val s = ui.settings
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Kodi · continue watching", Modifier.padding(top = 8.dp))
        Txt(
            "In Kodi: Settings → Services → Control → turn on \"Allow remote control via HTTP\" and set a password. " +
                "Enter the same user name and password here.",
            size = 12.sp,
            color = p.muted,
            maxLines = 3,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Address: ${s.kodiHost}", onClick = {
                promptText("Kodi address", s.kodiHost, TextKind.TEXT) { vm.setKodi(it, s.kodiPort, s.kodiUser, s.kodiPassword) }
            })
            PillButton("Port: ${s.kodiPort}", onClick = {
                promptText("Kodi port", s.kodiPort.toString(), TextKind.NUMBER) {
                    vm.setKodi(s.kodiHost, it.toIntOrNull() ?: s.kodiPort, s.kodiUser, s.kodiPassword)
                }
            })
            PillButton("User: ${s.kodiUser.ifBlank { "none" }}", onClick = {
                promptText("Kodi user name", s.kodiUser, TextKind.TEXT) { vm.setKodi(s.kodiHost, s.kodiPort, it, s.kodiPassword) }
            })
            PillButton(if (s.kodiPassword.isEmpty()) "Password: not set" else "Password: ••••", onClick = {
                promptText("Kodi password", s.kodiPassword, TextKind.PASSWORD) { vm.setKodi(s.kodiHost, s.kodiPort, s.kodiUser, it) }
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Test connection", onClick = { vm.testKodi() })
            when (val st = ui.kodiStatus) {
                null -> Unit
                "" -> Txt("Connected ✓", size = 13.sp, weight = FontWeight.SemiBold, color = p.accent)
                else -> Txt(st, size = 12.sp, color = p.text, maxLines = 2)
            }
        }
    }
}

private fun LazyListScope.homeSettings(ui: UiState, vm: LauncherViewModel, activateAmbient: () -> Unit) {
    val s = ui.settings
    item { SectionLabel("Home screen") }
    item {
        val times = listOf(0,2,5,10)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingRow("Ambient clock", listOf("Off","2m","5m","10m"), times.indexOf(s.idleMinutes),
                "Press any arrow to wake") { vm.setAmbient(times[it]) }
            PillButton("Activate now", onClick = activateAmbient)
        }
    }
    item {
        SettingRow("Performance mode", listOf("Off","On"), if (s.economy) 1 else 0,
            "Less artwork memory, fewer refreshes, reduced motion") { vm.setEconomy(it == 1) }
    }
    item { SettingsTools(ui, vm) }
}

@Composable
private fun SettingsTools(ui: UiState, vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun message(text: String) = android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_LONG).show()
    fun write(uri: android.net.Uri?, data: String) {
        if (uri == null) return
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(data) } }.isSuccess
            }
            message(if (ok) "Saved" else "Could not write file")
        }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { write(it, vm.exportSettings()) }
    val log = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { write(it, vm.report()) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    checkNotNull(ctx.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val result = StringBuilder()
                        val buffer = CharArray(4096)
                        while (true) {
                            val n = reader.read(buffer)
                            if (n < 0) break
                            require(result.length + n <= 524288)
                            result.append(buffer, 0, n)
                        }
                        result.toString()
                    }
                }.getOrNull()
            }
            if (raw == null) message("Cannot read backup")
            else android.app.AlertDialog.Builder(ctx).setMessage("Replace layout, favourites and filters with this backup?")
                .setNegativeButton("Cancel", null).setPositiveButton("Restore") { _, _ ->
                    runCatching { vm.restoreSettings(raw) }.onSuccess { message("Restored") }
                        .onFailure { message("Invalid Calm backup") }
                }.show()
        }
    }
    fun pick(action: () -> Unit) {
        runCatching(action).onFailure { message("Install a system document picker to use files on this TV") }
    }
    LaunchedEffect(Unit) { vm.measureCache() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Settings backup")
        Txt("Layout, favourites and filters only. Kodi access, history and saved videos stay on this TV.", size = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Export", onClick = { pick { backup.launch("Calm.json") } })
            PillButton("Restore", onClick = { pick { restore.launch(arrayOf("application/json","text/plain")) } })
        }
        SectionLabel("Diagnostics")
        val last = if (ui.refreshed == 0L) "Never" else java.text.DateFormat.getDateTimeInstance().format(java.util.Date(ui.refreshed))
        Txt("Kodi · " + ui.kodiHealth, size = 13.sp)
        Txt("TV access · " + (if (ui.hasTvPermission) "Granted" else "Unavailable") +
            "    Cache · " + android.text.format.Formatter.formatFileSize(ctx,ui.cacheBytes), size = 13.sp)
        Txt("Rows refreshed · " + last, size = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Refresh", onClick = { vm.refreshRows(); vm.measureCache() })
            PillButton("Sources", onClick = { vm.openDiagnostics() })
            PillButton("Export report", onClick = { pick { log.launch("Calm-report.txt") } })
        }
    }
}

@Composable
fun RowsScreen(ui: UiState, vm: LauncherViewModel) {
    val s = ui.settings
    val p = LocalPalette.current
    val first = remember { FocusRequester() }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(ui.overlay) {
        if (ui.overlay == null) {
            state.scrollToItem(0)
            delay(60)
            runCatching { first.requestFocus() }
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Rows", size = 24.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                PillButton("Add more rows", onClick = { vm.openOverlay(app.calmtv.launcher.Overlay.AddRow) },
                    focusRequester = first)
                Spacer(Modifier.width(12.dp))
                PillButton("Done", onClick = { vm.goHome() })
            }
        }
        item {
            SettingRow("Combine Continue watching", listOf("Off","On"), if (s.unified) 1 else 0,
                "Adds Kodi and Play Next. Keep both enabled to combine them.") { vm.combine(it == 1) }
        }
        item { SectionLabel("Home screen order") }
        if (s.rows.isEmpty()) {
            item { Txt("Select Add more rows to put videos below your favourites.", size = 14.sp, color = p.muted) }
        }
        s.rows.forEachIndexed { index, row ->
            item(key = row.key) {
                Row(Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(12.dp)).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(row.title, size = 15.sp, weight = FontWeight.Medium)
                        ui.appsByPkg[row.pkg]?.let { Txt(it.label, size = 12.sp, color = p.muted) }
                    }
                    if (index > 0) PillButton("Up", onClick = { vm.moveRow(row.key, -1) })
                    if (index < s.rows.lastIndex) PillButton("Down", onClick = { vm.moveRow(row.key, 1) })
                    PillButton("Remove", onClick = {
                        vm.removeRow(row.key)
                    })
                }
            }
        }
        item(key = "more-rows") {
            PillButton("+ Add more rows", onClick = { vm.openOverlay(app.calmtv.launcher.Overlay.AddRow) })
        }
    }
}
