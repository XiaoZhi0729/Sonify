package yos.music.player.ui.theme

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import me.tatarka.google.material.hct.Hct
import me.tatarka.google.material.palettes.TonalPalette
import me.tatarka.google.material.quantize.QuantizerCelebi
import me.tatarka.google.material.score.Score
import yos.music.player.data.objects.MediaViewModelObject

/**
 * 主题强调色来源。
 */
enum class AccentColorSource(val id: String) {
    Manual("manual"),
    Wallpaper("wallpaper"),
    Cover("cover");

    companion object {
        fun fromId(id: String): AccentColorSource =
            entries.firstOrNull { it.id == id } ?: Manual

        fun supportsWallpaper(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
            sdkInt >= Build.VERSION_CODES.S

        fun availableSources(sdkInt: Int = Build.VERSION.SDK_INT): List<AccentColorSource> =
            if (supportsWallpaper(sdkInt)) {
                listOf(Manual, Wallpaper, Cover)
            } else {
                listOf(Manual, Cover)
            }
    }
}

/**
 * 柔和莫奈表面配色方案，严格映射到 Sonify 的 ColorScheme 槽位：
 * - [background] / [surface]: 主页面底色
 * - [secondary]: 设置页与分组页背景（原 settingBack）
 * - [onSecondary]: 分组卡片底色（原 settingContainerBack）
 * - [onBackground] / [onSurface]: 主文字色
 */
@Immutable
data class MonetSurfacePalette(
    val background: Color,
    val surface: Color,
    val secondary: Color,
    val onSecondary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

/**
 * 当前生效的莫奈主题状态，供设置页实时预览，无需重复解码封面。
 */
@Immutable
data class MonetThemeStatus(
    val source: AccentColorSource,
    val livePrimary: Color,
    val isUsingFallback: Boolean,
)

/**
 * 使用 [compositionLocalOf] 而非 staticCompositionLocalOf：
 * 仅实际读取该状态的设置页色卡会在状态变化时重组，避免切歌/切色触发整个 App 重组。
 */
val LocalMonetThemeStatus = compositionLocalOf<MonetThemeStatus?> { null }

/**
 * 纯 Kotlin 小容量线程安全 LRU 缓存（兼容无 Android 运行时的 JVM 单测）。
 */
private class TinyLruCache<K, V>(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<K, V>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun getOrPut(key: K, compute: () -> V): V =
        map[key] ?: compute().also { map[key] = it }
}

/**
 * Sonify 莫奈色彩引擎（纯 Kotlin 色彩计算，可独立运行 JVM 单测）。
 */
object MonetThemeEngine {
    private const val QuantizeMaxColors = 32
    private const val ScoreFallbackSentinel = 0x00000001
    private const val NeutralChromaCutoff = 8.0
    private const val CoverSampleSizePx = 64
    private const val MaxQuantizePixels = CoverSampleSizePx * CoverSampleSizePx

    private val coverAccentCache = TinyLruCache<Long, Color>(64)
    private val surfacePaletteCache = TinyLruCache<Long, MonetSurfacePalette>(32)

    private fun cacheKey(argb: Int, darkTheme: Boolean): Long =
        (argb.toLong() shl 1) or if (darkTheme) 1L else 0L

    /**
     * 从像素数组提取封面种子 ARGB。
     * - 超过 [MaxQuantizePixels] 时按步进抽样，避免大图内存与聚类开销暴涨；
     * - 优先通过 QuantizerCelebi + Score 选出最具代表性的彩色主色；
     * - 若整图偏黑白灰，则回退到像素最多的中性聚类色。
     */
    fun extractCoverMonetSeed(pixels: IntArray): Int? {
        if (pixels.isEmpty()) return null
        val opaque = sampleOpaquePixels(pixels) ?: return null
        val clusters = QuantizerCelebi.quantize(opaque, QuantizeMaxColors)
        if (clusters.isEmpty()) return null

        val hasChromatic = clusters.keys.any { Hct.fromInt(it).chroma >= NeutralChromaCutoff }
        if (hasChromatic) {
            val scored = Score.score(
                clusters,
                /* desired = */ 1,
                /* fallbackColorArgb = */ ScoreFallbackSentinel,
                /* filter = */ true,
            ).firstOrNull()?.takeIf { it != ScoreFallbackSentinel }
            if (scored != null) return scored
        }

        // 灰阶/低饱和封面：取像素最多的聚类色作为中性种子
        return clusters.maxByOrNull { it.value }?.key
    }

    /**
     * 从 Bitmap 步进抽样至最多 64×64 像素再取色：
     * 即使 Coil 命中大图内存缓存，也只分配 ≤ 4096 项的 IntArray，零大图全量拷贝。
     */
    internal fun extractCoverMonetSeed(bitmap: Bitmap): Int? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val step = maxOf(1, maxOf(w, h) / CoverSampleSizePx)
        val outW = (w + step - 1) / step
        val outH = (h + step - 1) / step
        val sampled = IntArray(outW * outH)
        if (step == 1) {
            bitmap.getPixels(sampled, 0, w, 0, 0, w, h)
        } else {
            val rowBuf = IntArray(w)
            var dst = 0
            var y = 0
            while (y < h && dst < sampled.size) {
                bitmap.getPixels(rowBuf, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w && dst < sampled.size) {
                    sampled[dst++] = rowBuf[x]
                    x += step
                }
                y += step
            }
        }
        return extractCoverMonetSeed(sampled)
    }

    /**
     * 将封面原始种子色按 HCT 调校为高可读、Apple 质感的主题强调色（带缓存）。
     */
    fun resolveCoverAccent(seedArgb: Int, darkTheme: Boolean): Color =
        coverAccentCache.getOrPut(cacheKey(seedArgb, darkTheme)) {
            val hct = Hct.fromInt(seedArgb)
            if (hct.chroma < NeutralChromaCutoff) {
                val chroma = hct.chroma.coerceAtMost(6.0)
                val tone = if (darkTheme) 76.0 else 36.0
                Color(Hct.from(hct.hue, chroma, tone).toInt())
            } else {
                val chroma = hct.chroma.coerceIn(34.0, 68.0)
                val tone = if (darkTheme) 72.0 else 44.0
                Color(Hct.from(hct.hue, chroma, tone).toInt())
            }
        }

    /**
     * 根据任意种子色（预设色、自定义色、系统壁纸色、封面色）生成精简克制的柔和莫奈界面底色（带缓存）。
     */
    fun resolveMonetSurfaces(seedColor: Color, darkTheme: Boolean): MonetSurfacePalette =
        surfacePaletteCache.getOrPut(cacheKey(seedColor.toArgb(), darkTheme)) {
            val seedHct = Hct.fromInt(seedColor.toArgb())
            val isNeutral = seedHct.chroma < NeutralChromaCutoff
            val hue = seedHct.hue
            val neutralChroma = if (isNeutral) 0.0 else (seedHct.chroma * 0.16).coerceIn(4.0, 9.0)
            val variantChroma = if (isNeutral) 0.0 else (seedHct.chroma * 0.22).coerceIn(6.0, 12.0)
            val containerChroma = if (isNeutral) 4.0 else seedHct.chroma.coerceIn(20.0, 44.0)

            val neutral = TonalPalette.fromHueAndChroma(hue, neutralChroma)
            val variant = TonalPalette.fromHueAndChroma(hue, variantChroma)
            val primaryTone = TonalPalette.fromHueAndChroma(hue, containerChroma)

            if (darkTheme) {
                val bg = Color(neutral.tone(6))
                val onBg = Color(neutral.tone(95))
                MonetSurfacePalette(
                    background = bg,
                    surface = bg,
                    secondary = Color(neutral.tone(4)),
                    onSecondary = Color(variant.tone(13)),
                    onBackground = onBg,
                    onSurface = onBg,
                    primaryContainer = Color(primaryTone.tone(25)),
                    onPrimaryContainer = Color(primaryTone.tone(90)),
                )
            } else {
                val bg = Color(neutral.tone(98))
                val onBg = Color(neutral.tone(10))
                MonetSurfacePalette(
                    background = bg,
                    surface = bg,
                    secondary = Color(variant.tone(94)),
                    onSecondary = Color(neutral.tone(99)),
                    onBackground = onBg,
                    onSurface = onBg,
                    primaryContainer = Color(primaryTone.tone(90)),
                    onPrimaryContainer = Color(primaryTone.tone(15)),
                )
            }
        }

    private fun sampleOpaquePixels(pixels: IntArray): IntArray? {
        val step = maxOf(1, pixels.size / MaxQuantizePixels)
        var count = 0
        var i = 0
        while (i < pixels.size) {
            if ((pixels[i] ushr 24) >= 128) count++
            i += step
        }
        if (count == 0) return null
        if (step == 1 && count == pixels.size) return pixels
        val out = IntArray(count)
        var dst = 0
        i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            if ((p ushr 24) >= 128) {
                out[dst++] = p
            }
            i += step
        }
        return out
    }

    internal fun sampleSizePx(): Int = CoverSampleSizePx
}

private object CoverMonetSeedCache {
    private val cache = object : LruCache<String, Int>(64) {}

    fun get(key: String): Int? = cache.get(key)
    fun put(key: String, value: Int) {
        cache.put(key, value)
    }
}

private const val CoverSwitchDebounceMs = 120L

/**
 * 监听当前播放歌曲封面并异步提取莫奈种子色。
 * - [enabled] 为 false 时完全不订阅/不解码，零额外开销；
 * - 通过 `snapshotFlow + distinctUntilChanged + collectLatest` 隔离状态读取，
 *   切歌时不会先触发根主题无效重组，连切多首时自动取消中间封面的解码与聚类；
 * - 命中缓存时立即返回，未命中时 120ms 防抖后再解码，加载期间保持上一首种子色不闪烁；
 * - 队列为空（无封面 Uri）时返回 null，由调用方平滑回退至手动主题色。
 */
@Composable
internal fun rememberNowPlayingMonetSeed(enabled: Boolean): Int? {
    if (!enabled) return null

    val context = LocalContext.current
    val seedState = remember {
        mutableStateOf<Int?>(MediaViewModelObject.bitmap.value?.toString()?.let { CoverMonetSeedCache.get(it) })
    }

    LaunchedEffect(context) {
        snapshotFlow { MediaViewModelObject.bitmap.value }
            .distinctUntilChanged()
            .collectLatest { uri: Uri? ->
                val key = uri?.toString()
                if (uri == null || key == null) {
                    seedState.value = null
                    return@collectLatest
                }
                val cached = CoverMonetSeedCache.get(key)
                if (cached != null) {
                    seedState.value = cached
                    return@collectLatest
                }
                // 快速连切歌曲时跳过中间未缓存封面的解码与聚类
                delay(CoverSwitchDebounceMs)
                val extracted = runCatching {
                    withContext(Dispatchers.IO) {
                        val bitmap = context.imageLoader.execute(
                            ImageRequest.Builder(context)
                                .data(uri)
                                .allowHardware(false)
                                .size(MonetThemeEngine.sampleSizePx())
                                .build()
                        ).drawable?.toBitmap() ?: return@withContext null
                        MonetThemeEngine.extractCoverMonetSeed(bitmap)
                    }
                }.getOrNull()
                if (extracted != null) {
                    CoverMonetSeedCache.put(key, extracted)
                    seedState.value = extracted
                }
            }
    }

    return seedState.value
}
