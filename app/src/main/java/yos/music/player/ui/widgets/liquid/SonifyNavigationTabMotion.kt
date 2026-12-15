package yos.music.player.ui.widgets.liquid

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LiquidMenuSpring
import io.github.neoruaa.glasmio.glass.LiquidMenuSpringSpec
import io.github.neoruaa.glasmio.glass.awaitHorizontalControlGesture
import io.github.neoruaa.glasmio.glass.navigationPressScale
import io.github.neoruaa.glasmio.ui.GlasmioLoupeFlex
import io.github.neoruaa.glasmio.ui.GlasmioLoupeFlexMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.tanh

/**
 * 1:1 复刻 Glasmio `NavigationTabMotion`：
 * 在同一帧时钟上用独立 UIKit 弹簧推进 Tab 指示器中心、宽度、抬升度与 `_UIFlexInteraction` 速度/加速度弹性形变。
 */
internal class SonifyNavigationTabMotion(
    private val animationScope: CoroutineScope,
    private val isTopBar: Boolean = false,
    private val density: Float,
    initialCenterPx: Float,
    initialWidthPx: Float,
    private val heightPx: Float,
    private val dragCoordinateSpace: () -> LayoutCoordinates?,
    private val onDragStarted: SonifyNavigationTabMotion.(position: Offset) -> Unit,
    private val onDragStopped: SonifyNavigationTabMotion.(position: Offset, isTap: Boolean) -> Unit,
    private val onDragCancelled: SonifyNavigationTabMotion.() -> Unit,
    private val onDrag: SonifyNavigationTabMotion.(position: Offset, amount: Offset) -> Unit,
) {
    private val center = LiquidMenuSpring(.05f * density, .5f * density).apply { reset(initialCenterPx) }
    private val width = LiquidMenuSpring(.05f * density, .5f * density).apply { reset(initialWidthPx) }
    private val lift = LiquidMenuSpring(.001f, .015f)
    private val horizontalFlex = LiquidMenuSpring(.001f, .015f).apply { reset(1f) }
    private val verticalFlex = LiquidMenuSpring(.001f, .015f).apply { reset(1f) }
    private val flexDrift = LiquidMenuSpring(.05f * density, .5f * density)
    private var targetCenter = initialCenterPx
    private var targetWidth = initialWidthPx
    private var tracking = false
    private var liftRequested = false
    private var releasePending = false
    private var liftedFor = 0f
    private var renderJob: Job? = null

    private var filteredPosition = initialCenterPx / density
    private var filteredVelocity = 0f
    private var filteredAcceleration = 0f
    private var movementPending = false
    private var flexSizeFraction = -1f
    private var flexSpec = GlasmioLoupeFlexMotion()
    private var trackingFlexSpring = LiquidMenuSpringSpec(.90f, .50f)
    private var restingFlexSpring = LiquidMenuSpringSpec(1f, .50f)

    var centerPx by mutableFloatStateOf(initialCenterPx)
        private set
    var widthPx by mutableFloatStateOf(initialWidthPx)
        private set
    private val liftProgress = mutableFloatStateOf(0f)
    val pressProgressState: State<Float> get() = liftProgress
    val pressProgress: Float get() = liftProgress.floatValue
    private var flexScale by mutableStateOf(Offset(1f, 1f))
    val scaleX: Float get() = flexScale.x
    val scaleY: Float get() = flexScale.y
    var flexOffsetPx by mutableFloatStateOf(0f)
        private set
    var isDragging = false
        private set
    var isLensActive by mutableStateOf(false)
        private set
    val isMoving: Boolean get() = !center.isSettled || !width.isSettled

    private var inputCoordinates: LayoutCoordinates? = null

    fun gestureModifier(highlight: InteractiveHighlight?): Modifier = Modifier
        .onGloballyPositioned { inputCoordinates = it }
        .pointerInput(this, highlight) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val downPosition = inTabCoordinates(down.position)
                isDragging = true
                try {
                    highlight?.startPress(down.position)
                    press()
                    onDragStarted(downPosition)
                    awaitHorizontalControlGesture(
                        down = down,
                        allowPointerHandoff = false,
                        onTap = { up ->
                            finishDrag(
                                up.position,
                                up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis,
                            )
                        },
                        onDrag = { _, position, _ ->
                            if (isDragging) {
                                val current = inTabCoordinates(position)
                                onDrag(current, current - downPosition)
                            }
                        },
                        onDragEnd = { _, position -> finishDrag(position, isTap = false) },
                    )
                } finally {
                    highlight?.endPress()
                    cancelDrag()
                }
            }
        }

    private fun inTabCoordinates(position: Offset): Offset {
        val source = inputCoordinates
        val destination = dragCoordinateSpace()
        return if (source?.isAttached == true && destination?.isAttached == true) {
            destination.localPositionOf(source, position)
        } else {
            position
        }
    }

    private fun finishDrag(position: Offset, isTap: Boolean) {
        if (!isDragging) return
        isDragging = false
        onDragStopped(inTabCoordinates(position), isTap)
        release()
    }

    private fun cancelDrag() {
        if (!isDragging) return
        isDragging = false
        onDragCancelled()
        release()
    }

    fun moveTo(centerPx: Float, widthPx: Float, tracking: Boolean = false) {
        if (targetCenter == centerPx && targetWidth == widthPx && this.tracking == tracking) return
        targetCenter = centerPx
        targetWidth = widthPx
        this.tracking = tracking
        center.target(
            centerPx,
            when {
                tracking -> TrackingCenter
                isTopBar -> TopRestingCenter
                else -> BottomRestingCenter
            },
        )
        width.target(
            widthPx,
            when {
                !tracking -> RestingWidth
                isTopBar -> TopTrackingWidth
                else -> BottomTrackingWidth
            },
        )
        requestFrames()
    }

    fun snapTo(centerPx: Float, widthPx: Float) {
        targetCenter = centerPx
        targetWidth = widthPx
        tracking = false
        center.reset(centerPx)
        width.reset(widthPx)
        resetFlex()
        publish()
    }

    fun press() {
        releasePending = false
        if (!liftRequested) liftedFor = 0f
        liftRequested = true
        lift.target(1f, LensLift)
        requestFrames()
    }

    fun release() {
        if (!liftRequested) return
        releasePending = true
        requestFrames()
    }

    fun cancelPress() {
        isDragging = false
        releasePending = false
        liftRequested = false
        liftedFor = MinimumLiftSeconds
        lift.reset(0f)
        resetFlex()
        publish()
    }

    private val needsFrame: Boolean
        get() = isMoving || !lift.isSettled || releasePending ||
            (liftRequested && liftedFor < MinimumLiftSeconds) ||
            movementPending || !horizontalFlex.isSettled || !verticalFlex.isSettled || !flexDrift.isSettled

    private fun updateLensActive() {
        val active = isDragging || liftRequested || releasePending || needsFrame || lift.value > 0.001f
        if (isLensActive != active) {
            isLensActive = active
        }
    }

    private fun requestFrames() {
        updateLensActive()
        if (renderJob?.isActive == true || !needsFrame) return
        renderJob = animationScope.launch {
            try {
                var previousFrame = 0L
                val motion = coroutineContext[MotionDurationScale]
                while (needsFrame) withFrameNanos { now ->
                    val scale = motion?.scaleFactor ?: 1f
                    if (scale <= 0f) {
                        center.finish()
                        width.finish()
                        if (releasePending) liftRequested = false
                        releasePending = false
                        liftedFor = MinimumLiftSeconds
                        lift.reset(if (liftRequested) 1f else 0f)
                        resetFlex()
                        publish()
                    } else if (previousFrame != 0L) {
                        advance((now - previousFrame) / 1_000_000_000f / scale)
                    }
                    previousFrame = now
                }
            } finally {
                publish()
            }
        }
    }

    private fun advance(seconds: Float) {
        if (seconds <= 0f) return
        val dt = seconds.coerceAtMost(MaxFrameSeconds)
        val positionWasMoving = !center.isSettled
        center.advance(dt)
        width.advance(dt)
        lift.advance(dt)
        if (liftRequested) liftedFor = (liftedFor + dt).coerceAtMost(MinimumLiftSeconds)
        if (releasePending && liftedFor >= MinimumLiftSeconds &&
            abs(center.value - targetCenter) <= 8f * density
        ) {
            releasePending = false
            liftRequested = false
            lift.target(0f, LensLift)
        }
        if (positionWasMoving || movementPending) updateFlex(dt)
        horizontalFlex.advance(dt)
        verticalFlex.advance(dt)
        flexDrift.advance(dt)
        publish()
    }

    private fun updateFlex(dt: Float) {
        val position = center.value / density
        val alpha = sonifyLoupeLowPassAlpha(.3f, dt)
        val nextPosition = lerp(filteredPosition, position, alpha)
        val nextVelocity = lerp(filteredVelocity, (nextPosition - filteredPosition) / dt, alpha)
        val acceleration = (abs(nextVelocity) - abs(filteredVelocity)) / dt
        filteredAcceleration = lerp(filteredAcceleration, acceleration, alpha)
        filteredPosition = nextPosition
        filteredVelocity = nextVelocity
        movementPending = !center.isSettled || abs(filteredPosition - position) > .01f ||
            abs(filteredVelocity) > .1f || abs(filteredAcceleration) > 2f
        val liveWidth = (width.value / density + 16f * lift.value).coerceAtLeast(1f)
        val liveHeight = heightPx / density + 16f * lift.value
        val sizeFraction = ((minOf(liveWidth, liveHeight) - 37f) / 33f).coerceIn(0f, 1f)
        if (sizeFraction != flexSizeFraction) {
            flexSizeFraction = sizeFraction
            flexSpec = GlasmioLoupeFlexMotion(
                minScale = lerp(.90f, .75f, sizeFraction),
                maxScale = lerp(1.10f, 1.15f, sizeFraction),
                scalePoints = lerp(10f, 100f, sizeFraction),
                normalization = lerp(2000f, 2500f, sizeFraction),
            )
            val response = lerp(.444f, .50f, sizeFraction)
            trackingFlexSpring = LiquidMenuSpringSpec(lerp(.56f, .90f, sizeFraction), response)
            restingFlexSpring = LiquidMenuSpringSpec(lerp(.56f, 1f, sizeFraction), response)
        }
        val spring = if (tracking) trackingFlexSpring else restingFlexSpring
        val flex = if (movementPending) {
            sonifyLoupeFlex(
                acceleration = Offset(filteredAcceleration, 0f),
                velocity = Offset(filteredVelocity, 0f),
                width = liveWidth,
                height = liveHeight,
                motion = flexSpec,
            )
        } else {
            GlasmioLoupeFlex()
        }
        horizontalFlex.target(flex.scale.x, spring)
        verticalFlex.target(flex.scale.y, spring)
        flexDrift.target(flex.drift.x * density, spring)
    }

    private fun resetFlex() {
        filteredPosition = center.value / density
        filteredVelocity = 0f
        filteredAcceleration = 0f
        movementPending = false
        horizontalFlex.reset(1f)
        verticalFlex.reset(1f)
        flexDrift.reset(0f)
    }

    private fun publish() {
        centerPx = center.value
        widthPx = width.value
        liftProgress.floatValue = lift.value
        flexScale = Offset(horizontalFlex.value, verticalFlex.value)
        flexOffsetPx = flexDrift.value
        updateLensActive()
    }

    private companion object {
        const val ReferenceFrameSeconds = 1f / 60f
        const val MaxFrameSeconds = 0.1f
        const val MinimumLiftSeconds = .22f
        val TrackingCenter = LiquidMenuSpringSpec(.85f, .20f)
        val TopRestingCenter = LiquidMenuSpringSpec(.90f, .40f)
        val BottomRestingCenter = LiquidMenuSpringSpec(.85f, .40f)
        val TopTrackingWidth = LiquidMenuSpringSpec(.90f, .30f)
        val BottomTrackingWidth = LiquidMenuSpringSpec(.85f, .30f)
        val RestingWidth = LiquidMenuSpringSpec(.85f, .60f)
        val LensLift = LiquidMenuSpringSpec(1f, .25f)
    }
}

/** 1:1 Glasmio `nativeControlLensGeometry(NativeControlLensStyle.TabBarIndicator)`. */
@Composable
internal fun Modifier.sonifyTabLensGeometry(
    liftProgress: () -> Float,
): Modifier {
    // Only measurement uses whole pixels. Refraction still samples the continuous spring.
    val liftPx = with(LocalDensity.current) { 16.dp.toPx() }
    val expansion by remember(liftPx, liftProgress) {
        derivedStateOf { (liftPx * liftProgress()).fastRoundToInt() }
    }
    return layout { measurable, constraints ->
        val restingWidth = constraints.maxWidth
        val restingHeight = constraints.maxHeight
        val extra = expansion
        val width = (restingWidth + extra).coerceAtLeast(1)
        val height = (restingHeight + extra).coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(restingWidth, restingHeight) {
            placeable.place((restingWidth - width) / 2, (restingHeight - height) / 2)
        }
    }
}

/** 1:1 Glasmio `navigationPlatterPressScale` (expanded platter). */
internal fun sonifyNavigationPlatterPressScale(
    expandedWidthDp: Float,
    expandedHeightDp: Float,
    pressProgress: Float,
): Float {
    val shortDim = minOf(expandedWidthDp, expandedHeightDp)
    val longDim = maxOf(expandedWidthDp, expandedHeightDp)
    val liftPoints = if (longDim < 120f) 16f else 16f - 12f * ((shortDim - 44f) / 116f).coerceIn(0f, 1f)
    return navigationPressScale(longDim, liftPoints, pressProgress)
}

private const val SoftClampSlope = 0.55f

private fun sonifyLoupeLowPassAlpha(alphaPerFrame: Float, elapsedSeconds: Float): Float {
    val frame = elapsedSeconds.coerceIn(0f, 0.1f) / (1f / 60f)
    return 1f - (1f - alphaPerFrame).pow(frame)
}

private fun sonifyLoupeLerp(amount: Float, from: Float, to: Float): Float =
    (1f - amount) * from + amount * to

private fun sonifyLoupeSoftClamp(value: Float, lower: Float, upper: Float): Float {
    val margin = (upper - lower) / 3f
    if (margin <= 0f) return value.coerceIn(lower, upper)
    return when {
        value > upper -> upper + margin * tanh((value - upper) / margin * SoftClampSlope)
        value < lower -> {
            val floor = lower - margin
            floor + margin * (tanh((value - floor) / margin * SoftClampSlope - SoftClampSlope) + 1f)
        }
        else -> value
    }
}

private fun sonifyLoupeFlex(
    acceleration: Offset,
    velocity: Offset,
    width: Float,
    height: Float,
    motion: GlasmioLoupeFlexMotion,
): GlasmioLoupeFlex {
    if (!motion.enabled || acceleration == Offset.Zero) return GlasmioLoupeFlex()
    val liveWidth = width.coerceAtLeast(1f)
    val liveHeight = height.coerceAtLeast(1f)
    val nx = acceleration.x / motion.normalization
    var scaleX = 1f
    var scaleY = 1f
    var driftX = 0f
    if (nx != 0f) {
        val widthLower = max(motion.minScale, (liveWidth - motion.scalePoints) / liveWidth)
        val widthUpper = min(motion.maxScale, (liveWidth + motion.scalePoints) / liveWidth)
        val stretch = sonifyLoupeSoftClamp(sonifyLoupeLerp(nx, 1f, widthUpper), widthLower, widthUpper)
        scaleX += stretch - 1f
        val heightLower = max(motion.minScale, (liveHeight - motion.scalePoints) / liveHeight)
        val heightUpper = min(motion.maxScale, (liveHeight + motion.scalePoints) / liveHeight)
        val squeeze = sonifyLoupeSoftClamp(sonifyLoupeLerp(nx, 1f, heightLower), heightLower, heightUpper)
        scaleY += squeeze - 1f
        driftX = (1f - stretch) * 0.5f * liveWidth * sign(velocity.x)
    }
    return GlasmioLoupeFlex(scale = Offset(scaleX, scaleY), drift = Offset(driftX, 0f))
}
