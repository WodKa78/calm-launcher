package app.calmtv.launcher

import android.app.Application
import app.calmtv.launcher.data.KodiAuth
import coil.ImageLoader
import coil.ImageLoaderFactory
import okhttp3.OkHttpClient

/** Sets up image loading so Kodi's local artwork (behind Kodi's sign-in) loads on cards too. */
class CalmApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val req = chain.request()
                        val cfg = KodiAuth.config
                        val header = KodiAuth.header()
                        if (header != null && req.url.host == cfg.host && req.url.port == cfg.port) {
                            chain.proceed(req.newBuilder().header("Authorization", header).build())
                        } else {
                            chain.proceed(req)
                        }
                    }
                    .build()
            }
            .build()
}
