package yos.music.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import yos.music.player.ui.navigation.HouseId
import kotlin.math.abs

private val BottomChromeSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 400f,
    visibilityThreshold = .001f,
)

private const val ScrollRetargetCooldownMs = 100L

internal fun compactRightHouse(visibleHouses: List<HouseId>): HouseId? = when {
    visibleHouses.isEmpty() -> null
    HouseId.Search in visibleHouses -> HouseId.Search
    else -> visibleHouses.last()
}

private val DefaultVisibleBottomHouses = listOf(
    HouseId.Home,
    HouseId.Favorites,
    HouseId.Library,
    HouseId.Search,
)

/** One reversible clock for the navigation controls and the existing mini-player's bounds. */
@Stable
class BottomChromeState(private val scope: CoroutineScope, initialHouse: HouseId) {
    private val animation = Animatable(0f)
    private var recordedOrigin by mutableStateOf(
        if (initialHouse == HouseId.Search) HouseId.Home else initialHouse
    )
    private var collapsed = false
    private var playerBusy = false
    private var miniSwipeBusy = false
    private var motion: Job? = null
    private var generation = 0
    private var scrollRetarget: Job? = null
    private var pendingScrollTarget: Boolean? = null
    internal var onDiagnostic: ((phase: String, collapsed: Boolean) -> Unit)? = null

    // Animatable resets its own velocity on cancellation. Keep the last actual
    // frame's velocity, including across a pause before a resumed job gets a frame.
    private var retainedVelocity = 0f

    /** Read in layout/draw; momentum at a reversed endpoint must not yield invalid geometry. */
    val progress: Float get() = animation.value.coerceIn(0f, 1f)
    val origin: HouseId get() = recordedOrigin

    fun recordHouse(house: HouseId, visibleHouses: List<HouseId> = DefaultVisibleBottomHouses) {
        val right = compactRightHouse(visibleHouses)
        if (house in visibleHouses && (visibleHouses.size < 2 || house != right)) {
            recordedOrigin = house
        }
    }

    fun sanitizeOrigin(visibleHouses: List<HouseId>) {
        if (visibleHouses.isEmpty()) return
        val right = compactRightHouse(visibleHouses)
        if (recordedOrigin !in visibleHouses || (visibleHouses.size >= 2 && recordedOrigin == right)) {
            recordedOrigin = visibleHouses.firstOrNull { it != right } ?: visibleHouses.first()
        }
    }

    fun setCollapsed(collapsed: Boolean) {
        // Navigation/taps own an immediate command. A queued scroll must never
        // undo that command after the user has already switched screens.
        val intentChanged = (pendingScrollTarget ?: this.collapsed) != collapsed
        scrollRetarget?.cancel()
        scrollRetarget = null
        pendingScrollTarget = null
        retarget(collapsed)
        if (intentChanged) onDiagnostic?.invoke("command", collapsed)
    }

    fun setCollapsedFromScroll(collapsed: Boolean) {
        if (scrollRetarget != null) {
            val intentChanged = (pendingScrollTarget ?: this.collapsed) != collapsed
            pendingScrollTarget = collapsed
            if (intentChanged) onDiagnostic?.invoke("scroll_intent", collapsed)
            return
        }
        if (this.collapsed == collapsed) {
            // Already the intent: still heal a spring that stopped short of it.
            retarget(collapsed)
            return
        }
        retarget(collapsed)
        onDiagnostic?.invoke("scroll_intent", collapsed)
        scrollRetarget = scope.launch {
            try {
                do {
                    delay(ScrollRetargetCooldownMs)
                    val next = pendingScrollTarget
                    pendingScrollTarget = null
                    if (next == null) break
                    if (next == this@BottomChromeState.collapsed && animation.value == (if (next) 1f else 0f)) break
                    retarget(next)
                } while (true)
            } finally {
                if (scrollRetarget === coroutineContext[Job]) scrollRetarget = null
            }
        }
    }

    private fun retarget(collapsed: Boolean) {
        if (this.collapsed == collapsed) {
            val target = if (collapsed) 1f else 0f
            if (!isBusy && motion?.isActive != true && animation.value != target) animateToTarget()
            return
        }
        this.collapsed = collapsed
        if (!isBusy) animateToTarget()
    }

    internal fun describe(): String =
        "chrome=$progress chromeTarget=$collapsed chromeMotion=${motion?.isActive == true} " +
            "chromePlayerBusy=$playerBusy chromeSwipeBusy=$miniSwipeBusy chromePending=$pendingScrollTarget"

    fun setPlayerBusy(busy: Boolean) {
        if (playerBusy == busy) return
        val wasBusy = isBusy
        playerBusy = busy
        busyChanged(wasBusy)
    }

    fun setMiniSwipeBusy(busy: Boolean) {
        if (miniSwipeBusy == busy) return
        val wasBusy = isBusy
        miniSwipeBusy = busy
        busyChanged(wasBusy)
    }

    private val isBusy: Boolean get() = playerBusy || miniSwipeBusy

    private fun busyChanged(wasBusy: Boolean) {
        if (!wasBusy && isBusy) {
            generation++
            motion?.cancel()
            motion = null
            retainedVelocity = 0f
        } else if (wasBusy && !isBusy) {
            animateToTarget()
        }
    }

    private fun animateToTarget() {
        val velocity = retainedVelocity
        val owner = ++generation
        motion?.cancel()
        motion = null
        val target = if (collapsed) 1f else 0f
        if (animation.value == target && velocity == 0f) return
        motion = scope.launch {
            try {
                animation.animateTo(target, BottomChromeSpring, initialVelocity = velocity) {
                    retainedVelocity = this.velocity
                }
            } finally {
                if (generation == owner) {
                    motion = null
                    retainedVelocity = 0f
                }
            }
            if (generation == owner) onDiagnostic?.invoke("settled", collapsed)
        }
    }
}

@Composable
fun rememberBottomChromeState(initialHouse: HouseId): BottomChromeState {
    val scope = rememberCoroutineScope()
    // initialHouse seeds the origin once; navigation changes use recordHouse and
    // must never replace an in-flight animation or an existing freeze owner.
    return remember(scope) { BottomChromeState(scope, initialHouse) }
}

/** Pure per-gesture intent detector. True collapses, false expands, null leaves the target alone. */
internal class BottomChromeScrollIntent(private val touchSlop: Float) {
    private var total = Offset.Zero
    private var horizontal = false
    private var lastIntent: Boolean? = null
    private var extremeY = 0f

    fun dragBy(delta: Offset): Boolean? {
        if (horizontal) return null
        total += delta
        val previous = lastIntent
        if (previous == null) {
            if (total.getDistance() <= touchSlop) return null
            if (abs(total.x) >= abs(total.y)) {
                horizontal = true
                return null
            }
            extremeY = total.y
            return (total.y < 0f).also { lastIntent = it }
        }
        // Measure reversal from the latest extreme, not each delta's sign: a
        // little pointer jitter must not erase genuine reverse travel.
        extremeY = if (previous) minOf(extremeY, total.y) else maxOf(extremeY, total.y)
        val reversed = if (previous) total.y - extremeY else extremeY - total.y
        if (reversed <= touchSlop) return null
        extremeY = total.y
        return (!previous).also { lastIntent = it }
    }
}

/**
 * Stable host provided by [MainActivity] via [LocalBottomChromeScrollHost] so page-level scroll
 * containers can drive bottom-chrome collapse without reacting to nested scrollable lists.
 */
@Stable
class BottomChromeScrollHost(
    val state: BottomChromeState,
    val isEnabled: () -> Boolean,
)

val LocalBottomChromeScrollHost = staticCompositionLocalOf<BottomChromeScrollHost?> { null }

/**
 * Tracks vertical scroll displacement of a single page-level scroll container.
 * Nested list drags leave the outer container's scroll position unchanged (deltaY == 0),
 * so only genuine page travel drives bottom-chrome collapse/expand.
 */
internal class BottomChromePageScrollTracker(private val touchSlop: Float) {
    private var intent: BottomChromeScrollIntent? = null
    private var hadUserScroll = false
    private var lastSource: NestedScrollSource? = null

    fun onPageScrolled(deltaY: Float, source: NestedScrollSource, enabled: Boolean): Boolean? {
        if (!enabled) {
            reset()
            return null
        }
        if (source == NestedScrollSource.UserInput && lastSource == NestedScrollSource.SideEffect) {
            // A new finger drag interrupted an active fling: begin a fresh gesture.
            reset()
        }
        lastSource = source
        if (deltaY == 0f) return null
        return when (source) {
            NestedScrollSource.UserInput -> {
                hadUserScroll = true
                ensureIntent().dragBy(Offset(0f, deltaY))
            }
            NestedScrollSource.SideEffect -> {
                if (!hadUserScroll) return null
                ensureIntent().dragBy(Offset(0f, deltaY))
            }
            else -> null
        }
    }

    fun onGestureFinished() {
        reset()
    }

    private fun ensureIntent(): BottomChromeScrollIntent =
        intent ?: BottomChromeScrollIntent(touchSlop).also { intent = it }

    private fun reset() {
        intent = null
        hadUserScroll = false
        lastSource = null
    }
}

private class LazyScrollSnapshot {
    var valid = false
    var firstKey: Any? = null
    var firstOffset = 0
    var lastKey: Any? = null
    var lastOffset = 0
    var firstIndex = 0
    var firstScrollOffset = 0

    fun clear() {
        valid = false
        firstKey = null
        lastKey = null
    }
}

/**
 * Computes exact signed vertical content displacement of a lazy container between pre-scroll and
 * post-scroll snapshots. Negative values mean scrolling downward (collapse), positive mean upward
 * (expand), and 0f means the outer container itself did not scroll (e.g. a nested list scrolled).
 */
internal fun computeLazyScrollDelta(
    beforeFirstKey: Any?,
    beforeFirstOffset: Int,
    beforeLastKey: Any?,
    beforeLastOffset: Int,
    beforeFirstIndex: Int,
    beforeFirstScrollOffset: Int,
    afterFirstIndex: Int,
    afterFirstScrollOffset: Int,
    afterFirstMatchOffset: Int?,
    afterLastMatchOffset: Int?,
    consumedY: Float,
    reverseLayout: Boolean,
): Float {
    val rawDelta = when {
        afterFirstMatchOffset != null -> (afterFirstMatchOffset - beforeFirstOffset).toFloat()
        afterLastMatchOffset != null -> (afterLastMatchOffset - beforeLastOffset).toFloat()
        afterFirstIndex != beforeFirstIndex -> {
            val magnitude = abs(consumedY).takeIf { it > 0f } ?: 1f
            if (afterFirstIndex > beforeFirstIndex) -magnitude else magnitude
        }
        afterFirstScrollOffset != beforeFirstScrollOffset ->
            (beforeFirstScrollOffset - afterFirstScrollOffset).toFloat()
        else -> 0f
    }
    return if (reverseLayout) -rawDelta else rawDelta
}

/**
 * Observes genuine vertical scrolling of a page-level [LazyListState].
 * Place after `.overScrollVertical(...)` so nested child scroll containers do not trigger
 * bottom-chrome collapse when the outer page itself stays still.
 */
fun Modifier.observeBottomChromePageScroll(state: LazyListState): Modifier =
    this then ObserveBottomChromePageScrollElement(state)

/**
 * Observes genuine vertical scrolling of a page-level [LazyGridState].
 * Place after `.overScrollVertical(...)` so nested child scroll containers do not trigger
 * bottom-chrome collapse when the outer page itself stays still.
 */
fun Modifier.observeBottomChromePageScroll(state: LazyGridState): Modifier =
    this then ObserveBottomChromePageScrollElement(state)

/**
 * Observes genuine vertical scrolling of a page-level [ScrollState] (`verticalScroll`).
 */
fun Modifier.observeBottomChromePageScroll(state: ScrollState): Modifier =
    this then ObserveBottomChromePageScrollElement(state)

private data class ObserveBottomChromePageScrollElement(
    val scrollState: Any,
) : ModifierNodeElement<ObserveBottomChromePageScrollNode>() {
    override fun create() = ObserveBottomChromePageScrollNode(scrollState)

    override fun update(node: ObserveBottomChromePageScrollNode) {
        node.updateState(scrollState)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "observeBottomChromePageScroll"
        properties["scrollState"] = scrollState
    }
}

private class ObserveBottomChromePageScrollNode(
    private var scrollState: Any,
) : DelegatingNode(), CompositionLocalConsumerModifierNode {

    private val snapshot = LazyScrollSnapshot()
    private var beforeScrollValue = 0
    private var hasBeforeScrollValue = false
    private var trackerTouchSlop = Float.NaN
    private var tracker: BottomChromePageScrollTracker? = null

    private fun resolveTracker(): BottomChromePageScrollTracker {
        val touchSlop = currentValueOf(LocalViewConfiguration).touchSlop
        val existing = tracker
        if (existing != null && trackerTouchSlop == touchSlop) return existing
        trackerTouchSlop = touchSlop
        return BottomChromePageScrollTracker(touchSlop).also { tracker = it }
    }

    fun updateState(newState: Any) {
        if (scrollState !== newState) {
            scrollState = newState
            snapshot.clear()
            hasBeforeScrollValue = false
        }
    }

    private val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val host = currentValueOf(LocalBottomChromeScrollHost) ?: return Offset.Zero
            when (val s = scrollState) {
                is LazyListState -> {
                    val items = s.layoutInfo.visibleItemsInfo
                    if (items.isNotEmpty()) {
                        val first = items.first()
                        val last = items.last()
                        snapshot.valid = true
                        snapshot.firstKey = first.key
                        snapshot.firstOffset = first.offset
                        snapshot.lastKey = last.key
                        snapshot.lastOffset = last.offset
                        snapshot.firstIndex = s.firstVisibleItemIndex
                        snapshot.firstScrollOffset = s.firstVisibleItemScrollOffset
                    } else {
                        snapshot.clear()
                    }
                }
                is LazyGridState -> {
                    val items = s.layoutInfo.visibleItemsInfo
                    if (items.isNotEmpty()) {
                        val first = items.first()
                        val last = items.last()
                        snapshot.valid = true
                        snapshot.firstKey = first.key
                        snapshot.firstOffset = first.offset.y
                        snapshot.lastKey = last.key
                        snapshot.lastOffset = last.offset.y
                        snapshot.firstIndex = s.firstVisibleItemIndex
                        snapshot.firstScrollOffset = s.firstVisibleItemScrollOffset
                    } else {
                        snapshot.clear()
                    }
                }
                is ScrollState -> {
                    beforeScrollValue = s.value
                    hasBeforeScrollValue = true
                }
            }
            // Keep host referenced to match previous no-op when null.
            @Suppress("UNUSED_EXPRESSION") host
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val host = currentValueOf(LocalBottomChromeScrollHost) ?: return Offset.Zero
            val activeTracker = resolveTracker()
            when (val s = scrollState) {
                is LazyListState -> {
                    if (!snapshot.valid) {
                        if (!host.isEnabled()) activeTracker.onGestureFinished()
                        return Offset.Zero
                    }
                    val items = s.layoutInfo.visibleItemsInfo
                    val beforeFirstKey = snapshot.firstKey
                    val beforeLastKey = snapshot.lastKey
                    var firstMatchOffset: Int? = null
                    var lastMatchOffset: Int? = null
                    for (i in items.indices) {
                        val item = items[i]
                        if (firstMatchOffset == null && item.key == beforeFirstKey) {
                            firstMatchOffset = item.offset
                        }
                        if (lastMatchOffset == null && item.key == beforeLastKey) {
                            lastMatchOffset = item.offset
                        }
                        if (firstMatchOffset != null && lastMatchOffset != null) break
                    }
                    val deltaY = computeLazyScrollDelta(
                        beforeFirstKey = beforeFirstKey,
                        beforeFirstOffset = snapshot.firstOffset,
                        beforeLastKey = beforeLastKey,
                        beforeLastOffset = snapshot.lastOffset,
                        beforeFirstIndex = snapshot.firstIndex,
                        beforeFirstScrollOffset = snapshot.firstScrollOffset,
                        afterFirstIndex = s.firstVisibleItemIndex,
                        afterFirstScrollOffset = s.firstVisibleItemScrollOffset,
                        afterFirstMatchOffset = firstMatchOffset,
                        afterLastMatchOffset = lastMatchOffset,
                        consumedY = consumed.y,
                        reverseLayout = s.layoutInfo.reverseLayout,
                    )
                    snapshot.clear()
                    activeTracker.onPageScrolled(deltaY, source, host.isEnabled())
                        ?.let(host.state::setCollapsedFromScroll)
                }
                is LazyGridState -> {
                    if (!snapshot.valid) {
                        if (!host.isEnabled()) activeTracker.onGestureFinished()
                        return Offset.Zero
                    }
                    val items = s.layoutInfo.visibleItemsInfo
                    val beforeFirstKey = snapshot.firstKey
                    val beforeLastKey = snapshot.lastKey
                    var firstMatchOffset: Int? = null
                    var lastMatchOffset: Int? = null
                    for (i in items.indices) {
                        val item = items[i]
                        if (firstMatchOffset == null && item.key == beforeFirstKey) {
                            firstMatchOffset = item.offset.y
                        }
                        if (lastMatchOffset == null && item.key == beforeLastKey) {
                            lastMatchOffset = item.offset.y
                        }
                        if (firstMatchOffset != null && lastMatchOffset != null) break
                    }
                    val deltaY = computeLazyScrollDelta(
                        beforeFirstKey = beforeFirstKey,
                        beforeFirstOffset = snapshot.firstOffset,
                        beforeLastKey = beforeLastKey,
                        beforeLastOffset = snapshot.lastOffset,
                        beforeFirstIndex = snapshot.firstIndex,
                        beforeFirstScrollOffset = snapshot.firstScrollOffset,
                        afterFirstIndex = s.firstVisibleItemIndex,
                        afterFirstScrollOffset = s.firstVisibleItemScrollOffset,
                        afterFirstMatchOffset = firstMatchOffset,
                        afterLastMatchOffset = lastMatchOffset,
                        consumedY = consumed.y,
                        reverseLayout = s.layoutInfo.reverseLayout,
                    )
                    snapshot.clear()
                    activeTracker.onPageScrolled(deltaY, source, host.isEnabled())
                        ?.let(host.state::setCollapsedFromScroll)
                }
                is ScrollState -> {
                    if (!hasBeforeScrollValue) {
                        if (!host.isEnabled()) activeTracker.onGestureFinished()
                        return Offset.Zero
                    }
                    hasBeforeScrollValue = false
                    val deltaY = (beforeScrollValue - s.value).toFloat()
                    activeTracker.onPageScrolled(deltaY, source, host.isEnabled())
                        ?.let(host.state::setCollapsedFromScroll)
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            snapshot.clear()
            hasBeforeScrollValue = false
            tracker?.onGestureFinished()
            return Velocity.Zero
        }
    }

    init {
        delegate(nestedScrollModifierNode(connection, null))
    }
}
