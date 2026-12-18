package app.calmtv.launcher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeId(val label: String, val description: String) {
    NIGHT("Aqua Night", "Default · dark, Aqua Splash focus"),
    OLED("Aqua OLED", "True black, Aqua Splash focus"),
    MIST("Aqua Mist", "Light, for daytime"),
    LAGOON("Lagoon", "Deep teal, white focus"),
    DUSK("Dusk", "Soft lavender on dark plum-grey"),
    SAGE("Sage", "Calm green on dark moss"),
    GRAPHITE("Graphite", "Greyscale · silver focus"),
    CITRUS("Citrus", "Amber to bright orange"),
    SCARLET("Scarlet", "Crimson to poppy red"),
    BLOOM("Bloom", "Plum to electric pink"),
    SUNSET("Sunset", "Orange, red and hot pink"),
    AURORA("Aurora", "Midnight, violet and teal"),
}

enum class CardSize(val label: String) { SMALL("Small"), MEDIUM("Medium"), LARGE("Large") }

/**
 * A row the user added to the home screen.
 * [channelKey] identifies the channel inside its app: its internal provider id when the app sets one,
 * otherwise its display name. Channel database ids are not stored because apps may recreate channels.
 */
data class RowSpec(
    val kind: Kind,
    val pkg: String,
    val channelKey: String,
    val title: String,
) {
    enum class Kind { CHANNEL, PLAY_NEXT, WATCH_LATER, KODI }

    companion object {
        val WATCH_LATER = RowSpec(Kind.WATCH_LATER, "calm", "watch_later", "Watch later")
        val KODI = RowSpec(Kind.KODI, "org.xbmc.kodi", "continue", "Continue watching")
    }

    val key: String get() = "${kind.name}|$pkg|$channelKey"
}

/** A video saved with "Watch later"; kept on this device only. */
data class SavedVideo(
    val key: String,
    val pkg: String,
    val title: String,
    val imageUri: String?,
    val intentUri: String?,
    val description: String?,
    val durationMs: Long,
    val savedAt: Long,
)

data class Settings(
    val theme: ThemeId = ThemeId.NIGHT,
    /** 0 = the theme's own accent, otherwise an index into [app.calmtv.launcher.ui.AccentChoices]. */
    val accent: Int = 0,
    val clock24: Boolean = true,
    val cardSize: CardSize = CardSize.MEDIUM,
    val animations: Boolean = true,
    val openInTizenTube: Boolean = true,
    val favourites: List<String> = emptyList(),
    /** User's order for the Apps section; apps not listed follow in A–Z order. */
    val appOrder: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val rows: List<RowSpec> = emptyList(),
    val favouritesInitialised: Boolean = false,
    /** Watch later list, newest first. */
    val watchLater: List<SavedVideo> = emptyList(),
    /** Leave YouTube Shorts out of YouTube rows. */
    val hideShorts: Boolean = true,
    /** Leave videos opened from Calm Launcher out of YouTube rows. */
    val hideWatched: Boolean = true,
    /** Videos opened from Calm Launcher (video keys, newest first, at most 500). */
    val watched: List<String> = emptyList(),
    /** Channels whose videos are left out of YouTube rows. */
    val hiddenChannels: Set<String> = emptySet(),
    /** Switch between [theme] by day and [nightTheme] in the evening. */
    val autoTheme: Boolean = false,
    val nightTheme: ThemeId = ThemeId.DUSK,
    /** Hour (0–23) the evening theme starts; the day theme returns at 07:00. */
    val nightStartHour: Int = 19,
    val kodiHost: String = "127.0.0.1",
    val kodiPort: Int = 8080,
    val kodiUser: String = "kodi",
    val kodiPassword: String = "",
    val unified: Boolean = false,
    val idleMinutes: Int = 0,
    val economy: Boolean = false,
)

fun Settings.kodiConfig() = KodiConfig(kodiHost, kodiPort, kodiUser, kodiPassword)

/** Settings in one small JSON blob in SharedPreferences. No database, no extra libraries. */
class PrefsStore(context: Context) {
    private val sp = context.getSharedPreferences("calm_launcher", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value)
        if (next == state.value) return
        state.value = next
        sp.edit().putString(KEY, toJson(next).toString()).apply()
    }

    // Portable preferences only. Never transfer Kodi access, history or executable media links.
    fun exportSettings(): String = toJson(state.value).apply {
        listOf("kodiHost","kodiPort","kodiUser","kodiPassword","watchLater","watched").forEach { remove(it) }
        put("calmBackup", 1)
    }.toString(2)

    fun restore(raw: String) {
        val obj = JSONObject(raw)
        require(obj.getInt("calmBackup") == 1)
        val expected = JSONObject(exportSettings())
        for (key in expected.keys()) {
            val value = obj.get(key)
            require(expected.get(key).javaClass.isInstance(value))
            if (value is JSONArray) {
                require(value.length() <= 1000)
                for (i in 0 until value.length()) {
                    if (key == "rows") {
                        val row = value.getJSONObject(i)
                        RowSpec.Kind.valueOf(row.getString("kind"))
                        for (field in listOf("pkg","title","channelKey")) require(row.getString(field).isNotBlank())
                    } else require(value.get(i) is String)
                }
            }
        }
        val parsed = fromJson(obj)
        require(parsed.rows.distinctBy { it.key }.size == parsed.rows.size)
        require(parsed.favourites.distinct().size == parsed.favourites.size)
        require(parsed.accent in 0..32 && parsed.nightStartHour in 0..23)
        update { old -> parsed.copy(kodiHost = old.kodiHost, kodiPort = old.kodiPort,
            kodiUser = old.kodiUser, kodiPassword = old.kodiPassword,
            watched = old.watched, watchLater = old.watchLater) }
    }

    private fun load(): Settings {
        val raw = sp.getString(KEY, null) ?: return Settings()
        return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(Settings())
    }

    private fun toJson(s: Settings) = JSONObject().apply {
        put("unified", s.unified)
        put("idleMinutes", s.idleMinutes)
        put("economy", s.economy)
        put("theme", s.theme.name)
        put("accent", s.accent)
        put("clock24", s.clock24)
        put("cardSize", s.cardSize.name)
        put("animations", s.animations)
        put("openInTizenTube", s.openInTizenTube)
        put("favourites", JSONArray(s.favourites))
        put("appOrder", JSONArray(s.appOrder))
        put("hidden", JSONArray(s.hidden.toList()))
        put("favouritesInitialised", s.favouritesInitialised)
        put("hideShorts", s.hideShorts)
        put("hideWatched", s.hideWatched)
        put("watched", JSONArray(s.watched))
        put("hiddenChannels", JSONArray(s.hiddenChannels.toList()))
        put("autoTheme", s.autoTheme)
        put("nightTheme", s.nightTheme.name)
        put("nightStartHour", s.nightStartHour)
        put("kodiHost", s.kodiHost)
        put("kodiPort", s.kodiPort)
        put("kodiUser", s.kodiUser)
        put("kodiPassword", s.kodiPassword)
        put("watchLater", JSONArray().apply {
            s.watchLater.forEach { v ->
                put(JSONObject().apply {
                    put("key", v.key); put("pkg", v.pkg); put("title", v.title)
                    put("imageUri", v.imageUri ?: ""); put("intentUri", v.intentUri ?: "")
                    put("description", v.description ?: ""); put("durationMs", v.durationMs); put("savedAt", v.savedAt)
                })
            }
        })
        put("rows", JSONArray().apply {
            s.rows.forEach { r ->
                put(JSONObject().apply {
                    put("kind", r.kind.name)
                    put("pkg", r.pkg)
                    put("channelKey", r.channelKey)
                    put("title", r.title)
                })
            }
        })
    }

    private fun fromJson(o: JSONObject): Settings {
        val d = Settings()
        return Settings(
            unified = o.optBoolean("unified"),
            idleMinutes = o.optInt("idleMinutes").takeIf { it in listOf(2,5,10) } ?: 0,
            economy = o.optBoolean("economy"),
            theme = enumOr(o.optString("theme"), d.theme),
            accent = o.optInt("accent", d.accent),
            clock24 = o.optBoolean("clock24", d.clock24),
            cardSize = enumOr(o.optString("cardSize"), d.cardSize),
            animations = o.optBoolean("animations", d.animations),
            openInTizenTube = o.optBoolean("openInTizenTube", d.openInTizenTube),
            favourites = o.optJSONArray("favourites").strings(),
            appOrder = o.optJSONArray("appOrder").strings(),
            hidden = o.optJSONArray("hidden").strings().toSet(),
            favouritesInitialised = o.optBoolean("favouritesInitialised", false),
            hideShorts = o.optBoolean("hideShorts", d.hideShorts),
            hideWatched = o.optBoolean("hideWatched", d.hideWatched),
            watched = o.optJSONArray("watched").strings(),
            hiddenChannels = o.optJSONArray("hiddenChannels").strings().toSet(),
            autoTheme = o.optBoolean("autoTheme", d.autoTheme),
            nightTheme = enumOr(o.optString("nightTheme"), d.nightTheme),
            nightStartHour = o.optInt("nightStartHour", d.nightStartHour),
            kodiHost = o.optString("kodiHost", d.kodiHost).ifBlank { d.kodiHost },
            kodiPort = o.optInt("kodiPort", d.kodiPort),
            kodiUser = o.optString("kodiUser", d.kodiUser),
            kodiPassword = o.optString("kodiPassword", d.kodiPassword),
            watchLater = o.optJSONArray("watchLater")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val v = arr.optJSONObject(i) ?: return@mapNotNull null
                    SavedVideo(
                        key = v.optString("key"),
                        pkg = v.optString("pkg"),
                        title = v.optString("title"),
                        imageUri = v.optString("imageUri").ifBlank { null },
                        intentUri = v.optString("intentUri").ifBlank { null },
                        description = v.optString("description").ifBlank { null },
                        durationMs = v.optLong("durationMs"),
                        savedAt = v.optLong("savedAt"),
                    )
                }
            } ?: emptyList(),
            rows = o.optJSONArray("rows")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val r = arr.optJSONObject(i) ?: return@mapNotNull null
                    RowSpec(
                        kind = enumOr(r.optString("kind"), RowSpec.Kind.CHANNEL),
                        pkg = r.optString("pkg"),
                        channelKey = r.optString("channelKey"),
                        title = r.optString("title"),
                    )
                }
            } ?: emptyList(),
        )
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotEmpty) }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val KEY = "settings_v1"
    }
}
