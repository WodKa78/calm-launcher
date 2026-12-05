package app.calmtv.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Packages {
    const val YOUTUBE = "com.google.android.youtube.tv"
    const val TIZENTUBE = "io.gh.reisxd.tizentube.cobalt"
    const val KODI = "org.xbmc.kodi"

    /** SmartTube builds: they publish your YouTube recommendations and subscriptions as rows. */
    val SMARTTUBE = setOf(
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.smarttubetv",
        "com.teamsmart.videomanager.tv",
    )

    /** Apps whose rows contain YouTube videos; their cards can open in TizenTube or YouTube. */
    val YOUTUBE_SOURCES = SMARTTUBE + YOUTUBE
}

data class AppInfo(
    val pkg: String,
    val label: String,
    /** The app's 320×180 TV banner, when it has one. */
    val banner: ImageBitmap?,
    val icon: ImageBitmap?,
    /** True when the app declares itself as a TV app (LEANBACK_LAUNCHER). */
    val isTvApp: Boolean,
)

class AppRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager

    suspend fun load(): List<AppInfo> = withContext(Dispatchers.IO) {
        val tvIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val phoneIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val tv = pm.queryIntentActivities(tvIntent, 0)
        val phone = pm.queryIntentActivities(phoneIntent, 0)
        val tvPackages = tv.map { it.activityInfo.packageName }.toSet()

        val result = LinkedHashMap<String, AppInfo>()
        for (ri in tv + phone) {
            val info = ri.activityInfo ?: continue
            val pkg = info.packageName
            if (pkg == context.packageName || result.containsKey(pkg)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            val banner = runCatching {
                (info.loadBanner(pm) ?: info.applicationInfo.loadBanner(pm))
                    ?.toBitmap(320, 180)?.asImageBitmap()
            }.getOrNull()
            val icon = runCatching { ri.loadIcon(pm).toBitmap(128, 128).asImageBitmap() }.getOrNull()
            result[pkg] = AppInfo(pkg, label, banner, icon, pkg in tvPackages)
        }
        result.values.sortedBy { it.label.lowercase() }
    }

    fun launchIntent(pkg: String): Intent? =
        pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)

    fun isInstalled(pkg: String): Boolean =
        runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
}
