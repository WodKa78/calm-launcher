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
    enum class Kind { CHANNEL, PLAY_NEXT }

    val key: String get() = "${kind.name}|$pkg|$channelKey"
}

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
)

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

    private fun load(): Settings {
        val raw = sp.getString(KEY, null) ?: return Settings()
        return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(Settings())
    }

    private fun toJson(s: Settings) = JSONObject().apply {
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
