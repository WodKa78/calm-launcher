package app.calmtv.launcher

import android.content.BroadcastReceiver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.role.RoleManager
import android.os.Build
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import app.calmtv.launcher.ui.TextKind
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import app.calmtv.launcher.data.TvRowsRepository
import app.calmtv.launcher.ui.LauncherApp

open class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    var sleeping by androidx.compose.runtime.mutableStateOf(false)
        private set
    private var wakeKey = -1
    private val idle = Runnable {
        val state = vm.ui.value
        if (state.screen == Screen.HOME && state.overlay == null && state.moving == null && hasWindowFocus()) sleeping = true
    }

    fun activateAmbient() {
        window.decorView.removeCallbacks(idle)
        sleeping = true
    }

    private fun resetIdle() {
        sleeping = false
        window.decorView.removeCallbacks(idle)
        val minutes = vm.ui.value.settings.idleMinutes
        if (minutes > 0) window.decorView.postDelayed(idle, minutes * 60000L)
    }
    override fun onPause() {
        window.decorView.removeCallbacks(idle)
        sleeping = false
        wakeKey = -1
        super.onPause()
    }
    override fun onUserInteraction() {
        super.onUserInteraction()
        if (!sleeping) resetIdle()
    }
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (sleeping) { resetIdle(); return true }
        return super.dispatchTouchEvent(event)
    }

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionResult() }

    private val defaultHomeRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onDefaultRequestFinished(launched = true) }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            vm.onPackageChanged(intent.data?.schemeSpecificPart)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.CHANNEL == "preview" && savedInstanceState == null) vm.show(Screen.STUDIO)
        setContent {
            LauncherApp(
                vm,
                promptText = ::promptText,
                requestPermission = ::requestTvPermission,
                makeDefault = ::makeDefaultLauncher,
                openAccessibilitySettings = ::openAccessibilitySettings,
                ambientActive = sleeping,
                activateAmbient = ::activateAmbient,
            )
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)

        // First start: ask once for the permission that lets us read other apps' rows.
        val prefs = getSharedPreferences("calm_launcher_boot", MODE_PRIVATE)
        if (BuildConfig.CHANNEL != "preview" && !prefs.getBoolean("asked_tv_permission", false)) {
            prefs.edit().putBoolean("asked_tv_permission", true).apply()
            requestTvPermission()
        }
    }

    /**
     * Compose screens don't make Android's navigation sounds by themselves, so play them here whenever an
     * arrow key was handled. View.playSoundEffect respects the system "Sound effects" setting.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (sleeping) { wakeKey = event.keyCode; resetIdle() }
        if (event.keyCode == wakeKey) {
            if (event.action == KeyEvent.ACTION_UP) wakeKey = -1
            return true
        }
        resetIdle()
        val handled = super.dispatchKeyEvent(event)
        if (handled && event.action == KeyEvent.ACTION_DOWN) {
            val sound = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> SoundEffectConstants.NAVIGATION_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> SoundEffectConstants.NAVIGATION_DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> SoundEffectConstants.NAVIGATION_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> SoundEffectConstants.NAVIGATION_RIGHT
                else -> null
            }
            if (sound != null) window.decorView.playSoundEffect(sound)
        }
        return handled
    }

    override fun onResume() {
        super.onResume()
        resetIdle()
        // We're in front: no need for the service to reopen us after an update anymore.
        getSharedPreferences(HomeOverrideService.BOOT_PREFS, MODE_PRIVATE)
            .edit().putBoolean(HomeOverrideService.KEY_RELAUNCH, false).apply()
        vm.onResume()
    }

    /** Pressing Home while already on the launcher returns to the top of the home screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resetIdle()
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.goHome()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    /**
     * Asks Android to make this the default home app: the system "default home app" dialog where it exists
     * (Android 10+), else the Home settings screen. Many TVs, including the Shield, offer neither.
     */
    private fun makeDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                val ok = runCatching { defaultHomeRequest.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }.isSuccess
                if (ok) return
            }
        }
        val ok = runCatching { defaultHomeRequest.launch(Intent(Settings.ACTION_HOME_SETTINGS)) }.isSuccess
        if (!ok) vm.onDefaultRequestFinished(launched = false)
    }

    private fun openAccessibilitySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    /** Android's own text dialog: works with the TV's on-screen keyboard and voice input. */
    private fun promptText(title: String, current: String, kind: TextKind, onDone: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            setSelection(text.length)
            isSingleLine = true
            inputType = when (kind) {
                TextKind.NUMBER -> InputType.TYPE_CLASS_NUMBER
                TextKind.PASSWORD -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                TextKind.TEXT -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Save") { _, _ -> onDone(input.text.toString()) }
            .setNegativeButton("Cancel", null)
            .show()
        input.requestFocus()
    }

    private fun requestTvPermission() {
        runCatching { permissionRequest.launch(TvRowsRepository.PERMISSION) }
            .onFailure { vm.onPermissionResult() }
    }
}
