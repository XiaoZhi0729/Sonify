package yos.music.player.ui.widgets.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.ui.pages.FadingMarqueeText
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 迷你播放器横向切歌方向判定（移植自 MeiloX-2.0.1）：
 * - 速度达到 500px/s 优先按甩动方向切歌；
 * - 否则位移达到视口宽度一半才切歌；
 * - 返回 1 表示下一首，-1 表示上一首，0 表示回弹取消。
 */
internal fun miniPlayerSwipeDirection(offset: Float, width: Int, velocity: Float): Int = when {
    width <= 0 -> 0
    abs(velocity) >= 500f -> if (velocity < 0f) 1 else -1
    abs(offset) >= width / 2f -> if (offset < 0f) 1 else -1
    else -> 0
}

/**
 * 将手指松手速度（px/s）换算为归一化比例速度（fraction/s），并钳制在合理区间防止弹簧过冲失控。
 */
internal fun swipeReleaseVelocityFraction(velocityPxPerSec: Float, width: Int): Float {
    if (width <= 0) return 0f
    return (velocityPxPerSec / width.toFloat()).coerceIn(-8f, 8f)
}

/**
 * 边界橡皮筋阻力：有邻曲时保持 1:1 跟手；无邻曲（单曲或首尾关闭循环）时柔和压缩位移，
 * 渐近上限 0.28f，避免撞墙感并确保无法触发 50% 切换阈值。
 */
internal fun applySwipeBoundaryResistance(
    rawFraction: Float,
    hasPrev: Boolean,
    hasNext: Boolean,
): Float {
    val limited = when {
        rawFraction > 0f && !hasPrev -> {
            val mag = rawFraction
            (mag * 0.28f) / (0.28f + mag)
        }
        rawFraction < 0f && !hasNext -> {
            val mag = -rawFraction
            -((mag * 0.28f) / (0.28f + mag))
        }
        else -> rawFraction
    }
    return limited.coerceIn(-1f, 1f)
}

// 与 PlayerControlMotion 保持同款临界阻尼无回弹弹簧手感：干脆利落、支持接住手指初速度。
private val MiniSwipeCommitSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 460f,
    visibilityThreshold = 0.001f,
)

private val MiniSwipeCancelSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 460f,
    visibilityThreshold = 0.001f,
)

/** 迷你播放器三页（上一首 / 当前 / 下一首）滑动状态与弹簧落位控制器。 */
internal class MiniPlayerTrackSwipeState(private val scope: CoroutineScope) {
    var fraction by mutableFloatStateOf(0f)
        private set
    var captured by mutableStateOf<List<YosMediaItem?>?>(null)
        private set

    private var capturedIndex = -1
    private var capturedMediaId: String? = null
    private var settling: Job? = null

    fun begin(current: YosMediaItem) {
        settling?.cancel()
        fraction = 0f
        val snapshot = MediaController.captureTrackSwipeSnapshot(current)
        capturedIndex = snapshot.capturedIndex
        capturedMediaId = snapshot.capturedMediaId
        captured = listOf(snapshot.previous, snapshot.current, snapshot.next)
    }

    fun drag(rawFraction: Float) {
        val items = captured
        this.fraction = applySwipeBoundaryResistance(
            rawFraction = rawFraction,
            hasPrev = items?.getOrNull(0) != null,
            hasNext = items?.getOrNull(2) != null,
        )
    }

    fun settle(
        direction: Int,
        releaseVelocityPx: Float = 0f,
        viewportWidth: Int = 0,
        onConfirmed: () -> Unit = {},
    ) {
        val target = captured?.getOrNull(direction + 1)
        val controller = MediaController.mediaControl
        val previousIndex = runCatching { controller?.currentMediaItemIndex }.getOrNull()
            ?: MediaController.currentRawIndex.intValue
        val previousMediaId = runCatching { controller?.currentMediaItem?.mediaId }.getOrNull()
            ?: MediaController.musicPlaying.value?.mediaId
            ?: capturedMediaId
        val resolved = if (direction != 0) {
            MediaController.resolveSwipeTarget(forward = direction > 0)
        } else {
            null
        }
        val targetMatches = target != null && resolved != null && (
            resolved.second == target.mediaId ||
                (resolved.second.isNullOrBlank() && target.mediaId.isNullOrBlank() && resolved.first != capturedIndex)
            )
        val commit = direction != 0 &&
            capturedIndex >= 0 &&
            previousIndex == capturedIndex &&
            targetMatches &&
            MediaController.canUserControlSkip()

        val initialVelocity = if (commit) {
            swipeReleaseVelocityFraction(releaseVelocityPx, viewportWidth)
        } else {
            val items = captured
            val movingTowardMissingNeighbor =
                (releaseVelocityPx > 0f && items?.getOrNull(0) == null) ||
                    (releaseVelocityPx < 0f && items?.getOrNull(2) == null)
            if (movingTowardMissingNeighbor) {
                0f
            } else {
                swipeReleaseVelocityFraction(releaseVelocityPx, viewportWidth)
            }
        }
        val spec = if (commit) MiniSwipeCommitSpring else MiniSwipeCancelSpring

        settling = scope.launch {
            val confirmation = if (commit) {
                async {
                    // 延后 1 帧再触发切歌命令，让弹簧动画第 0 帧先顺滑起飞，避免 IPC/封面解码抢占首帧。
                    withFrameNanos { }
                    if (direction > 0) {
                        MediaController.userSkipNext()
                    } else {
                        MediaController.userSkipPrevious()
                    }
                    val switched = withTimeoutOrNull(750) {
                        snapshotFlow {
                            val nowIndex = MediaController.currentRawIndex.intValue
                            val nowMediaId = MediaController.musicPlaying.value?.mediaId
                            nowIndex != previousIndex || nowMediaId != previousMediaId
                        }.first { it }
                    }
                    if (switched != null) onConfirmed()
                }
            } else {
                null
            }
            animate(
                initialValue = fraction,
                targetValue = if (commit) -direction.toFloat() else 0f,
                initialVelocity = initialVelocity,
                animationSpec = spec,
            ) { value, _ ->
                fraction = value
            }
            confirmation?.await()
            fraction = 0f
            captured = null
        }
    }

    fun dispose() {
        settling?.cancel()
    }
}

/**
 * 迷你播放器歌名/歌手左右滑动切歌视口（仅滑动文字区域，封面保持固定不动）。
 * 静止态（`captured == null`）不开启离屏层和渐隐遮罩，保证列表滚动零额外开销。
 */
@Composable
internal fun MiniPlayerTrackSwipe(
    track: YosMediaItem,
    modifier: Modifier = Modifier,
    edgeInset: Dp = 8.dp,
    enabled: Boolean = true,
    onSwipeActiveChanged: (Boolean) -> Unit = {},
    content: @Composable (track: YosMediaItem, allowMarquee: Boolean) -> Unit,
) {
    var width by remember { mutableIntStateOf(0) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentContent by rememberUpdatedState(content)
    val currentTrack by rememberUpdatedState(track)
    val currentOnSwipeActiveChanged by rememberUpdatedState(onSwipeActiveChanged)
    val motion = remember(scope) { MiniPlayerTrackSwipeState(scope) }

    DisposableEffect(motion) {
        onDispose {
            currentOnSwipeActiveChanged(false)
            motion.dispose()
        }
    }

    val swipeWidth = width
    val captured = motion.captured

    fun settle(direction: Int, releaseVelocityPx: Float = 0f, velocitySwitch: Boolean = false) {
        motion.settle(
            direction = direction,
            releaseVelocityPx = releaseVelocityPx,
            viewportWidth = swipeWidth,
        ) {
            if (velocitySwitch) {
                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
            }
        }
    }

    Box(
        modifier
            .layout { measurable, constraints ->
                // 向左延伸 edgeInset 到封面间距内，让静止基线不变且滑动/跑马灯在间距内柔和淡出。
                val inset = edgeInset.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = inset))
                layout(constraints.constrainWidth(placeable.width - inset), placeable.height) {
                    placeable.placeRelative(-inset, 0)
                }
            }
            .graphicsLayer {
                clip = true
                compositingStrategy = if (captured != null) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithCache {
                val edge = (edgeInset.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(0.5f)
                val mask = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    edge to Color.Black,
                    1f - edge to Color.Black,
                    1f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    if (captured != null && edge > 0f) {
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                }
            }
            .onSizeChanged { width = it.width }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(edgeInset, enabled, swipeWidth) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!enabled) return@awaitEachGesture
                    fun rootPosition(position: Offset): Offset =
                        coordinates?.takeIf { it.isAttached }?.localToRoot(position) ?: position
                    val origin = rootPosition(down.position)
                    var dragOriginX = origin.x
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, origin)
                    var horizontal = false
                    var finished = false
                    var thresholdReached = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val position = rootPosition(change.position)
                            tracker.addPosition(change.uptimeMillis, position)
                            if (!change.pressed) {
                                if (horizontal) {
                                    // 消费抬手事件，避免滑动松手后误触发外层 clickable 展开全屏播放页。
                                    change.consume()
                                    val velocity = tracker.calculateVelocity().x
                                    settle(
                                        direction = miniPlayerSwipeDirection(
                                            offset = motion.fraction * swipeWidth,
                                            width = swipeWidth,
                                            velocity = velocity,
                                        ),
                                        releaseVelocityPx = velocity,
                                        velocitySwitch = abs(velocity) >= 500f,
                                    )
                                    finished = true
                                }
                                break
                            }
                            if (change.isConsumed) break
                            val distance = position - origin
                            if (!horizontal) {
                                if (abs(distance.y) > viewConfiguration.touchSlop &&
                                    abs(distance.y) >= abs(distance.x)
                                ) {
                                    break
                                }
                                if (abs(distance.x) <= viewConfiguration.touchSlop) continue
                                horizontal = true
                                // 以跨越 touchSlop 的位置作为滑动零点，消除起步瞬间跳动。
                                dragOriginX = position.x
                                currentOnSwipeActiveChanged(true)
                                motion.begin(currentTrack)
                            }
                            change.consume()
                            motion.drag((position.x - dragOriginX) / swipeWidth.coerceAtLeast(1))
                            val direction = if (motion.fraction < 0f) 1 else -1
                            val reached = swipeWidth > 0 &&
                                abs(motion.fraction) >= 0.5f &&
                                motion.captured?.getOrNull(direction + 1) != null
                            if (reached && !thresholdReached) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            }
                            thresholdReached = reached
                        }
                    } finally {
                        currentOnSwipeActiveChanged(false)
                        if (horizontal && !finished) settle(0)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val items = captured
        if (items == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = edgeInset),
                verticalArrangement = Arrangement.Center,
            ) {
                currentContent(track, true)
            }
        } else {
            // 中间页负责测量宽度，左右邻页精确复用同宽并按 fraction 位移。
            items.forEachIndexed { index, item ->
                if (item != null) {
                    Column(
                        modifier = (if (index == 1) Modifier.fillMaxWidth() else Modifier.matchParentSize())
                            .align(Alignment.CenterStart)
                            .absoluteOffset {
                                // 仅在布局阶段读取 motion.fraction，实现拖动与弹簧落位期间零重组。
                                IntOffset(((motion.fraction + (index - 1)) * swipeWidth).roundToInt(), 0)
                            }
                            .padding(start = edgeInset),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        currentContent(item, false)
                    }
                }
            }
        }
    }
}

/**
 * 迷你播放器歌名/歌手两行文本：
 * - 静止且可见时复用项目既有的 [FadingMarqueeText] 平滑跑马灯；
 * - 左右滑动切歌期间切回普通单行裁剪 [Text]，避免每页叠加 `saveLayer` 并保持滚动静止。
 */
@Composable
internal fun MiniPlayerMarqueeTitleLines(
    track: YosMediaItem,
    defaultTitle: String,
    titleFontSize: TextUnit,
    titleLineHeight: TextUnit,
    artistFontSize: TextUnit,
    artistLineHeight: TextUnit,
    titleColor: Color,
    artistColor: Color,
    marqueeEnabled: Boolean,
    allowMarquee: Boolean,
    fadeWidth: Dp = 8.dp,
) {
    val titleText = track.title ?: defaultTitle
    val artistText = track.artists ?: ""
    val useMarquee = allowMarquee && marqueeEnabled
    if (allowMarquee) {
        key(track.mediaId ?: titleText, titleText) {
            FadingMarqueeText(
                text = titleText,
                fontSize = titleFontSize,
                fontWeight = FontWeight.Medium,
                lineHeight = titleLineHeight,
                color = titleColor,
                marqueeEnabled = useMarquee,
                leftFadeWidth = fadeWidth,
                rightFadeWidth = fadeWidth,
            )
        }
        key(track.mediaId ?: titleText, artistText) {
            FadingMarqueeText(
                text = artistText,
                fontSize = artistFontSize,
                fontWeight = FontWeight.Normal,
                lineHeight = artistLineHeight,
                color = artistColor,
                marqueeEnabled = useMarquee,
                leftFadeWidth = fadeWidth,
                rightFadeWidth = fadeWidth,
            )
        }
    } else {
        Text(
            text = titleText,
            fontWeight = FontWeight.Medium,
            fontSize = titleFontSize,
            lineHeight = titleLineHeight,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            color = titleColor,
        )
        Text(
            text = artistText,
            fontWeight = FontWeight.Normal,
            fontSize = artistFontSize,
            lineHeight = artistLineHeight,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            color = artistColor,
        )
    }
}
