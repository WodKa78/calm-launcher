package app.calmtv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import app.calmtv.launcher.data.TvRowsRepository
import app.calmtv.launcher.ui.LauncherApp

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionResult() }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            vm.onPackageChanged(intent.data?.schemeSpecificPart)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LauncherApp(vm, requestPermission = ::requestTvPermission) }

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
        if (!prefs.getBoolean("asked_tv_permission", false)) {
            prefs.edit().putBoolean("asked_tv_permission", true).apply()
            requestTvPermission()
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    /** Pressing Home while already on the launcher returns to the top of the home screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.goHome()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    private fun requestTvPermission() {
        runCatching { permissionRequest.launch(TvRowsRepository.PERMISSION) }
            .onFailure { vm.onPermissionResult() }
    }
}
