package app.calmtv.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/** A home-screen row ("channel") published by some app through Android's TV provider. */
data class ChannelInfo(
    val id: Long,
    val pkg: String,
    val name: String,
    /** Stable key inside the app: internal provider id if set, else the display name. */
    val key: String,
)

data class ChannelDiag(
    val id: Long,
    val pkg: String,
    val name: String,
    val type: String?,
    val browsable: Int?,
    val searchable: Int?,
    val programs: Int,
    /** First card's title and raw description, to see what the app actually writes. */
    val sample: String? = null,
)

data class Diagnostics(
    val permission: Boolean,
    val channels: List<ChannelDiag>,
    val previewProgramsTotal: Int,
    val playNext: Int,
    val error: String?,
    val youtubeVersion: String?,
    val youtubeReceivers: Int,
    val tizenTubeVersion: String?,
    val stockLauncherEnabled: Boolean?,
)

/** One card in a row. */
data class Program(
    val id: Long,
    val pkg: String,
    val title: String,
    val subtitle: String?,
    val imageUri: String?,
    /** True for 16:9 artwork; false for portrait posters. */
    val wide: Boolean,
    val intentUri: String?,
    val durationMs: Long,
    val positionMs: Long,
    /** The app's short description; for SmartTube's YouTube rows "Channel • 3 days ago • 1.2M views". */
    val description: String? = null,
    /** Kodi item to resume ("movieid:12" / "episodeid:34"); only for the Kodi row. */
    val kodiRef: String? = null,
    val engaged: Long = 0L, val published: Long = 0L, val live: Boolean = false,
    val externalId: String? = null,
) {
    /** YouTube Shorts: a minute or less, or tagged #shorts. */
    val isShort: Boolean
        get() = (durationMs in 1..61_000) || title.contains("#shorts", ignoreCase = true)

    /**
     * The parts of the description. SmartTube writes "[badge •] Channel • 3 days ago • 1.2M views", joined
     * with "•" and wrapped in invisible text-direction marks, which are removed here.
     */
    private val parts: List<String>
        get() = description.orEmpty()
            .replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .split(SEPARATORS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .dropWhile { it.uppercase() in BADGES } // quality badges like "4K" come first

    /**
     * When the video was posted ("3 days ago", "Streamed 2 weeks ago"). Found by what it says, not by its
     * position: depending on the feed, YouTube puts the date in its own part or inside the views text.
     */
    val postedAgo: String?
        get() {
            val rest = parts.drop(1) // first part is the channel
            rest.firstOrNull { !looksLikeViews(it) && looksLikeTime(it) }?.let { return it }
            // Date inside a combined part ("1.2M views 3 days ago"), or anywhere in a line that didn't split.
            for (part in rest + description.orEmpty()) {
                TIME_PHRASES.firstNotNullOfOrNull { it.find(part) }?.let { return it.value.trim() }
            }
            // Last resort: a part with a number that isn't the view count (e.g. "2 Dec 2026").
            return rest.firstOrNull { !looksLikeViews(it) && it.any(Char::isDigit) }
        }

    /** Channel name: the first part of the description, else the author column. */
    val channel: String? get() = parts.firstOrNull()?.takeIf { parts.size >= 2 } ?: subtitle

    private fun looksLikeTime(text: String): Boolean {
        val t = text.lowercase()
        return TIME_WORDS.any { it.containsMatchIn(t) } || TIME_WORDS_PLAIN.any { it in t }
    }

    private fun looksLikeViews(text: String): Boolean {
        val t = text.lowercase()
        return VIEW_WORDS.any { it in t }
    }

    private companion object {
        /** "views" in common languages, to tell a view count apart from a posting date. */
        /** "ago" and friends, matched as whole words. */
        val TIME_WORDS = listOf(
            "ago", "geleden", "fa", "vor", "il y a", "hace", "atrás", "temu", "sedan", "siden", "sitten",
            "streamed", "premiered", "gestreamd", "uitgezonden", "trasmesso", "live",
        ).map { Regex("\\b" + Regex.escape(it) + "\\b") }

        /** Words in scripts where word boundaries don't apply. */
        val TIME_WORDS_PLAIN = listOf("назад", "önce", "前", "전")

        /** A time phrase inside a longer text: "3 days ago", "5 uur geleden", "vor 2 Tagen", "hace 3 días". */
        val TIME_PHRASES = listOf(
            Regex("(streamed\\s+|gestreamd\\s+)?\\d+\\s*[\\p{L}.]+\\s+(ago|geleden|fa|sedan|siden|sitten|temu|назад|önce)", RegexOption.IGNORE_CASE),
            Regex("(vor|hace|il y a|há)\\s+\\d+\\s*[\\p{L}.]+", RegexOption.IGNORE_CASE),
        )

        /**
         * What separates the parts: a bullet or similar symbol, or a wide gap. SmartTube's source uses " • ",
         * but on the Shield the parts arrive separated by wide spaces.
         */
        val SEPARATORS = Regex(
            "\\s*[•·●∙⋅‧|]\\s*" +                       // bullets
                "|\\s+[^\\p{L}\\p{N}\\s.,'’()\\-]\\s+" + // any other lone symbol between spaces
                "|[\\s\\u00A0\\u2000-\\u200B\\u3000]{2,}" + // two or more (wide) spaces
                "|[\\t\\u2002\\u2003\\u2007\\u3000]",     // tab or a single wide space
        )

        val BADGES = setOf("4K", "8K", "HD", "HDR", "CC", "NEW", "VR180", "360°", "360", "LIVE")

        val VIEW_WORDS = listOf("view", "weergave", "aufruf", "vue", "visualizz", "visualiza", "visualizaç", "просмотр", "wyświetle", "görüntüle", "visning", "katselu")
    }
}

/**
 * Reads other apps' home-screen rows from the system TV provider — the same data the stock
 * Android TV home screen shows. Needs READ_TV_LISTINGS (granted at first start or via adb).
 *
 * Notes on the provider's rules for apps that are not the system launcher:
 *  - a query may not carry a selection, so all filtering happens here in code;
 *  - only channels/programs marked "searchable" by their app are returned (most are).
 */
class TvRowsRepository(private val context: Context) {
    private val resolver = context.contentResolver

    /** The last error the TV database returned, shown on the diagnostics screen. */
    @Volatile var lastError: String? = null
        private set

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    suspend fun channels(): List<ChannelInfo> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ChannelInfo>()
        query(TvContract.Channels.CONTENT_URI) { c ->
            if (c.str("type") != TYPE_PREVIEW) return@query
            val id = c.long("_id") ?: return@query
            val pkg = c.str("package_name") ?: return@query
            val name = c.str("display_name")?.takeIf { it.isNotBlank() } ?: "Untitled row"
            val key = c.str("internal_provider_id")?.takeIf { it.isNotBlank() } ?: name
            out += ChannelInfo(id, pkg, name, key)
        }
        out
    }

    suspend fun programs(channel: ChannelInfo): List<Program> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Pair<Int, Program>>()
        query(TvContract.buildPreviewProgramsUriForChannel(channel.id)) { c ->
            if (c.long("channel_id")?.let { it != channel.id } == true) return@query
            if (c.int("browsable") == 0) return@query           // removed by the user in the stock UI
            rows += (c.int("weight") ?: 0) to c.toProgram(channel.pkg)
        }
        rows.sortedByDescending { it.first }.map { it.second }
    }

    /** Android's "Play Next" list: things you started watching in any app. */
    suspend fun playNext(): List<Program> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Pair<Long, Program>>()
        query(TvContract.WatchNextPrograms.CONTENT_URI) { c ->
            if (c.int("browsable") == 0) return@query
            val pkg = c.str("package_name") ?: return@query
            rows += (c.long("last_engagement_time_utc_millis") ?: 0L) to c.toProgram(pkg)
        }
        rows.sortedByDescending { it.first }.map { it.second }
    }

    /**
     * Asks an app to (re)publish its home-screen rows by sending it the same broadcast the stock
     * home screen sends after an install: android.media.tv.action.INITIALIZE_PROGRAMS.
     * Sent explicitly to each receiver the app declares for it. Returns how many receivers were found.
     * Apps that protect their receiver with a permission simply won't get it; nothing breaks.
     */
    fun requestPublish(pkg: String): Int {
        val probe = Intent(TvContract.ACTION_INITIALIZE_PROGRAMS).setPackage(pkg)
        @Suppress("DEPRECATION")
        val receivers = runCatching { context.packageManager.queryBroadcastReceivers(probe, 0) }
            .getOrDefault(emptyList())
        for (r in receivers) {
            val info = r.activityInfo ?: continue
            val intent = Intent(TvContract.ACTION_INITIALIZE_PROGRAMS)
                .setComponent(ComponentName(info.packageName, info.name))
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            runCatching { context.sendBroadcast(intent) }
                .onFailure { Log.w(TAG, "Could not ask $pkg to publish its rows", it) }
        }
        Log.i(TAG, "Asked $pkg to publish its rows (${receivers.size} receiver(s))")
        return receivers.size
    }

    /** Everything the launcher can see in the TV database, for the diagnostics screen. */
    suspend fun diagnose(): Diagnostics = withContext(Dispatchers.IO) {
        lastError = null
        val channels = mutableListOf<ChannelDiag>()
        query(TvContract.Channels.CONTENT_URI) { c ->
            channels += ChannelDiag(
                id = c.long("_id") ?: -1,
                pkg = c.str("package_name") ?: "?",
                name = c.str("display_name") ?: "(no name)",
                type = c.str("type"),
                browsable = c.int("browsable"),
                searchable = c.int("searchable"),
                programs = 0,
            )
        }
        val withCounts = channels.map { ch ->
            var n = 0
            var sample: String? = null
            if (ch.id >= 0) query(TvContract.buildPreviewProgramsUriForChannel(ch.id)) { c ->
                if (n == 0) {
                    val p = c.toProgram(ch.pkg)
                    sample = "\"${p.title}\" — description: ${p.description ?: "(none)"} → shows: " +
                        listOfNotNull(p.postedAgo, p.channel).joinToString(" · ").ifEmpty { "(nothing)" }
                }
                n++
            }
            ch.copy(programs = n, sample = sample)
        }
        var allPreview = 0
        query(TvContract.PreviewPrograms.CONTENT_URI) { allPreview++ }
        var playNext = 0
        query(TvContract.WatchNextPrograms.CONTENT_URI) { playNext++ }
        Diagnostics(
            permission = hasPermission(),
            channels = withCounts,
            previewProgramsTotal = allPreview,
            playNext = playNext,
            error = lastError,
            youtubeVersion = versionOf(Packages.YOUTUBE),
            youtubeReceivers = publishReceivers(Packages.YOUTUBE),
            tizenTubeVersion = versionOf(Packages.TIZENTUBE),
            stockLauncherEnabled = isEnabled("com.google.android.tvlauncher") ?: isEnabled("com.google.android.leanbacklauncher"),
        )
    }

    private fun publishReceivers(pkg: String): Int {
        val probe = Intent(TvContract.ACTION_INITIALIZE_PROGRAMS).setPackage(pkg)
        @Suppress("DEPRECATION")
        return runCatching { context.packageManager.queryBroadcastReceivers(probe, 0).size }.getOrDefault(0)
    }

    private fun versionOf(pkg: String): String? = runCatching {
        context.packageManager.getPackageInfo(pkg, 0).versionName ?: "installed"
    }.getOrNull()

    private fun isEnabled(pkg: String): Boolean? = runCatching {
        context.packageManager.getApplicationInfo(pkg, 0).enabled
    }.getOrNull()

    /** Emits whenever any app changes its channels or programs. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val uris = listOf(
            TvContract.Channels.CONTENT_URI,
            TvContract.PreviewPrograms.CONTENT_URI,
            TvContract.WatchNextPrograms.CONTENT_URI,
        )
        uris.forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, true, observer) }
                .onFailure { Log.w(TAG, "Cannot observe $uri", it) }
        }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private inline fun query(uri: Uri, each: (Cursor) -> Unit) {
        try {
            val cursor = resolver.query(uri, null, null, null, null)
            if (cursor == null) lastError = "No answer from the TV database for $uri"
            cursor?.use { c ->
                while (c.moveToNext()) each(c)
            }
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName}: ${e.message}"
            // SecurityException without the permission, or a provider that is missing/busy.
            Log.w(TAG, "Query failed for $uri", e)
        }
    }

    private fun Cursor.toProgram(pkg: String): Program {
        val aspect = int("poster_art_aspect_ratio")
        val poster = str("poster_art_uri")
        val thumb = str("thumbnail_uri")
        val subtitle = listOfNotNull(
            str("author"),
            str("episode_title"),
        ).firstOrNull { it.isNotBlank() }
        return Program(
            id = long("_id") ?: 0L,
            pkg = pkg,
            title = str("title")?.takeIf { it.isNotBlank() } ?: "Untitled",
            subtitle = subtitle,
            imageUri = poster ?: thumb,
            wide = aspect == null || aspect == ASPECT_16_9 || aspect == ASPECT_3_2 || aspect == ASPECT_4_3,
            intentUri = str("intent_uri"),
            durationMs = long("duration_millis") ?: 0L,
            positionMs = long("last_playback_position_millis") ?: 0L,
            engaged = long("last_engagement_time_utc_millis") ?: 0L,
            published = long("start_time_utc_millis") ?: 0L, live = int("live") == 1,
            externalId = str("content_id")?.takeIf { it.matches(Regex("tt[0-9]{7,10}")) },
            description = str("short_description")?.takeIf { it.isNotBlank() },
        )
    }

    private fun Cursor.idx(col: String): Int = getColumnIndex(col)
    private fun Cursor.str(col: String): String? = idx(col).let { if (it < 0 || isNull(it)) null else getString(it) }
    private fun Cursor.long(col: String): Long? = idx(col).let { if (it < 0 || isNull(it)) null else getLong(it) }
    private fun Cursor.int(col: String): Int? = idx(col).let { if (it < 0 || isNull(it)) null else getInt(it) }

    companion object {
        const val PERMISSION = "android.permission.READ_TV_LISTINGS"
        private const val TAG = "CalmRows"
        private const val TYPE_PREVIEW = "TYPE_PREVIEW"
        private const val ASPECT_16_9 = 0
        private const val ASPECT_3_2 = 1
        private const val ASPECT_4_3 = 2
    }
}
