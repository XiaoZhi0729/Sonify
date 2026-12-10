package yos.music.player.ui.widgets.vinyl

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.tatarka.google.material.hct.Hct
import me.tatarka.google.material.quantize.QuantizerCelebi
import me.tatarka.google.material.score.Score
import java.util.concurrent.ConcurrentHashMap

internal data class VinylCoverQuantization(
    val seed: Int,
    val quantizedColors: Map<Int, Int>,
)

internal object VinylPaletteExtractor {
    private const val Tag = "VinylPalette"
    private const val SamplePx = 96
    private const val MaxColors = 64
    private const val ScoreFallbackSentinel = 0x00000000
    private const val MaxCacheEntries = 128

    private val cache = ConcurrentHashMap<String, VinylCoverQuantization>()

    fun cached(coverKey: String): VinylCoverQuantization? = cache[coverKey]

    suspend fun extract(
        context: Context,
        coverKey: String,
        artworkData: Any?,
    ): VinylCoverQuantization? {
        if (coverKey.isEmpty() || artworkData == null) return null
        cache[coverKey]?.let { return it }
        return withContext(Dispatchers.Default) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkData)
                    .size(SamplePx)
                    .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                    ?: return@withContext null
                val bitmap = result.drawable.toBitmap()
                val quantization = quantizeBitmap(bitmap) ?: return@withContext null
                if (cache.size >= MaxCacheEntries) {
                    cache.clear()
                }
                cache[coverKey] = quantization
                quantization
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(Tag, "Failed to extract vinyl cover quantization for $coverKey", error)
                null
            }
        }
    }

    internal fun quantizeBitmap(bitmap: Bitmap): VinylCoverQuantization? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val sampled = if (maxOf(width, height) > SamplePx) {
            val scale = SamplePx.toFloat() / maxOf(width, height).toFloat()
            bitmap.scale(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
            )
        } else {
            bitmap
        }
        val pixels = IntArray(sampled.width * sampled.height)
        sampled.getPixels(pixels, 0, sampled.width, 0, 0, sampled.width, sampled.height)
        return quantizePixels(pixels)
    }

    internal fun quantizePixels(pixels: IntArray): VinylCoverQuantization? {
        if (pixels.isEmpty()) return null
        val opaque = IntArray(pixels.size)
        var count = 0
        for (pixel in pixels) {
            if ((pixel ushr 24) >= 0x80) {
                opaque[count++] = pixel or 0xFF000000.toInt()
            }
        }
        if (count == 0) return null
        val trimmed = if (count == opaque.size) opaque else opaque.copyOf(count)
        val clusters = QuantizerCelebi.quantize(trimmed, MaxColors)
        if (clusters.isEmpty()) return null

        val scored = Score.score(
            clusters,
            /* desired = */ 1,
            /* fallbackColorArgb = */ ScoreFallbackSentinel,
            /* filter = */ true,
        ).firstOrNull()?.takeIf { it != ScoreFallbackSentinel }

        val seed = scored ?: run {
            var toneSum = 0.0
            var popSum = 0.0
            for ((argb, pop) in clusters) {
                if (pop <= 0) continue
                toneSum += Hct.fromInt(argb).tone * pop
                popSum += pop
            }
            val avgTone = if (popSum > 0.0) (toneSum / popSum).coerceIn(0.0, 100.0) else 50.0
            Hct.from(0.0, 0.0, avgTone).toInt()
        }

        return VinylCoverQuantization(seed = seed, quantizedColors = clusters)
    }
}
