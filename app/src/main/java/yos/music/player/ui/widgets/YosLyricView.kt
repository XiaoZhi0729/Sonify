package yos.music.player.ui.widgets

import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOutQuad
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import coil.imageLoader
import coil.request.ImageRequest
import android.graphics.drawable.BitmapDrawable
import androidx.palette.graphics.Palette
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import yos.music.player.code.utils.lrc.YosMediaEvent
import yos.music.player.code.utils.lrc.YosUIConfig
import yos.music.player.code.utils.lrc.LyricEntry
import yos.music.player.code.utils.lrc.LyricLayoutSpec
import yos.music.player.code.utils.lrc.LyricPreparedCache
import yos.music.player.code.utils.lrc.LyricRenderWarmup
import yos.music.player.code.utils.lrc.resolveSyncedLyrics
import yos.music.player.code.utils.lrc.effectiveLyricFontScale
import yos.music.player.code.utils.lrc.lyricListStateKey
import yos.music.player.code.utils.lrc.lyricMainTextStyle
import yos.music.player.code.utils.lrc.lyricRenderKey
import yos.music.player.code.utils.lrc.lyricRenderStylesFromMain
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MainViewModelObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.ui.widgets.basic.YosWrapper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas

import androidx.compose.runtime.produceState
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLineText
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionProfile
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionStyle
import yos.music.player.code.MediaController
import yos.music.player.code.hdr.LyricHdr
import yos.music.player.code.hdr.hdrSolidBrush
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.ui.pages.LocalPlayerManualLyricsScroll
import yos.music.player.ui.pages.PlayerLyricsScrollAction
import yos.music.player.ui.pages.PlayerLyricsScrollGestureTracker
import yos.music.player.ui.widgets.lyricshare.LocalLyricsShareHost
import yos.music.player.ui.widgets.lyricshare.LyricsShareSourceStyle
import yos.music.player.ui.widgets.lyricshare.sharePhonetic
import yos.music.player.ui.widgets.lyricshare.shareText
import yos.music.player.ui.widgets.lyricshare.shareTranslation
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior

// ===== 已唱字色（对齐 Flamingo：白 + 封面提取色）=====
// 基色 = 70% 白 + 30% 封面提取色；未唱字 = 白 50%。提取色由歌词页按当前封面更新。
private const val LyricSungCoverMix = 0.3f

// 与 NowPlaying.kt SDR 底部 DstIn 渐变遮罩完全一致的逐段不透明度曲线（仅在 hdrBrush != null 时传入，
// 避免关闭 HDR 或不支持 HDR 时在外层遮罩之外再叠加一次衰减）。
private val HdrBottomFadeStopsControlsVisible = listOf(1f, 0.233f, 0.043f, 0f)
private val BottomHeaderFadeStops = listOf(1f, 0.55f, 0.18f, 0f)
private val HdrBottomFadeStopsControlsHidden = listOf(1f, 0.262f, 0.124f, 0.032f, 0f)
private val BottomFadeControlsVisible = LyricsFade.Range(
    7f / 17f,
    10f / 17f,
    alphaStops = HdrBottomFadeStopsControlsVisible,
)
private val BottomFadeControlsHidden = LyricsFade.Range(
    15f / 19f,
    1f,
    alphaStops = HdrBottomFadeStopsControlsHidden,
)

private object LyricCoverTint {
    val color = mutableStateOf(Color.White)
    private val cache = LruCache<Uri, Color>(12)

    fun getCached(uri: Uri): Color? = synchronized(cache) { cache.get(uri) }

    fun putCached(uri: Uri, tint: Color) {
        synchronized(cache) { cache.put(uri, tint) }
    }
}

/**
 * 换行跟随的「链式弹簧」参数。
 *
 * 歌词库默认值（`LyricsScrollChain()` = stiffness 100 / damping 12）的阻尼比只有
 * ζ = 12 / (2·√100) ≈ 0.6，是明显欠阻尼：每换一行，各行相对偏移都会**过冲约 9.5% 再回摆**，
 * 前一行先走、后一行追上，观感就是整块歌词像果冻一样「弹」。
 *
 * 这里把阻尼比拉到临界点附近：
 * - `stiffness = 180` / `damping = 28` → ζ = 28 / (2·√180) ≈ 1.04，过冲消失（严格单调收敛），
 *   但起手仍是弹簧的「先快后软」，不是 tween 那种匀速硬滑；
 * - `coupling` / `distanceFalloff` / `minResponse` 保持库默认，保留邻行跟随的拖尾手感；
 * - 库内部按 `response` 缩放刚度、按 `response^0.3` 缩放阻尼，于是 ζ(d) ∝ response^(-0.2)，
 *   越远的行阻尼比越大，拖尾也不会自己荡起来。
 *
 * 注意 [KaraokeLyricsView] 的 `scrollAnimationSpec`（我们传的 tween 650ms）只管列表本体位移，
 * **管不到这条链**——调它治不了「弹」，必须从这里下手。
 */
internal val LyricFollowScrollChain = LyricsScrollChain(
    stiffness = 180f,
    damping = 28f,
    coupling = 0.65f,
    distanceFalloff = 0.25f,
    minResponse = 0.35f,
)

/**
 * Flamingo 同款焦点模糊步进与上限（px）：
 * 每远离当前行 1 行增加 2.5dp，手机上限 9.0dp，平板横屏放大 1.5 倍（上限 13.5dp）。
 */
internal fun computeLyricFocusBlurPx(
    density: androidx.compose.ui.unit.Density,
    isTabletLandscape: Boolean,
): Pair<Float, Float> {
    val scale = if (isTabletLandscape) 1.5f else 1f
    return with(density) {
        (2.5f * scale).dp.toPx() to (9.0f * scale).dp.toPx()
    }
}


/**
 * 歌词滚动状态容器：由调用方在常驻层持有（如 NowPlaying）。
 * 歌词页在开启/关闭、歌词↔队列切换、横竖屏间往返时会整体离开组合，
 * 内部 remember 的状态随之销毁；把列表位置提升到这里，滚动位置即可跨组合保留。
 *
 * 注意这里**只提升位置、不提升 LazyListState 本体**：
 * LazyListState 是单归属对象，内部 connection 与滚动互斥锁指向当前持有它的那个
 * LazyList，旧列表销毁时会清理它们。而 MainActivity 声明了
 * `configChanges="orientation|screenSize|screenLayout|smallestScreenSize"`，旋转不重建
 * Activity，于是 remember { YosLyricScrollState() } 跨方向存活——竖屏歌词页与横屏歌词
 * 面板这两个不同的 LazyColumn 会在同一次重组里交接同一个 LazyListState。
 * 交接顺序不保证「先接后卸」，旧列表也可能带着进行中的 fling 被销毁；任何一种都会让
 * 新列表的 scrollBy 得到 0 consumed，于是它一点都不消费竖直手势，事件泄给外壳的收起
 * draggable——表现为「横屏歌词滑不动、整页跟着上下动又弹回」，而直接横屏进入不出问题
 * （没有交接）。所以这里改成传位置过去，由每个组合位点各自 new 一个 LazyListState。
 */
@Stable
class YosLyricScrollState {
    /** 上一次停在第几行（含首行占位，与 LazyListState.firstVisibleItemIndex 同义） */
    var firstVisibleItemIndex: Int = 0

    /** 该行内的像素偏移，与 LazyListState.firstVisibleItemScrollOffset 同义 */
    var firstVisibleItemOffset: Int = 0

    val viewportHeight = mutableIntStateOf(0)
    val lastLineHeight = mutableIntStateOf(0)
}


/**
 * 主行样式（对齐 Flamingo：37.5/47.5sp）。@Composable 使字号缩放/字重/行平衡设置变化即时生效。
 * 样式构造本身在 [lyricMainTextStyle] 里，后台预热读同一份，保证两边排版输入一致。
 */
@Composable
fun mainTextStyle(): TextStyle {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    return lyricMainTextStyle(isLandscape = isLandscape)
}

/*val BackgroundTextStyle = TextStyle(
    fontSize = 34.sp,
    lineHeight = 42.sp,
    fontWeight = FontWeight.Bold
).copy(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None
    )
)*/

@Stable


/**
 * 歌词页（整页交给第三方库）。
 *
 * 与逐行版相比：整份歌词只有一个 scene / 一条时间轴，排版只在歌词变化时做一次；
 * 列表、自动滚动、预取、行内 reveal 都由库负责，避免每行各自排版造成的滚动卡顿
 * 以及「原文晚到、译文先出现」。
 *
 * 参数保持与旧 [YosLyricView] 一致，调用方无需改动。
 */
@Composable
fun YosLyricViewLib(
    lrcEntriesLambda: () -> List<LyricEntry>,
    liveTimeLambda: () -> Int,
    mediaEvent: YosMediaEvent,
    lyricState: YosLyricScrollState,
    translationLambda: () -> Boolean = { true },
    blurLambda: () -> Boolean = { false },
    uiConfig: YosUIConfig = YosUIConfig(),
    weightLambda: () -> Boolean,
    modifier: Modifier,
    onBackClick: () -> Unit,
    onScrollDown: () -> Unit = onBackClick,
    // 应用侧左右留白（库内部另有 16dp）。默认 16dp：竖屏与封面两侧齐平；
    // 平板横屏的歌词栏贴着屏幕右缘，没有需要对齐的对象，调用方可以只收右侧留白，
    // 把省下的宽度让给歌词行，减少长句折行。
    startInset: Dp = 16.dp,
    endInset: Dp = 16.dp,
    lastLineObstructionFraction: Float = 0f,
    activeAnchorFraction: Float = LYRIC_ACTIVE_ANCHOR_FRACTION,
    customBottomFadeEndFraction: Float? = null,
    useOcclusionMask: Boolean = false,
    placeholderModifier: Modifier = Modifier,
    active: Boolean = true,
    isPlaying: () -> Boolean = { true },
    playbackSpeed: () -> Float = { 1f },
    contentSlideFraction: () -> Float = { 0f },
    onLineLongPress: ((SyncedLyrics, ISyncedLine) -> Unit)? = null,
) {
    val entries = lrcEntriesLambda()
    val otherSideForLines = MediaViewModelObject.otherSideForLines
    val richSyncedLyrics = MediaViewModelObject.syncedLyrics.value
    val renderStyleRevision by LyricRenderWarmup.renderStyleRevision
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fontScaleSetting = effectiveLyricFontScale(isLandscape)
    val fontWeightSetting = SettingsLibrary.LyricFontWeight
    val lineBalanceSetting = SettingsLibrary.LyricLineBalance
    val duetAlignmentSetting = SettingsLibrary.LyricDuetAlignment
    val showPhoneticSetting = SettingsLibrary.LyricShowPhonetic
    val customFontPathSetting = SettingsLibrary.LyricCustomFontPath
    val style = remember(
        renderStyleRevision,
        isLandscape,
        fontScaleSetting,
        fontWeightSetting,
        lineBalanceSetting,
        customFontPathSetting,
    ) {
        lyricMainTextStyle(
            isLandscape = isLandscape,
            scaleOverride = fontScaleSetting,
            customFontPath = customFontPathSetting,
        )
    }
    val renderStyles = remember(style, uiConfig.subTextSize, fontScaleSetting) {
        lyricRenderStylesFromMain(
            normal = style,
            subTextSize = uiConfig.subTextSize,
            scale = fontScaleSetting,
        )
    }
    val context = LocalContext.current
    val lyricCoverUri = MediaViewModelObject.bitmap.value
    LaunchedEffect(lyricCoverUri) {
        if (lyricCoverUri == null) {
            LyricCoverTint.color.value = Color.White
            return@LaunchedEffect
        }
        LyricCoverTint.getCached(lyricCoverUri)?.let { cached ->
            LyricCoverTint.color.value = cached
            return@LaunchedEffect
        }
        LyricCoverTint.color.value = Color.White

        val tintArgb = runCatching {
            val result = context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(lyricCoverUri)
                    .size(96)
                    .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                    .allowHardware(false)
                    .build()
            )
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            withContext(Dispatchers.Default) {
                val palette = Palette.from(bitmap).generate()
                val fallback = 0
                listOf(
                    palette.getLightVibrantColor(fallback),
                    palette.getVibrantColor(fallback),
                    palette.getLightMutedColor(fallback),
                    palette.getMutedColor(fallback),
                ).firstOrNull { it != fallback }
            }
        }.getOrNull()
        val resolved = if (tintArgb != null && tintArgb != 0) Color(tintArgb) else Color.White
        LyricCoverTint.putCached(lyricCoverUri, resolved)
        LyricCoverTint.color.value = resolved
    }
    val textColor = lerp(Color.White, LyricCoverTint.color.value, LyricSungCoverMix)

    // 真 HDR 高光：窗口没切到 HDR（未展开 / 系统不支持 / 开关关闭）时 boost 恒为 1，
    // hdrBrush 为 null，整条链路退回原来的 8 位栅格 + 加色泛光。
    // 读 boost 会订阅 headroom / strength 的变化，屏幕余量一变就重算画刷。
    val hdrBoost =
        if (SettingsLibrary.LyricHdrEffect) LyricHdr.boost(SettingsLibrary.LyricHdrStrength) else 1f
    val hdrBrush = remember(hdrBoost, textColor) {
        if (hdrBoost > 1.001f) hdrSolidBrush(textColor.copy(alpha = 1f), hdrBoost) else null
    }

    val lyrics = remember(entries, richSyncedLyrics, duetAlignmentSetting, showPhoneticSetting) {
        resolveSyncedLyrics(
            entries = entries,
            otherSideForLines = otherSideForLines,
            syncedLyrics = richSyncedLyrics,
            duetAlignment = duetAlignmentSetting,
            showPhonetic = showPhoneticSetting,
        )
    }

    // 库要求 currentPosition 必须来自 Compose 状态，否则 snapshotFlow 收不到变化、歌词不会走。
    // 仅在歌词面板处于可见激活态、宿主生命周期 STARTED 以上且播放中（或拖动进度条时）更新状态，
    // 收起或暂停时不空转 withFrameNanos。
    val latestLiveTime by rememberUpdatedState(liveTimeLambda)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val lifecycleOwner = LocalLifecycleOwner.current
    val positionClock = remember { LyricPositionClock(initialPosMs = liveTimeLambda()) }
    val positionState = remember { mutableIntStateOf(positionClock.displayedPosMs) }
    fun syncPositionNow() {
        val value = positionClock.syncNow(latestLiveTime())
        if (value != positionState.intValue) positionState.intValue = value
    }
    LaunchedEffect(active, entries, lyricCoverUri) {
        syncPositionNow()
    }
    val latestLyrics by rememberUpdatedState(lyrics)
    LaunchedEffect(active, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (!active) {
                // 歌词页保活隐藏期间：不跑 60fps 逐字扫光，仅低频检查「是否换句或大幅 seek」，
                // 换句时静默推进 positionState（此时 firstFollow=true 走 snap、且外层跳过绘制），
                // 做到零 GPU 开销、极低 CPU 开销，同时保证再次打开歌词瞬间已停在当前句。
                var lastTrackedLineIdx = -2
                fun findLineIndex(posMs: Int): Int {
                    val lines = latestLyrics.lines
                    if (lines.isEmpty()) return -1
                    var lo = 0
                    var hi = lines.lastIndex
                    var ans = -1
                    while (lo <= hi) {
                        val mid = (lo + hi) ushr 1
                        if (lines[mid].start <= posMs) {
                            ans = mid
                            lo = mid + 1
                        } else {
                            hi = mid - 1
                        }
                    }
                    return ans
                }
                fun syncIfLineChanged() {
                    val posMs = latestLiveTime()
                    val lineIdx = findLineIndex(posMs)
                    if (lineIdx != lastTrackedLineIdx || abs(posMs - positionState.intValue) >= 3_000) {
                        lastTrackedLineIdx = lineIdx
                        syncPositionNow()
                    }
                }
                syncIfLineChanged()
                launch {
                    snapshotFlow { MainViewModelObject.scrubPositionMs.value }
                        .collect { scrub ->
                            if (scrub != null) {
                                lastTrackedLineIdx = findLineIndex(scrub)
                                syncPositionNow()
                            }
                        }
                }
                snapshotFlow { latestIsPlaying() }
                    .collectLatest { playing ->
                        syncIfLineChanged()
                        if (!playing) return@collectLatest
                        while (isActive) {
                            delay(450L)
                            syncIfLineChanged()
                        }
                    }
                return@repeatOnLifecycle
            }
            syncPositionNow()
            launch {
                snapshotFlow { MainViewModelObject.scrubPositionMs.value }
                    .collect { syncPositionNow() }
            }
            snapshotFlow { latestIsPlaying() }
                .collectLatest { playing ->
                    syncPositionNow()
                    if (!playing) return@collectLatest
                    while (isActive) {
                        // 稳态逐字扫光节流到 ~60Hz（120Hz 屏每 2 个 VSYNC 推进一次，60Hz 屏仍对齐每帧）：
                        // 切行滚动（scrollAnimationSpec）、链式弹簧和手势拖动仍走 Compose 原生 120Hz 动画时钟，
                        // 拖动进度条或刚 seek/切歌重校准时跳过节流以零延迟响应。
                        val scrubbing = MainViewModelObject.scrubPositionMs.value != null
                        if (positionClock.shouldThrottleFrame(scrubbing)) {
                            delay(12L)
                        }
                        withFrameNanos { frameNanos ->
                            val nextPos = positionClock.tick(
                                frameNanos = frameNanos,
                                scrubPosMs = MainViewModelObject.scrubPositionMs.value,
                                realPosMsProvider = latestLiveTime,
                                playbackSpeed = latestPlaybackSpeed(),
                            )
                            if (nextPos != positionState.intValue) {
                                positionState.intValue = nextPos
                            }
                        }
                    }
                }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onBackClick() }
    ) {
        if (entries.isEmpty()) {
            val emptyHolderModifier = if (useOcclusionMask) {
                Modifier.fillMaxSize().then(placeholderModifier)
            } else if (customBottomFadeEndFraction != null && weightLambda()) {
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(customBottomFadeEndFraction.coerceIn(0.35f, 1f))
            } else {
                Modifier.fillMaxSize()
            }
            Box(
                modifier = emptyHolderModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = uiConfig.noLrcText,
                    color = Color(0x66FFFFFF),
                )
            }
        } else {
            // 库内部左右各留 16dp，封面是 32dp；这里再补 16dp，两侧与封面齐平
            // （平板横屏传 16/4：左留白保持不变，右侧只留 4dp，行宽多出 12dp）
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = startInset, end = endInset)) {
                val localDensity = LocalDensity.current
                // 库内顶部渐隐与应用层遮罩用同一份几何：短视口（手机横屏约 267dp）时
                // 常量 32dp inset 会把 anchor−inset 压到 0，渐隐带整条消失变成硬边。
                // 这里按实际高度算出收窄后的 inset 再交给库，两层同时保住。
                val topFadeInset = with(localDensity) {
                    lyricTopFadeInsetPx(
                        viewportHeightPx = maxHeight.toPx(),
                        insetPx = LYRIC_TOP_FADE_INSET_DP.dp.toPx(),
                        anchorFraction = activeAnchorFraction,
                    ).toDp()
                }
                val bottomContentPadding = with(localDensity) {
                    lyricBottomContentPaddingPx(maxHeight.toPx(), lastLineObstructionFraction)
                        .toDp()
                }
                // 库内部排版宽度 = maxWidth - 32dp
                val layoutWidthPx =
                    with(localDensity) { (maxWidth - 32.dp).toPx() }.coerceAtLeast(1f)
                // 缓存键由 LyricRenderCache 统一生成：后台预热用同一个键，页面打开即命中。
                val mediaIdKey = MediaViewModelObject.lyricMediaId.value ?: entries.hashCode().toString()
                // 设置项须作为 remember 的键读取，否则改了字号/字重/行平衡/自定义字体仍会命中旧排版。
                val cacheKey = remember(
                    lyrics,
                    layoutWidthPx,
                    fontScaleSetting,
                    fontWeightSetting,
                    lineBalanceSetting,
                    duetAlignmentSetting,
                    showPhoneticSetting,
                    richSyncedLyrics != null,
                    customFontPathSetting,
                    localDensity.fontScale,
                ) {
                    lyricRenderKey(
                        mediaIdKey = mediaIdKey,
                        layoutWidthDp = layoutWidthPx / localDensity.density,
                        subTextSize = uiConfig.subTextSize,
                        systemFontScale = localDensity.fontScale,
                        entriesSize = entries.size,
                        fontScaleSetting = fontScaleSetting,
                        fontWeightSetting = fontWeightSetting,
                        lineBalance = lineBalanceSetting,
                        customFontPath = customFontPathSetting,
                        duetAlignment = duetAlignmentSetting,
                        showPhonetic = showPhoneticSetting,
                        hasRichSyncedLyrics = richSyncedLyrics != null,
                    )
                }
                // 排版结果只读缓存：这里绝不发起测量。组合期测量的结果回写状态会让库的
                // remember(request, preparedLyrics) 键翻转，整份 scene 作废重建 = 一次可见闪变。
                // 未预热时交给库自己排一次（冷路径，与预热前观感相同）。
                val preparedLyrics = remember(cacheKey) {
                    LyricPreparedCache.preparedFor(cacheKey)
                }
                // 列表位置缓存：同一首歌切页回来不再从顶部滚一次。
                // 键只含歌曲与栏宽、不含字号/字重：改样式不该把歌词弹回顶部重滚。
                // **只缓存位置、不缓存 LyricsLazyListState 本体**：那个 state 是单归属对象，
                // 跨组合位点共享会让旧组合的 dispose 清掉新组合刚挂上的 remeasurement，
                // 把过期 MeasureResult 重放到已回收的行节点上
                // （崩溃：place is called on a deactivated node）。
                val listStateKey = lyricListStateKey(mediaIdKey, layoutWidthPx / localDensity.density)
                val listState = remember(listStateKey) {
                    val anchor = LyricPreparedCache.scrollAnchorFor(listStateKey)
                    LyricsLazyListState(
                        initialFirstVisibleItemIndex = anchor?.index ?: 0,
                        initialFirstVisibleItemScrollOffset = anchor?.offset ?: 0,
                    )
                }
                val overscrollOffsetPx = remember { mutableFloatStateOf(0f) }
                val latestListState by rememberUpdatedState(listState)
                val overscrollFlingBehavior = rememberOverscrollFlingBehavior { latestListState }
                DisposableEffect(listStateKey, listState) {
                    onDispose {
                        LyricPreparedCache.putScrollAnchor(
                            listStateKey,
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset,
                        )
                    }
                }
                LaunchedEffect(cacheKey) {
                    // 歌词页已接管这首歌：放弃同键后台预热，避免两边重复测量
                    LyricRenderWarmup.markLive(cacheKey)
                    // 记录真实排版宽度，供下次启动时的预热估算（按横竖屏分别保存）
                    LyricLayoutSpec.record(context, layoutWidthPx, localDensity.density)
                    // 命中与否是「打开播放页有没有卡一下」的直接判据
                    runCatching {
                        yos.music.player.code.utils.others.YosDiagnostics.log(
                            "LYRIC_RENDER_READY",
                            "warm" to (preparedLyrics != null),
                            "lines" to entries.size,
                        )
                    }
                }
                DisposableEffect(cacheKey) {
                    onDispose {
                        LyricRenderWarmup.clearLive(cacheKey)
                        // 页面在预热完成前就打开了 → 预热已被取消，库里那份排版也拿不到。
                        // 离开歌词页时补一次后台预热，否则「开歌词页→返回→再打开」会每次重排。
                        if (LyricPreparedCache.preparedFor(cacheKey) == null) {
                            LyricRenderWarmup.onLyricsPublished(
                                context = context,
                                mediaIdKey = mediaIdKey,
                                entries = entries,
                                otherSideForLines = otherSideForLines.toList(),
                                reason = "rewarm_after_leave",
                                syncedLyrics = richSyncedLyrics,
                            )
                        }
                    }
                }
                // 进入（或保活切回）歌词页后的第一次跟随用瞬时定位：离开歌词页期间播放位置已经变了，
                // 回来时不要从旧位置滚过去。之后迅速恢复正常补间与弹性链。
                var firstFollow by remember { mutableStateOf(true) }
                LaunchedEffect(active) {
                    if (active) {
                        firstFollow = true
                        syncPositionNow()
                        delay(250)
                        firstFollow = false
                    } else {
                        firstFollow = true
                    }
                }
                val latestOnScrollDown by rememberUpdatedState(onScrollDown)
                val latestOnManualScrollHide by rememberUpdatedState(LocalPlayerManualLyricsScroll.current)
                val swipeControlsThresholdPx = with(localDensity) { 12.dp.toPx() }
                val lyricControlsNestedScroll = remember(swipeControlsThresholdPx) {
                    val tracker = PlayerLyricsScrollGestureTracker(
                        thresholdPx = swipeControlsThresholdPx,
                        revealCooldownMs = 300L,
                    )
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (source == NestedScrollSource.UserInput) {
                                when (tracker.onUserScroll(available.y, android.os.SystemClock.uptimeMillis())) {
                                    PlayerLyricsScrollAction.Reveal -> latestOnScrollDown()
                                    PlayerLyricsScrollAction.Hide -> latestOnManualScrollHide()
                                    PlayerLyricsScrollAction.None -> Unit
                                }
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            tracker.reset()
                            return Velocity.Zero
                        }

                        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                            tracker.reset()
                            return Velocity.Zero
                        }
                    }
                }
                val lyricsShareHost = LocalLyricsShareHost.current
                val lyricViewportRef = remember {
                    object {
                        var leftPx = 0f
                        var topPx = 0f
                        var widthPx = 0f
                        var heightPx = 0f
                        var lastTouchLocalY = Float.NaN
                    }
                }
                val innerHorizontalGutterPx = with(localDensity) { 6.dp.toPx() }
                val mainLineHeightPx = with(localDensity) { renderStyles.normal.lineHeight.toPx() }
                val subLineHeightPx = with(localDensity) { renderStyles.translation.lineHeight.toPx() }
                val sourcePadVPx = with(localDensity) { 14.dp.toPx() }
                val motionStyle = SettingsLibrary.LyricsMotionStyle
                val gentleScrollChain = remember { LyricsScrollChain() }
                val config = LocalConfiguration.current
                val isTabletLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                    config.smallestScreenWidthDp >= 600
                val (focusBlurDeltaPx, focusBlurMaxPx) = computeLyricFocusBlurPx(
                    density = localDensity,
                    isTabletLandscape = isTabletLandscape,
                )
                KaraokeLyricsView(
                    listState = listState,
                    lyrics = lyrics,
                    currentPosition = { positionState.intValue },
                    onLineClicked = { line ->
                        // 误触防护：歌词是 LazyColumn，滚动时手指会按下/抬起在某个条目上，
                        // 库里那层 clickable 就会把它当成点击并回调 onLineClicked。
                        // 表现是"明明只是在滚歌词，播放位置却跳回某一句的开头"——真机实测
                        // 《不用说抱歉》Hi-Res 档就是这样反复回跳、每跳一次都要重新 open
                        // 数据源，听感是"唱到一半没声"（11-12 取证：SEEK_SRC fn=lyric_line
                        // to=126421 精确等于该行 startTime）。
                        // 滚动进行中一律不响应；真点击时 isScrollInProgress 为 false。
                        if (listState.isScrollInProgress || abs(overscrollOffsetPx.floatValue) > 0.5f) {
                            YosDiagnostics.log(
                                "LYRIC_CLICK_IGNORED",
                                "to" to line.start, "why" to "scrolling"
                            )
                            return@KaraokeLyricsView
                        }
                        mediaEvent.onSeek(line.start)
                        positionState.intValue = positionClock.onSeekCommitted(line.start)
                    },
                    onLinePressed = { line ->
                        if (listState.isScrollInProgress || abs(overscrollOffsetPx.floatValue) > 0.5f) {
                            return@KaraokeLyricsView
                        }
                        val lineText = line.shareText().trim()
                        if (lineText.isBlank()) return@KaraokeLyricsView
                        Vibrator.longClick(context)
                        val showTrans = translationLambda()
                        val hasTrans = showTrans && !line.shareTranslation().isNullOrBlank()
                        val hasPhonetic = showPhoneticSetting && !line.sharePhonetic().isNullOrBlank()
                        val isRightAligned = (line as? KaraokeLine)?.alignment == KaraokeAlignment.End
                        val sourceStyle = LyricsShareSourceStyle(
                            mainStyle = renderStyles.normal,
                            translationStyle = renderStyles.translation,
                            phoneticStyle = renderStyles.phonetic,
                            textColor = textColor,
                            showTranslation = showTrans,
                            showPhonetic = showPhoneticSetting,
                            isRightAligned = isRightAligned,
                            sourceContentWidthPx = layoutWidthPx,
                        )
                        // 按真实行高与近似折行数估算源浮窗高度，使多行歌词在原位弹出时完整不裁切
                        val approxCharsPerLine = if (lineText.any { it.code > 127 }) 9f else 18f
                        val estMainLines = kotlin.math.ceil(lineText.length / approxCharsPerLine).toInt().coerceIn(1, 4)
                        val estHeightPx = estMainLines * mainLineHeightPx +
                            (if (hasTrans) subLineHeightPx * 1.15f else 0f) +
                            (if (hasPhonetic) subLineHeightPx * 1.0f else 0f) +
                            sourcePadVPx * 2f
                        val halfH = (estHeightPx / 2f).coerceIn(
                            with(localDensity) { 42.dp.toPx() },
                            (lyricViewportRef.heightPx * 0.42f).coerceAtLeast(with(localDensity) { 64.dp.toPx() }),
                        )
                        val sourceRect = if (lyricViewportRef.widthPx > 0f && !lyricViewportRef.lastTouchLocalY.isNaN()) {
                            val centerY = (lyricViewportRef.topPx + lyricViewportRef.lastTouchLocalY)
                                .coerceIn(
                                    lyricViewportRef.topPx + halfH,
                                    (lyricViewportRef.topPx + lyricViewportRef.heightPx - halfH)
                                        .coerceAtLeast(lyricViewportRef.topPx + halfH),
                                )
                            Rect(
                                left = lyricViewportRef.leftPx + innerHorizontalGutterPx,
                                top = centerY - halfH,
                                right = lyricViewportRef.leftPx + lyricViewportRef.widthPx - innerHorizontalGutterPx,
                                bottom = centerY + halfH,
                            )
                        } else {
                            null
                        }
                        if (onLineLongPress != null) {
                            onLineLongPress(lyrics, line)
                        } else {
                            lyricsShareHost?.openFromLine(
                                lyrics = lyrics,
                                line = line,
                                song = MediaController.musicPlaying.value,
                                artworkUri = MediaViewModelObject.bitmap.value,
                                sourceBoundsInWindow = sourceRect,
                                sourceStyle = sourceStyle,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            lyricViewportRef.leftPx = pos.x
                            lyricViewportRef.topPx = pos.y
                            lyricViewportRef.widthPx = coords.size.width.toFloat()
                            lyricViewportRef.heightPx = coords.size.height.toFloat()
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val down = event.changes.firstOrNull { it.pressed }
                                    if (down != null) {
                                        lyricViewportRef.lastTouchLocalY = down.position.y
                                    }
                                }
                            }
                        }
                        .overScrollVertical(
                            nestedScrollToParent = false,
                            offsetObserver = { overscrollOffsetPx.floatValue = it },
                            applyVisualOffset = false,
                        )
                        .nestedScroll(lyricControlsNestedScroll),
                    normalLineTextStyle = renderStyles.normal,
                    translationTextStyle = renderStyles.translation,
                    accompanimentLineTextStyle = renderStyles.accompaniment,
                    phoneticTextStyle = renderStyles.phonetic,
                    textColor = textColor,
                    // 混合模式：真 HDR 生效时（hdrBrush != null）直接绘制且使用 SrcOver，
                    // 由 KaraokeLyricsView 绕开 Offscreen 图层，并经逐行 ModulateAlpha 应用
                    // bottomFade（LyricsFade.Range）以免截断扩展亮度；关闭 HDR 高光时退回 SrcOver，
                    // 不支持 HDR 但开启开关时保留 Plus 泛光。
                    blendMode = when {
                        hdrBrush != null -> BlendMode.SrcOver
                        SettingsLibrary.LyricHdrEffect -> BlendMode.Plus
                        else -> BlendMode.SrcOver
                    },
                    hdrBrush = hdrBrush,
                    hdrBoost = hdrBoost,
                    fadeViewportOffsetY = { viewportHeightPx ->
                        viewportHeightPx * contentSlideFraction()
                    },
                    useBlurEffect = blurLambda(),
                    blurDelta = focusBlurDeltaPx,
                    maxBlurRadius = focusBlurMaxPx,
                    showTranslation = translationLambda(),
                    showPhonetic = showPhoneticSetting,
                    anchor = LyricsAnchor.Fraction(activeAnchorFraction),
                    topFade = LyricsFade.ToAnchor(topFadeInset),
                    bottomFade = if (useOcclusionMask) {
                        // 经典竖屏模式由外层 playerLyricsControlMask 与底部控件同频羽化，
                        // 内部保持稳态全屏底渐隐，消除 1 帧硬切与控件显隐期 KaraokeLyricsView 重组。
                        BottomFadeControlsHidden
                    } else if (customBottomFadeEndFraction != null && weightLambda()) {
                        val (fadeStart, fadeEnd) = lyricBottomFadeRangeForVisibleEnd(
                            customBottomFadeEndFraction
                        )
                        LyricsFade.Range(
                            fadeStart,
                            fadeEnd,
                            alphaStops = BottomHeaderFadeStops,
                        )
                    } else if (weightLambda()) {
                        BottomFadeControlsVisible
                    } else {
                        BottomFadeControlsHidden
                    },
                    itemSpacing = 24.dp,
                    scrollAnimationSpec =
                        if (firstFollow) snap() else tween(650, easing = FastOutSlowInEasing),
                    // 柔和档（KASUMI）沿用库默认柔和弹性链；迅捷档（LYRICS_X）正常跟随走 LyricsXSpring，
                    // 非参考态使用临界阻尼 LyricFollowScrollChain。
                    // 隐藏保活与刚切回首帧窗口（firstFollow=true）关闭弹簧链，确保走 snap() 瞬时就位。
                    scrollChain = if (firstFollow) {
                        null
                    } else if (motionStyle == LyricsMotionStyle.KASUMI) {
                        gentleScrollChain
                    } else {
                        LyricFollowScrollChain
                    },
                    seekDragActive = MainViewModelObject.scrubPositionMs.value != null,
                    motionProfile = motionStyle.profile,
                    preparedLyrics = preparedLyrics,
                    // 场景缓存：切页回来复用排版 + 渲染资源 + 已栅格化的行，等同页面常驻
                    sceneCacheKey = "$cacheKey|${textColor.value}",
                    // 折行方式：开=均衡（各行等长），关=首行塞满（平台 first-fit 行为）
                    lineBalance = lineBalanceSetting,
                    bottomContentPadding = bottomContentPadding,
                    flingBehavior = overscrollFlingBehavior,
                    overscrollOffsetY = { overscrollOffsetPx.floatValue },
                )
            }
        }
    }
}
