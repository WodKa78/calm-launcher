package app.calmtv.launcher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Makes the remote's Home button open Calm Launcher on TVs where the default launcher can't be changed
 * (e.g. the NVIDIA Shield). It catches the Home key before the system handles it — the same approach
 * other TV launchers use. As a fallback it also reacts when a stock home screen opens.
 * Only the Home key is touched; every other key passes through, and no screen content is read.
 */
class HomeOverrideService : AccessibilityService() {
    private var lastLaunch = 0L
    private var homePackages: Set<String> = emptySet()
    private var homePackagesAt = 0L

    /**
     * Runs when Android (re)starts this service: after enabling it, after a reboot and after every update
     * of Calm Launcher. Right after an update, bring Calm Launcher back instead of the other home app.
     */
    override fun onServiceConnected() {
        super.onServiceConnected()
        refreshHomePackages()
        val prefs = getSharedPreferences(BOOT_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_RELAUNCH, false)) {
            prefs.edit().putBoolean(KEY_RELAUNCH, false).apply()
            launchCalm()
        }
    }

    /**
     * Real home-screen apps (stock launcher, Projectivy, …), except Calm Launcher itself.
     * Left out: Android's Settings app and other system apps that only carry a hidden backup home screen
     * (declared with a negative priority, used for a moment during startup), so opening them isn't mistaken
     * for another launcher taking over.
     */
    private fun refreshHomePackages() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val settingsApps = runCatching {
            packageManager.queryIntentActivities(Intent(Settings.ACTION_SETTINGS), 0).map { it.activityInfo.packageName }.toSet()
        }.getOrDefault(emptySet())
        val launchers = runCatching {
            packageManager.queryIntentActivities(home, 0)
                .filter { it.priority >= 0 }
                .map { it.activityInfo.packageName }
                .toSet()
        }.getOrDefault(emptySet())
        homePackages = (launchers + STOCK_HOMES) - settingsApps - NEVER_HOME - packageName
        homePackagesAt = SystemClock.elapsedRealtime()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) launchCalm()
        return true // swallow both down and up so the system home screen doesn't open
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        // Remember the last app that came to the front: the home screen's "still playing" chip names it.
        getSharedPreferences(BOOT_PREFS, MODE_PRIVATE).edit().putString(KEY_LAST_APP, pkg).apply()
        // Just updated: whatever screen Android shows next (the installer, or Settings that was open
        // before), bring Calm Launcher back once.
        val prefs = getSharedPreferences(BOOT_PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_RELAUNCH, false)) {
            prefs.edit().putBoolean(KEY_RELAUNCH, false).apply()
            launchCalm()
            return
        }
        if (SystemClock.elapsedRealtime() - homePackagesAt > 10 * 60 * 1000L) refreshHomePackages()
        // Another home screen came up by itself (after an update, a reboot, or its own Home handling):
        // put Calm Launcher back in front.
        if (pkg in homePackages) launchCalm()
    }

    private fun launchCalm() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < 700) return
        lastLaunch = now
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() = Unit

    companion object {
        const val BOOT_PREFS = "calm_launcher_boot"
        const val KEY_RELAUNCH = "relaunch_after_update"

        /** The last app that was in front (package name), for the launcher's "still playing" chip. */
        const val KEY_LAST_APP = "last_foreground_app"

        /** System apps that are never treated as another launcher. */
        val NEVER_HOME = setOf(
            "android",
            "com.android.settings",
            "com.android.tv.settings",
            "com.android.provision",
            "com.google.android.tungsten.setupwraith",
            "com.google.android.apps.tv.launcherx.setup",
        )

        val STOCK_HOMES = setOf(
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.google.android.apps.tv.launcherx",
        )

        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, HomeOverrideService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return false
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
