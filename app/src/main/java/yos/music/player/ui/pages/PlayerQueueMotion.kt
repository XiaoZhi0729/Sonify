package yos.music.player.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Remeasurement
import androidx.compose.ui.layout.RemeasurementModifier
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.code.utils.player.QueueDisplayEntry
import kotlin.math.abs

internal val PlayerQueueHistoryGap = 16.dp
internal const val PlayerQueueCurrentHeaderKey = "queue_current_song"
internal const val PlayerQueueUpcomingControlsKey = "queue_upcoming_controls"
internal const val PlayerQueueHistorySectionKey = "queue_history_section"
internal const val PlayerQueueHistoryPaddingKey = "queue_history_padding"
internal const val PlayerQueueAutoplaySectionKey = "autoplay_section"

// 对齐 MeiloX 实测调优曲线：行位移起速干脆、落位柔和收尾。
internal val PlayerQueueRowAnimationSpec = tween<Float>(
    durationMillis = 400,
    easing = CubicBezierEasing(0.34f, 0.52f, 0.07f, 1f),
)

internal suspend fun animatePlayerQueueRows(
    progress: Animatable<Float, AnimationVector1D>,
    listState: LazyListState,
    headerReturnDistance: Float = 0f,
    isHeaderReturnInterrupted: () -> Boolean = { false },
) {
    var returned = 0f
    var interrupted = false
    progress.animateTo(1f, PlayerQueueRowAnimationSpec) {
        interrupted = interrupted || isHeaderReturnInterrupted()
        if (interrupted) return@animateTo
        val target = headerReturnDistance * value
        if (target != returned) listState.dispatchRawDelta(target - returned)
        returned = target
    }
}

internal data class QueueRowPlacement(
    val top: Float,
    val opacity: Float = 1f,
)

/** 进出分区的行原地淡入淡出，同区留存的行平滑位移。 */
internal fun queueRowPlacement(
    before: QueueRowPlacement?,
    after: QueueRowPlacement?,
    progress: Float,
): QueueRowPlacement {
    require(before != null || after != null)
    val start = before ?: after!!.copy(opacity = 0f)
    val end = after ?: before!!.copy(opacity = 0f)
    val fraction = progress.coerceIn(0f, 1f)
    return QueueRowPlacement(
        top = start.top + (end.top - start.top) * fraction,
        opacity = start.opacity + (end.opacity - start.opacity) * fraction,
    )
}

internal data class PlayerQueueHeaderPosition(
    val top: Float,
    val viewportHeight: Float,
)

internal data class QueueArtworkTarget(
    val topOffset: Float,
    val opacity: Float,
)

/**
 * 将内联当前歌曲头在队列视口内的实时坐标，映射为外壳小封面/全屏静态封面卡片的偏移与淡出系数。
 * 滚出顶边或底边后钳制在边缘并淡至 0，切回封面/歌词页时返场轨迹近而连贯。
 */
internal fun computeQueueArtworkTarget(
    headerTop: Float,
    headerHeight: Float,
    viewportHeight: Float,
): QueueArtworkTarget {
    if (viewportHeight <= 0f || headerHeight <= 0f) {
        return QueueArtworkTarget(topOffset = 0f, opacity = 1f)
    }
    val clampedTop = headerTop.coerceIn(-headerHeight, viewportHeight)
    val visibleBottom = minOf(clampedTop + headerHeight, viewportHeight)
    val visibleTop = maxOf(clampedTop, 0f)
    val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0f)
    return QueueArtworkTarget(
        topOffset = clampedTop,
        opacity = (visibleHeight / headerHeight).coerceIn(0f, 1f),
    )
}

@Composable
internal fun rememberPlayerQueueHeaderPosition(
    listState: LazyListState,
    headerKey: String?,
    headerIndex: Int,
    headerHeight: Float,
    visualOffset: () -> Float = { 0f },
): State<PlayerQueueHeaderPosition> {
    val currentKey = rememberUpdatedState(headerKey)
    val currentIndex = rememberUpdatedState(headerIndex)
    val currentHeight = rememberUpdatedState(headerHeight)
    val currentVisualOffset = rememberUpdatedState(visualOffset)
    return remember(listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val height = (layout.viewportEndOffset - layout.viewportStartOffset)
                .toFloat().coerceAtLeast(0f)
            val header = layout.visibleItemsInfo.firstOrNull { it.key == currentKey.value }
            val top = header?.offset?.toFloat() ?: when {
                currentKey.value == null -> 0f
                listState.firstVisibleItemIndex > currentIndex.value -> -currentHeight.value
                else -> height
            }
            PlayerQueueHeaderPosition(top + currentVisualOffset.value(), height)
        }
    }
}

/**
 * 无历史记录时的顶部阻尼下拉（对标 MeiloX PlayerQueueTopOverscroll）：
 * 下拉时轻微露出临时「历史记录」标题并带弹性阻力，松手后以临界阻尼弹簧回弹归零。
 */
internal class PlayerQueueTopOverscroll(
    private val scope: CoroutineScope,
    private val limit: Float,
    private val isAtTop: () -> Boolean,
    private val onUserInput: () -> Unit = {},
    private val onListScroll: (Float) -> Unit = {},
    private val enabled: () -> Boolean,
) : NestedScrollConnection {
    var offset by mutableFloatStateOf(0f)
        private set
    private var pull = 0f
    private var releaseJob: Job? = null

    private fun interruptRelease() {
        if (releaseJob != null) {
            releaseJob?.cancel()
            releaseJob = null
            pull = 3f * limit * offset / (limit - offset).coerceAtLeast(0.001f)
        }
    }

    private fun updateOffset() {
        offset = if (limit <= 0f || pull <= 0f) 0f else limit * pull / (pull + 3f * limit)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
        onUserInput()
        if (available.y > 0f) {
            if (!enabled() || !isAtTop()) return Offset.Zero
            interruptRelease()
            pull += available.y
            updateOffset()
            return Offset(0f, available.y)
        }
        if (offset <= 0f) return Offset.Zero
        interruptRelease()
        val consumed = maxOf(available.y, -pull)
        pull += consumed
        updateOffset()
        return Offset(0f, consumed)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        onListScroll(consumed.y)
        if (!enabled() || !isAtTop() || source != NestedScrollSource.UserInput || available.y <= 0f) {
            return Offset.Zero
        }
        interruptRelease()
        pull += available.y
        updateOffset()
        return Offset(0f, available.y)
    }

    suspend fun release() {
        if (offset <= 0f) return
        releaseJob?.cancel()
        val job = scope.launch {
            Animatable(offset).animateTo(
                0f,
                spring(dampingRatio = 1f, stiffness = 400f, visibilityThreshold = 0.1f),
            ) { offset = value.coerceAtLeast(0f) }
            offset = 0f
            pull = 0f
        }
        releaseJob = job
        job.join()
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset <= 0f) return Velocity.Zero
        release()
        return Velocity(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (offset <= 0f) return Velocity.Zero
        release()
        return Velocity(0f, available.y)
    }
}

/**
 * 队列数据变更（切歌、清空历史、随机重排）时的视觉锚定器：
 * 利用 `dispatchRawDelta` + `forceRemeasure` 在绘制前修正偏移，保住当前歌曲头视觉位置不跳帧。
 */
internal class PlayerQueueHeaderAnchor(private val listState: LazyListState) : RemeasurementModifier {
    private var currentKey: String? = null
    private var previousHistoryTailKey: String? = null
    private var previousHistoryGap = 0f
    private var beforeLayout: LazyListLayoutInfo? = null
    private var remeasurement: Remeasurement? = null
    private var top = 0f
    private var expectedContentRevision = 0
    var isPending by mutableStateOf(false)
        private set

    override fun onRemeasurementAvailable(remeasurement: Remeasurement) {
        this.remeasurement = remeasurement
    }

    fun update(
        key: String?,
        enabled: Boolean,
        historyTailKey: String?,
        historyGap: Float,
        headerTop: Float? = null,
        layoutChanged: Boolean = false,
        contentRevision: Int = 0,
    ) {
        if (!enabled || key == null) {
            isPending = false
            beforeLayout = null
        } else if (currentKey != null && (currentKey != key || layoutChanged)) {
            val layout = listState.layoutInfo
            if (!isPending) {
                val header = layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }
                val historyTail = layout.visibleItemsInfo.firstOrNull { it.key == previousHistoryTailKey }
                val headerAtViewport = header != null && header.offset <= layout.viewportEndOffset &&
                    header.offset + header.size >= layout.viewportStartOffset
                val historyTailVisible = historyTail != null && historyTail.offset < layout.viewportEndOffset &&
                    historyTail.offset + historyTail.size > layout.viewportStartOffset
                isPending = headerTop != null || headerAtViewport || historyTailVisible
                beforeLayout = if (isPending) layout else null
                top = headerTop ?: header?.offset?.toFloat()
                    ?: historyTail?.let { it.offset + it.size + previousHistoryGap } ?: 0f
            }
            expectedContentRevision = contentRevision
        }
        currentKey = key
        previousHistoryTailKey = historyTailKey
        previousHistoryGap = historyGap
    }

    fun onScroll(consumed: Float) {
        if (isPending) top += consumed
    }

    fun restore(contentRevision: Int = 0, headerTop: (LazyListLayoutInfo) -> Float?) {
        if (!isPending || contentRevision != expectedContentRevision) return
        val layout = listState.layoutInfo
        if (layout === beforeLayout) return
        val measuredTop = headerTop(layout)
        isPending = false
        beforeLayout = null
        if (measuredTop != null && abs(measuredTop - top) >= 0.5f) {
            listState.dispatchRawDelta(measuredTop - top)
            remeasurement?.forceRemeasure()
        }
    }
}

@Composable
internal fun rememberPlayerQueueHeaderAnchor(
    listState: LazyListState,
    currentKey: String?,
    enabled: Boolean,
    historyTailKey: String? = null,
    historyGap: Float = 0f,
    contentRevision: Int = 0,
): PlayerQueueHeaderAnchor {
    val anchor = remember(listState) { PlayerQueueHeaderAnchor(listState) }
    SideEffect {
        anchor.update(currentKey, enabled, historyTailKey, historyGap, contentRevision = contentRevision)
    }
    return anchor
}

/**
 * 动态尾部留白：确保即使待播歌曲数量较少，也能顺利将内联头部滑出顶边并让吸顶控制栏停靠顶部。
 */
internal fun playerQueueTailHeight(
    viewportHeight: Float,
    contentHeight: Float,
    rowHeight: Float,
    bottomContentPadding: Float,
    coverHeight: Float = 0f,
    keepHeaderCollapsed: Boolean = false,
): Float {
    val minimumTail = maxOf(rowHeight, bottomContentPadding)
    val hasScrollableUpcoming = contentHeight + minimumTail > viewportHeight
    val targetHeight = viewportHeight + if (hasScrollableUpcoming) coverHeight else 0f
    val tailHeight = if (contentHeight - coverHeight + rowHeight >= viewportHeight) {
        rowHeight
    } else {
        maxOf(minimumTail, targetHeight - contentHeight).coerceAtLeast(0f)
    }
    return if (keepHeaderCollapsed) maxOf(tailHeight, viewportHeight + coverHeight - contentHeight) else tailHeight
}

internal fun playerQueueHistoryPadding(
    viewportHeight: Float,
    headingHeight: Float,
    rowsHeight: Float,
    gapHeight: Float,
): Float = (viewportHeight - headingHeight - rowsHeight - gapHeight).coerceAtLeast(0f)

/**
 * 三档物理吸附目标计算（对标 MeiloX playerQueueSnapTarget）：
 * - 档位 1（历史展开）：`coverTop = historyLimit`（当存在历史且下拉越过 25% 阈值或静止过半）；
 * - 档位 2（默认头态）：`coverTop = 0f`；
 * - 档位 3（收起头态）：`coverTop = -coverHeight`（上滑收起当前歌曲头，吸顶控制栏顶格停靠）。
 */
internal fun playerQueueSnapTarget(
    coverTop: Float,
    coverHeight: Float,
    viewportHeight: Float,
    scrollDirection: Int,
    hasHistory: Boolean,
    canPinUpcoming: Boolean,
    historyHeight: Float = viewportHeight,
    headerTextTop: Float = 0f,
): Float? {
    if (viewportHeight <= 0f || coverTop !in -coverHeight..viewportHeight) return null
    val historyLimit = historyHeight.coerceIn(0f, viewportHeight)
    if (coverTop == 0f) return 0f
    if (coverTop == historyLimit && hasHistory) return historyLimit
    if (coverTop == -coverHeight && canPinUpcoming) return -coverHeight
    if (coverTop > 0f) {
        val historyRevealThreshold = historyLimit * 0.25f
        return if (hasHistory && ((scrollDirection < 0 && coverTop >= historyRevealThreshold) ||
                (scrollDirection == 0 && coverTop >= historyLimit / 2f))) historyLimit else 0f
    }
    if (!canPinUpcoming) return 0f
    if (scrollDirection > 0) return -coverHeight
    return if (coverTop + headerTextTop.coerceIn(0f, coverHeight) >= 0f) 0f else -coverHeight
}

@Composable
internal fun PlayerQueueSnapEffect(
    listState: LazyListState,
    active: Boolean,
    canSnap: () -> Boolean,
    isReordering: () -> Boolean,
    coverTop: () -> Float,
    snapTarget: (top: Float, travel: Float) -> Float?,
) {
    val currentCanSnap by rememberUpdatedState(canSnap)
    val currentIsReordering by rememberUpdatedState(isReordering)
    val currentCoverTop by rememberUpdatedState(coverTop)
    val currentSnapTarget by rememberUpdatedState(snapTarget)
    LaunchedEffect(listState, active) {
        if (!active) return@LaunchedEffect
        var snapJob: Job? = null
        var dragStart by mutableStateOf<DragInteraction.Start?>(null)
        var pendingSettle by mutableStateOf(false)
        var gestureRevision = 0
        var gestureStartCoverTop = 0f
        launch {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        snapJob?.cancel()
                        gestureRevision++
                        gestureStartCoverTop = currentCoverTop()
                        dragStart = interaction
                        pendingSettle = true
                    }
                    is DragInteraction.Stop -> if (dragStart === interaction.start) dragStart = null
                    is DragInteraction.Cancel -> if (dragStart === interaction.start) {
                        dragStart = null
                        pendingSettle = false
                    }
                }
            }
        }
        snapshotFlow {
            Triple(
                listState.isScrollInProgress || dragStart != null,
                currentIsReordering(),
                currentCanSnap() && pendingSettle,
            )
        }.collect { (scrolling, dragging, ready) ->
            if (!ready || dragging) snapJob?.cancel()
            if (dragging) {
                pendingSettle = false
                return@collect
            }
            if (!scrolling && ready && snapJob?.isActive != true) {
                val top = currentCoverTop()
                val target = currentSnapTarget(top, gestureStartCoverTop - top)
                val distance = target?.let { top - it }
                if (distance == null || abs(distance) < 0.5f) {
                    pendingSettle = false
                } else {
                    val revision = gestureRevision
                    snapJob = launch {
                        listState.animateScrollBy(distance)
                        if (gestureRevision == revision) pendingSettle = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerQueueHeaderAlignmentEffect(
    listState: LazyListState,
    requestKey: String?,
    headerIndex: Int,
    animated: Boolean,
    canAlign: () -> Boolean,
    onScrollInProgress: (Boolean) -> Unit,
    onAligned: (String) -> Unit,
    headerScrollOffset: Int = 0,
) {
    val currentCanAlign by rememberUpdatedState(canAlign)
    val currentOnScrollInProgress by rememberUpdatedState(onScrollInProgress)
    val currentOnAligned by rememberUpdatedState(onAligned)
    LaunchedEffect(listState, requestKey, headerIndex, animated, headerScrollOffset) {
        val key = requestKey ?: return@LaunchedEffect
        snapshotFlow { currentCanAlign() && !listState.isScrollInProgress }.first { it }
        val header = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }
        if (header?.offset != -headerScrollOffset) {
            currentOnScrollInProgress(true)
            try {
                if (animated) listState.animateScrollToItem(headerIndex, headerScrollOffset)
                else listState.scrollToItem(headerIndex, headerScrollOffset)
            } finally {
                currentOnScrollInProgress(false)
            }
        }
        currentOnAligned(key)
    }
}

internal fun playerQueueAutoplaySectionIndex(
    currentQueueIndex: Int,
    autoplayQueueIndex: Int,
    displayedCount: Int,
    inlineCurrent: Boolean,
): Int = when {
    autoplayQueueIndex < 0 || displayedCount == 0 -> displayedCount
    inlineCurrent -> (autoplayQueueIndex - currentQueueIndex - 1).coerceIn(0, displayedCount)
    else -> autoplayQueueIndex.coerceIn(0, displayedCount)
}

internal data class QueueRowVisual(
    val entry: QueueDisplayEntry?,
    val history: Boolean,
    val placement: QueueRowPlacement,
)

internal data class QueueRowsSnapshot(
    val entries: List<QueueDisplayEntry>,
    val currentKey: String?,
    val tops: Map<String, Float>,
    val viewportHeight: Float,
    val rowHeight: Float,
    val historyGap: Float,
    val autoplayKey: String?,
    val autoplayEnabled: Boolean,
    val autoplayHeight: Float,
) {
    fun headerTop(headerHeight: Float, controlsHeight: Float): Float? {
        val current = entries.indexOfFirst { it.key == currentKey }
        if (current < 0) return null
        tops[PlayerQueueCurrentHeaderKey]?.let { return it }
        for (index in 0 until current) {
            tops[entries[index].key]?.let { return it + (current - index) * rowHeight + historyGap }
        }
        val autoplay = if (autoplayEnabled) entries.indexOfFirst { it.key == autoplayKey } else -1
        for (index in current + 1 until entries.size) {
            tops[entries[index].key]?.let {
                val divider = if (autoplay >= 0 && index >= maxOf(autoplay, current + 1)) autoplayHeight else 0f
                return it - (index - current - 1) * rowHeight - divider - headerHeight - controlsHeight
            }
        }
        tops["queue_upcoming_controls_bottom"]?.let { return it - headerHeight - controlsHeight }
        return null
    }

    fun rows(extraKeys: Set<String> = emptySet(), viewportExtension: Float = 0f): Map<String, QueueRowVisual> = buildMap {
        val queueEntries = this@QueueRowsSnapshot.entries
        val current = queueEntries.indexOfFirst { it.key == currentKey }
        if (current < 0) return@buildMap
        listOf(queueEntries.take(current), queueEntries.drop(current + 1)).forEachIndexed { section, rows ->
            val history = section == 0
            val prefix = if (history) "history:" else "upcoming:"
            val autoplay = if (history || !autoplayEnabled) -1 else {
                val index = queueEntries.indexOfFirst { it.key == autoplayKey }
                if (index in 0..current) 0 else rows.indexOfFirst { it.key == autoplayKey }.takeIf { it >= 0 } ?: rows.size
            }
            fun relativeTop(index: Int) = index * rowHeight + if (autoplay in 0..index) autoplayHeight else 0f
            val anchor = rows.indexOfFirst { it.key in tops }
            val base = when {
                anchor >= 0 -> tops.getValue(rows[anchor].key) - relativeTop(anchor)
                history -> tops[PlayerQueueCurrentHeaderKey]?.minus(historyGap + rows.size * rowHeight)
                else -> tops["queue_upcoming_controls_bottom"]
            } ?: return@forEachIndexed
            rows.forEachIndexed { index, entry ->
                val id = prefix + entry.key
                val top = tops[entry.key] ?: (base + relativeTop(index))
                if (id in extraKeys || top in -rowHeight..(viewportHeight + rowHeight + viewportExtension)) {
                    put(id, QueueRowVisual(entry, history, QueueRowPlacement(top)))
                }
            }
            if (autoplay >= 0) {
                val id = "upcoming:autoplay_section"
                val top = tops[PlayerQueueAutoplaySectionKey] ?: (base + autoplay * rowHeight)
                if (id in extraKeys || (top + autoplayHeight >= -rowHeight && top <= viewportHeight + rowHeight + viewportExtension)) {
                    put(id, QueueRowVisual(null, false, QueueRowPlacement(top)))
                }
            }
        }
    }
}

internal class QueueRowsTransition(
    val snapshot: QueueRowsSnapshot,
    val beforeLayout: LazyListLayoutInfo,
    initial: Map<String, QueueRowVisual>,
    val alignHeader: Boolean = false,
    val headerCollapsed: Boolean = false,
) {
    var before by mutableStateOf(initial)
    var after by mutableStateOf<Map<String, QueueRowVisual>?>(null)
    val progress = Animatable(0f)

    fun scrollOffset(history: Boolean, layout: LazyListLayoutInfo): Float {
        val destination = after ?: return 0f
        for (item in layout.visibleItemsInfo) {
            val id = (if (history) "history:" else "upcoming:") + item.key
            destination[id]?.let { return item.offset - it.placement.top }
        }
        return 0f
    }

    fun frame(id: String, layout: LazyListLayoutInfo): QueueRowVisual {
        val start = before[id]
        val end = after?.get(id)
        val visual = end ?: start!!
        val placement = if (after == null) start!!.placement else queueRowPlacement(start?.placement, end?.placement, progress.value)
        return visual.copy(placement = placement.copy(top = placement.top + scrollOffset(visual.history, layout)))
    }

    fun frames(layout: LazyListLayoutInfo): Map<String, QueueRowVisual> =
        (before.keys + after.orEmpty().keys).associateWith { frame(it, layout) }
}
