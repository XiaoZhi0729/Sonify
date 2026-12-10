package yos.music.player.ui.navigation

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.google.material.hct.Hct
import me.tatarka.google.material.palettes.TonalPalette
import me.tatarka.google.material.quantize.QuantizerCelebi
import me.tatarka.google.material.score.Score
import yos.music.player.data.NormalSaver
import yos.music.player.ui.theme.isFlamingoInDarkMode
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 详情页（歌单 / 专辑 / 排行榜）统一感知取色体系（HCT TonalPalette）。
 *
 * 融合 Cirro 的 `CoverPalette` + `CoverBrightness` 算法与 Sonify 的 Apple/Mochi 视觉语汇：
 * 1. 96px 缩图 → QuantizerCelebi(64) 聚类 → 整图加权平均 HCT Tone 判深浅；
 * 2. Score 精选主色，彩度钳制至 [SeedChromaCap] 避免红橙爆亮、黑白灰封面退回纯中性灰；
 * 3. 深色封面（coverAverageTone < [DarkCoverToneThreshold]）恒定深色页，
 *    浅色封面随 App 深浅主题切换（深色模式永不刺眼泛白，浅色模式通透粉彩丝绸底）；
 * 4. 独立采样居中方形封面顶部 12% 相对亮度 [DetailPaletteSeed.topLuminance]，
 *    驱动全屏封面下状态栏黑白图标与顶栏按钮自适应。
 */

private const val SampleMaxPx = 96
private const val QuantizeMaxColors = 64
private const val SeedChromaCap = 36.0
private const val BgDarkChromaCap = 28.0
private const val SecondaryDarkChromaCap = 24.0
private const val SecondaryLightChromaCap = 26.0
private const val BodyChromaCap = 18.0
private const val NeutralChromaCutoff = 5.0
private const val DarkCoverToneThreshold = 42.0
private const val ScoreFallbackSentinel = 0x00000000

/** HCT 明度档位（深色页 vs 浅色页）。 */
private const val BgToneDark = 22
private const val BgToneDarkForBrightCover = 29
private const val BgToneDarkNeutral = 12
private const val BgToneLight = 88
private const val BgToneLightNeutral = 96
private const val ContentToneLight = 12
private const val SecondaryToneDark = 80
private const val SecondaryToneDarkLifted = 84
private const val SecondaryToneLight = 38
private const val PlayPillBgToneDark = 98
private const val PlayPillFgToneDark = 16
private const val PlayPillBgToneLight = 22
private const val RoundBgToneDark = 36
private const val RoundBgToneDarkLifted = 42
private const val RoundFgToneDark = 95
private const val RoundBgToneLight = 78
private const val RoundFgToneLight = 20
private const val DividerToneDark = 80
private const val DividerToneLight = 30

/** 深色模式下遇亮封面时的柔光暗房参数（平均明度 <= 48 零干预，48..96 线性柔和过渡）。 */
private const val BrightCoverDimStartTone = 48.0
private const val BrightCoverDimEndTone = 96.0
private const val MaxBrightCoverDimAlpha = 0.20f

/**
 * 计算「深色页面 + 亮封面」的柔光暗房强度（`0f..1f`）：
 * - 浅色页面恒为 `0f`，100% 保持原图通透；
 * - 封面平均明度 <= 48（暗封面）恒为 `0f`，零干预；
 * - 封面平均明度 48..96 线性攀升至 `1f`，同步驱动封面柔光压暗、超长过渡幕与深色底盘微抬。
 */
internal fun computeBrightCoverInDarkFactor(
    seed: DetailPaletteSeed?,
    isDarkPage: Boolean,
): Float {
    if (!isDarkPage || seed == null) return 0f
    val tone = seed.coverAverageTone
    if (tone <= BrightCoverDimStartTone) return 0f
    return ((tone - BrightCoverDimStartTone) / (BrightCoverDimEndTone - BrightCoverDimStartTone))
        .toFloat()
        .coerceIn(0f, 1f)
}

/** 根据柔光暗房系数换算封面整图的温和暗调叠层透明度（上限 20%）。 */
internal fun computeHeroCoverDimAlpha(brightDarkFactor: Float): Float =
    brightDarkFactor.coerceIn(0f, 1f) * MaxBrightCoverDimAlpha

@Immutable
data class DetailPaletteSeed(
    val seedArgb: Int,
    val coverAverageTone: Double,
    val isCoverDark: Boolean,
    val topLuminance: Double?,
    val isNeutral: Boolean,
)

@Immutable
data class DetailResolvedColors(
    val bgColor: Color,
    val contentColor: Color,
    val secondaryTextColor: Color,
    val bodyTextColor: Color,
    val secondaryUseOverlay: Boolean,
    val playPillBg: Color,
    val playPillFg: Color,
    val roundButtonBg: Color,
    val roundButtonFg: Color,
    val roundButtonBorder: Color,
    val dividerColor: Color,
    val isDarkPage: Boolean,
    val hasCoverSeed: Boolean,
    val topLuminance: Double?,
    val topBarAccentTint: Color?,
) {
    internal fun secondaryMetaStyle(): ArtistSecondaryTextStyle =
        ArtistSecondaryTextStyle(secondaryTextColor, useOverlayEffect = secondaryUseOverlay)

    internal fun secondaryBodyStyle(): ArtistSecondaryTextStyle =
        ArtistSecondaryTextStyle(bodyTextColor, useOverlayEffect = secondaryUseOverlay)
}

/** 从已解码像素数组提取感知种子（纯 Kotlin，可直接用于 JVM 单测）。 */
internal fun extractDetailPaletteSeed(
    pixels: IntArray,
    width: Int,
    height: Int,
): DetailPaletteSeed? {
    if (width <= 0 || height <= 0 || pixels.size < width.toLong() * height) return null
    val opaque = filterOpaquePixels(pixels, width * height) ?: return null
    val clusters = QuantizerCelebi.quantize(opaque, QuantizeMaxColors)
    if (clusters.isEmpty()) return null

    val coverTone = weightedAverageTone(clusters) ?: return null
    val hasChromaticCluster = clusters.keys.any { Hct.fromInt(it).chroma >= NeutralChromaCutoff }
    val scored = if (hasChromaticCluster) {
        Score.score(
            clusters,
            /* desired = */ 1,
            /* fallbackColorArgb = */ ScoreFallbackSentinel,
            /* filter = */ true,
        ).firstOrNull()?.takeIf { it != ScoreFallbackSentinel }
    } else null

    val scoredHct = scored?.let { Hct.fromInt(it) }
    val isNeutral = scoredHct == null || scoredHct.chroma < NeutralChromaCutoff
    val seedArgb = if (isNeutral) {
        Hct.from(0.0, 0.0, coverTone.coerceIn(0.0, 100.0)).toInt()
    } else {
        scored
    }

    return DetailPaletteSeed(
        seedArgb = seedArgb,
        coverAverageTone = coverTone,
        isCoverDark = coverTone < DarkCoverToneThreshold,
        topLuminance = computeCoverTopLuminance(pixels, width, height),
        isNeutral = isNeutral,
    )
}

/** 居中 1:1 方形裁切顶部 12% 区域的相对亮度（0..1），用于状态栏黑白图标判定。 */
internal fun computeCoverTopLuminance(
    pixels: IntArray,
    width: Int,
    height: Int,
): Double? {
    if (width <= 0 || height <= 0 || pixels.size < width.toLong() * height) return null
    val side = minOf(width, height)
    val left = (width - side) / 2
    val top = (height - side) / 2
    val rows = (side * 0.12).roundToInt().coerceAtLeast(1)

    fun linear(channel: Int): Double {
        val v = channel / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    var sum = 0.0
    var weight = 0.0
    for (y in top until (top + rows).coerceAtMost(height)) {
        val rowOffset = y * width
        for (x in left until (left + side).coerceAtMost(width)) {
            val c = pixels[rowOffset + x]
            val a = ((c ushr 24) and 0xFF) / 255.0
            if (a <= 0.0) continue
            val lum = 0.2126 * linear((c ushr 16) and 0xFF) +
                0.7152 * linear((c ushr 8) and 0xFF) +
                0.0722 * linear(c and 0xFF)
            sum += a * lum
            weight += a
        }
    }
    return if (weight > 0.0) sum / weight else null
}

/**
 * 根据种子色与当前应用深浅主题生成整页和谐的 HCT 视觉槽位。
 *
 * [fallbackRgb] 用于「从歌手页进入专辑页、专辑封面尚在解码」等场景：
 * 以来源色合成一个临时种子，避免首帧闪回纯白/纯黑。
 */
internal fun resolveDetailColors(
    seed: DetailPaletteSeed?,
    isAppDark: Boolean,
    fallbackRgb: Int? = null,
): DetailResolvedColors {
    val effectiveSeed = seed ?: fallbackRgb?.let { rgb ->
        val hct = Hct.fromInt(rgb)
        DetailPaletteSeed(
            seedArgb = rgb,
            coverAverageTone = hct.tone,
            isCoverDark = hct.tone < DarkCoverToneThreshold,
            topLuminance = null,
            isNeutral = hct.chroma < NeutralChromaCutoff,
        )
    }

    if (effectiveSeed == null) {
        val isDark = isAppDark
        val bg = if (isDark) Color(0xFF141416) else Color(0xFFF5F5F7)
        val content = if (isDark) Color.White else Color(0xFF161616)
        return DetailResolvedColors(
            bgColor = bg,
            contentColor = content,
            secondaryTextColor = content.copy(alpha = if (isDark) 0.58f else 0.55f),
            bodyTextColor = content.copy(alpha = if (isDark) 0.55f else 0.52f),
            secondaryUseOverlay = isDark,
            playPillBg = if (isDark) Color.White else Color(0xFF1C1C1E),
            playPillFg = if (isDark) Color(0xFF161616) else Color.White,
            roundButtonBg = content.copy(alpha = if (isDark) 0.16f else 0.10f),
            roundButtonFg = content,
            roundButtonBorder = Color.White.copy(alpha = if (isDark) 0.12f else 0.25f),
            dividerColor = content.copy(alpha = if (isDark) 0.14f else 0.12f),
            isDarkPage = isDark,
            hasCoverSeed = false,
            topLuminance = null,
            topBarAccentTint = null,
        )
    }

    val isDarkPage = effectiveSeed.isCoverDark || isAppDark
    val brightDarkFactor = computeBrightCoverInDarkFactor(effectiveSeed, isDarkPage)
    val hct = Hct.fromInt(effectiveSeed.seedArgb)
    val neutral = effectiveSeed.isNeutral || hct.chroma < NeutralChromaCutoff

    if (neutral) {
        val bg = if (isDarkPage) {
            // 深色模式遇纯白/极亮灰阶封面时，将炭黑底柔和微抬至高级深炭灰（严格 R==G==B 零偏色），
            // 缩小与亮封面的明度落差，同时保持 >10:1 白字对比度。
            val channel = (0x1B + ((0x3E - 0x1B) * brightDarkFactor)).roundToInt().coerceIn(0x1B, 0x3E)
            Color(channel, channel, channel)
        } else {
            Color(0xFFF5F5F5)
        }
        val content = if (isDarkPage) Color.White else Color(0xFF161616)
        return DetailResolvedColors(
            bgColor = bg,
            contentColor = content,
            secondaryTextColor = content.copy(alpha = if (isDarkPage) 0.62f else 0.55f),
            bodyTextColor = content.copy(alpha = if (isDarkPage) 0.58f else 0.52f),
            secondaryUseOverlay = isDarkPage,
            playPillBg = if (isDarkPage) Color.White else Color(0xFF1C1C1E),
            playPillFg = if (isDarkPage) Color(0xFF161616) else Color.White,
            roundButtonBg = if (isDarkPage) {
                Color.White.copy(alpha = 0.16f + 0.04f * brightDarkFactor)
            } else {
                Color.Black.copy(alpha = 0.09f)
            },
            roundButtonFg = content,
            roundButtonBorder = if (isDarkPage) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.35f),
            dividerColor = content.copy(alpha = if (isDarkPage) 0.14f else 0.12f),
            isDarkPage = isDarkPage,
            hasCoverSeed = true,
            topLuminance = effectiveSeed.topLuminance,
            topBarAccentTint = null,
        )
    }

    val hue = hct.hue
    val baseChroma = minOf(hct.chroma, SeedChromaCap)
    val primaryPalette = TonalPalette.fromHueAndChroma(hue, baseChroma)
    val bgPalette = if (isDarkPage) {
        TonalPalette.fromHueAndChroma(hue, minOf(baseChroma, BgDarkChromaCap))
    } else {
        primaryPalette
    }
    val secondaryPalette = TonalPalette.fromHueAndChroma(
        hue,
        minOf(baseChroma, if (isDarkPage) SecondaryDarkChromaCap else SecondaryLightChromaCap),
    )
    val bodyPalette = TonalPalette.fromHueAndChroma(hue, minOf(baseChroma, BodyChromaCap))

    val darkBgTone = (BgToneDark + (BgToneDarkForBrightCover - BgToneDark) * brightDarkFactor).roundToInt()
    val darkSecondaryTone = (SecondaryToneDark + (SecondaryToneDarkLifted - SecondaryToneDark) * brightDarkFactor).roundToInt()
    val darkRoundBgTone = (RoundBgToneDark + (RoundBgToneDarkLifted - RoundBgToneDark) * brightDarkFactor).roundToInt()

    val bgColor = Color(bgPalette.tone(if (isDarkPage) darkBgTone else BgToneLight))
    val contentColor = if (isDarkPage) Color.White else Color(primaryPalette.tone(ContentToneLight))
    val secondaryColor = Color(secondaryPalette.tone(if (isDarkPage) darkSecondaryTone else SecondaryToneLight))
    val bodyColor = Color(bodyPalette.tone(if (isDarkPage) darkSecondaryTone else SecondaryToneLight))
    val playPillBg = if (isDarkPage) {
        Color(primaryPalette.tone(PlayPillBgToneDark))
    } else {
        Color(primaryPalette.tone(PlayPillBgToneLight))
    }
    val playPillFg = if (isDarkPage) {
        Color(primaryPalette.tone(PlayPillFgToneDark))
    } else {
        Color.White
    }
    val roundBg = if (isDarkPage) {
        Color(primaryPalette.tone(darkRoundBgTone)).copy(alpha = 0.76f)
    } else {
        Color(primaryPalette.tone(RoundBgToneLight)).copy(alpha = 0.65f)
    }
    val roundFg = Color(primaryPalette.tone(if (isDarkPage) RoundFgToneDark else RoundFgToneLight))
    val roundBorder = if (isDarkPage) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.28f)
    }
    val dividerColor = Color(
        primaryPalette.tone(if (isDarkPage) DividerToneDark else DividerToneLight)
    ).copy(alpha = 0.14f)

    return DetailResolvedColors(
        bgColor = bgColor,
        contentColor = contentColor,
        secondaryTextColor = secondaryColor,
        bodyTextColor = bodyColor,
        secondaryUseOverlay = false,
        playPillBg = playPillBg,
        playPillFg = playPillFg,
        roundButtonBg = roundBg,
        roundButtonFg = roundFg,
        roundButtonBorder = roundBorder,
        dividerColor = dividerColor,
        isDarkPage = isDarkPage,
        hasCoverSeed = true,
        topLuminance = effectiveSeed.topLuminance,
        topBarAccentTint = accentTintOfPure(bgColor, isDarkPage),
    )
}

/**
 * 纯 Kotlin 版本玻璃 tint（避免在 JVM 单测里依赖 android.graphics.Color.colorToHSV）。
 * 语义与 [accentTintOf] 对齐：饱和度过低返回 null，其余返回柔和半透明染色。
 */
private fun accentTintOfPure(source: Color, isDark: Boolean): Color? {
    val hct = Hct.fromInt(source.toArgb())
    if (hct.chroma < NeutralChromaCutoff) return null
    val toned = TonalPalette.fromHueAndChroma(
        hct.hue,
        hct.chroma.coerceIn(18.0, 42.0),
    ).tone(if (isDark) 42 else 74)
    return Color(toned).copy(alpha = if (isDark) bottomTintAlphaDark else bottomTintAlphaLight)
}

/**
 * 详情页状态栏深浅图标判定：
 * - 滚动越过 Hero（顶栏变为页面底色背景）后，看页面底色明暗 (`!isDarkPage`)；
 * - 未滚过 Hero（封面顶满状态栏背后）时，看封面顶部 12% 相对亮度 (`topLuminance > 0.42`)；
 * - 无封面或亮度未知时，按页面底色明暗 (`!isDarkPage`) 兜底。
 */
internal fun resolveDetailStatusBarDarkIcons(
    seed: DetailPaletteSeed?,
    isDarkPage: Boolean,
    scrolledPastHero: Boolean,
    isAppDark: Boolean,
    coverDimAlpha: Float = 0f,
): Boolean {
    if (scrolledPastHero) return !isDarkPage
    val topLum = seed?.topLuminance
    if (topLum != null) {
        val effectiveTopLum = topLum * (1.0 - coverDimAlpha.coerceIn(0f, 0.5f))
        return effectiveTopLum > 0.42
    }
    return if (seed != null) !isDarkPage else !isAppDark
}

/**
 * 无封面实体（如新建空歌单 / 加载失败）的稳定 HCT 身份种子，
 * 保证全屏英雄区始终拥有和谐、低饱和的专属质感底色而非白板。
 */
internal fun detailIdentitySeed(identity: String, isAppDark: Boolean): DetailPaletteSeed {
    val h = identity.hashCode()
    val hue = (((h % 360) + 360) % 360).toDouble()
    val chroma = 18.0 + ((h ushr 8) % 10).toDouble()
    val tone = if (isAppDark) 24.0 else 86.0
    val argb = Hct.from(hue, chroma, tone).toInt()
    return DetailPaletteSeed(
        seedArgb = argb,
        coverAverageTone = tone,
        isCoverDark = isAppDark,
        topLuminance = if (isAppDark) 0.08 else 0.72,
        isNeutral = false,
    )
}

internal fun rankPaletteKey(rankId: String, coverUrl: String): String =
    "detail-hct:rank:$rankId:$coverUrl#v1"

internal fun localAlbumPaletteKey(albumName: String, thumbKey: String): String =
    "detail-hct:local-album:$albumName:$thumbKey#v1"

internal fun onlineAlbumHctKey(albumId: String): String =
    "detail-hct:album:$albumId#v1"

internal fun onlinePlaylistHctKey(source: String, playlistId: String, coverUrl: String): String =
    "detail-hct:playlist:$source:$playlistId:$coverUrl#v1"

private fun filterOpaquePixels(pixels: IntArray, count: Int): IntArray? {
    val out = IntArray(count)
    var n = 0
    for (i in 0 until count) {
        val p = pixels[i]
        if ((p ushr 24) < 16) continue
        out[n++] = p or 0xFF000000.toInt()
    }
    if (n == 0) return null
    return if (n == count) out else out.copyOf(n)
}

private fun weightedAverageTone(clusters: Map<Int, Int>): Double? {
    var sum = 0.0
    var total = 0L
    for ((argb, count) in clusters) {
        if (count <= 0) continue
        sum += Hct.fromInt(argb).tone * count
        total += count
    }
    return if (total <= 0L) null else sum / total
}

internal fun detailSeedFromBitmap(bitmap: Bitmap): DetailPaletteSeed? {
    val maxDim = maxOf(bitmap.width, bitmap.height)
    if (maxDim <= 0) return null
    val sample = if (maxDim > SampleMaxPx) {
        val scale = SampleMaxPx.toFloat() / maxDim
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            false,
        )
    } else bitmap
    return try {
        val pixels = IntArray(sample.width * sample.height)
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
        extractDetailPaletteSeed(pixels, sample.width, sample.height)
    } finally {
        if (sample !== bitmap) sample.recycle()
    }
}

private data class PersistedDetailSeed(
    val key: String,
    val seedArgb: Int,
    val coverAverageTone: Double,
    val isCoverDark: Boolean,
    val topLuminance: Double?,
    val isNeutral: Boolean,
)

private data class DetailPaletteSnapshot(
    val entries: List<PersistedDetailSeed> = emptyList(),
)

/** 详情页 HCT 种子两级缓存（内存 LRU + MMKV 轻量落盘），按 key 去重，切页不取消。 */
internal object DetailPaletteCache {
    private const val SAVE_KEY = "detail_hct_palette_cache_v1"
    private const val MAX_ENTRIES = 160
    private const val PERSIST_DEBOUNCE_MS = 400L

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = linkedMapOf<String, MutableState<DetailPaletteSeed?>>()
    private val inFlight = mutableMapOf<String, CompletableDeferred<DetailPaletteSeed?>>()
    private var persistJob: Job? = null
    private var loaded = false

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val raw = runCatching { NormalSaver.readData(SAVE_KEY, "") }.getOrDefault("")
        if (raw.isBlank()) return
        val snapshot = runCatching { gson.fromJson(raw, DetailPaletteSnapshot::class.java) }.getOrNull() ?: return
        runCatching {
            snapshot.entries.orEmpty().takeLast(MAX_ENTRIES).forEach { e ->
                if (e.key.isNotBlank()) {
                    entries[e.key] = mutableStateOf(
                        DetailPaletteSeed(
                            seedArgb = e.seedArgb,
                            coverAverageTone = e.coverAverageTone,
                            isCoverDark = e.isCoverDark,
                            topLuminance = e.topLuminance,
                            isNeutral = e.isNeutral,
                        )
                    )
                }
            }
        }
    }

    @Synchronized
    fun state(key: String): State<DetailPaletteSeed?> {
        ensureLoaded()
        val existing = entries.remove(key) ?: mutableStateOf<DetailPaletteSeed?>(null)
        entries[key] = existing
        trimLocked()
        return existing
    }

    @Synchronized
    fun peek(key: String): DetailPaletteSeed? {
        ensureLoaded()
        return entries[key]?.value
    }

    suspend fun load(
        key: String,
        compute: suspend () -> DetailPaletteSeed?,
    ): DetailPaletteSeed? {
        val deferred = synchronized(this) {
            ensureLoaded()
            entries[key]?.value?.let { return it }
            inFlight[key] ?: CompletableDeferred<DetailPaletteSeed?>().also { created ->
                inFlight[key] = created
                scope.launch {
                    val result = runCatching { compute() }.getOrNull()
                    synchronized(this@DetailPaletteCache) {
                        if (result != null) {
                            val holder = entries.remove(key) ?: mutableStateOf<DetailPaletteSeed?>(null)
                            holder.value = result
                            entries[key] = holder
                            trimLocked()
                            schedulePersistLocked()
                        }
                        inFlight.remove(key)
                    }
                    created.complete(result)
                }
            }
        }
        return deferred.await()
    }

    private fun trimLocked() {
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
    }

    private fun buildSnapshotLocked(): DetailPaletteSnapshot = DetailPaletteSnapshot(
        entries = entries.entries.mapNotNull { (k, state) ->
            val v = state.value ?: return@mapNotNull null
            PersistedDetailSeed(
                key = k,
                seedArgb = v.seedArgb,
                coverAverageTone = v.coverAverageTone,
                isCoverDark = v.isCoverDark,
                topLuminance = v.topLuminance,
                isNeutral = v.isNeutral,
            )
        }
    )

    /**
     * 防抖合并异步落盘：锁内仅记录并重置延时任务，真正的 160 条 JSON 序列化与 MMKV 写盘
     * 在 Dispatchers.IO 且完全持锁之外执行，杜绝后台预加载写盘阻塞主线程 `state()` 读取。
     */
    private fun schedulePersistLocked() {
        persistJob?.cancel()
        persistJob = persistScope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            val snapshot = synchronized(this@DetailPaletteCache) {
                buildSnapshotLocked()
            }
            val encoded = runCatching { gson.toJson(snapshot) }.getOrNull() ?: return@launch
            runCatching { NormalSaver.saveData(SAVE_KEY, encoded) }
        }
    }
}

private val lastEntityDetailSeed = ConcurrentHashMap<String, DetailPaletteSeed>()

internal suspend fun preloadDetailCoverPalette(
    context: Context,
    paletteKey: String,
    imageData: Any?,
): DetailPaletteSeed? {
    if (paletteKey.isBlank() || imageData == null) return null
    if (imageData is String && imageData.isBlank()) return null
    DetailPaletteCache.peek(paletteKey)?.let { return it }
    return DetailPaletteCache.load(paletteKey) {
        val bitmap = runCatching {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(imageData)
                    .allowHardware(false)
                    .size(SampleMaxPx)
                    .memoryCacheKey("detail-hct-sample:$paletteKey")
                    .build()
            ).drawable?.toBitmap()
        }.getOrNull() ?: return@load null
        withContext(Dispatchers.Default) { detailSeedFromBitmap(bitmap) }
    }
}

/**
 * 组合期读取（必要时异步计算）封面 HCT 调色板。
 *
 * 当同一实体封面 URL 变化期间（如歌单加删歌），短暂保留上一次有效种子，避免底色闪烁回灰。
 */
@Composable
internal fun rememberDetailCoverPalette(
    entityKey: String,
    paletteKey: String,
    imageData: Any?,
    fallbackRgb: Int? = null,
): Pair<DetailPaletteSeed?, DetailResolvedColors> {
    val context = LocalContext.current
    val isAppDark = isFlamingoInDarkMode()
    val hasImage = imageData != null && (imageData !is String || imageData.isNotBlank())
    val cacheState = remember(paletteKey, hasImage) {
        if (hasImage && paletteKey.isNotBlank()) DetailPaletteCache.state(paletteKey) else null
    }
    val stickySeed = remember(entityKey) { mutableStateOf(lastEntityDetailSeed[entityKey]) }
    val currentSeed = cacheState?.value
    SideEffect {
        if (currentSeed != null) {
            lastEntityDetailSeed[entityKey] = currentSeed
            if (stickySeed.value != currentSeed) stickySeed.value = currentSeed
        } else if (!hasImage) {
            lastEntityDetailSeed.remove(entityKey)
            stickySeed.value = null
        }
    }
    val pageTransition = yos.music.player.ui.navigation.cirro.LocalPageTransitionState.current
    LaunchedEffect(paletteKey, imageData, pageTransition) {
        if (!hasImage || paletteKey.isBlank()) return@LaunchedEffect
        if (cacheState?.value != null) return@LaunchedEffect
        // 未预热的封面（如搜索结果或快速滑出的卡片）错开卡片展开弹簧再解码取色，
        // 避免在 375ms 动画中途触发整页重组与底色跳变。
        pageTransition?.awaitNearlySettled()
        preloadDetailCoverPalette(context, paletteKey, imageData)
    }

    val effectiveSeed = currentSeed ?: stickySeed.value
    val resolved = remember(effectiveSeed, isAppDark, fallbackRgb) {
        resolveDetailColors(effectiveSeed, isAppDark, fallbackRgb)
    }
    return effectiveSeed to resolved
}
