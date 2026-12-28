package app.calmtv.launcher

import android.app.Application
import app.calmtv.launcher.data.KodiAuth
import coil.ImageLoader
import coil.Coil
import coil.ImageLoaderFactory
import okhttp3.OkHttpClient

/** Sets up image loading so Kodi's local artwork (behind Kodi's sign-in) loads on cards too. */
class CalmApp : Application(), ImageLoaderFactory {
    fun resizeCache(enabled: Boolean) {
        Coil.setImageLoader(newImageLoader())
    }
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache { coil.memory.MemoryCache.Builder(this@CalmApp).maxSizePercent(if (app.calmtv.launcher.data.PrefsStore(this@CalmApp).settings.value.economy) 0.08 else 0.20).build() }
            .okHttpClient {
                OkHttpClient.Builder()
                    .addNetworkInterceptor { chain ->
                        val req = chain.request()
                        val cfg = KodiAuth.config
                        val header = KodiAuth.header()
                        if (header != null && req.url.scheme == "http" && req.url.encodedPath.startsWith("/image/") &&
                            req.url.host == cfg.host && req.url.port == cfg.port) {
                            chain.proceed(req.newBuilder().header("Authorization", header).build())
                        } else {
                            chain.proceed(req)
                        }
                    }
                    .build()
            }
            .build()
}
