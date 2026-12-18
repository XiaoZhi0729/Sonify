package yos.music.player.ui.widgets.basic

import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A retained Cirro slot keeps its identity when the entry is rebound during a reversal. */
data class SonifyHeaderOwner(val hostId: Any, val slotId: String, val entryId: String)

/** [progress] always runs from the source (0) to the destination (1), including a pop. */
data class SonifyHeaderFrame(
    val from: SonifyHeaderOwner,
    val to: SonifyHeaderOwner,
    val progress: State<Float>,
    val returning: Boolean = false,
    val tracking: () -> Boolean = { false },
)

data class SonifyHeaderActionSpec(
    val key: Any,
    val visualKey: Any = key,
    val compositionContext: CompositionLocalContext,
    val contentDescription: String? = null,
    val content: @Composable () -> Unit,
)

data class SonifyHeaderSpec(
    val leading: List<SonifyHeaderActionSpec> = emptyList(),
    val trailing: List<SonifyHeaderActionSpec> = emptyList(),
    val leadingInset: Dp = 16.dp,
    val trailingInset: Dp = 6.dp,
    val topPadding: Dp = 5.dp,
) {
    init {
        require(leading.map { it.key }.distinct().size == leading.size) { "Duplicate leading header action" }
        require(trailing.map { it.key }.distinct().size == trailing.size) { "Duplicate trailing header action" }
    }
}

private data class HeaderSlotKey(val hostId: Any, val slotId: String)
private data class HeaderRegistration(val token: Any, val spec: SonifyHeaderSpec)
private data class RetainedHeaderRegistration(val hostId: Any, val slotId: String)

internal data class ResolvedSonifyHeader(
    val frame: SonifyHeaderFrame,
    val from: SonifyHeaderSpec,
    val to: SonifyHeaderSpec,
    val fromRetained: Boolean = false,
    val toRetained: Boolean = false,
)

@Stable
class SonifyHeaderHostState {
    private val registrations = mutableStateMapOf<HeaderSlotKey, HeaderRegistration>()
    private val retained = mutableStateMapOf<RetainedHeaderRegistration, SonifyHeaderSpec>()
    private val retainedSlots = mutableStateMapOf<RetainedHeaderRegistration, Boolean>()
    private val frames = mutableStateMapOf<Any, SonifyHeaderFrame>()

    fun register(owner: SonifyHeaderOwner, token: Any, spec: SonifyHeaderSpec) {
        registrations[HeaderSlotKey(owner.hostId, owner.slotId)] = HeaderRegistration(token, spec)
        retained.remove(RetainedHeaderRegistration(owner.hostId, owner.slotId))
    }

    fun unregister(owner: SonifyHeaderOwner, token: Any) {
        val key = HeaderSlotKey(owner.hostId, owner.slotId)
        val registration = registrations[key]
        if (registration?.token === token) {
            if (retainedSlots.containsKey(RetainedHeaderRegistration(owner.hostId, owner.slotId))) {
                retained[RetainedHeaderRegistration(owner.hostId, owner.slotId)] = registration.spec
            }
            registrations.remove(key)
        }
    }

    /** Cirro keeps slot chrome alive across a predictive transition after its page tree unmounts. */
    fun retainSlots(hostId: Any, slotIds: Set<String>) {
        val desired = slotIds.mapTo(mutableSetOf()) { RetainedHeaderRegistration(hostId, it) }
        retainedSlots.keys.filter { it.hostId == hostId && it !in desired }.forEach {
            retainedSlots.remove(it)
            retained.remove(it)
        }
        desired.forEach { retainedSlots[it] = true }
    }

    /** Called by Cirro only after a slot has left the retained transition set. */
    fun releaseSlot(hostId: Any, slotId: String) {
        val key = RetainedHeaderRegistration(hostId, slotId)
        retainedSlots.remove(key)
        retained.remove(key)
        registrations.remove(HeaderSlotKey(hostId, slotId))
    }

    fun publishFrame(hostId: Any, frame: SonifyHeaderFrame) { frames[hostId] = frame }
    fun removeFrame(hostId: Any) {
        frames.remove(hostId)
        retainedSlots.keys.filter { it.hostId == hostId }.forEach { retainedSlots.remove(it) }
        retained.keys.filter { it.hostId == hostId }.forEach { retained.remove(it) }
    }

    internal fun resolve(activeHostIds: List<Any>): ResolvedSonifyHeader? {
        for (hostId in activeHostIds) {
            val frame = frames[hostId] ?: continue
            val fromKey = HeaderSlotKey(hostId, frame.from.slotId)
            val toKey = HeaderSlotKey(hostId, frame.to.slotId)
            val fromRegistration = registrations[fromKey]?.spec
            val toRegistration = registrations[toKey]?.spec
            val fromCached = retained[RetainedHeaderRegistration(hostId, frame.from.slotId)]
            val toCached = retained[RetainedHeaderRegistration(hostId, frame.to.slotId)]
            val from = fromRegistration ?: fromCached
            val to = toRegistration ?: toCached
            // An unregistered shared_empty route must not mask the selected house.
            if (from == null && to == null) continue
            // The destination can publish one composition later; retain the source in that frame.
            return ResolvedSonifyHeader(
                frame,
                from ?: to!!,
                to ?: from!!,
                fromRegistration == null,
                toRegistration == null,
            )
        }
        return null
    }

    fun hasActions(activeHostIds: List<Any>): Boolean = resolve(activeHostIds)?.let {
        it.from.leading.isNotEmpty() || it.from.trailing.isNotEmpty() ||
            it.to.leading.isNotEmpty() || it.to.trailing.isNotEmpty()
    } ?: false
}

val LocalSonifyHeaderHost = staticCompositionLocalOf<SonifyHeaderHostState?> { null }
val LocalSonifyHeaderOwner = staticCompositionLocalOf<SonifyHeaderOwner?> { null }
val LocalSonifyHeaderActionActive = staticCompositionLocalOf { true }
val LocalSonifyHeaderVisualProgress = staticCompositionLocalOf<() -> Float> { { 1f } }
val LocalSonifyHeaderBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberSonifyHeaderHostState(): SonifyHeaderHostState = remember { SonifyHeaderHostState() }

/**
 * Persistent native Glasmio controls. This host is a sibling of the transformed/captured page body;
 * the page still owns its title and scroll-edge treatment.
 */
@Composable
fun SonifyNavigationHeader(
    host: SonifyHeaderHostState,
    activeHostIds: List<Any>,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    visible: () -> Boolean = { true },
    alpha: () -> Float = { 1f },
    enabled: () -> Boolean = { true },
) {
    val resolved = host.resolve(activeHostIds)
    val overlay = remember { TitleOverlayHost() }
    val shown = visible()
    if (resolved == null || !shown) return
    val interactive = enabled() && alpha() > .01f
    val topPadding = if (resolved.frame.tracking()) resolved.from.topPadding else resolved.to.topPadding

    Box(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }) {
        GlasmioBackdropProvider(backdrop) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = topPadding).height(48.dp)) {
                HeaderActions(resolved, leading = true, backdrop, overlay, interactive)
                HeaderActions(resolved, leading = false, backdrop, overlay, interactive)
            }
            TitleOverlayHostSlot(overlay)
        }
    }
}

private data class ActionLayerKey(val action: Any, val visual: Any)

private class HeaderActionLayer(
    val id: ActionLayerKey,
    spec: SonifyHeaderActionSpec,
    presence: Float,
) {
    var spec by mutableStateOf(spec)
    val visibility = HeaderSpringTrack(presence)
    val x = HeaderSpringTrack(0f, positionTolerance = .1f)
    val pulse = HeaderActionPulse()
    var measuredWidth = 0
    var initializedPosition = false
    var fromPresence = presence
    var toPresence = presence
}

private class HeaderSideMotion {
    val layers = mutableStateMapOf<ActionLayerKey, HeaderActionLayer>()
    val kick = HeaderSpringTrack(0f, positionTolerance = .1f).apply {
        response = .25f
        damping = 1f
    }
    var kickRequested = false
    var returnIn = 0f
    var revision by mutableIntStateOf(0)
    var initial = true
    var signature: List<ActionLayerKey> = emptyList()

    fun update(source: List<SonifyHeaderActionSpec>, target: List<SonifyHeaderActionSpec>, ownerTarget: Boolean) {
        val sourceById = source.associateBy { ActionLayerKey(it.key, it.visualKey) }
        val targetById = target.associateBy { ActionLayerKey(it.key, it.visualKey) }
        val owner = if (ownerTarget) targetById else sourceById
        val ids = sourceById.keys + targetById.keys
        val nextSignature = targetById.keys.toList()
        val changed = signature != nextSignature
        for ((id, layer) in layers) {
            if (id !in ids) { layer.fromPresence = 0f; layer.toPresence = 0f }
        }
        for (id in ids) {
            val action = owner[id] ?: targetById[id] ?: sourceById.getValue(id)
            val layer = layers.getOrPut(id) {
                HeaderActionLayer(id, action, if (initial) 1f else 0f)
            }
            layer.spec = action
            layer.fromPresence = if (id in sourceById) 1f else 0f
            layer.toPresence = if (id in targetById) 1f else 0f
            if (changed && !initial && id in targetById) layer.pulse.trigger()
        }
        if (changed && !initial) kickRequested = true
        signature = nextSignature
        initial = false
        revision++
    }

    fun advance(dt: Float, progress: Float, tracking: Boolean, instant: Boolean): Boolean {
        var running = false
        kick.advance(dt)
        if (returnIn > 0f) {
            returnIn -= dt
            if (returnIn <= 0f) {
                kick.target = 0f
                kick.response = .5f
                kick.damping = .834f
                kick.delay = 0f
            }
        }
        for (layer in layers.values) {
            layer.visibility.target = layer.fromPresence + (layer.toPresence - layer.fromPresence) * progress
            layer.visibility.response = if (tracking) .2f else .416f
            layer.visibility.damping = if (tracking) 1f else .75f
            layer.x.response = if (tracking) .2f else .416f
            layer.x.damping = if (tracking) 1f else .75f
            if (instant) {
                layer.visibility.snap(layer.visibility.target)
                layer.x.snap(layer.x.target)
                layer.pulse.snap()
            } else {
                layer.visibility.advance(dt)
                layer.x.advance(dt)
                layer.pulse.advance(dt)
            }
            running = running || !layer.visibility.settled || !layer.x.settled || !layer.pulse.settled
        }
        running = running || !kick.settled || returnIn > 0f
        if (instant) {
            kick.snap(kick.target)
            returnIn = 0f
        }
        layers.entries.removeAll { (_, layer) ->
            layer.fromPresence == 0f && layer.toPresence == 0f && layer.visibility.settled && layer.visibility.target == 0f
        }
        return running
    }
}

@Composable
private fun HeaderActions(
    resolved: ResolvedSonifyHeader,
    leading: Boolean,
    backdrop: Backdrop,
    overlay: TitleOverlayHost,
    enabled: Boolean,
) {
    val source = if (leading) resolved.from.leading else resolved.from.trailing
    val target = if (leading) resolved.to.leading else resolved.to.trailing
    val tracking = resolved.frame.tracking()
    val ownerTarget = !tracking
    // Cirro's page spring already eases this value. Ordinary header motion is driven by
    // Glasmio's own spring, so only a live card gesture feeds page progress into the header.
    val headerProgress = headerMotionProgress(resolved.frame.progress.value, tracking)
    val retainedOwner = if (ownerTarget) resolved.toRetained else resolved.fromRetained
    val motion = remember { HeaderSideMotion() }
    SideEffect { motion.update(source, target, ownerTarget) }
    val currentFrame by rememberUpdatedState(resolved.frame)
    val currentMotion by rememberUpdatedState(motion)
    LaunchedEffect(motion) {
        val durationScale = currentCoroutineContext()[MotionDurationScale]
        while (currentCoroutineContext().isActive) {
            val observedRevision = motion.revision
            val observedProgress = headerMotionProgress(currentFrame.progress.value, currentFrame.tracking())
            var previous = 0L
            var running: Boolean
            do {
                running = withFrameNanos { now ->
                    val scale = durationScale?.scaleFactor ?: 1f
                    val dt = if (previous == 0L) 1f / 120f else (now - previous) / 1e9f / scale.coerceAtLeast(.01f)
                    previous = now
                    val frame = currentFrame
                    val progress = headerMotionProgress(frame.progress.value, frame.tracking())
                    currentMotion.advance(dt.coerceAtMost(.064f), progress, frame.tracking(), scale == 0f)
                }
            } while (running)
            snapshotFlow { motion.revision to headerMotionProgress(currentFrame.progress.value, currentFrame.tracking()) }
                .first { it.first != observedRevision || it.second != observedProgress }
        }
    }

    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val activeIds = (if (ownerTarget) target else source).map { ActionLayerKey(it.key, it.visualKey) }.toSet()
    val layers = motion.layers.values.toList()
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            layers.forEach { layer ->
                key(layer.id) {
                    val active = enabled && !retainedOwner && layer.id in activeIds
                    HeaderActionContent(layer, active, backdrop, overlay)
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)) }
        layers.forEachIndexed { index, layer -> layer.measuredWidth = placeables[index].width }
        fun widths(actions: List<SonifyHeaderActionSpec>) = actions.map { action ->
            layers.firstOrNull { it.id == ActionLayerKey(action.key, action.visualKey) }?.measuredWidth ?: 0
        }
        val sourceWidths = widths(source)
        val targetWidths = widths(target)
        val sourceInset = with(density) { (if (leading) resolved.from.leadingInset else resolved.from.trailingInset).roundToPx() }
        val targetInset = with(density) { (if (leading) resolved.to.leadingInset else resolved.to.trailingInset).roundToPx() }
        val p = headerProgress
        fun logicalPosition(index: Int, widths: List<Int>, inset: Int): Float {
            val offset = widths.take(index).sum()
            return (if (leading) inset + offset else constraints.maxWidth - inset - widths.sum() + offset).toFloat()
        }
        if (motion.kickRequested) {
            val oldPositions = source.mapIndexed { index, action ->
                action.key to logicalPosition(index, sourceWidths, sourceInset)
            }.toMap()
            val newPositions = target.mapIndexed { index, action ->
                action.key to logicalPosition(index, targetWidths, targetInset)
            }.toMap()
            val sharedOffsets = oldPositions.keys.intersect(newPositions.keys)
                .map { key -> newPositions.getValue(key) - oldPositions.getValue(key) }
            motion.kick.target = if (sharedOffsets.isEmpty()) 0f else sharedOffsets.average().toFloat() / 6f
            motion.kick.response = .25f
            motion.kick.damping = 1f
            motion.kick.delay = .05f
            motion.returnIn = .15f
            motion.kickRequested = false
        }
        layers.forEach { layer ->
            val fromIndex = source.indexOfFirst { it.key == layer.id.action }
            val toIndex = target.indexOfFirst { it.key == layer.id.action }
            val oldX = if (fromIndex >= 0) logicalPosition(fromIndex, sourceWidths, sourceInset) else null
            val newX = if (toIndex >= 0) logicalPosition(toIndex, targetWidths, targetInset) else null
            val logicalX = when {
                oldX != null && newX != null -> oldX + (newX - oldX) * p
                newX != null -> newX
                oldX != null -> oldX
                else -> layer.x.target
            }
            val physicalX = if (rtl) constraints.maxWidth - logicalX - layer.measuredWidth else logicalX
            if (layer.toPresence > 0f || !layer.initializedPosition) {
                if (layer.x.target != physicalX) motion.revision++
                layer.x.target = physicalX
            }
            if (!layer.initializedPosition) {
                layer.x.snap(physicalX)
                layer.initializedPosition = true
            }
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val direction = if (rtl) -1f else 1f
                val x = layers[index].x.value + motion.kick.value * direction
                placeable.place(x.roundToInt(), (constraints.maxHeight - placeable.height) / 2)
            }
        }
    }
}

@Composable
private fun HeaderActionContent(
    layer: HeaderActionLayer,
    active: Boolean,
    backdrop: Backdrop,
    overlay: TitleOverlayHost,
) {
    val visualProgress: () -> Float = remember(layer) { { layer.visibility.value.coerceIn(0f, 1f) } }
    Box(
        Modifier
            .zIndex(if (active) 1f else 0f)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            })
            .graphicsLayer {
                val p = layer.visibility.value.coerceIn(0f, 1f)
                alpha = p
                scaleX = (.2f + .8f * p) * layer.pulse.scale(size.width, 16.dp.toPx(), horizontal = true)
                scaleY = (.2f + .8f * p) * layer.pulse.scale(size.height, 16.dp.toPx(), horizontal = false)
                val blur = 10.dp.toPx() * (1f - p)
                renderEffect = if (blur > .01f) RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL).asComposeRenderEffect() else null
            },
    ) {
        // A captured context contains the originating providers' dynamic state holders.
        // Updating one persistent context provider from page A to page B would write B's
        // values into A's holders (including LocalViewModelStoreOwner), making both pages
        // resolve the same navigation saveable-state UUID. Recreate only this inner scope
        // when its context changes; the button's position, presence and springs stay alive.
        val context = layer.spec.compositionContext
        key(context) {
            CompositionLocalProvider(context) {
                val glass = LocalTitleBarGlass.current
                CompositionLocalProvider(
                    LocalTitleBarGlass provides glass?.let { TitleBarGlassContext(backdrop, it.backdropAlpha) },
                    LocalTitleBarMenuBackdrop provides backdrop,
                    LocalTitleTopBandSource provides null,
                    LocalTitleOverlayHost provides overlay,
                    LocalSonifyHeaderActionActive provides active,
                    LocalSonifyHeaderVisualProgress provides visualProgress,
                    LocalSonifyHeaderBackdrop provides backdrop,
                ) { layer.spec.content() }
            }
        }
    }
}

/** Exact damped oscillator; changing [target] retains the presentation position and velocity. */
internal class HeaderSpringTrack(initial: Float, private val positionTolerance: Float = .001f) {
    var value by mutableFloatStateOf(initial)
        private set
    var velocity = 0f
        private set
    var target = initial
    var response = .416f
    var damping = .75f
    var delay = 0f
    val settled get() = abs(value - target) < positionTolerance && abs(velocity) < .015f

    fun snap(value: Float) {
        this.value = value
        velocity = 0f
        target = value
        delay = 0f
    }

    fun advance(seconds: Float) {
        val dt = (seconds - delay.coerceAtLeast(0f)).coerceAtLeast(0f)
        delay = (delay - seconds).coerceAtLeast(0f)
        if (dt == 0f) return
        if (settled) return
        val omega = (2 * PI / response).toFloat()
        val x = value - target
        val v = velocity
        val decay = exp(-damping * omega * dt)
        if (damping < 1f) {
            val wd = omega * sqrt(1f - damping * damping)
            val c = cos(wd * dt)
            val s = sin(wd * dt)
            value = target + decay * (x * c + (v + damping * omega * x) / wd * s)
            velocity = decay * (v * c - (damping * omega * v + omega * omega * x) / wd * s)
        } else {
            val b = v + omega * x
            value = target + decay * (x + b * dt)
            velocity = decay * (v - omega * b * dt)
        }
        if (settled) { value = target; velocity = 0f }
    }
}

/** Two overlapping spring channels preserve the MeiloX pulse when changes arrive mid-flight. */
private class HeaderActionPulse {
    private val x = arrayOf(HeaderSpringTrack(0f), HeaderSpringTrack(1f))
    private val y = arrayOf(HeaderSpringTrack(0f), HeaderSpringTrack(1f))
    private var rising = 0

    fun trigger() {
        val up = rising
        val down = 1 - up
        for (tracks in listOf(x, y)) {
            tracks[up].target = 1f
            tracks[up].response = .292f
            tracks[up].damping = .5f
            tracks[up].delay = 0f
            tracks[down].target = 0f
            tracks[down].response = .416f
        }
        x[down].damping = .5f
        x[down].delay = .142f
        y[down].damping = .584f
        y[down].delay = .113f
        rising = down
    }

    fun advance(dt: Float) { (x + y).forEach { it.advance(dt) } }
    fun snap() { (x + y).forEach { it.snap(it.target) } }
    val settled get() = (x + y).all { it.settled && it.delay <= 0f }

    fun scale(size: Float, pointLimit: Float, horizontal: Boolean): Float {
        val r = minOf(sqrt(1.2f), sqrt(1f + pointLimit / size.coerceAtLeast(1f)))
        val tracks = if (horizontal) x else y
        fun channel(p: Float) = 1f / r + (r - 1f / r) * p
        return channel(tracks[0].value) * channel(tracks[1].value)
    }
}
