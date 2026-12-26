package app.calmtv.launcher.data

import org.json.JSONObject

/** Only non-secret display and filter preferences. File grants stay local. */
data class Personal(
    val keywords: String = "", val priority: String = "", val minimum: Int = 0,
    val shortSeconds: Int = 61, val skipLive: Boolean = false,
    val maxDays: Int = 0, val dedupe: Boolean = false, val smart: Boolean = false,
    val start: String = "", val end: String = "", val tint: String = "",
    val clock: Int = 0, val photos: List<String> = emptyList(),
    val wallpaper: Boolean = false, val dim: Int = 50, val interval: Int = 30,
    val scale: Int = 100, val radius: Int = 10, val spacing: Int = 16,
    val folders: Map<String,String> = emptyMap(), val icons: Map<String,String> = emptyMap(),
    val customRow: String = "", val widget: String = "", val weather: String = "",
    val solar: Boolean = false, val style: Int = 0, val fade: Boolean = true,
    val mute: Map<String,Long> = emptyMap(), val presets: Map<String,String> = emptyMap(),
    val direction: Int = 0, val simple: Boolean = false
) {
    fun json(portable: Boolean = false) = JSONObject().apply {
        put("keywords", keywords); put("priority",priority); put("minimum",minimum)
        put("shortSeconds",shortSeconds); put("skipLive",skipLive); put("maxDays",maxDays)
        put("dedupe",dedupe); put("smart",smart); put("start",start); put("end",end); put("tint",tint)
        put("clock",clock); put("wallpaper",wallpaper); put("dim",dim); put("interval",interval)
        put("scale",scale); put("radius",radius); put("spacing",spacing); put("folders",JSONObject(folders))
        put("customRow",customRow); put("style",style); put("fade",fade); put("solar",solar)
        put("presets",JSONObject(presets))
        put("direction",direction)
        if (!portable) {
            put("simple",simple)
            put("photos",org.json.JSONArray(photos)); put("icons",JSONObject(icons))
            put("mute",JSONObject(mute)); put("weather",weather); put("widget",widget)
        }
    }
    companion object {
        fun parse(o: JSONObject): Personal {
            fun map(key: String) = o.optJSONObject(key)?.let { obj ->
                obj.keys().asSequence().take(500).associateWith { obj.optString(it) }
            }.orEmpty()
            fun colour(key: String) = o.optString(key).takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }.orEmpty()
            return Personal(o.optString("keywords"), o.optString("priority"), o.optInt("minimum").coerceIn(0,600),
                o.optInt("shortSeconds",61).coerceIn(0,300),o.optBoolean("skipLive"),o.optInt("maxDays").coerceIn(0,365),
                o.optBoolean("dedupe"),o.optBoolean("smart"),colour("start"),colour("end"),colour("tint"),
                o.optInt("clock").coerceIn(0,3),o.optJSONArray("photos")?.let { a ->
                    (0 until minOf(a.length(),200)).map { a.optString(it) }.filter { it.startsWith("content://") }
                }.orEmpty(),o.optBoolean("wallpaper"),o.optInt("dim",50).coerceIn(15,95),o.optInt("interval",30).coerceIn(10,600),
                o.optInt("scale",100).coerceIn(70,140),o.optInt("radius",10).coerceIn(0,32),o.optInt("spacing",16).coerceIn(8,36),
                map("folders"),map("icons").filterValues { it.startsWith("content://") },o.optString("customRow"),
                o.optString("widget"),o.optString("weather"),o.optBoolean("solar"),o.optInt("style").coerceIn(0,2),
                o.optBoolean("fade",true),map("mute").mapValues { it.value.toLongOrNull() ?: 0L },map("presets"),
                o.optInt("direction").coerceIn(0,3),o.optBoolean("simple"))
        }
    }
}

internal fun String.terms() = split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }

internal fun Personal.accepts(p: Program, hideShorts: Boolean, now: Long): Boolean {
    val label = (p.title + " " + p.channel.orEmpty()).lowercase()
    if (hideShorts && (p.title.contains("#shorts",true) || p.durationMs in 1L..shortSeconds*1000L)) return false
    if (p.durationMs in 1L until minimum*60000L || keywords.terms().any { it in label }) return false
    if (skipLive && (p.live || Regex("(?i)\\b(live now|live stream|livestream)\\b").containsMatchIn(label))) return false
    if ((mute[p.channel.orEmpty()] ?: 0L) > now) return false
    return maxDays == 0 || p.published <= 0 || now - p.published <= maxDays * 86400000L
}
