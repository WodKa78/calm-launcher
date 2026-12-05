package app.calmtv.launcher.ui

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

/**
 * A light blur that works on every Android version (the system blur needs Android 12+):
 * shrink the picture, then scale it back up with smoothing.
 */
class SoftenTransformation(private val factor: Int = 6) : Transformation {
    override val cacheKey: String = "soften-$factor"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = (input.width / factor).coerceAtLeast(1)
        val h = (input.height / factor).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(input, w, h, true)
        // Two smooth steps up look softer than one big jump.
        val mid = Bitmap.createScaledBitmap(small, (w * factor / 2).coerceAtLeast(1), (h * factor / 2).coerceAtLeast(1), true)
        return Bitmap.createScaledBitmap(mid, input.width, input.height, true)
    }
}
