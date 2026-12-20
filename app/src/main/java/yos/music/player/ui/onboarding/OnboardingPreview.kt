package yos.music.player.ui.onboarding

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionStyle
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.lrc.lyricMainTextStyle
import yos.music.player.code.utils.lrc.lyricRenderStylesFromMain
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.widgets.LyricFollowScrollChain
import yos.music.player.ui.widgets.computeLyricFocusBlurPx
import yos.music.player.ui.widgets.effects.YosFloatingLight
import yos.music.player.ui.widgets.effects.warmUpFloatingLightArtwork
import yos.music.player.ui.widgets.effects.warmUpMeshArtwork

/**
 * ══ 屏 4（歌词与动态背景）的预览舞台 ══════════════════════════════════════
 *
 * 与真实播放页复用完全相同的两条管线：
 * 1. 背景：[YosFloatingLight]（支持 PearMesh 流体网格 / 慢速漂移 / 关闭）；
 * 2. 歌词：[KaraokeLyricsView]（真实逐字扫光、封面取色、焦点模糊、行间弹性滚动与顶底渐隐）。
 */

/**
 * 预览舞台要展示的那首歌。
 *
 * 优先级（单一来源，避免"封面是 A、歌词是 B"）：
 *   ① 曲库里标题命中「甜蜜的死亡」(Komm, süsser Tod) 的那首；
 *   ② 当前正在播的那首；
 *   ③ 都没有 → null（退回程序生成的柔和多色专辑渐变封面 + 循环示例逐字歌词）。
 */
@Composable
internal fun rememberPreviewTrack(): YosMediaItem? {
    val playing = MediaController.musicPlaying.value
    val songs = MusicLibrary.songs

    return remember(playing, songs) {
        val wanted = PreviewTrackKeywords
        songs.firstOrNull { song ->
            val title = song.title?.lowercase().orEmpty()
            wanted.any { title.contains(it) }
        } ?: playing
    }
}

private val PreviewTrackKeywords = listOf(
    "甜蜜的死亡",
    "komm",
    "süsser",
    "susser",
    "sweet death",
)

/**
 * 歌词与动态背景预览舞台：真实播放页背景管线 + 真实 `KaraokeLyricsView`。
 *
 * @param overrideBackgroundMode 与 `YosFloatingLight.overrideBackgroundMode` 同口径：
 *   `0` = 关闭，`1` = 慢速漂移，`2` = PearMesh 流体网格。
 */
@Composable
internal fun LyricStage(
    colors: OnboardingColors,
    fontScale: Float,
    overrideBackgroundMode: Int,
    availableHeight: Dp? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val track = rememberPreviewTrack()
    val playing = MediaController.musicPlaying.value
    val liveSyncedLyrics = MediaViewModelObject.syncedLyrics.value
    val useLiveLyrics = track != null &&
        playing != null &&
        track.uri == playing.uri &&
        liveSyncedLyrics != null &&
        liveSyncedLyrics.lines.isNotEmpty()

    val fallbackArtworkUri = rememberOnboardingFallbackArtworkUri(context)
    val artworkUri = track?.thumb ?: fallbackArtworkUri

    LaunchedEffect(artworkUri, overrideBackgroundMode) {
        val uri = artworkUri ?: return@LaunchedEffect
        launch {
            if (overrideBackgroundMode == 2) {
                warmUpMeshArtwork(context, uri)
            } else {
                warmUpFloatingLightArtwork(context, uri)
            }
        }
    }

    // 封面主色混合：与 YosLyricView.kt 保持完全一致（70% 白 + 30% 封面提取色）。
    var coverTint by remember(artworkUri) { mutableStateOf(Color.White) }
    LaunchedEffect(artworkUri) {
        val uri = artworkUri ?: run {
            coverTint = Color.White
            return@LaunchedEffect
        }
        val tintArgb = runCatching {
            val result = context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(96)
                    .memoryCachePolicy(CachePolicy.DISABLED)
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
        coverTint = if (tintArgb != null && tintArgb != 0) Color(tintArgb) else Color.White
    }
    val lyricTextColor = lerp(Color.White, coverTint, LyricSungCoverMix)

    val prevText = stringResource(id = R.string.onboarding_lyric_prev)
    val currentText = stringResource(id = R.string.onboarding_lyric_current)
    val nextText = stringResource(id = R.string.onboarding_lyric_next)
    val sampleLyrics = remember(prevText, currentText, nextText) {
        buildOnboardingPreviewLyrics(prevText, currentText, nextText)
    }
    val activeLyrics = if (useLiveLyrics) liveSyncedLyrics!! else sampleLyrics

    val stageHeight = if (availableHeight != null) {
        (availableHeight.value * 0.39f).coerceIn(216f, 268f).dp
    } else {
        252.dp
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(stageHeight)
            .clip(YosRoundedCornerShape(Ob.StageCorner))
            .background(colors.stageBase)
    ) {
        // ① 真实播放页背景管线（流体网格 / 慢速漂移 / 静态压暗）
        YosFloatingLight(
            modifier = Modifier.fillMaxSize(),
            album = { artworkUri },
            isPlaying = { true },
            nowPage = { "" },
            showMiniPlayer = true,
            enableMesh = true,
            animateAlways = true,
            overrideBackgroundMode = overrideBackgroundMode,
        )

        // ② 真实 KaraokeLyricsView（含逐字扫光、焦点模糊、封面取色与弹性滚动）
        OnboardingKaraokeLyrics(
            lyrics = activeLyrics,
            fontScale = fontScale,
            textColor = lyricTextColor,
            useLivePlayback = useLiveLyrics,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun OnboardingKaraokeLyrics(
    lyrics: SyncedLyrics,
    fontScale: Float,
    textColor: Color,
    useLivePlayback: Boolean,
    modifier: Modifier = Modifier,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var loopGeneration by remember(useLivePlayback) { mutableIntStateOf(0) }
    var samplePosMs by remember(useLivePlayback) { mutableIntStateOf(SampleLoopStartMs) }
    var livePosMs by remember(useLivePlayback) {
        mutableIntStateOf((MediaController.mediaControl?.currentPosition ?: 0L).toInt())
    }

    LaunchedEffect(resumed, useLivePlayback, loopGeneration) {
        if (!resumed) return@LaunchedEffect
        if (useLivePlayback) {
            while (isActive) {
                withFrameNanos {
                    val pos = (MediaController.mediaControl?.currentPosition ?: 0L).toInt()
                    if (pos != livePosMs) livePosMs = pos
                }
            }
        } else {
            var lastNanos = -1L
            var elapsed = SampleLoopStartMs.toFloat()
            samplePosMs = SampleLoopStartMs
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNanos < 0L) {
                        lastNanos = now
                        return@withFrameNanos
                    }
                    val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(0f, 100f)
                    lastNanos = now
                    elapsed += dtMs
                    if (elapsed >= SampleLoopEndMs) {
                        elapsed = SampleLoopStartMs.toFloat()
                        samplePosMs = SampleLoopStartMs
                        loopGeneration++
                    } else {
                        samplePosMs = elapsed.toInt()
                    }
                }
            }
        }
    }

    val animatedScale by animateFloatAsState(
        targetValue = fontScale.coerceIn(0.8f, 1.2f),
        animationSpec = Ob.SlideSpring,
        label = "stageLyricScale",
    )
    val baseMainStyle = lyricMainTextStyle(
        isLandscape = false,
        scaleOverride = animatedScale,
    )
    val previewMainStyle = remember(baseMainStyle) {
        baseMainStyle.copy(
            fontSize = baseMainStyle.fontSize * StageLyricScale,
            lineHeight = baseMainStyle.lineHeight * StageLyricScale,
        )
    }
    val renderStyles = remember(previewMainStyle, animatedScale) {
        lyricRenderStylesFromMain(
            normal = previewMainStyle,
            subTextSize = PreviewSubTextSizeSp,
            scale = animatedScale,
        )
    }

    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val isTabletLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        config.smallestScreenWidthDp >= 600
    val (focusBlurDeltaPx, focusBlurMaxPx) = computeLyricFocusBlurPx(
        density = density,
        isTabletLandscape = isTabletLandscape,
    )
    val motionStyle = SettingsLibrary.LyricsMotionStyle
    val gentleScrollChain = remember { LyricsScrollChain() }
    val showTranslation = useLivePlayback && SettingsLibrary.NowPlayingTranslation
    val showPhonetic = useLivePlayback && SettingsLibrary.LyricShowPhonetic
    val useBlur = SettingsLibrary.LyricBlurEffect
    val lineBalance = SettingsLibrary.LyricLineBalance

    var firstFollow by remember(useLivePlayback, loopGeneration) { mutableStateOf(true) }
    LaunchedEffect(useLivePlayback, loopGeneration) {
        firstFollow = true
        delay(120L)
        firstFollow = false
    }

    key(useLivePlayback, loopGeneration) {
        val listState = rememberLyricsLazyListState()
        KaraokeLyricsView(
            listState = listState,
            lyrics = lyrics,
            currentPosition = { if (useLivePlayback) livePosMs else samplePosMs },
            onLineClicked = {},
            onLinePressed = {},
            modifier = modifier.padding(horizontal = Ob.S8),
            normalLineTextStyle = renderStyles.normal,
            translationTextStyle = renderStyles.translation,
            accompanimentLineTextStyle = renderStyles.accompaniment,
            phoneticTextStyle = renderStyles.phonetic,
            textColor = textColor,
            blendMode = BlendMode.SrcOver,
            useBlurEffect = useBlur,
            blurDelta = focusBlurDeltaPx,
            maxBlurRadius = focusBlurMaxPx,
            showTranslation = showTranslation,
            showPhonetic = showPhonetic,
            anchor = LyricsAnchor.Fraction(0.38f),
            topFade = LyricsFade.ToAnchor(16.dp),
            bottomFade = LyricsFade.Fraction(0.55f),
            itemSpacing = 14.dp,
            scrollAnimationSpec =
                if (firstFollow) snap() else tween(650, easing = FastOutSlowInEasing),
            scrollChain = if (firstFollow) {
                null
            } else if (motionStyle == LyricsMotionStyle.KASUMI) {
                gentleScrollChain
            } else {
                LyricFollowScrollChain
            },
            autoScrollResumeDelayMillis = 500,
            motionProfile = motionStyle.profile,
            lineBalance = lineBalance,
        )
    }
}

/** 预览舞台相对真实播放页（37.5sp）的等比缩放：保留小/中/大（0.8/1.0/1.2）的真实比例差。 */
private const val StageLyricScale = 0.62f
private const val PreviewSubTextSizeSp = 13
private const val LyricSungCoverMix = 0.3f

private const val SampleLineDurationMs = 3_600
private const val SampleLoopStartMs = SampleLineDurationMs
private const val SampleLoopEndMs = SampleLineDurationMs * 4

/** 重复两组三行歌词，使首帧（start = line 1）即同时呈现上一句、当前扫光句与下一句。 */
private fun buildOnboardingPreviewLyrics(
    prev: String,
    current: String,
    next: String,
): SyncedLyrics {
    val texts = listOf(prev, current, next, prev, current, next)
    var cursor = 0
    val lines = texts.map { text ->
        val start = cursor
        val end = start + SampleLineDurationMs
        cursor = end
        KaraokeLine.MainKaraokeLine(
            syllables = splitKaraokeSyllables(text, start, end),
            translation = null,
            alignment = KaraokeAlignment.Start,
            start = start,
            end = end,
            phonetic = null,
            languageTag = null,
        )
    }
    return SyncedLyrics(lines = lines)
}

/** CJK 按单字切分逐字扫光，拉丁语系按词切分并保留空格。 */
private fun splitKaraokeSyllables(
    text: String,
    startMs: Int,
    endMs: Int,
): List<KaraokeSyllable> {
    if (text.isEmpty()) return emptyList()
    val tokens = if (text.any { it.code > 127 }) {
        text.map { it.toString() }
    } else {
        Regex("\\S+\\s*").findAll(text).map { it.value }.toList().ifEmpty { listOf(text) }
    }
    val totalWeight = tokens.sumOf { it.length.coerceAtLeast(1) }.coerceAtLeast(1)
    val duration = (endMs - startMs).coerceAtLeast(tokens.size)
    var cursor = startMs
    return tokens.mapIndexed { index, token ->
        val share = if (index == tokens.lastIndex) {
            endMs - cursor
        } else {
            (duration * token.length.coerceAtLeast(1) / totalWeight).coerceAtLeast(1)
        }
        val tokenEnd = (cursor + share).coerceAtMost(endMs)
        KaraokeSyllable(token, cursor, tokenEnd).also { cursor = tokenEnd }
    }
}

/**
 * 无本地/正在播放曲目时使用的柔和多色渐变封面（512×512 PNG 缓存于 `cacheDir`）。
 *
 * 相比偏白/偏黑的宣传横幅（且含文字），深色饱和的多色径向渐变交给 PearMesh 三副本旋转与
 * Palette 取色时，呈现更接近真实专辑封面的流动色彩层次与歌词对比度。
 */
@Composable
private fun rememberOnboardingFallbackArtworkUri(context: Context): Uri? {
    var uri by remember(context) {
        val file = File(context.cacheDir, FallbackCoverFileName)
        mutableStateOf(if (file.exists() && file.length() > 0L) Uri.fromFile(file) else null)
    }
    LaunchedEffect(context) {
        if (uri != null) return@LaunchedEffect
        val generated = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.cacheDir, FallbackCoverFileName)
                if (!file.exists() || file.length() == 0L) {
                    val bitmap = renderFallbackCoverBitmap(FallbackCoverSizePx)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
                    }
                    bitmap.recycle()
                }
                Uri.fromFile(file)
            }.getOrNull()
        }
        if (generated != null) uri = generated
    }
    return uri
}

private fun renderFallbackCoverBitmap(size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(0xFF121833.toInt())

    val s = size.toFloat()
    val blobs = listOf(
        Triple(0.18f to 0.22f, 0.72f, 0xFFE04A5A.toInt()), // 珊瑚红
        Triple(0.84f to 0.20f, 0.68f, 0xFF6D4AE6.toInt()), // 暮光紫
        Triple(0.24f to 0.84f, 0.66f, 0xFFE38B4D.toInt()), // 暖琥珀
        Triple(0.82f to 0.78f, 0.74f, 0xFF2399A6.toInt()), // 群青绿
        Triple(0.50f to 0.50f, 0.56f, 0xFF31438E.toInt()), // 午夜蓝
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for ((center, radiusFrac, color) in blobs) {
        val cx = s * center.first
        val cy = s * center.second
        val r = s * radiusFrac
        paint.shader = RadialGradient(
            cx,
            cy,
            r,
            intArrayOf(color, color and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, paint)
    }
    return bitmap
}

private const val FallbackCoverFileName = "onboarding_preview_cover_v1.png"
private const val FallbackCoverSizePx = 512

// ── 共用：控件卡 ────────────────────────────────────────────────────────────

/**
 * 一行偏好装进一张 22dp 圆角的控件卡。
 */
@Composable
internal fun ControlCard(
    colors: OnboardingColors,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val shape = YosRoundedCornerShape(Ob.ControlCorner)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card.copy(alpha = 0.72f))
            .border(Ob.CardStrokeWidth, colors.cardStroke, shape)
            .padding(horizontal = Ob.S16, vertical = Ob.S12),
        content = content,
    )
}

/** 控件卡里的一行：左标题（+ 可选副标题）+ 右控件。 */
@Composable
internal fun ControlRow(
    colors: OnboardingColors,
    title: String,
    subtitle: String? = null,
    control: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f, fill = true)) {
            Text(
                text = title,
                color = colors.ink,
                fontSize = Ob.RowSize,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(Ob.S2))
                Text(
                    text = subtitle,
                    color = colors.ink3,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Spacer(Modifier.width(Ob.S12))
        control()
    }
}

/** 舞台下面的脚注：一行小字，说明这个开关会不会影响别处。 */
@Composable
internal fun StageFootnote(text: String, colors: OnboardingColors) {
    Text(
        text = text,
        color = colors.ink3,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Ob.S2, vertical = Ob.S4),
    )
}
