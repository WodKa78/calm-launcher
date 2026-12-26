package app.calmtv.launcher.data

import android.content.Context
import app.calmtv.launcher.BuildConfig

/** Test access is compiled into preview builds only. Production access requires a verified receipt. */
class Premium(context: Context) {
    private val db = context.getSharedPreferences("access", Context.MODE_PRIVATE)
    val preview get() = BuildConfig.CHANNEL == "preview"
    val active get() = if (preview) db.getBoolean("test",true) else db.getBoolean("paid",false)
    fun test(enabled: Boolean) { if (preview) db.edit().putBoolean("test",enabled).apply() }
    fun storePurchase(value: Boolean) {
        if (BuildConfig.CHANNEL == "play") db.edit().putBoolean("paid",value).apply()
    }
}
