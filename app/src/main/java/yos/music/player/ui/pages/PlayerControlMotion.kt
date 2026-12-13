package yos.music.player.ui.pages

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawModifierNode
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Shared fade window for phone landscape control crossfades. */
internal const val PlayerControlsFadeDurationMillis = 220

internal val PlayerControlsFadeSpec = tween<Float>(
    durationMillis = PlayerControlsFadeDurationMillis,
    easing = FastOutSlowInEasing,
)

/** Vertical displacement distance (in dp) for portrait bottom controls enter/exit glide. */
internal const val PlayerControlsSlideDistanceDp = 104

/**
 * Critically damped Apple-style springs (`dampingRatio = 1.0f`, zero overshoot):
 * - Enter: responsive rise from bottom into rest without exposing a bottom gap.
 * - Exit: ~25% brisker stiffness so controls tuck smoothly out of the way.
 * - `visibilityThreshold = 0.0005f` guarantees clean arrival past `0.001f`/`0.999f` phase cutoffs.
 */
internal val PlayerControlsEnterSpringSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 360f,
    visibilityThreshold = 0.0005f,
)

internal val PlayerControlsExitSpringSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 460f,
    visibilityThreshold = 0.0005f,
)

/** Invoked when the user intentionally scrolls upward on lyrics to tuck controls away. */
internal val LocalPlayerManualLyricsScroll = staticCompositionLocalOf<() -> Unit> { {} }

internal enum class PlayerLyricsScrollAction {
    None,
    Reveal,
    Hide,
}

/**
 * Pure directional lyric-scroll recognizer for [androidx.compose.ui.input.nestedscroll.NestedScrollConnection].
 *
 * - Finger drags **down** (`deltaY > 0`, scrolling toward earlier lyrics or pulling down at top)
 *   past [thresholdPx]: emits [PlayerLyricsScrollAction.Reveal] (re-emittable after [revealCooldownMs]
 *   during sustained drag).
 * - Finger drags **up** (`deltaY < 0`, reading upcoming lyrics) past [thresholdPx]: emits
 *   [PlayerLyricsScrollAction.Hide] once per continuous upward gesture.
 * - Reversing direction immediately resets the opposite accumulator without lifting the finger,
 *   allowing fluid mid-flight animation reversal.
 */
internal class PlayerLyricsScrollGestureTracker(
    private val thresholdPx: Float,
    private val revealCooldownMs: Long = 300L,
) {
    private var downwardDragPx = 0f
    private var upwardDragPx = 0f
    private var revealTriggered = false
    private var hideTriggered = false
    private var lastRevealMs = Long.MIN_VALUE

    fun onUserScroll(deltaY: Float, nowMs: Long): PlayerLyricsScrollAction {
        val threshold = thresholdPx.coerceAtLeast(1f)
        if (deltaY > 0f) {
            upwardDragPx = 0f
            hideTriggered = false
            downwardDragPx += deltaY
            if (downwardDragPx >= threshold) {
                val cooldownElapsed = lastRevealMs == Long.MIN_VALUE || (nowMs - lastRevealMs) >= revealCooldownMs
                if (!revealTriggered || cooldownElapsed) {
                    revealTriggered = true
                    lastRevealMs = nowMs
                    return PlayerLyricsScrollAction.Reveal
                }
            }
        } else if (deltaY < 0f) {
            downwardDragPx = 0f
            revealTriggered = false
            upwardDragPx += -deltaY
            if (upwardDragPx >= threshold && !hideTriggered) {
                hideTriggered = true
                return PlayerLyricsScrollAction.Hide
            }
        }
        return PlayerLyricsScrollAction.None
    }

    fun reset() {
        downwardDragPx = 0f
        upwardDragPx = 0f
        revealTriggered = false
        hideTriggered = false
    }
}

/**
 * Five independent visual tiers for portrait bottom-control wave choreography.
 *
 * Design invariants (zero row collision on both enter and exit):
 * - Structural rows (`Progress < Transport < Volume < BottomDock`) have strictly increasing
 *   vertical travel (`42dp < 62dp < 78dp < 92dp`) and strictly increasing enter stagger
 *   (`0ms < 28ms < 54ms < 78ms`), reversing cleanly on exit (`0ms < 20ms < 38ms < 56ms`).
 * - Because lower rows travel farther and trail on enter / lead on exit, inter-row spacing
 *   gently compresses into formation on arrival and fans out cleanly on dismissal.
 * - `FloatingPills` bloom lightly above the progress bar on enter (`+62ms`, `0.86f → 1f`) and
 *   tuck immediately on exit (`0ms`) so no orphan chips linger in mid-air.
 */
internal enum class PlayerControlMotionTier(
    val slideDistanceDp: Float,
    val minScale: Float,
    val enterDelayMs: Long,
    val exitDelayMs: Long,
    val enterDamping: Float,
    val enterStiffness: Float,
    val exitStiffness: Float,
    val pivotY: Float,
) {
    FloatingPills(
        slideDistanceDp = 24f,
        minScale = 0.86f,
        enterDelayMs = 62L,
        exitDelayMs = 0L,
        enterDamping = 0.86f,
        enterStiffness = 360f,
        exitStiffness = 560f,
        pivotY = 0.78f,
    ),
    Progress(
        slideDistanceDp = 42f,
        minScale = 0.965f,
        enterDelayMs = 0L,
        exitDelayMs = 56L,
        enterDamping = 0.92f,
        enterStiffness = 340f,
        exitStiffness = 460f,
        pivotY = 0.80f,
    ),
    Transport(
        slideDistanceDp = 62f,
        minScale = 0.92f,
        enterDelayMs = 28L,
        exitDelayMs = 38L,
        enterDamping = 0.86f,
        enterStiffness = 320f,
        exitStiffness = 480f,
        pivotY = 0.65f,
    ),
    Volume(
        slideDistanceDp = 78f,
        minScale = 0.945f,
        enterDelayMs = 54L,
        exitDelayMs = 20L,
        enterDamping = 0.94f,
        enterStiffness = 310f,
        exitStiffness = 500f,
        pivotY = 0.80f,
    ),
    BottomDock(
        slideDistanceDp = 92f,
        minScale = 0.955f,
        enterDelayMs = 78L,
        exitDelayMs = 0L,
        enterDamping = 0.96f,
        enterStiffness = 300f,
        exitStiffness = 500f,
        pivotY = 0.85f,
    ),
}

/** Subtle horizontal bloom distance (dp) for left/right floating lyric pills. */
internal const val PlayerControlPillHorizontalBloomDp = 6f

/**
 * Scales a tier's stagger delay by remaining travel so mid-flight reversals respond immediately
 * instead of freezing behind a full rest-to-rest stagger delay.
 */
internal fun computeAdaptiveStaggerDelayMs(
    baseDelayMs: Long,
    currentProgress: Float,
    targetProgress: Float,
): Long {
    if (baseDelayMs <= 0L) return 0L
    val remaining = abs(targetProgress - currentProgress).coerceIn(0f, 1f)
    return (baseDelayMs * remaining).roundToLong()
}

/**
 * Tier vertical displacement in px. Permits tiny (< 1.5%) organic settle above `1f` from buoyant
 * enter springs while clamping strictly at `0f` on the hidden end.
 */
internal fun computeTierSlideOffsetY(
    progress: Float,
    slideDistancePx: Float,
): Float = (1f - progress.coerceIn(0f, 1.015f)) * slideDistancePx.coerceAtLeast(0f)

/** Subtle Z-depth scale emerging toward the viewer on enter (`minScale → 1f`). */
internal fun computeTierScale(
    progress: Float,
    minScale: Float,
): Float {
    val clampedMin = minScale.coerceIn(0.5f, 1f)
    return clampedMin + (1f - clampedMin) * progress.coerceIn(0f, 1.015f)
}

/**
 * Smoothstep opacity curve per tier:
 * - Dissolves cleanly to `0f` by `progress <= 0.06f` (no lingering ghost near bottom edge).
 * - Reaches full `1f` by `progress >= 0.84f` so each tier feels solid as it lands.
 */
internal fun computeTierAlpha(progress: Float): Float {
    val start = 0.06f
    val end = 0.84f
    val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Subtle horizontal expand/tuck drift for floating left/right lyric pills:
 * - `directionSign = -1f` (left pill): starts shifted `+maxDriftPx` inward toward center, glides to `0f`.
 * - `directionSign = +1f` (right pill): starts shifted `-maxDriftPx` inward toward center, glides to `0f`.
 */
internal fun computePillHorizontalBloomPx(
    progress: Float,
    maxDriftPx: Float,
    directionSign: Float,
): Float = -(1f - progress.coerceIn(0f, 1.015f)) * maxDriftPx.coerceAtLeast(0f) * directionSign

/**
 * Coordinates the 5 independent tier springs for portrait bottom controls with zero per-frame
 * recomposition. Reads of [progressOf], [isTierRunning], and [backdropProgress] happen strictly
 * in Draw / derived Layout phases.
 */
@Stable
internal class PlayerControlLayeredMotion(initialVisible: Boolean) {
    private val initialValue = if (initialVisible) 1f else 0f
    private val animatables = Array(PlayerControlMotionTier.entries.size) {
        Animatable(initialValue)
    }

    val isAnyVisible: Boolean by derivedStateOf(structuralEqualityPolicy()) {
        for (i in animatables.indices) {
            val anim = animatables[i]
            if (anim.value > 0.001f || anim.isRunning) return@derivedStateOf true
        }
        false
    }

    /** Tracks the top structural edge (`Progress` tier) for mask, veil, and placeholder sync. */
    val backdropProgress: Float
        get() = animatables[PlayerControlMotionTier.Progress.ordinal].value.coerceIn(0f, 1f)

    fun progressOf(tier: PlayerControlMotionTier): Float = animatables[tier.ordinal].value

    fun isTierRunning(tier: PlayerControlMotionTier): Boolean = animatables[tier.ordinal].isRunning

    internal fun animatableFor(tier: PlayerControlMotionTier): Animatable<Float, *> =
        animatables[tier.ordinal]
}

@Composable
internal fun rememberPlayerControlLayeredMotion(
    visible: Boolean,
    snapImmediately: Boolean = false,
): PlayerControlLayeredMotion {
    val motion = remember { PlayerControlLayeredMotion(initialVisible = visible) }
    LaunchedEffect(visible, snapImmediately) {
        val target = if (visible) 1f else 0f
        if (snapImmediately) {
            for (tier in PlayerControlMotionTier.entries) {
                motion.animatableFor(tier).snapTo(target)
            }
            return@LaunchedEffect
        }
        for (tier in PlayerControlMotionTier.entries) {
            launch {
                val anim = motion.animatableFor(tier)
                val baseDelay = if (visible) tier.enterDelayMs else tier.exitDelayMs
                val staggerMs = computeAdaptiveStaggerDelayMs(baseDelay, anim.value, target)
                if (staggerMs > 0L) {
                    delay(staggerMs)
                }
                val spec = if (visible) {
                    spring(
                        dampingRatio = tier.enterDamping,
                        stiffness = tier.enterStiffness,
                        visibilityThreshold = 0.0005f,
                    )
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = tier.exitStiffness,
                        visibilityThreshold = 0.0005f,
                    )
                }
                anim.animateTo(targetValue = target, animationSpec = spec)
            }
        }
    }
    return motion
}

/**
 * Outer keep-alive placement gate for the layered portrait control deck.
 * Skips placement (`layout(0, 0) {}`) only once every tier has finished exiting, and introduces
 * zero outer graphics layer while visible or animating.
 */
internal fun Modifier.playerControlKeepAliveHost(
    visible: () -> Boolean,
): Modifier = this then PlayerControlKeepAliveHostElement(visible)

private class PlayerControlKeepAliveHostElement(
    private val visible: () -> Boolean,
) : ModifierNodeElement<PlayerControlKeepAliveHostNode>() {
    override fun create() = PlayerControlKeepAliveHostNode(visible)

    override fun update(node: PlayerControlKeepAliveHostNode) {
        node.visibleProvider = visible
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerControlKeepAliveHost"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerControlKeepAliveHostElement) return false
        return visible === other.visible
    }

    override fun hashCode(): Int = visible.hashCode()
}

private class PlayerControlKeepAliveHostNode(
    visibleProvider: () -> Boolean,
) : Modifier.Node(), LayoutModifierNode {
    var visibleProvider by mutableStateOf(visibleProvider)

    private val isVisible = derivedStateOf(structuralEqualityPolicy()) {
        this.visibleProvider()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurable.measure(constraints)
        return if (!isVisible.value) {
            layout(0, 0) {}
        } else {
            layout(child.width, child.height) {
                child.placeRelative(0, 0)
            }
        }
    }
}

/**
 * Per-tier Draw-phase parallax, Z-depth scale, and `ModulateAlpha` motion modifier.
 *
 * - No-op when [motion] is `null` (landscape & `BottomHeader` layout incur zero overhead).
 * - Retires its `graphicsLayer` completely at rest (`!isTierRunning && progress >= 0.999f`)
 *   for zero idle GPU layer overhead.
 * - Uses `CompositingStrategy.ModulateAlpha` during transitions so `BlendMode.Plus`
 *   (`overlayEffect`) highlights stay bright without offscreen graying.
 */
internal fun Modifier.playerControlMotionTier(
    motion: PlayerControlLayeredMotion?,
    tier: PlayerControlMotionTier,
): Modifier = if (motion == null) this else this then PlayerControlMotionTierElement(motion, tier)

private class PlayerControlMotionTierElement(
    private val motion: PlayerControlLayeredMotion,
    private val tier: PlayerControlMotionTier,
) : ModifierNodeElement<PlayerControlMotionTierNode>() {
    override fun create() = PlayerControlMotionTierNode(motion, tier)

    override fun update(node: PlayerControlMotionTierNode) {
        node.motion = motion
        node.tier = tier
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerControlMotionTier"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerControlMotionTierElement) return false
        return motion === other.motion && tier == other.tier
    }

    override fun hashCode(): Int = 31 * motion.hashCode() + tier.hashCode()
}

private class PlayerControlMotionTierNode(
    motion: PlayerControlLayeredMotion,
    tier: PlayerControlMotionTier,
) : Modifier.Node(), LayoutModifierNode {
    var motion by mutableStateOf(motion)
    var tier by mutableStateOf(tier)

    private val isRestingOpaque = derivedStateOf(structuralEqualityPolicy()) {
        val currentMotion = this.motion
        val currentTier = this.tier
        !currentMotion.isTierRunning(currentTier) && currentMotion.progressOf(currentTier) >= 0.999f
    }

    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        val currentTier = this@PlayerControlMotionTierNode.tier
        val progress = this@PlayerControlMotionTierNode.motion.progressOf(currentTier)
        val slidePx = currentTier.slideDistanceDp.dp.toPx()
        val scale = computeTierScale(progress, currentTier.minScale)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        clip = false
        alpha = computeTierAlpha(progress)
        translationY = computeTierSlideOffsetY(progress, slidePx)
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(0.5f, currentTier.pivotY)
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurable.measure(constraints)
        return if (isRestingOpaque.value) {
            layout(child.width, child.height) {
                child.placeRelative(0, 0)
            }
        } else {
            layout(child.width, child.height) {
                child.placeRelativeWithLayer(0, 0, layerBlock = layerBlock)
            }
        }
    }
}

/**
 * Per-pill Draw-phase motion host for floating lyric pills (`VocalSeparationPill` &
 * `TranslationToggleButton`).
 *
 * - Skips placement (`layout(0, 0) {}`) when hidden (`!isMounted`).
 * - Applies `ModulateAlpha` vertical rise, subtle horizontal bloom (`±6dp`), and Z-depth scale
 *   during enter/exit or page transitions.
 * - Retires its `graphicsLayer` completely at rest (`!isTierRunning && pillProgress >= 0.999f &&
 *   pageAlpha >= 0.999f`) so `overlayEffect()` (`BlendMode.Plus`) renders directly onto the
 *   window canvas with 100% original brightness and zero idle GPU layer overhead.
 */
internal fun Modifier.playerControlPillMotion(
    motion: PlayerControlLayeredMotion?,
    pageAlpha: () -> Float,
    directionSign: Float,
    transformOrigin: TransformOrigin,
): Modifier = this then PlayerControlPillMotionElement(
    motion = motion,
    pageAlpha = pageAlpha,
    directionSign = directionSign,
    transformOrigin = transformOrigin,
)

private class PlayerControlPillMotionElement(
    private val motion: PlayerControlLayeredMotion?,
    private val pageAlpha: () -> Float,
    private val directionSign: Float,
    private val transformOrigin: TransformOrigin,
) : ModifierNodeElement<PlayerControlPillMotionNode>() {
    override fun create() = PlayerControlPillMotionNode(
        motion = motion,
        pageAlphaProvider = pageAlpha,
        directionSign = directionSign,
        pillTransformOrigin = transformOrigin,
    )

    override fun update(node: PlayerControlPillMotionNode) {
        node.motion = motion
        node.pageAlphaProvider = pageAlpha
        node.directionSign = directionSign
        node.pillTransformOrigin = transformOrigin
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerControlPillMotion"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerControlPillMotionElement) return false
        return motion === other.motion &&
            pageAlpha === other.pageAlpha &&
            directionSign == other.directionSign &&
            transformOrigin == other.transformOrigin
    }

    override fun hashCode(): Int {
        var result = motion?.hashCode() ?: 0
        result = 31 * result + pageAlpha.hashCode()
        result = 31 * result + directionSign.hashCode()
        result = 31 * result + transformOrigin.hashCode()
        return result
    }
}

private enum class PillMotionPhase { Hidden, Animating, RestingOpaque }

private class PlayerControlPillMotionNode(
    motion: PlayerControlLayeredMotion?,
    pageAlphaProvider: () -> Float,
    directionSign: Float,
    pillTransformOrigin: TransformOrigin,
) : Modifier.Node(), LayoutModifierNode {
    var motion by mutableStateOf(motion)
    var pageAlphaProvider by mutableStateOf(pageAlphaProvider)
    var directionSign by mutableStateOf(directionSign)
    var pillTransformOrigin by mutableStateOf(pillTransformOrigin)

    private val phase = derivedStateOf(structuralEqualityPolicy()) {
        val pageP = pageAlphaProvider().coerceIn(0f, 1f)
        if (pageP <= 0.001f) return@derivedStateOf PillMotionPhase.Hidden
        val currentMotion = this.motion
        if (currentMotion == null) {
            return@derivedStateOf if (pageP >= 0.999f) {
                PillMotionPhase.RestingOpaque
            } else {
                PillMotionPhase.Animating
            }
        }
        val pillProgress = currentMotion.progressOf(PlayerControlMotionTier.FloatingPills)
        val pillRunning = currentMotion.isTierRunning(PlayerControlMotionTier.FloatingPills)
        when {
            !pillRunning && pillProgress <= 0.001f -> PillMotionPhase.Hidden
            !pillRunning && pillProgress >= 0.999f && pageP >= 0.999f -> PillMotionPhase.RestingOpaque
            else -> PillMotionPhase.Animating
        }
    }

    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        val currentMotion = this@PlayerControlPillMotionNode.motion
        val pillProgress = currentMotion?.progressOf(PlayerControlMotionTier.FloatingPills) ?: 1f
        val pageP = this@PlayerControlPillMotionNode.pageAlphaProvider().coerceIn(0f, 1f)
        val pageScale = 0.88f + 0.12f * pageP
        val tierScale = computeTierScale(
            progress = pillProgress,
            minScale = PlayerControlMotionTier.FloatingPills.minScale,
        )
        compositingStrategy = CompositingStrategy.ModulateAlpha
        clip = false
        scaleX = tierScale * pageScale
        scaleY = tierScale * pageScale
        transformOrigin = this@PlayerControlPillMotionNode.pillTransformOrigin
        translationX = computePillHorizontalBloomPx(
            progress = pillProgress,
            maxDriftPx = PlayerControlPillHorizontalBloomDp.dp.toPx(),
            directionSign = this@PlayerControlPillMotionNode.directionSign,
        )
        translationY = computeTierSlideOffsetY(
            progress = pillProgress,
            slideDistancePx = PlayerControlMotionTier.FloatingPills.slideDistanceDp.dp.toPx(),
        )
        alpha = computeTierAlpha(pillProgress) * pageP
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurable.measure(constraints)
        return when (phase.value) {
            PillMotionPhase.Hidden -> layout(0, 0) {}
            PillMotionPhase.RestingOpaque -> layout(child.width, child.height) {
                child.placeRelative(0, 0)
            }
            PillMotionPhase.Animating -> layout(child.width, child.height) {
                child.placeRelativeWithLayer(0, 0, layerBlock = layerBlock)
            }
        }
    }
}

/**
 * Smooth vertical displacement in px derived from continuous visibility [progress] in `0f..1f`:
 * - `progress == 1f` (rest): `0f`
 * - `progress == 0f` (hidden): `+slideDistancePx` (below resting baseline)
 */
internal fun computeControlSlideOffsetY(
    progress: Float,
    slideDistancePx: Float,
): Float = (1f - progress.coerceIn(0f, 1f)) * slideDistancePx.coerceAtLeast(0f)

/**
 * Continuous smoothstep opacity curve derived purely from [progress] in `0f..1f`.
 *
 * - Reaches `0f` at `progress <= 0.06f` so controls dissolve cleanly before the spring's slow tail
 *   (no lingering ghost near the navigation bar).
 * - Reaches `1f` at `progress >= 0.88f` so controls feel crisp and solid as they settle into place.
 * - Pure single function of [progress] guarantees zero alpha jump on mid-flight direction reversal.
 */
internal fun computeControlMotionAlpha(progress: Float): Float {
    val start = 0.06f
    val end = 0.88f
    val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Smooth 220ms fade clock for phone landscape controls, snapping immediately while collapsed. */
@Composable
internal fun rememberPlayerControlsFadeAlpha(
    visible: Boolean,
    snapImmediately: Boolean = false,
    label: String = "PlayerControlsFadeAlpha",
): State<Float> = animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = if (snapImmediately) snap() else PlayerControlsFadeSpec,
    label = label,
)

/**
 * Interruptible critically damped spring clock (`0f` hidden ↔ `1f` visible) for portrait bottom
 * controls vertical slide + fade choreography.
 */
@Composable
internal fun rememberPlayerControlsSlideProgress(
    visible: Boolean,
    snapImmediately: Boolean = false,
    label: String = "PlayerControlsSlideProgress",
): State<Float> = animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = when {
        snapImmediately -> snap()
        visible -> PlayerControlsEnterSpringSpec
        else -> PlayerControlsExitSpringSpec
    },
    label = label,
)

/**
 * Keep-alive motion host for bottom/transport player controls.
 *
 * - `progress <= 0.001f`: skips placement (`layout(0, 0) {}`) so hidden controls have zero draw
 *   cost and zero ghost hit targets while remaining mounted in composition (zero re-mount jank
 *   on sliders, quality menu, and Bluetooth/AudioManager listeners).
 * - `0.001f < progress < 0.999f`: places with a `CompositingStrategy.ModulateAlpha` graphics layer
 *   applying [alphaTransform] and optional Draw-phase [translationY] so `BlendMode.Plus`
 *   (`overlayEffect`) stays bright with zero mid-flight graying and zero per-frame recomposition.
 * - `progress >= 0.999f`: retires the graphics layer (`placeRelative(0, 0)`) for zero idle GPU
 *   layer overhead at rest.
 */
internal fun Modifier.playerControlFadeHost(
    opacity: () -> Float,
    strategy: CompositingStrategy = CompositingStrategy.ModulateAlpha,
    alphaTransform: (Float) -> Float = { it },
    translationY: () -> Float = { 0f },
): Modifier = this then PlayerControlFadeHostElement(opacity, strategy, alphaTransform, translationY)

private class PlayerControlFadeHostElement(
    private val opacity: () -> Float,
    private val strategy: CompositingStrategy,
    private val alphaTransform: (Float) -> Float,
    private val translationY: () -> Float,
) : ModifierNodeElement<PlayerControlFadeHostNode>() {
    override fun create() = PlayerControlFadeHostNode(opacity, strategy, alphaTransform, translationY)

    override fun update(node: PlayerControlFadeHostNode) {
        node.opacity = opacity
        node.strategy = strategy
        node.alphaTransform = alphaTransform
        node.translationYProvider = translationY
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerControlFadeHost"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerControlFadeHostElement) return false
        return strategy == other.strategy &&
            opacity === other.opacity &&
            alphaTransform === other.alphaTransform &&
            translationY === other.translationY
    }

    override fun hashCode(): Int {
        var result = strategy.hashCode()
        result = 31 * result + opacity.hashCode()
        result = 31 * result + alphaTransform.hashCode()
        result = 31 * result + translationY.hashCode()
        return result
    }
}

private enum class FadeHostPhase { Hidden, Fading, Opaque }

internal fun resolveControlFadePhase(opacity: Float): Int = when {
    opacity <= 0.001f -> 0
    opacity >= 0.999f -> 2
    else -> 1
}

private class PlayerControlFadeHostNode(
    opacity: () -> Float,
    strategy: CompositingStrategy,
    alphaTransform: (Float) -> Float,
    translationYProvider: () -> Float,
) : Modifier.Node(), LayoutModifierNode {
    var opacity by mutableStateOf(opacity)
    var strategy by mutableStateOf(strategy)
    var alphaTransform by mutableStateOf(alphaTransform)
    var translationYProvider by mutableStateOf(translationYProvider)

    private val phase = derivedStateOf(structuralEqualityPolicy()) {
        when (resolveControlFadePhase(this.opacity())) {
            0 -> FadeHostPhase.Hidden
            2 -> FadeHostPhase.Opaque
            else -> FadeHostPhase.Fading
        }
    }

    private val layerBlock: GraphicsLayerScope.() -> Unit = {
        compositingStrategy = this@PlayerControlFadeHostNode.strategy
        alpha = this@PlayerControlFadeHostNode.alphaTransform(
            this@PlayerControlFadeHostNode.opacity()
        ).coerceIn(0f, 1f)
        translationY = this@PlayerControlFadeHostNode.translationYProvider()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurable.measure(constraints)
        return when (phase.value) {
            FadeHostPhase.Hidden -> layout(0, 0) {}
            FadeHostPhase.Opaque -> layout(child.width, child.height) {
                child.placeRelative(0, 0)
            }
            FadeHostPhase.Fading -> layout(child.width, child.height) {
                child.placeRelativeWithLayer(0, 0, layerBlock = layerBlock)
            }
        }
    }
}

/** Stationary bounds survive the fading control subtree skipping placement when hidden. */
internal class PlayerHiddenControlTapRegion {
    var bounds: Rect = Rect.Zero
}

/**
 * Reveals hidden portrait controls on blank taps in the bottom control area or side margins.
 *
 * Uses `Modifier.Node` + on-demand `requireLayoutCoordinates()` (zero `Modifier.composed`, zero
 * continuous `onGloballyPositioned` callbacks) and observes `PointerEventPass.Final` so:
 * 1. Tapping a seekable lyric line is consumed by the line first and never reveals controls.
 * 2. Dragging anywhere (including inside the hidden control area) scrolls lyrics unimpeded.
 * 3. Tapping blank space in the bottom region or left/right margins immediately reveals controls.
 */
internal fun Modifier.playerHiddenControlsTapToReveal(
    region: PlayerHiddenControlTapRegion,
    hidden: () -> Boolean,
    onReveal: () -> Unit,
    sideInset: Dp = 28.5.dp,
): Modifier = this then PlayerHiddenControlsTapToRevealElement(region, hidden, onReveal, sideInset)

private class PlayerHiddenControlsTapToRevealElement(
    private val region: PlayerHiddenControlTapRegion,
    private val hidden: () -> Boolean,
    private val onReveal: () -> Unit,
    private val sideInset: Dp,
) : ModifierNodeElement<PlayerHiddenControlsTapToRevealNode>() {
    override fun create() = PlayerHiddenControlsTapToRevealNode(region, hidden, onReveal, sideInset)

    override fun update(node: PlayerHiddenControlsTapToRevealNode) {
        node.region = region
        node.hidden = hidden
        node.onReveal = onReveal
        node.sideInset = sideInset
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerHiddenControlsTapToReveal"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerHiddenControlsTapToRevealElement) return false
        return region === other.region &&
            sideInset == other.sideInset &&
            hidden === other.hidden &&
            onReveal === other.onReveal
    }

    override fun hashCode(): Int {
        var result = region.hashCode()
        result = 31 * result + sideInset.hashCode()
        result = 31 * result + hidden.hashCode()
        result = 31 * result + onReveal.hashCode()
        return result
    }
}

private class PlayerHiddenControlsTapToRevealNode(
    var region: PlayerHiddenControlTapRegion,
    var hidden: () -> Boolean,
    var onReveal: () -> Unit,
    var sideInset: Dp,
) : DelegatingNode() {
    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Final,
                    )
                    if (!hidden() || down.isConsumed || !isAttached) return@awaitEachGesture
                    val origin = requireLayoutCoordinates().positionInRoot()
                    val edgePx = sideInset.toPx().coerceAtMost(size.width / 2f)
                    val x = down.position.x
                    val inTapZone = x < edgePx ||
                        x >= size.width - edgePx ||
                        region.bounds.contains(down.position + origin)
                    if (!inTapZone) return@awaitEachGesture

                    var validTap = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val pointer = event.changes.firstOrNull { it.id == down.id }
                        if (event.changes.size > 1 ||
                            pointer == null ||
                            pointer.isConsumed ||
                            (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop ||
                            pointer.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                        ) {
                            validTap = false
                        }
                        if (validTap && pointer != null && pointer.previousPressed && !pointer.pressed && hidden()) {
                            pointer.consume()
                            onReveal()
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
        )
    }
}

/** Draw-only occlusion bounds shared by controls and lyrics; never remeasures lyrics. */
@Stable
internal class PlayerControlOcclusion {
    internal val bounds = mutableStateMapOf<Any, Rect>()
}

/**
 * Registers a control band's root bounds into [occlusion] using a `Modifier.Node`
 * (zero `Modifier.composed` overhead, quantized updates to avoid subpixel shader churn).
 */
internal fun Modifier.playerControlBounds(
    occlusion: PlayerControlOcclusion?,
    topInset: Dp = 0.dp,
): Modifier = if (occlusion == null) this else this then PlayerControlBoundsElement(occlusion, topInset)

private class PlayerControlBoundsElement(
    private val occlusion: PlayerControlOcclusion,
    private val topInset: Dp,
) : ModifierNodeElement<PlayerControlBoundsNode>() {
    override fun create() = PlayerControlBoundsNode(occlusion, topInset)

    override fun update(node: PlayerControlBoundsNode) {
        node.updateTarget(occlusion, topInset)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerControlBounds"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerControlBoundsElement) return false
        return occlusion === other.occlusion && topInset == other.topInset
    }

    override fun hashCode(): Int = 31 * occlusion.hashCode() + topInset.hashCode()
}

private class PlayerControlBoundsNode(
    private var occlusion: PlayerControlOcclusion,
    private var topInset: Dp,
) : Modifier.Node(), GlobalPositionAwareModifierNode {
    private val token = Any()
    private var lastBounds: Rect = Rect.Zero

    fun updateTarget(nextOcclusion: PlayerControlOcclusion, nextTopInset: Dp) {
        val insetChanged = topInset != nextTopInset
        val occlusionChanged = occlusion !== nextOcclusion
        if (occlusionChanged) {
            occlusion.bounds.remove(token)
            occlusion = nextOcclusion
            lastBounds = Rect.Zero
        }
        topInset = nextTopInset
        if ((insetChanged || occlusionChanged) && isAttached) {
            publish(requireLayoutCoordinates())
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        publish(coordinates)
    }

    private fun publish(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        val raw = coordinates.boundsInRoot()
        val insetPx = with(requireDensity()) { topInset.toPx() }
        val quantized = Rect(
            left = raw.left.roundToInt().toFloat(),
            top = minOf(raw.bottom, raw.top + insetPx).roundToInt().toFloat(),
            right = raw.right.roundToInt().toFloat(),
            bottom = raw.bottom.roundToInt().toFloat(),
        )
        if (quantized != lastBounds) {
            lastBounds = quantized
            occlusion.bounds[token] = quantized
        }
    }

    override fun onDetach() {
        occlusion.bounds.remove(token)
        lastBounds = Rect.Zero
    }
}

// Calibrated from Kasumi's portrait occlusion feathering:
// gentle upper entry near the progress bar/pills, broad lower & side falloff.
internal const val PlayerLyricsDefaultFeatherTopDp = 64
internal const val PlayerLyricsDefaultFeatherBottomDp = 80
internal const val PlayerLyricsDefaultFeatherSidesDp = 28

internal fun computeLyricsOcclusionSplitY(
    expandedTops: List<Float>,
    viewportHeight: Float,
): Float {
    if (viewportHeight <= 0f || expandedTops.isEmpty()) return viewportHeight.coerceAtLeast(0f)
    var minTop = viewportHeight
    for (i in expandedTops.indices) {
        val top = expandedTops[i]
        if (top < minTop) minTop = top
    }
    return minTop.coerceIn(0f, viewportHeight)
}

/**
 * Synchronized, HDR-preserving feathered occlusion mask over portrait/landscape controls.
 *
 * Key optimizations over Kasumi's full-screen `CompositingStrategy.Offscreen` mask:
 * 1. **Zero cost when hidden**: when `opacity() <= 0.001f`, draws content directly with zero
 *    `saveLayer` and zero split.
 * 2. **HDR-preserving scoped bottom-band `saveLayer`**: instead of wrapping the entire lyric
 *    viewport in an 8-bit offscreen FBO (which would clamp extended HDR brightness on the active
 *    singing line at the top and burn 100% screen fill-rate), splits drawing cleanly at `splitY`
 *    (the highest feathered control edge):
 *    - `[0, splitY)`: drawn directly to the hardware HDR canvas (full HDR luminance preserved).
 *    - `[splitY, height]`: drawn inside a tightly scoped `saveLayer` (~44% of screen height)
 *      with Kasumi's 16-stop cubic-smoothstep + AGSL dithered `DstOut` mask scaled by `opacity()`.
 * 3. **Zero recomposition & zero AGSL recompilation**: `Modifier.Node` + pooled `RuntimeShader`
 *    and quantized integer bounds.
 */
internal fun Modifier.playerLyricsControlMask(
    occlusion: PlayerControlOcclusion,
    featherTop: Dp = PlayerLyricsDefaultFeatherTopDp.dp,
    featherBottom: Dp = PlayerLyricsDefaultFeatherBottomDp.dp,
    featherSides: Dp = PlayerLyricsDefaultFeatherSidesDp.dp,
    opacity: () -> Float = { 1f },
    translationY: () -> Float = { 0f },
): Modifier = this then PlayerLyricsControlMaskElement(
    occlusion = occlusion,
    featherTop = featherTop,
    featherBottom = featherBottom,
    featherSides = featherSides,
    opacity = opacity,
    translationY = translationY,
)

private class PlayerLyricsControlMaskElement(
    private val occlusion: PlayerControlOcclusion,
    private val featherTop: Dp,
    private val featherBottom: Dp,
    private val featherSides: Dp,
    private val opacity: () -> Float,
    private val translationY: () -> Float,
) : ModifierNodeElement<PlayerLyricsControlMaskNode>() {
    override fun create() = PlayerLyricsControlMaskNode(
        occlusion = occlusion,
        featherTop = featherTop,
        featherBottom = featherBottom,
        featherSides = featherSides,
        opacity = opacity,
        translationY = translationY,
    )

    override fun update(node: PlayerLyricsControlMaskNode) {
        node.updateParams(occlusion, featherTop, featherBottom, featherSides, opacity, translationY)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerLyricsControlMask"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerLyricsControlMaskElement) return false
        return occlusion === other.occlusion &&
            featherTop == other.featherTop &&
            featherBottom == other.featherBottom &&
            featherSides == other.featherSides &&
            opacity === other.opacity &&
            translationY === other.translationY
    }

    override fun hashCode(): Int {
        var result = occlusion.hashCode()
        result = 31 * result + featherTop.hashCode()
        result = 31 * result + featherBottom.hashCode()
        result = 31 * result + featherSides.hashCode()
        result = 31 * result + opacity.hashCode()
        result = 31 * result + translationY.hashCode()
        return result
    }
}

private class CachedMaskBand(
    val expanded: Rect,
    val vertical: android.graphics.LinearGradient,
    val horizontal: android.graphics.LinearGradient,
    val shaderPaint: android.graphics.Paint?,
)

private class PlayerLyricsControlMaskNode(
    private var occlusion: PlayerControlOcclusion,
    private var featherTop: Dp,
    private var featherBottom: Dp,
    private var featherSides: Dp,
    private var opacity: () -> Float,
    private var translationY: () -> Float,
) : DelegatingNode(), GlobalPositionAwareModifierNode {
    private var origin by mutableStateOf(Offset.Zero)
    private val shaderPool = mutableListOf<RuntimeShader>()
    private val saveLayerPaint = Paint()
    private val erasePaint = Paint().apply { blendMode = BlendMode.DstOut }
    private val verticalPaint = android.graphics.Paint(
        android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG,
    )
    private val horizontalPaint = android.graphics.Paint(
        android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG,
    ).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    }

    private val drawNode = delegate(
        CacheDrawModifierNode { buildDrawResult() }
    )

    fun updateParams(
        nextOcclusion: PlayerControlOcclusion,
        nextTop: Dp,
        nextBottom: Dp,
        nextSides: Dp,
        nextOpacity: () -> Float,
        nextTranslationY: () -> Float,
    ) {
        val geometryChanged = occlusion !== nextOcclusion ||
            featherTop != nextTop ||
            featherBottom != nextBottom ||
            featherSides != nextSides
        occlusion = nextOcclusion
        featherTop = nextTop
        featherBottom = nextBottom
        featherSides = nextSides
        opacity = nextOpacity
        translationY = nextTranslationY
        if (geometryChanged) {
            drawNode.invalidateDrawCache()
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        val pos = coordinates.positionInRoot()
        val quantized = Offset(pos.x.roundToInt().toFloat(), pos.y.roundToInt().toFloat())
        if (quantized != origin) {
            origin = quantized
        }
    }

    private fun buildStops(
        leading: Float,
        core: Float,
        trailing: Float,
        lightLeading: Boolean = false,
    ): Pair<FloatArray, IntArray> {
        val total = (leading + core + trailing).coerceAtLeast(1f)
        val leadSteps = if (lightLeading) 16 else 8
        val positions = FloatArray(leadSteps + 1 + 9)
        val colors = IntArray(leadSteps + 1 + 9)
        var idx = 0
        for (step in 0..leadSteps) {
            val t = step.toFloat() / leadSteps
            val eased = t * t * (3f - 2f * t)
            val alpha = if (lightLeading) eased * eased * eased else eased
            positions[idx] = leading * t / total
            colors[idx] = android.graphics.Color.argb((alpha * 255f).roundToInt().coerceIn(0, 255), 0, 0, 0)
            idx++
        }
        for (step in 0..8) {
            val t = step / 8f
            val alpha = 1f - t * t * (3f - 2f * t)
            positions[idx] = (leading + core + trailing * t) / total
            colors[idx] = android.graphics.Color.argb((alpha * 255f).roundToInt().coerceIn(0, 255), 0, 0, 0)
            idx++
        }
        return positions to colors
    }

    private fun CacheDrawScope.buildDrawResult(): DrawResult {
        val ox = origin.x
        val oy = origin.y
        val topPx = featherTop.toPx().coerceAtLeast(0f)
        val bottomPx = featherBottom.toPx().coerceAtLeast(0f)
        val sidesPx = featherSides.toPx().coerceAtLeast(0f)

        val rawRects = occlusion.bounds.values.toList()
        val bands = ArrayList<CachedMaskBand>(rawRects.size)
        val expandedTops = ArrayList<Float>(rawRects.size)
        var poolCursor = 0

        for (i in rawRects.indices) {
            val r = rawRects[i]
            val localLeft = (r.left - ox).roundToInt().toFloat()
            val localTop = (r.top - oy).roundToInt().toFloat()
            val localRight = (r.right - ox).roundToInt().toFloat()
            val localBottom = (r.bottom - oy).roundToInt().toFloat()
            val rectWidth = localRight - localLeft
            val rectHeight = localBottom - localTop
            if (rectWidth <= 0f || rectHeight <= 0f) continue

            val expanded = Rect(
                left = localLeft - sidesPx,
                top = localTop - topPx,
                right = localRight + sidesPx,
                bottom = localBottom + bottomPx,
            )
            if (expanded.right <= 0f ||
                expanded.bottom <= 0f ||
                expanded.left >= size.width ||
                expanded.top >= size.height
            ) {
                continue
            }

            val (vPos, vCol) = buildStops(topPx, rectHeight, bottomPx, lightLeading = true)
            val (hPos, hCol) = buildStops(sidesPx, rectWidth, sidesPx)
            val vertical = android.graphics.LinearGradient(
                0f, expanded.top, 0f, expanded.bottom,
                vCol, vPos, android.graphics.Shader.TileMode.CLAMP,
            )
            val horizontal = android.graphics.LinearGradient(
                expanded.left, 0f, expanded.right, 0f,
                hCol, hPos, android.graphics.Shader.TileMode.CLAMP,
            )
            val shaderPaint = if (Build.VERSION.SDK_INT >= 33) {
                val rt = if (poolCursor < shaderPool.size) {
                    shaderPool[poolCursor]
                } else {
                    RuntimeShader(LYRICS_OCCLUSION_MASK_SHADER).also { shaderPool.add(it) }
                }
                poolCursor++
                rt.setInputShader("vertical", vertical)
                rt.setInputShader("horizontal", horizontal)
                android.graphics.Paint().apply {
                    shader = rt
                    blendMode = android.graphics.BlendMode.DST_OUT
                }
            } else null

            bands.add(CachedMaskBand(expanded, vertical, horizontal, shaderPaint))
            expandedTops.add(expanded.top)
        }

        val splitY = computeLyricsOcclusionSplitY(expandedTops, size.height)
        val bottomLayerRect = Rect(0f, splitY, size.width, size.height)

        return onDrawWithContent {
            val maskAlpha = opacity().coerceIn(0f, 1f)
            if (maskAlpha <= 0.001f || bands.isEmpty() || splitY >= size.height) {
                drawContent()
                return@onDrawWithContent
            }

            // 1. Unoccluded upper region [0, splitY): direct draw to window canvas so true HDR
            //    luminance on the active lyric line is never clamped by an 8-bit offscreen FBO.
            if (splitY > 0f) {
                clipRect(left = 0f, top = 0f, right = size.width, bottom = splitY) {
                    this@onDrawWithContent.drawContent()
                }
            }

            // 2. Occluded lower band [splitY, height]: tightly scoped saveLayer + dithered DstOut.
            //    Translating the DstOut mask downward by `offsetY >= 0f` keeps the feathered edge
            //    gliding in exact lockstep with the sliding controls while staying strictly inside
            //    `[splitY, height]` (zero CacheDraw invalidation, zero HDR clamping above splitY).
            val offsetY = translationY().coerceAtLeast(0f)
            clipRect(left = 0f, top = splitY, right = size.width, bottom = size.height) {
                drawContext.canvas.saveLayer(bottomLayerRect, saveLayerPaint)
                this@onDrawWithContent.drawContent()
                val nativeCanvas = drawContext.canvas.nativeCanvas
                val alphaInt = (maskAlpha * 255f).roundToInt().coerceIn(0, 255)
                if (offsetY > 0.01f) {
                    drawContext.canvas.save()
                    drawContext.canvas.translate(0f, offsetY)
                }
                for (i in bands.indices) {
                    val band = bands[i]
                    val rect = band.expanded
                    val shaderPaint = band.shaderPaint
                    if (shaderPaint != null && nativeCanvas.isHardwareAccelerated) {
                        shaderPaint.alpha = alphaInt
                        nativeCanvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, shaderPaint)
                    } else {
                        erasePaint.alpha = maskAlpha
                        drawContext.canvas.saveLayer(rect, erasePaint)
                        verticalPaint.shader = band.vertical
                        horizontalPaint.shader = band.horizontal
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, verticalPaint)
                            canvas.nativeCanvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, horizontalPaint)
                        }
                        drawContext.canvas.restore()
                    }
                }
                if (offsetY > 0.01f) {
                    drawContext.canvas.restore()
                }
                drawContext.canvas.restore()
            }
        }
    }
}

private val LYRICS_OCCLUSION_MASK_SHADER = """
    uniform shader vertical;
    uniform shader horizontal;
    half4 main(float2 p) {
        float a = vertical.eval(p).a * horizontal.eval(p).a;
        float threshold = fract(52.9829189 * fract(dot(floor(p), float2(.06711056, .00583715))));
        return half4(0, 0, 0, floor(a * 255.0 + threshold) / 255.0);
    }
""".trimIndent()

/** Coordinates of stationary containers for smooth empty-lyrics placeholder recentering. */
@Stable
internal class PlayerLyricsPlaceholderGeometry {
    var page by mutableStateOf(Rect.Zero)
    var viewport by mutableStateOf(Rect.Zero)

    fun offsetY(occlusion: PlayerControlOcclusion?, controlVisibility: Float): Float {
        var controlTop: Float? = null
        val values = occlusion?.bounds?.values
        if (values != null) {
            for (rect in values) {
                if (rect.right > viewport.left && rect.left < viewport.right && rect.bottom > viewport.top) {
                    if (controlTop == null || rect.top < controlTop) {
                        controlTop = rect.top
                    }
                }
            }
        }
        return lyricsPlaceholderOffsetY(page, viewport, controlTop, controlVisibility)
    }
}

internal fun lyricsPlaceholderOffsetY(
    page: Rect,
    viewport: Rect,
    controlTop: Float?,
    controlVisibility: Float,
): Float {
    if (page.height <= 0f || viewport.height <= 0f) return 0f
    val collapsedCenter = page.center.y
    val expandedCenter = controlTop?.let {
        (viewport.top + it.coerceIn(viewport.top, viewport.bottom)) / 2f
    } ?: collapsedCenter
    val visibility = controlVisibility.coerceIn(0f, 1f)
    return collapsedCenter + (expandedCenter - collapsedCenter) * visibility - viewport.center.y
}
