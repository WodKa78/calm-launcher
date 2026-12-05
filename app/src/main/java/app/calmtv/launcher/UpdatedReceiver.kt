package app.calmtv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Android sends this right after Calm Launcher has been updated. Ask the Home button service to bring
 * Calm Launcher back once it restarts, and try to open it straight away as well.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        context.getSharedPreferences(HomeOverrideService.BOOT_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(HomeOverrideService.KEY_RELAUNCH, true).apply()
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(open) } // may be blocked by Android; the service then takes over
    }
}
