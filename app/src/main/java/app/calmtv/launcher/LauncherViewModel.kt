package app.calmtv.launcher

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.calmtv.launcher.data.AppInfo
import app.calmtv.launcher.data.AppRepository
import app.calmtv.launcher.data.CardSize
import app.calmtv.launcher.data.ChannelInfo
import app.calmtv.launcher.data.Diagnostics
import app.calmtv.launcher.data.Packages
import app.calmtv.launcher.data.PrefsStore
import app.calmtv.launcher.data.Program
import app.calmtv.launcher.data.RowSpec
import app.calmtv.launcher.data.SavedVideo
import app.calmtv.launcher.data.Settings
import app.calmtv.launcher.data.kodiConfig
import app.calmtv.launcher.data.Starter
import app.calmtv.launcher.data.ThemeId
import app.calmtv.launcher.data.TvRowsRepository
import app.calmtv.launcher.data.InstallEvents
import app.calmtv.launcher.data.KodiAuth
import app.calmtv.launcher.data.KodiClient
import app.calmtv.launcher.data.UpdateInfo
import app.calmtv.launcher.data.UpdateState
import app.calmtv.launcher.data.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Screen { HOME, APPS, SETTINGS, DIAGNOSTICS }

/** Where an app tile lives on the home screen; used for menus and for move mode. */
enum class Area { FAVOURITES, APPS }

/** An app being rearranged with the D-pad. */
data class Moving(val pkg: String, val area: Area)

sealed interface Overlay {
    data object AddRow : Overlay
    data class AppMenu(val pkg: String, val area: Area = Area.APPS) : Overlay
    data class RowMenu(val rowKey: String, val program: Program?) : Overlay
}

data class RowContent(val spec: RowSpec, val programs: List<Program>, val loaded: Boolean, val combined: Boolean = false)

data class UiState(
    val screen: Screen = Screen.HOME,
    val overlay: Overlay? = null,
    val apps: List<AppInfo> = emptyList(),
    val settings: Settings = Settings(),
    val rows: List<RowContent> = emptyList(),
    val available: List<ChannelInfo> = emptyList(),
    val hasTvPermission: Boolean = false,
    val showHidden: Boolean = false,
    val tizenTubeInstalled: Boolean = false,
    val youtubeInstalled: Boolean = false,
    val diagnostics: Diagnostics? = null,
    val moving: Moving? = null,
    /** All apps screen: OK ticks favourites on/off instead of opening apps. */
    val pickFavourites: Boolean = false,
    /** Calm Launcher is the system's default home app. */
    val isDefaultHome: Boolean = false,
    /** The Home button takeover (accessibility service) is switched on. */
    val homeOverrideOn: Boolean = false,
    val defaultLauncherNote: String? = null,
    /** The app Android currently opens for Home, when it isn't Calm Launcher (e.g. Projectivy). */
    val otherDefaultHome: Pair<String, String>? = null,
    /** Other launchers whose Home-button accessibility option is on and would catch the key first. */
    val competingHomeButtons: List<String> = emptyList(),
    /** Result of "Test connection" for Kodi: null = not tested, "" = works, else the problem. */
    val refreshed: Long = 0,
    val kodiHealth: String = "Idle",
    val cacheBytes: Long = 0,
    val kodiStatus: String? = null,
    val update: UpdateState = UpdateState.Idle,
    val versionName: String = "",
    /** Wall-clock time of the last request to YouTube to publish its rows (0 = never). */
    val lastNudgeAt: Long = 0L,
    /** Bumped to ask the home screen to put focus back on its first item. */
    val focusHomeToken: Int = 0,
) {
    val appsByPkg: Map<String, AppInfo> by lazy { apps.associateBy { it.pkg } }

    /** Every app that isn't hidden, in the user's order (unlisted apps follow A–Z). */
    val orderedApps: List<AppInfo> by lazy { orderApps(apps, settings) }
}

fun orderApps(apps: List<AppInfo>, s: Settings): List<AppInfo> {
    val visible = apps.filter { it.pkg !in s.hidden }
    val rank = s.appOrder.withIndex().associate { (i, pkg) -> pkg to i }
    return visible.sortedWith(compareBy<AppInfo>({ rank[it.pkg] ?: Int.MAX_VALUE }, { it.label.lowercase() }))
}

/** Columns of the Apps grid on the home screen; moving up/down jumps by this many places. */
const val APP_COLUMNS = 6

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = PrefsStore(app)
    private val appsRepo = AppRepository(app)
    private val tv = TvRowsRepository(app)
    private val starter = Starter(app, appsRepo)
    private val updater = Updater(app)
    private val kodi = KodiClient(app)
    private var updateJob: Job? = null

    private val _ui = MutableStateFlow(UiState(settings = prefs.settings.value))
    val ui: StateFlow<UiState> = _ui

    private var lastNudge = 0L
    private var rowsJob: Job? = null

    init {
        viewModelScope.launch {
            prefs.settings.collect { s ->
                KodiAuth.config = s.kodiConfig()
                _ui.update { it.copy(settings = s) }
            }
        }
        // Reload row contents whenever the list of added rows changes.
        viewModelScope.launch {
            prefs.settings
                .map { listOf(it.rows, it.limits, it.unified, it.watchLater, it.hideShorts, it.hideWatched, it.watched, it.hiddenChannels, it.kodiConfig()) }
                .distinctUntilChanged()
                .collect { refreshRows() }
        }
        // Reload when any app updates its rows (debounced).
        viewModelScope.launch {
            tv.changes().collectLatest {
                delay(if (prefs.settings.value.economy) 5000L else 800L)
                refreshRows()
                if (_ui.value.overlay == Overlay.AddRow) refreshAvailable()
            }
        }
        // Keep YouTube's row fresh while the launcher is alive.
        viewModelScope.launch {
            while (true) {
                nudgeYouTube(force = true)
                delay((if (prefs.settings.value.economy) 12 else 3) * 3600000L)
            }
        }
        reloadApps()

        _ui.update { it.copy(versionName = runCatching { updater.currentVersionName() }.getOrDefault("?")) }
        // Look for a new version shortly after start, then twice a day.
        viewModelScope.launch {
            delay(15_000)
            while (true) {
                checkForUpdate(manual = false)
                delay(12 * 60 * 60 * 1000L)
            }
        }
        viewModelScope.launch {
            InstallEvents.failure.collect { msg ->
                if (msg != null) _ui.update { it.copy(update = UpdateState.Failed(msg)) }
            }
        }
    }

    // ---- default launcher -------------------------------------------------------------------

    fun refreshLauncherStatus() {
        val ctx = getApplication<Application>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pm = ctx.packageManager
        val defaultPkg = runCatching {
            pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        // "android" means Android would ask which home app to use: there's no default yet.
        val homeApps = runCatching { pm.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet() }
            .getOrDefault(emptySet())
        fun label(pkg: String) = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        val other = defaultPkg
            ?.takeIf { it != ctx.packageName && it != "android" && it in homeApps }
            ?.let { it to label(it) }
        val enabledServices = android.provider.Settings.Secure.getString(
            ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        val competing = enabledServices.split(':')
            .mapNotNull { it.substringBefore('/').takeIf(String::isNotBlank) }
            .filter { it != ctx.packageName && it in homeApps }
            .distinct()
            .map { label(it) }
        _ui.update {
            it.copy(
                isDefaultHome = defaultPkg == ctx.packageName,
                homeOverrideOn = HomeOverrideService.isEnabled(ctx),
                otherDefaultHome = other,
                competingHomeButtons = competing,
            )
        }
    }

    /** Called after Android's "default home app" request or screen closes. */
    fun onDefaultRequestFinished(launched: Boolean) {
        refreshLauncherStatus()
        val note = when {
            _ui.value.isDefaultHome -> null
            !launched -> "This TV has no setting for the default home app. Use the Home button option below."
            else -> "Android didn't switch the home app. On the Shield, use the Home button option below."
        }
        _ui.update { it.copy(defaultLauncherNote = note) }
    }

    // ---- self-update ----------------------------------------------------------------------

    fun checkForUpdate(manual: Boolean = true) {
        val busy = _ui.value.update
        if (busy is UpdateState.Downloading || busy == UpdateState.Installing || updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            if (manual) _ui.update { it.copy(update = UpdateState.Checking) }
            val result = runCatching { updater.latest() }
            val next = result.fold(
                onSuccess = { info ->
                    if (info != null && info.versionCode > updater.currentVersionCode()) UpdateState.Available(info)
                    else UpdateState.UpToDate
                },
                onFailure = { e -> if (manual) UpdateState.Failed("Couldn't check: ${e.message}") else _ui.value.update },
            )
            // A silent background check never replaces a visible result with "up to date".
            if (manual || next is UpdateState.Available) _ui.update { it.copy(update = next) }
        }
    }

    fun installUpdate() {
        val info = when (val s = _ui.value.update) {
            is UpdateState.Available -> s.info
            is UpdateState.NeedsPermission -> s.info
            else -> return
        }
        if (!updater.canInstall()) {
            _ui.update { it.copy(update = UpdateState.NeedsPermission(info)) }
            updater.openInstallPermissionSettings()
            return
        }
        updateJob?.cancel()
        updateJob = viewModelScope.launch { downloadAndInstall(info) }
    }

    private suspend fun downloadAndInstall(info: UpdateInfo) {
        _ui.update { it.copy(update = UpdateState.Downloading(info, 0)) }
        runCatching {
            val apk = updater.download(info) { pct ->
                _ui.update { it.copy(update = UpdateState.Downloading(info, pct)) }
            }
            _ui.update { it.copy(update = UpdateState.Installing) }
            updater.install(apk)
        }.onFailure { e ->
            _ui.update { it.copy(update = UpdateState.Failed(e.message ?: e.javaClass.simpleName)) }
        }
    }

    // ---- apps ------------------------------------------------------------------------------

    fun reloadApps() {
        viewModelScope.launch {
            val apps = appsRepo.load()
            _ui.update {
                it.copy(
                    apps = apps,
                    tizenTubeInstalled = appsRepo.isInstalled(Packages.TIZENTUBE),
                    youtubeInstalled = appsRepo.isInstalled(Packages.YOUTUBE),
                )
            }
        }
    }

    fun onPackageChanged(pkg: String?) {
        reloadApps()
        if (pkg == Packages.YOUTUBE) nudgeYouTube(force = true)
    }

    fun launchApp(pkg: String) {
        starter.app(pkg)
    }

    fun openAndroidSettings() {
        starter.androidSettings()
    }

    fun openAppInfo(pkg: String) {
        closeOverlay()
        starter.appInfo(pkg)
    }

    fun toggleFavourite(pkg: String) = prefs.update { s ->
        if (pkg in s.favourites) s.copy(favourites = s.favourites - pkg)
        else s.copy(favourites = s.favourites + pkg)
    }

    fun moveFavourite(pkg: String, delta: Int) = prefs.update { s ->
        val list = s.favourites.toMutableList()
        val i = list.indexOf(pkg)
        val j = i + delta
        if (i < 0 || j !in list.indices) return@update s
        list.removeAt(i)
        list.add(j, pkg)
        s.copy(favourites = list)
    }

    fun toggleHidden(pkg: String) = prefs.update { s ->
        if (pkg in s.hidden) s.copy(hidden = s.hidden - pkg)
        else s.copy(hidden = s.hidden + pkg, favourites = s.favourites - pkg)
    }

    // ---- move mode ----------------------------------------------------------------------------

    fun startMove(pkg: String, area: Area) =
        _ui.update { it.copy(screen = Screen.HOME, overlay = null, moving = Moving(pkg, area)) }

    fun endMove() = _ui.update { it.copy(moving = null) }

    /** Moves the app being rearranged by [dx] places, or [dy] rows in the Apps grid. */
    fun moveBy(dx: Int, dy: Int) {
        val m = _ui.value.moving ?: return
        when (m.area) {
            Area.FAVOURITES -> moveFavourite(m.pkg, if (dx != 0) dx else dy)
            Area.APPS -> {
                val delta = dx + dy * APP_COLUMNS
                prefs.update { s ->
                    val list = orderApps(_ui.value.apps, s).map { it.pkg }.toMutableList()
                    val i = list.indexOf(m.pkg)
                    if (i < 0) return@update s
                    val j = (i + delta).coerceIn(0, list.lastIndex)
                    if (j == i) return@update s
                    list.removeAt(i)
                    list.add(j, m.pkg)
                    s.copy(appOrder = list)
                }
            }
        }
    }

    fun resetAppOrder() = prefs.update { it.copy(appOrder = emptyList()) }

    fun toggleShowHidden() = _ui.update { it.copy(showHidden = !it.showHidden) }

    // ---- rows ------------------------------------------------------------------------------

    fun onResume() {
        _ui.update { it.copy(hasTvPermission = tv.hasPermission()) }
        refreshLauncherStatus()
        // Came back from "Install unknown apps" with the permission granted: carry on with the update.
        if (_ui.value.update is UpdateState.NeedsPermission && updater.canInstall()) installUpdate()
        // Came back from the installer without installing (e.g. pressed Cancel): offer it again.
        (_ui.value.update as? UpdateState.Installing)?.let { checkForUpdate(manual = false) }
        refreshRows()
    }

    fun onPermissionResult() {
        _ui.update { it.copy(hasTvPermission = tv.hasPermission()) }
        nudgeYouTube(force = true)
        refreshAvailable()
        refreshRows()
    }

    /**
     * "Force" YouTube to present its recommendations: ask it to (re)publish its home-screen rows.
     * Rate-limited unless [force], because YouTube rebuilds the row each time it receives the request.
     */
    fun nudgeYouTube(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNudge < 10 * 60 * 1000L) return
        lastNudge = now
        tv.requestPublish(Packages.YOUTUBE)
        _ui.update { it.copy(lastNudgeAt = System.currentTimeMillis()) }
    }

    fun openDiagnostics() {
        _ui.update { it.copy(screen = Screen.DIAGNOSTICS, overlay = null) }
        refreshDiagnostics()
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            val d = tv.diagnose()
            _ui.update { it.copy(diagnostics = d, hasTvPermission = d.permission) }
        }
    }

    fun setEconomy(enabled: Boolean) {
        prefs.update { it.copy(economy = enabled) }
        (getApplication<Application>() as CalmApp).resizeCache(enabled)
    }
    fun setAmbient(minutes: Int) = prefs.update { it.copy(idleMinutes = minutes) }
    fun setLimit(key: String, n: Int) = prefs.update {
        it.copy(limits = if (n == 0) it.limits - key else it.limits + (key to n))
    }
    fun combine(enabled: Boolean) = prefs.update { s ->
        val next = RowSpec(RowSpec.Kind.PLAY_NEXT, "android", "play_next", "Play Next")
        val rows = if (enabled) (s.rows + listOf(RowSpec.KODI, next)).distinctBy { it.key } else s.rows
        s.copy(rows = rows, unified = enabled)
    }
    fun exportSettings() = prefs.exportSettings()
    fun restoreSettings(raw: String) {
        prefs.restore(raw)
        setEconomy(prefs.settings.value.economy)
    }
    fun measureCache() = viewModelScope.launch {
        val size = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            getApplication<Application>().cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        _ui.update { it.copy(cacheBytes = size) }
    }
    fun report(): String = with(ui.value) {
        listOf("Calm Launcher " + versionName, "Android API " + android.os.Build.VERSION.SDK_INT,
            "TV permission " + hasTvPermission, "Kodi " + kodiHealth,
            "Last row refresh (epoch ms) " + refreshed, "Cache bytes " + cacheBytes,
            "Economy " + settings.economy).plus(rows.map { it.spec.kind.name + " cards " + it.programs.size }).joinToString("\n")
    }

    fun refreshRows() {
        rowsJob?.cancel()
        rowsJob = viewModelScope.launch {
            val settings = prefs.settings.value
            val specs = settings.rows
            if (specs.isEmpty()) {
                _ui.update { it.copy(rows = emptyList(), kodiHealth = "Idle", refreshed = 0) }
                return@launch
            }
            val channels = tv.channels()
            val contents = specs.map { spec ->
                val programs = when (spec.kind) {
                    RowSpec.Kind.PLAY_NEXT -> tv.playNext()
                    RowSpec.Kind.WATCH_LATER -> prefs.settings.value.watchLater.mapIndexed { i, v ->
                        Program(
                            id = -1L - i, pkg = v.pkg, title = v.title, subtitle = null, imageUri = v.imageUri,
                            wide = true, intentUri = v.intentUri, durationMs = v.durationMs, positionMs = 0L,
                            description = v.description,
                        )
                    }
                    RowSpec.Kind.CHANNEL -> {
                        val ch = channels.firstOrNull { it.pkg == spec.pkg && it.key == spec.channelKey }
                            ?: channels.firstOrNull { it.pkg == spec.pkg && it.name == spec.title }
                        if (ch == null) emptyList() else tv.programs(ch)
                    }
                    RowSpec.Kind.KODI -> kodi.continueWatching(prefs.settings.value.kodiConfig())
                }
                val shown = if (spec.kind == RowSpec.Kind.CHANNEL && spec.pkg in Packages.YOUTUBE_SOURCES) {
                    filterYouTube(programs)
                } else {
                    programs
                }
                RowContent(spec, shown, loaded = true)
            }
            val displayed = arrangeRows(contents, settings)
            val health = when {
                specs.none { it.kind == RowSpec.Kind.KODI } -> "Idle"
                kodi.lastError != null -> "Offline or access denied · cached if available"
                else -> "Connected"
            }
            _ui.update { it.copy(rows = displayed, refreshed = System.currentTimeMillis(), kodiHealth = health) }
            if (contents.any { it.spec.pkg in Packages.YOUTUBE_SOURCES && it.programs.isEmpty() }) {
                nudgeYouTube()
                Packages.SMARTTUBE.forEach { tv.requestPublish(it) }
            }
        }
    }

    /** Hide Shorts, already-watched videos and hidden channels, as set under Themes → Rows. */
    private fun filterYouTube(programs: List<Program>): List<Program> {
        val s = prefs.settings.value
        val watched = s.watched.toSet()
        return programs.filter { p ->
            !(s.hideShorts && p.isShort) &&
                !(s.hideWatched && videoKey(p) in watched) &&
                (p.channel == null || p.channel !in s.hiddenChannels)
        }
    }

    fun refreshAvailable() {
        viewModelScope.launch {
            val list = tv.channels()
                .sortedWith(compareBy<ChannelInfo>({ it.pkg !in Packages.YOUTUBE_SOURCES }, { it.pkg }, { it.name }))
            _ui.update { it.copy(available = list, hasTvPermission = tv.hasPermission()) }
        }
    }

    fun toggleChannelRow(ch: ChannelInfo) = prefs.update { s ->
        val spec = RowSpec(RowSpec.Kind.CHANNEL, ch.pkg, ch.key, ch.name)
        if (s.rows.any { it.key == spec.key }) s.copy(rows = s.rows.filterNot { it.key == spec.key })
        else s.copy(rows = s.rows + spec)
    }

    fun togglePlayNextRow() = prefs.update { s ->
        val spec = RowSpec(RowSpec.Kind.PLAY_NEXT, "android", "play_next", "Play Next")
        if (s.rows.any { it.key == spec.key }) s.copy(rows = s.rows.filterNot { it.key == spec.key })
        else s.copy(rows = s.rows + spec)
    }

    fun moveRow(key: String, delta: Int) = prefs.update { s ->
        val list = s.rows.toMutableList()
        val i = list.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@update s
        val item = list.removeAt(i)
        list.add(j, item)
        s.copy(rows = list)
    }

    fun removeRow(key: String) {
        prefs.update { s -> s.copy(rows = s.rows.filterNot { it.key == key }) }
        closeOverlay()
    }

    // ---- watch later ------------------------------------------------------------------------

    /** Same video, whichever row it came from: its YouTube id when it has one. */
    fun videoKey(p: Program): String =
        p.intentUri?.let { Starter.youtubeVideoId(it) }?.let { "yt:$it" } ?: "${p.pkg}:${p.intentUri ?: p.title}"

    fun isSavedForLater(p: Program): Boolean = prefs.settings.value.watchLater.any { it.key == videoKey(p) }

    fun saveForLater(p: Program) {
        val key = videoKey(p)
        prefs.update { s ->
            if (s.watchLater.any { it.key == key }) return@update s
            val video = SavedVideo(key, p.pkg, p.title, p.imageUri, p.intentUri, p.description, p.durationMs, System.currentTimeMillis())
            // The Watch later row appears the first time something is saved (at the end; it can be moved).
            val rows = if (s.rows.any { it.kind == RowSpec.Kind.WATCH_LATER }) s.rows else s.rows + RowSpec.WATCH_LATER
            s.copy(watchLater = listOf(video) + s.watchLater, rows = rows)
        }
        closeOverlay()
    }

    fun removeFromLater(p: Program) {
        val key = videoKey(p)
        prefs.update { s -> s.copy(watchLater = s.watchLater.filterNot { it.key == key }) }
        closeOverlay()
    }

    fun toggleWatchLaterRow() = prefs.update { s ->
        if (s.rows.any { it.kind == RowSpec.Kind.WATCH_LATER }) s.copy(rows = s.rows.filterNot { it.kind == RowSpec.Kind.WATCH_LATER })
        else s.copy(rows = s.rows + RowSpec.WATCH_LATER)
    }

    fun openProgram(p: Program) {
        val s = prefs.settings.value
        if (p.kodiRef != null) {
            openInKodi(p.kodiRef)
            return
        }
        markWatched(p)
        when {
            p.pkg in Packages.YOUTUBE_SOURCES && s.openInTizenTube -> starter.program(p, openInTizenTube = true)
            p.pkg in Packages.SMARTTUBE && !s.openInTizenTube -> starter.programInYouTube(p)
            else -> starter.program(p, openInTizenTube = false)
        }
    }

    fun openProgramInYouTube(p: Program) {
        closeOverlay()
        markWatched(p)
        starter.programInYouTube(p)
    }

    fun openProgramInTizenTube(p: Program) {
        closeOverlay()
        markWatched(p)
        starter.program(p, openInTizenTube = true)
    }

    // ---- watched, shorts, hidden channels ---------------------------------------------------

    private fun markWatched(p: Program) {
        if (p.pkg !in Packages.YOUTUBE_SOURCES) return
        val key = videoKey(p)
        prefs.update { s -> s.copy(watched = (listOf(key) + s.watched.filterNot { it == key }).take(500)) }
    }

    fun clearWatched() = prefs.update { it.copy(watched = emptyList()) }
    fun setHideShorts(v: Boolean) = prefs.update { it.copy(hideShorts = v) }
    fun setHideWatched(v: Boolean) = prefs.update { it.copy(hideWatched = v) }

    fun hideChannel(name: String) {
        prefs.update { it.copy(hiddenChannels = it.hiddenChannels + name) }
        closeOverlay()
    }

    fun showChannel(name: String) = prefs.update { it.copy(hiddenChannels = it.hiddenChannels - name) }

    // ---- Kodi -------------------------------------------------------------------------------

    fun toggleKodiRow() = prefs.update { s ->
        if (s.rows.any { it.kind == RowSpec.Kind.KODI }) s.copy(rows = s.rows.filterNot { it.kind == RowSpec.Kind.KODI })
        else s.copy(rows = s.rows + RowSpec.KODI)
    }

    fun setKodi(host: String, port: Int, user: String, password: String) =
        prefs.update { it.copy(kodiHost = host.trim().ifBlank { "127.0.0.1" }, kodiPort = port, kodiUser = user.trim(), kodiPassword = password) }

    fun testKodi() {
        _ui.update { it.copy(kodiStatus = null) }
        viewModelScope.launch {
            val problem = kodi.test(prefs.settings.value.kodiConfig())
            _ui.update { it.copy(kodiStatus = problem ?: "") }
            if (problem == null) refreshRows()
        }
    }

    /** Opens Kodi and resumes the movie or episode where you left off. */
    private fun openInKodi(ref: String) {
        starter.app(Packages.KODI)
        viewModelScope.launch {
            if (!kodi.play(prefs.settings.value.kodiConfig(), ref)) {
                _ui.update { it.copy(kodiStatus = kodi.lastError ?: "Kodi didn't start the video.") }
            }
        }
    }

    // ---- appearance ------------------------------------------------------------------------

    fun setAutoTheme(v: Boolean) = prefs.update { it.copy(autoTheme = v) }
    fun setNightTheme(t: ThemeId) = prefs.update { it.copy(nightTheme = t) }
    fun setNightStartHour(h: Int) = prefs.update { it.copy(nightStartHour = h) }

    fun setTheme(t: ThemeId) = prefs.update { it.copy(theme = t) }
    fun setAccent(i: Int) = prefs.update { it.copy(accent = i) }
    fun setClock24(v: Boolean) = prefs.update { it.copy(clock24 = v) }
    fun setCardSize(v: CardSize) = prefs.update { it.copy(cardSize = v) }
    fun setAnimations(v: Boolean) = prefs.update { it.copy(animations = v) }
    fun setOpenInTizenTube(v: Boolean) = prefs.update { it.copy(openInTizenTube = v) }

    // ---- navigation ------------------------------------------------------------------------

    fun show(screen: Screen) = _ui.update { it.copy(screen = screen, overlay = null, pickFavourites = false) }

    fun openAllApps(pickFavourites: Boolean) =
        _ui.update { it.copy(screen = Screen.APPS, overlay = null, pickFavourites = pickFavourites) }

    fun togglePickFavourites() = _ui.update { it.copy(pickFavourites = !it.pickFavourites) }

    fun goHome() = _ui.update {
        it.copy(screen = Screen.HOME, overlay = null, pickFavourites = false, focusHomeToken = it.focusHomeToken + 1)
    }

    fun openOverlay(o: Overlay) {
        _ui.update { it.copy(overlay = o) }
        if (o == Overlay.AddRow) {
            nudgeYouTube(force = true)
            refreshAvailable()
        }
    }

    fun closeOverlay() = _ui.update { it.copy(overlay = null) }
}
