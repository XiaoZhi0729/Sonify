package yos.music.player.ui.navigation

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import me.tatarka.google.material.hct.Hct
import me.tatarka.google.material.palettes.TonalPalette
import kotlin.math.roundToInt

@Immutable
internal data class ArtistSecondaryTextStyle(
    val color: Color,
    val useOverlayEffect: Boolean
)

/** 纯 Kotlin 小缓存：避免同帧几十条歌曲行重复跑 HCT 转换，同时兼容无 Android 运行时的 JVM 单测。 */
private object SecondaryStyleCache {
    private const val MAX_ENTRIES = 64
    private val map = object : LinkedHashMap<Long, ArtistSecondaryTextStyle>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ArtistSecondaryTextStyle>): Boolean =
            size > MAX_ENTRIES
    }

    fun get(argb: Int, maxChroma: Double, onCardSurface: Boolean): ArtistSecondaryTextStyle? = synchronized(map) {
        map[key(argb, maxChroma, onCardSurface)]
    }

    fun put(argb: Int, maxChroma: Double, onCardSurface: Boolean, value: ArtistSecondaryTextStyle) = synchronized(map) {
        map[key(argb, maxChroma, onCardSurface)] = value
    }

    private fun key(argb: Int, maxChroma: Double, onCardSurface: Boolean): Long =
        (argb.toLong() shl 17) or
            (((maxChroma * 10.0).roundToInt().toLong() and 0xFFFFL) shl 1) or
            (if (onCardSurface) 1L else 0L)
}

/**
 * 稳定持有人：详情页通过 [LocalBackdropSecondaryText] 提供动态底色对应的次级文字样式，
 * 仅在叶子文字节点读取 `.meta()` / `.body()`，动画期间不触发整页重组。
 */
@Stable
internal class BackdropSecondaryTextSource(
    metaProvider: () -> ArtistSecondaryTextStyle?,
    bodyProvider: () -> ArtistSecondaryTextStyle?
) {
    private val metaState = mutableStateOf(metaProvider)
    private val bodyState = mutableStateOf(bodyProvider)

    fun update(
        metaProvider: () -> ArtistSecondaryTextStyle?,
        bodyProvider: () -> ArtistSecondaryTextStyle?
    ) {
        metaState.value = metaProvider
        bodyState.value = bodyProvider
    }

    fun meta(): ArtistSecondaryTextStyle? = metaState.value()
    fun body(): ArtistSecondaryTextStyle? = bodyState.value()
}

internal val LocalBackdropSecondaryText = compositionLocalOf<BackdropSecondaryTextSource?> { null }

@Composable
internal fun rememberBackdropSecondaryTextSource(
    metaProvider: () -> ArtistSecondaryTextStyle?,
    bodyProvider: () -> ArtistSecondaryTextStyle? = metaProvider
): BackdropSecondaryTextSource {
    val holder = remember { BackdropSecondaryTextSource(metaProvider, bodyProvider) }
    holder.update(metaProvider, bodyProvider)
    return holder
}

/**
 * 读取当前页面背景对应的副标题文字样式：
 * 1. 优先使用详情页显式提供的 [LocalBackdropSecondaryText]（艺人页/专辑页/独立歌单页）；
 * 2. 其次使用四大 Tab 的 [LocalPageGradient]（开启「封面取色背景」时）；
 * 3. 无彩色背景时原样回退到 [defaultColor]，保持原有中性灰阶。
 */
@Composable
internal fun rememberBackdropSecondaryTextStyle(
    defaultAlpha: Float = 0.5f,
    defaultColor: Color = LocalContentColor.current.copy(alpha = defaultAlpha),
    useBodyChroma: Boolean = false
): ArtistSecondaryTextStyle {
    val customSource = LocalBackdropSecondaryText.current
    val custom = if (customSource != null) {
        if (useBodyChroma) customSource.body() else customSource.meta()
    } else null
    if (custom != null) return custom

    val gradient = LocalPageGradient.current?.current()
    val gradientColor = if (useBodyChroma) {
        gradient?.backdropSecondaryBodyText ?: gradient?.backdropSecondaryText
    } else {
        gradient?.backdropSecondaryText
    }
    if (gradientColor != null) {
        return ArtistSecondaryTextStyle(gradientColor, useOverlayEffect = false)
    }

    return ArtistSecondaryTextStyle(defaultColor, useOverlayEffect = false)
}

/**
 * 根据页面/卡片底色派生次级文字样式：
 * - 底色本身带色相（HCT 色度 ≥ 8）时，按底色色相生成同色系 HCT 文字色，确保至少 4.5:1 对比度；
 * - [onCardSurface] = true 时用于带有胶囊底衬的卡片（允许更高色度与明度层次）；
 * - [onCardSurface] = false 时用于直接铺在淡彩背景上的裸字，收轻色度与明度避免抢夺主标题；
 * - 黑白灰或低饱和兜底底色保持原本中性灰/半透明白 + Plus 微光，避免凭空生出彩色。
 */
internal fun artistSecondaryTextStyle(
    surfaceColor: Color,
    maxChroma: Double = 16.0,
    onCardSurface: Boolean = false
): ArtistSecondaryTextStyle {
    val argb = surfaceColor.toArgb()
    SecondaryStyleCache.get(argb, maxChroma, onCardSurface)?.let { return it }

    val bgLum = surfaceColor.luminance().toDouble()
    val lightSurface = bgLum > 0.179
    val hct = Hct.fromInt(argb)
    val style = if (hct.chroma < 8.0) {
        if (lightSurface) {
            ArtistSecondaryTextStyle(Color(0xFF161616).copy(alpha = 0.55f), useOverlayEffect = false)
        } else {
            ArtistSecondaryTextStyle(Color.White.copy(alpha = 0.45f), useOverlayEffect = true)
        }
    } else {
        val targetChroma = if (onCardSurface) {
            (hct.chroma * 1.6).coerceIn(14.0, maxChroma)
        } else {
            (hct.chroma * 1.05).coerceIn(10.0, maxChroma)
        }
        val targetTone = if (lightSurface) {
            val maxTextLum = ((bgLum + 0.05) / 4.5 - 0.05).coerceAtLeast(0.0)
            val baseTone = if (onCardSurface) 40.0 else 45.0
            val maxClamp = if (onCardSurface) 42.0 else 46.0
            minOf(baseTone, luminanceToTone(maxTextLum)).coerceIn(0.0, maxClamp)
        } else {
            val minTextLum = (4.5 * (bgLum + 0.05) - 0.05).coerceAtMost(1.0)
            val baseTone = if (onCardSurface) 75.0 else 66.0
            val minClamp = if (onCardSurface) 72.0 else 64.0
            maxOf(baseTone, luminanceToTone(minTextLum)).coerceIn(minClamp, 100.0)
        }
        val tintedArgb = TonalPalette.fromHueAndChroma(hct.hue, targetChroma).tone(targetTone.roundToInt())
        ArtistSecondaryTextStyle(Color(tintedArgb), useOverlayEffect = false)
    }
    SecondaryStyleCache.put(argb, maxChroma, onCardSurface, style)
    return style
}

private fun luminanceToTone(y: Double): Double {
    val clamped = y.coerceIn(0.0, 1.0)
    val f = if (clamped > 216.0 / 24389.0) {
        Math.cbrt(clamped)
    } else {
        (24389.0 / 27.0 * clamped + 16.0) / 116.0
    }
    return (116.0 * f - 16.0).coerceIn(0.0, 100.0)
}

/** Raw artwork color and gentle RGB variants; no theme-driven HSV clipping. */
@Immutable
data class ArtistArtworkColors(
    val accent: Color,
    val bright: Color,
    val dark: Color
) {
    val content: Color
        get() = if (accent.luminance() > 0.179f) Color(0xFF161616) else Color.White

    companion object {
        fun fromRgb(rgb: Int?, isDark: Boolean): ArtistArtworkColors {
            val accent = rgb?.let(::Color)
                ?: if (isDark) Color(0xFF1B1B1D) else Color(0xFFF2F2F4)
            return ArtistArtworkColors(
                accent = accent,
                bright = lerp(accent, Color.White, 0.16f),
                dark = lerp(accent, Color.Black, 0.16f)
            )
        }
    }
}

/**
 * 无照片歌手的稳定身份派生色。酷狗对未上传头像的歌手返回空 url，取色链路整条失效，
 * 页面退化为主题兜底色（见 fromRgb）——这就是「歌手页白板、且没有背景色」的根因。
 * 以艺人稳定标识（优先 artistId，退化为名字）派生一个受控色相的实色冒充「提取色」，
 * 喂回既有调色板链路，使整页背景 / 文字色 / 底栏遮罩 / 子页面配色全部自动生效。
 *
 * 同一 seed 恒得同色（String.hashCode 由 Java 规范固定，跨进程/重启稳定）；相邻数值
 * artistId 的哈希步长恒定，色相天然散开不聚集。明度刻意压在中低区间：hero 歌手名与
 * 各文字层在白底上会发淡，且 ArtistArtworkColors.content 因此判定为白字，与既有观感一致；
 * 深色模式再压一档，保证同一歌手在深浅主题下同色相、深浅分明。
 */
internal fun artistIdentityRgb(seed: String, isDark: Boolean): Int {
    val h = seed.hashCode()
    val hue = (((h % 360) + 360) % 360).toFloat()
    val saturation = 0.34f + ((h ushr 8) % 18) / 100f
    val value = if (isDark) 0.30f + ((h ushr 16) % 10) / 100f
                else 0.44f + ((h ushr 16) % 10) / 100f
    return hsvToArgb(hue, saturation, value)
}

/** 纯 Kotlin HSV→ARGB；不依赖 android.graphics，供本地 JVM 单测直接调用。 */
private fun hsvToArgb(hue: Float, saturation: Float, value: Float): Int {
    val h = ((hue % 360f) + 360f) % 360f / 60f
    val sector = h.toInt()
    val f = h - sector
    val p = value * (1f - saturation)
    val q = value * (1f - saturation * f)
    val t = value * (1f - saturation * (1f - f))
    val (r, g, b) = when (sector) {
        0 -> Triple(value, t, p)
        1 -> Triple(q, value, p)
        2 -> Triple(p, value, t)
        3 -> Triple(p, q, value)
        4 -> Triple(t, p, value)
        else -> Triple(value, p, q)
    }
    return (0xFF shl 24) or
        ((r * 255f).roundToInt() shl 16) or
        ((g * 255f).roundToInt() shl 8) or
        (b * 255f).roundToInt()
}
