package app.calmtv.launcher.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Where Kodi's remote control (JSON-RPC over HTTP) listens. On the Shield Kodi runs on the same box. */
data class KodiConfig(
    val host: String = "127.0.0.1",
    val port: Int = 8080,
    val user: String = "kodi",
    val password: String = "",
)

/**
 * Reads "continue watching" (movies and episodes started but not finished) from Kodi and resumes them.
 * Needs Kodi → Settings → Services → Control → "Allow remote control via HTTP" (port 8080 by default).
 * The last list read is remembered, so the row still shows when Kodi isn't running.
 */
class KodiClient(context: Context) {
    private val cache = context.getSharedPreferences("kodi_cache", Context.MODE_PRIVATE)

    /** Last error, for the settings screen ("Test connection"). */
    @Volatile var lastError: String? = null
        private set

    private fun cacheKey(cfg: KodiConfig) = JSONArray(listOf(cfg.host,cfg.port,cfg.user)).toString()
    fun cached(cfg: KodiConfig) = cache.getString(cacheKey(cfg), null)?.let {
        runCatching { parse(JSONArray(it), cfg) }.getOrNull()
    }.orEmpty()
    suspend fun continueWatching(cfg: KodiConfig): List<Program> = withContext(Dispatchers.IO) {
        val fresh = runCatching { fetch(cfg) }
            .onSuccess { lastError = null }
            .onFailure { lastError = it.message ?: it.javaClass.simpleName }
            .getOrNull()
        if (fresh != null) {
            cache.edit().remove("items").putString(cacheKey(cfg), fresh.toString()).apply()
            parse(fresh, cfg)
        } else {
            cached(cfg)
        }
    }

    /** Checks the connection; null when it works, otherwise what went wrong. */
    suspend fun test(cfg: KodiConfig): String? = withContext(Dispatchers.IO) {
        runCatching { call(cfg, "JSONRPC.Ping", JSONObject()) }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
    }

    /** Resumes a movie or episode. Kodi may still be starting, so it retries for a few seconds. */
    suspend fun play(cfg: KodiConfig, ref: String): Boolean = withContext(Dispatchers.IO) {
        val (kind, id) = ref.split(':').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: return@withContext false) }
        val params = JSONObject()
            .put("item", JSONObject().put(kind, id))
            .put("options", JSONObject().put("resume", true))
        repeat(12) {
            if (runCatching { call(cfg, "Player.Open", params) }.isSuccess) return@withContext true
            delay(1000)
        }
        false
    }

    private fun fetch(cfg: KodiConfig): JSONArray {
        val inProgress = JSONObject().put("field", "inprogress").put("operator", "true").put("value", "")
        val sort = JSONObject().put("method", "lastplayed").put("order", "descending")
        val limits = JSONObject().put("start", 0).put("end", 20)
        val movies = call(
            cfg, "VideoLibrary.GetMovies",
            JSONObject().put("filter", inProgress).put("sort", sort).put("limits", limits)
                .put("properties", JSONArray(listOf("title", "year", "art", "resume", "lastplayed", "uniqueid"))),
        ).optJSONArray("movies") ?: JSONArray()
        val episodes = call(
            cfg, "VideoLibrary.GetEpisodes",
            JSONObject().put("filter", inProgress).put("sort", sort).put("limits", limits)
                .put("properties", JSONArray(listOf("title", "showtitle", "season", "episode", "art", "resume", "lastplayed", "uniqueid"))),
        ).optJSONArray("episodes") ?: JSONArray()

        // One list, most recently played first.
        val all = mutableListOf<JSONObject>()
        for (i in 0 until movies.length()) all += movies.getJSONObject(i).put("_kind", "movieid")
        for (i in 0 until episodes.length()) all += episodes.getJSONObject(i).put("_kind", "episodeid")
        all.sortByDescending { it.optString("lastplayed") }
        return JSONArray(all.take(20))
    }

    private fun parse(items: JSONArray, cfg: KodiConfig): List<Program> = (0 until items.length()).map { i ->
        val o = items.getJSONObject(i)
        val kind = o.optString("_kind")
        val id = o.optInt(kind)
        val resume = o.optJSONObject("resume")
        val art = o.optJSONObject("art")
        val isEpisode = kind == "episodeid"
        val subtitle = if (isEpisode) {
            "S${o.optInt("season")} E${o.optInt("episode")} · ${o.optString("showtitle")}"
        } else {
            o.optInt("year").takeIf { it > 0 }?.toString() ?: "Movie"
        }
        val image = art?.let {
            if (isEpisode) it.optString("thumb").ifBlank { it.optString("tvshow.fanart") }
            else it.optString("fanart").ifBlank { it.optString("thumb") }
        }
        Program(
            id = -10_000L - i,
            pkg = Packages.KODI,
            title = o.optString("title"),
            subtitle = subtitle,
            imageUri = image?.takeIf { it.isNotBlank() }?.let { imageUrl(it, cfg) },
            wide = true,
            intentUri = null,
            durationMs = ((resume?.optDouble("total") ?: 0.0) * 1000).toLong(),
            positionMs = ((resume?.optDouble("position") ?: 0.0) * 1000).toLong(),
            kodiRef = "$kind:$id",
            engaged = runCatching { java.time.LocalDateTime.parse(o.getString("lastplayed").replace(' ','T'))
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(0L),
            externalId = o.optJSONObject("uniqueid")?.optString("imdb")?.takeIf { it.matches(Regex("tt[0-9]{7,10}")) },
        )
    }

    /**
     * Kodi art paths look like image://<encoded url>/. Online artwork (TMDB etc.) is loaded directly;
     * local artwork goes through Kodi's web server, which [KodiAuth] signs in to.
     */
    private fun imageUrl(art: String, cfg: KodiConfig): String {
        if (art.startsWith("image://")) {
            val inner = Uri.decode(art.removePrefix("image://").removeSuffix("/"))
            if (inner.startsWith("http://") || inner.startsWith("https://")) return inner
        }
        return "http://${cfg.host}:${cfg.port}/image/" + Uri.encode(art)
    }

    private fun call(cfg: KodiConfig, method: String, params: JSONObject): JSONObject {
        val conn = URL("http://${cfg.host}:${cfg.port}/jsonrpc").openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 2500
            conn.readTimeout = 4000
            conn.setRequestProperty("Content-Type", "application/json")
            KodiAuth.header(cfg)?.let { conn.setRequestProperty("Authorization", it) }
            val body = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            when (val code = conn.responseCode) {
                200 -> Unit
                401 -> error("Kodi rejected the user name or password")
                else -> error("Kodi answered $code")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            json.optJSONObject("error")?.let { error("Kodi: ${it.optString("message")}") }
            return json.optJSONObject("result") ?: JSONObject()
        } catch (e: java.net.ConnectException) {
            error("Kodi isn't reachable. Is Kodi running, with \"Allow remote control via HTTP\" on?")
        } finally {
            conn.disconnect()
        }
    }
}

/** Basic sign-in for Kodi's web server, shared with the image loader so local artwork loads too. */
object KodiAuth {
    @Volatile var config: KodiConfig = KodiConfig()

    fun header(cfg: KodiConfig = config): String? {
        if (cfg.user.isBlank() && cfg.password.isBlank()) return null
        val raw = "${cfg.user}:${cfg.password}".toByteArray()
        return "Basic " + Base64.encodeToString(raw, Base64.NO_WRAP)
    }
}
