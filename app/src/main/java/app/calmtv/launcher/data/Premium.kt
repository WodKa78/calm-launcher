package app.calmtv.launcher.data

import android.content.Context
import app.calmtv.launcher.BuildConfig

/** Test access is compiled into preview builds only. GitHub releases can include Studio without activating billing. */
class Premium(context: Context) {
    private val db = context.getSharedPreferences("access", Context.MODE_PRIVATE)
    val preview get() = BuildConfig.CHANNEL == "preview"
    val active get() = when(BuildConfig.CHANNEL) {
        "preview" -> db.getBoolean("test",true)
        "play" -> db.getBoolean("paid",false)
        else -> BuildConfig.STUDIO_INCLUDED || verify(db.getString("licence","").orEmpty())
    }
    fun test(enabled: Boolean) { if (preview) db.edit().putBoolean("test",enabled).apply() }
    fun storePurchase(value: Boolean) {
        if (BuildConfig.CHANNEL == "play") db.edit().putBoolean("paid",value).apply()
    }
    private fun verify(text:String):Boolean = runCatching {
        require(BuildConfig.CHANNEL=="direct" && BuildConfig.LICENCE_KEY.isNotBlank())
        val parts=text.split('.')
        require(parts.size==2)
        fun bytes(s:String)=android.util.Base64.decode(s,android.util.Base64.DEFAULT)
        val payload=bytes(parts[0])
        val key=java.security.KeyFactory.getInstance("RSA").generatePublic(java.security.spec.X509EncodedKeySpec(bytes(BuildConfig.LICENCE_KEY)))
        val signature=java.security.Signature.getInstance("SHA256withRSA")
        signature.initVerify(key)
        signature.update(payload)
        signature.verify(bytes(parts[1])) && String(payload,Charsets.UTF_8).matches(Regex("calm-premium-v1:[a-zA-Z0-9_-]{12,100}"))
    }.getOrDefault(false)
    fun importLicence(text:String):Boolean {
        if (!verify(text)) return false
        return db.edit().putString("licence",text).commit()
    }
}
