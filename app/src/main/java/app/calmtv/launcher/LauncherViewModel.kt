package app.calmtv.launcher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.PowerManager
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
import app.calmtv.launcher.data.*
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Screen { STUDIO, PROFILES, HOME, APPS, SETTINGS, THEMES, ROWS, DIAGNOSTICS, SEARCH }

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
    val pro: Boolean = false,
    val sourceStatus: Map<String,String> = emptyMap(),
    val backupStatus: String = "",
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
    /** Some app is playing media in the background right now, for the home screen chip. */
    val playing: Boolean = false,
    /** The app that is playing, when the Home button service saw it come to the front (else null). */
    val playingApp: String? = null,
    /** The search screen's query and its results. */
    val searchQuery: String = "",
    val searchApps: List<AppInfo> = emptyList(),
    val searchVideos: List<Program> = emptyList(),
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
    val access = Premium(app)
    private val libraries = LibrarySources(app)
    private val folders = app.getSharedPreferences("backups",0)
    private val prefs = PrefsStore(app, access.active)
    private val appsRepo = AppRepository(app)
    private val tv = TvRowsRepository(app)
    private val starter = Starter(app, appsRepo)
    private val updater = Updater(app)
    private val kodi = KodiClient(app)
    private var updateJob: Job? = null

    private val _ui = MutableStateFlow(UiState(settings = prefs.settings.value, pro = access.active))
    val ui: StateFlow<UiState> = _ui

    private var lastNudge = 0L
    private var lastSmartNudge = 0L
    private var rowsJob: Job? = null

    /**
     * True while the screen is on. Broadcasts that start other apps (INITIALIZE_PROGRAMS) are only
     * sent while the user is actually looking: while the display is off they would cold-start
     * YouTube's / SmartTube's process overnight, and a background-started YouTube restores its
     * last playback session, which then shows up as "a video is playing" when the TV wakes.
     */
    private fun screenOn(): Boolean =
        (getApplication<Application>().getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    /** The app that was in front last, as the Home button service saw it. */
    private fun lastForegroundApp(): String? =
        getApplication<Application>().getSharedPreferences(HomeOverrideService.BOOT_PREFS, Context.MODE_PRIVATE)
            .getString(HomeOverrideService.KEY_LAST_APP, null)?.takeIf { it.isNotBlank() }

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
                .map { listOf(it.profile, it.personal, it.completed, it.rows, it.unified, it.watchLater, it.hideShorts, it.hideWatched, it.watched, it.hiddenChannels, it.kodiConfig()) }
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
        // Keep YouTube's row fresh while the launcher is alive, but only while the screen is on;
        // while it is off, just check again in half an hour instead of waking other apps.
        viewModelScope.launch {
            while (true) {
                if (screenOn()) nudgeYouTube(force = true)
                delay(if (screenOn()) (if (prefs.settings.value.economy) 12 else 3) * 3600000L else 30 * 60 * 1000L)
            }
        }
        reloadApps()
        viewModelScope.launch { while(true) { delay(3600000L); backup() } }
        // "Still playing" chip: while some app plays media in the background, say so on the home
        // screen so it can't play invisibly (the Home button leaves backgrounded apps running).
        viewModelScope.launch {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
            while (true) {
                // isMusicActive: any app is playing on the music stream right now. Simple and
                // reliable; no permission, no per-app playback details to interpret.
                val playing = screenOn() && runCatching { am.isMusicActive }.getOrDefault(false)
                val pkg = if (playing) lastForegroundApp() else null
                // Updated on every screen (the chip shows it on the home screen, Diagnostics shows it live).
                _ui.update { it.copy(playing = playing, playingApp = pkg) }
                delay(5000L)
            }
        }

        _ui.update { it.copy(versionName = runCatching { updater.currentVersionName() }.getOrDefault("?")) }
        if (BuildConfig.CHANNEL == "direct") viewModelScope.launch {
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
        if (BuildConfig.CHANNEL == "preview") return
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

    private fun updateError(e: Throwable): String {
        if (generateSequence(e) { it.cause }.take(10).any {
            it is javax.net.ssl.SSLPeerUnverifiedException || it is java.security.cert.CertificateException ||
                it.message?.contains("certificate", ignoreCase = true) == true
        }) return "Could not verify GitHub’s certificate. Check automatic date and time, then retry on a trusted network."
        return e.message ?: e.javaClass.simpleName
    }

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
                onFailure = { e -> if (manual) UpdateState.Failed(updateError(e)) else _ui.value.update },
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
            _ui.update { it.copy(update = UpdateState.Failed(updateError(e))) }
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
        backup()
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
     * Never sent while the screen is off: see [screenOn].
     */
    fun nudgeYouTube(force: Boolean = false) {
        if (!screenOn()) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNudge < 10 * 60 * 1000L) return
        lastNudge = now
        tv.requestPublish(Packages.YOUTUBE)
        _ui.update { it.copy(lastNudgeAt = System.currentTimeMillis()) }
    }

    /**
     * Asks the app a row belongs to (re)publish its rows: YouTube for YouTube's own rows, the
     * specific SmartTube build for SmartTube rows. Only while the screen is on.
     */
    fun nudgeRow(pkg: String) {
        if (!screenOn()) return
        if (pkg == Packages.YOUTUBE) {
            nudgeYouTube(force = true)
        } else {
            lastSmartNudge = SystemClock.elapsedRealtime()
            tv.requestPublish(pkg)
        }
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
            val enabled = sources.filter { access.active && libraries.configured(settings.profile,it.name) }
            if (enabled.isEmpty()) _ui.update { it.copy(sourceStatus=emptyMap()) }
            val pending = enabled.map { src -> async {
                src.name to runCatching { libraries.read(settings.profile,src) }
            } }
            if (specs.isEmpty() && enabled.isEmpty()) {
                _ui.update { it.copy(rows = emptyList(), kodiHealth = "Idle", refreshed = 0) }
                return@launch
            }
            val cfg = settings.kodiConfig()
            val kodiJob = if (specs.any { it.kind == RowSpec.Kind.KODI })
                async { kodi.continueWatching(cfg) } else null
            val channels = if (specs.any { it.kind == RowSpec.Kind.CHANNEL }) tv.channels() else emptyList()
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
                    RowSpec.Kind.KODI -> kodi.cached(cfg)
                }
                val shown = if (spec.kind == RowSpec.Kind.CHANNEL && spec.pkg in Packages.YOUTUBE_SOURCES) {
                    filterYouTube(programs)
                } else {
                    programs
                }
                RowContent(spec, shown, loaded = true)
            }
            fun display(rows: List<RowContent>, health: String) {
                val displayed = arrangeRows(rows,settings) + if (access.active) suggestions(rows, settings) else emptyList()
                _ui.update { if (it.settings.profile != settings.profile) it else
                    it.copy(rows = displayed, refreshed = System.currentTimeMillis(), kodiHealth = health) }
            }
            display(contents, if (kodiJob == null) "Idle" else "Checking Kodi…")
            if (kodiJob != null) {
                val result = kodiJob.await()
                display(contents.map { if (it.spec.kind == RowSpec.Kind.KODI) it.copy(programs = result) else it },
                    if (kodi.lastError == null) "Connected" else "Offline · cached if available")
            }
            if (pending.isNotEmpty()) {
                val results = pending.map { it.await() }
                val extra = results.flatMap { it.second.getOrNull().orEmpty() }
                val status = results.associate { (name, response) ->
                    name to (response.getOrNull()?.let { rows -> "${rows.sumOf { it.programs.size }} items" } ?: "Check connection or sign-in")
                }
                val core = _ui.value.rows.filterNot { it.spec.pkg == "calm.smart" }
                _ui.update { if (it.settings.profile != settings.profile || !it.pro) it else
                    it.copy(sourceStatus=status, rows=core+extra+suggestions(core+extra,settings)) }
            }
            // An empty YouTube-source row: ask exactly the app that owns the row to republish,
            // only while the user is looking and at most every 10 minutes per app.
            if (screenOn()) {
                val now = SystemClock.elapsedRealtime()
                for (pkg in contents.filter { it.spec.pkg in Packages.YOUTUBE_SOURCES && it.programs.isEmpty() }
                        .map { it.spec.pkg }.toSet()) {
                    when {
                        pkg == Packages.YOUTUBE -> nudgeYouTube()
                        now - lastSmartNudge >= 10 * 60 * 1000L -> {
                            lastSmartNudge = now
                            tv.requestPublish(pkg)
                        }
                    }
                }
            }
        }
    }

    /** Hide Shorts, already-watched videos and hidden channels, as set under Settings → YouTube rows. */
    private fun filterYouTube(programs: List<Program>): List<Program> {
        val s = prefs.settings.value
        val watched = s.watched.toSet() + s.completed
        val filter = if (access.active) s.personal else Personal()
        val now = System.currentTimeMillis()
        return programs.filter { p ->
            filter.accepts(p, s.hideShorts, now) &&
                !(s.hideWatched && videoKey(p) in watched) &&
                (p.channel == null || p.channel !in s.hiddenChannels)
        }.let { if (filter.dedupe) it.distinctBy(::videoKey) else it }
            .sortedByDescending { it.channel?.lowercase() in filter.priority.terms() }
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

    // ---- search ------------------------------------------------------------------------------

    fun openSearch() = _ui.update { it.copy(screen = Screen.SEARCH, overlay = null, pickFavourites = false) }

    /** Matches app names and the videos on the current rows; results open straight from the search screen. */
    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            _ui.update { it.copy(screen = Screen.SEARCH, overlay = null, pickFavourites = false,
                searchQuery = "", searchApps = emptyList(), searchVideos = emptyList()) }
            return
        }
        val state = _ui.value
        val apps = state.orderedApps.filter { it.label.contains(q, ignoreCase = true) }
        val videos = state.rows.asSequence().flatMap { it.programs }
            .filter { it.title.contains(q, ignoreCase = true) || it.channel?.contains(q, ignoreCase = true) == true }
            .distinctBy { videoKey(it) }
            .take(40)
            .toList()
        _ui.update { it.copy(screen = Screen.SEARCH, overlay = null, pickFavourites = false,
            searchQuery = q, searchApps = apps, searchVideos = videos) }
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
        val opened = when {
            p.pkg in Packages.YOUTUBE_SOURCES && s.openInTizenTube -> starter.program(p, openInTizenTube = true)
            p.pkg in Packages.SMARTTUBE && !s.openInTizenTube -> starter.programInYouTube(p)
            else -> starter.program(p, openInTizenTube = false)
        }
        if (opened) markWatched(p)
    }

    fun openProgramInYouTube(p: Program) {
        closeOverlay()
        if (starter.programInYouTube(p)) markWatched(p)
    }

    fun openProgramInTizenTube(p: Program) {
        closeOverlay()
        if (starter.program(p, openInTizenTube = true)) markWatched(p)
    }

    // ---- watched, shorts, hidden channels ---------------------------------------------------

    private fun markWatched(p: Program) {
        if (p.pkg !in Packages.YOUTUBE_SOURCES) return
        val key = videoKey(p)
        prefs.update { s -> s.copy(watched = (listOf(key) + s.watched.filterNot { it == key }).take(500)) }
    }

    fun clearWatched() = prefs.update { it.copy(watched = emptyList(), completed = emptySet()) }
    fun complete(p: Program) {
        prefs.update { it.copy(completed = it.completed + videoKey(p)) }
        closeOverlay()
    }
    fun personal(change: (Personal) -> Personal) {
        if (access.active) prefs.update { it.copy(personal = change(it.personal)) }
    }
    fun configured(name:String) = libraries.configured(ui.value.settings.profile,name)
    fun connect(name:String,host:String,user:String,token:String) {
        if (!access.active || ui.value.settings.profile=="Guest") return
        libraries.configure(ui.value.settings.profile,name,host,user,token)
        _ui.update { it.copy(sourceStatus=emptyMap()) }
        refreshRows()
    }
    fun checkPin(pin:String) = prefs.verify(pin)
    fun backupFolder(uri:String) {
        val profile=ui.value.settings.profile
        if (profile=="Guest") return
        folders.edit().putString(profile,uri).remove("last.$profile").apply()
        _ui.update { it.copy(backupStatus=if(uri.isBlank()) "Off" else "Saving…") }
        backup()
    }
    private fun backup() {
        val profile=prefs.settings.value.profile
        val uri=folders.getString(profile,null)?.takeIf { it.isNotBlank() } ?: return
        val date=java.time.LocalDate.now().toString()
        if (!access.active || profile=="Guest" || folders.getString("last.$profile","")==date) return
        val body=prefs.exportSettings()
        viewModelScope.launch {
            val ok=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val ctx=getApplication<Application>()
                    val tree=androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx,android.net.Uri.parse(uri))!!
                    val file=tree.createFile("application/json","Calm-$date-${profile.hashCode()}.json")!!
                    ctx.contentResolver.openOutputStream(file.uri,"wt")!!.bufferedWriter().use { it.write(body) }
                }.isSuccess
            }
            if(ok) folders.edit().putString("last.$profile",date).apply()
            _ui.update { if(it.settings.profile==profile) it.copy(backupStatus=if(ok) "Saved $date" else "Cannot write backup") else it }
        }
    }
    fun profiles() = prefs.names()
    fun locked(name: String) = prefs.hasPin(name)
    fun lock(pin: String) = prefs.pin(pin)
    fun select(name: String, pin: String): Boolean {
        if (!access.active || !prefs.select(name,pin)) return false
        if (!prefs.settings.value.favouritesInitialised && ui.value.apps.isNotEmpty()) {
            prefs.update { it.copy(favourites = ui.value.apps.take(6).map { app -> app.pkg }, favouritesInitialised = true) }
        }
        rowsJob?.cancel()
        _ui.update { it.copy(settings = prefs.settings.value, rows = emptyList(), overlay = null,
            showHidden = false, moving = null, screen = Screen.HOME, kodiStatus = null, sourceStatus = emptyMap(), backupStatus="",
            focusHomeToken = it.focusHomeToken + 1) }
        refreshRows()
        return true
    }
    fun updateAccess() {
        _ui.update { it.copy(pro = access.active) }
        refreshRows()
    }
    fun testAccess(enabled: Boolean) {
        if (ui.value.settings.profile != "Home") return
        access.test(enabled)
        updateAccess()
    }
    fun reorder(favourites: List<String>, rows: List<String>, blocked: String) {
        if (!access.active) return
        prefs.update { s ->
            val order = rows.distinct().withIndex().associate { it.value to it.index }
            s.copy(favourites = favourites.distinct().filter { it in ui.value.appsByPkg }, favouritesInitialised = true,
                rows = s.rows.sortedBy { order[it.key] ?: Int.MAX_VALUE },
                personal = s.personal.copy(keywords = blocked.take(512)))
        }
    }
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
