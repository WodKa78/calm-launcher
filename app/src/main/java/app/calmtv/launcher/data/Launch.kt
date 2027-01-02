package app.calmtv.launcher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import app.calmtv.launcher.HomeOverrideService

/** Starts apps, videos and system screens. */
class Starter(private val context: Context, private val apps: AppRepository) {

    fun app(pkg: String): Boolean {
        val intent = apps.launchIntent(pkg) ?: return false
        return start(intent)
    }

    fun androidSettings(): Boolean = start(Intent(Settings.ACTION_SETTINGS))

    fun appInfo(pkg: String): Boolean =
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

    /**
     * Opens a card from a row. YouTube cards go to TizenTube when that's the chosen player and it is
     * installed: TizenTube Cobalt accepts normal youtube.com / youtu.be links (VIEW intent).
     */
    fun program(p: Program, openInTizenTube: Boolean): Boolean {
        val raw = p.intentUri
        if (p.description in sources.map { it.name } && p.pkg in sources.map { it.pkg } && raw?.startsWith("https://") == true) {
            val link = Intent(Intent.ACTION_VIEW,Uri.parse(raw))
            if (start(link.setPackage(p.pkg))) return true
            return start(Intent(Intent.ACTION_VIEW,Uri.parse(raw)))
        }
        if (openInTizenTube && p.pkg in Packages.YOUTUBE_SOURCES && apps.isInstalled(Packages.TIZENTUBE)) {
            val id = raw?.let { youtubeVideoId(it) }
            val tizen = if (id != null) {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id"))
                    .setPackage(Packages.TIZENTUBE)
            } else {
                apps.launchIntent(Packages.TIZENTUBE)
            }
            if (tizen != null && start(tizen)) return id != null
        }
        if (raw != null) {
            val parsed = runCatching { Intent.parseUri(raw, Intent.URI_INTENT_SCHEME) }.getOrNull()
            if (parsed != null) {
                parsed.selector = null
                if (parsed.`package` == null && parsed.component == null) parsed.setPackage(p.pkg)
                if (start(parsed)) return true
            }
        }
        app(p.pkg)
        return false
    }

    /** Same card, opened in the official YouTube app (also for cards that came from SmartTube). */
    fun programInYouTube(p: Program): Boolean {
        val id = p.intentUri?.let { youtubeVideoId(it) }
        if (id != null && apps.isInstalled(Packages.YOUTUBE)) {
            val yt = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")).setPackage(Packages.YOUTUBE)
            if (start(yt)) return true
        }
        return program(p, openInTizenTube = false)
    }

    private fun start(intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        // Remember which app we just opened, so the home screen's "still playing" chip can offer to
        // go back to it even when the Home button service is switched off. The service writes the
        // same preference when it sees another app come to the front, so both sources agree.
        val pkg = intent.`package` ?: intent.component?.packageName
        if (pkg != null && pkg != context.packageName) {
            context.getSharedPreferences(HomeOverrideService.BOOT_PREFS, Context.MODE_PRIVATE)
                .edit().putString(HomeOverrideService.KEY_LAST_APP, pkg).apply()
        }
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("CalmStart", "Nothing handles $intent", e)
        false
    } catch (e: SecurityException) {
        Log.w("CalmStart", "Not allowed to start $intent", e)
        false
    }

    companion object {
        private val VIDEO_ID = Regex(
            "(?:[?&]v=|youtu\\.be/|vnd\\.youtube:|/watch/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])"
        )

        fun youtubeVideoId(text: String): String? =
            VIDEO_ID.find(text)?.groupValues?.get(1)
                ?: VIDEO_ID.find(Uri.decode(text))?.groupValues?.get(1)
    }
}
