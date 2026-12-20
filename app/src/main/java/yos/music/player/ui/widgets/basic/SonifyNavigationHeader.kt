package yos.music.player.ui.widgets.basic

import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.GlassColors
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionHost
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceBrightness
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.LocalIosToolbarActionGroup
import io.github.neoruaa.glasmio.glass.ToolbarActionTransform
import io.github.neoruaa.glasmio.glass.createAnimatedBlurComposeRenderEffect
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.LocalSfToolbarSymbols
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.roundToInt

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
    val groupKey: Any? = null,
    val groupStyle: GlasmioToolbarActionStyle = GlasmioToolbarActionStyle.Merged,
    val glassHosted: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val enabled: Boolean = true,
    val menuAnchor: GlasmioMenuAnchorState? = null,
    val overlay: (@Composable () -> Unit)? = null,
    val compositionContext: CompositionLocalContext,
    val contentDescription: String? = null,
    val content: @Composable () -> Unit,
)

data class SonifyHeaderGroupSpec(
    val key: Any,
    val actions: List<SonifyHeaderActionSpec>,
    val style: GlasmioToolbarActionStyle = GlasmioToolbarActionStyle.Merged,
    val glassHosted: Boolean = true,
) {
    init {
        require(actions.map { it.key }.distinct().size == actions.size) { "Duplicate header action keys" }
    }
}

data class SonifyHeaderSpec(
    val leading: List<SonifyHeaderGroupSpec> = emptyList(),
    val trailing: List<SonifyHeaderGroupSpec> = emptyList(),
    val leadingInset: Dp = SonifyHeaderHorizontalPadding,
    val trailingInset: Dp = SonifyHeaderHorizontalPadding,
    val topPadding: Dp = 5.dp,
    val colors: GlassColors? = null,
) {
    val leadingActions: List<SonifyHeaderActionSpec> get() = leading.flatMap { it.actions }
    val trailingActions: List<SonifyHeaderActionSpec> get() = trailing.flatMap { it.actions }

    init {
        require(leading.map { it.key }.distinct().size == leading.size) { "Duplicate leading header group keys" }
        require(trailing.map { it.key }.distinct().size == trailing.size) { "Duplicate trailing header group keys" }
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
        it.from.leadingActions.isNotEmpty() || it.from.trailingActions.isNotEmpty() ||
            it.to.leadingActions.isNotEmpty() || it.to.trailingActions.isNotEmpty()
    } ?: false
}

val LocalSonifyHeaderHost = staticCompositionLocalOf<SonifyHeaderHostState?> { null }
val LocalSonifyHeaderOwner = staticCompositionLocalOf<SonifyHeaderOwner?> { null }
val LocalSonifyHeaderActionActive = staticCompositionLocalOf { true }
val LocalSonifyHeaderVisualProgress = staticCompositionLocalOf<() -> Float> { { 1f } }
val LocalSonifyHeaderBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberSonifyHeaderHostState(): SonifyHeaderHostState = remember { SonifyHeaderHostState() }

private data class HeaderLayerKey(val action: Any, val visual: Any)

private data class HeaderSpecSignature(
    val leading: List<Pair<Any, List<HeaderLayerKey>>>,
    val trailing: List<Pair<Any, List<HeaderLayerKey>>>,
)

/**
 * Synthesizes `from -> to` specs across bottom-tab switches and in-page action changes so
 * Glasmio's width morph, `HeaderPulse`, and `kick` work identically to `GlasmioNavigationScaffold`.
 */
internal class SonifyHeaderTransitionHistory {
    private var lastOwner: SonifyHeaderOwner? = null
    private var lastSpec: SonifyHeaderSpec? = null
    private var lastSignature: HeaderSpecSignature? = null
    private var syntheticFrom: SonifyHeaderSpec? = null
    private var syntheticOwner: SonifyHeaderOwner? = null

    private fun specSignature(spec: SonifyHeaderSpec): HeaderSpecSignature = HeaderSpecSignature(
        leading = spec.leading.map { g -> g.key to g.actions.map { HeaderLayerKey(it.key, it.visualKey) } },
        trailing = spec.trailing.map { g -> g.key to g.actions.map { HeaderLayerKey(it.key, it.visualKey) } },
    )

    fun clear() {
        lastOwner = null
        lastSpec = null
        lastSignature = null
        syntheticFrom = null
        syntheticOwner = null
    }

    /** Pure read during composition (no side-effect mutation if composition restarts). */
    fun peekEndpoints(resolved: ResolvedSonifyHeader): Pair<SonifyHeaderSpec, SonifyHeaderSpec> {
        val frame = resolved.frame
        if (frame.from != frame.to) return resolved.from to resolved.to
        val currentOwner = frame.to
        val currentSpec = resolved.to
        val prevOwner = lastOwner
        val prevSpec = lastSpec
        if (prevOwner == null || prevSpec == null) return currentSpec to currentSpec
        val currentSig = specSignature(currentSpec)
        val effectiveFrom = when {
            prevOwner != currentOwner || currentSig != lastSignature -> prevSpec
            syntheticOwner == currentOwner && syntheticFrom != null -> syntheticFrom!!
            else -> currentSpec
        }
        return effectiveFrom to currentSpec
    }

    /** Commit after composition succeeds (invoked from SideEffect). */
    fun commit(resolved: ResolvedSonifyHeader) {
        val frame = resolved.frame
        val tracking = frame.tracking()
        if (frame.from != frame.to) {
            syntheticFrom = null
            syntheticOwner = null
            val activeOwner = if (tracking) frame.from else frame.to
            val activeSpec = if (tracking) resolved.from else resolved.to
            lastOwner = activeOwner
            lastSpec = activeSpec
            lastSignature = specSignature(activeSpec)
            return
        }
        val currentOwner = frame.to
        val currentSpec = resolved.to
        val currentSig = specSignature(currentSpec)
        val prevOwner = lastOwner
        val prevSpec = lastSpec
        if (prevOwner != null && prevSpec != null) {
            if (prevOwner != currentOwner || currentSig != lastSignature) {
                syntheticFrom = prevSpec
                syntheticOwner = currentOwner
            } else if (syntheticOwner != currentOwner) {
                syntheticFrom = null
                syntheticOwner = null
            }
        }
        lastOwner = currentOwner
        lastSpec = currentSpec
        lastSignature = currentSig
    }
}

/**
 * Persistent native Glasmio header controls aligned 1:1 with Glasmio 0.1.6's
 * `GlasmioNavigationHeader` (`HeaderSide` -> `HeaderGroup` -> `GlasmioToolbarActionHost`).
 * This host sits outside the transformed/captured page body; each page still owns its title
 * and scroll-edge blur treatment.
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
    val history = remember { SonifyHeaderTransitionHistory() }
    val shown = visible()
    if (resolved == null || !shown) {
        SideEffect { history.clear() }
        return
    }

    val (sourceSpec, targetSpec) = history.peekEndpoints(resolved)
    SideEffect { history.commit(resolved) }
    val tracking = resolved.frame.tracking()
    val ownerIsTarget = !tracking
    val ownerSpec = if (ownerIsTarget) targetSpec else sourceSpec
    val retainedOwner = if (ownerIsTarget) resolved.toRetained else resolved.fromRetained
    val progress = headerMotionProgress(resolved.frame.progress.value, tracking)
    val interactive = enabled() && !retainedOwner && alpha() > .01f
    val topPadding = ownerSpec.topPadding
    val leadingInset = ownerSpec.leadingInset
    val trailingInset = ownerSpec.trailingInset
    val retainedLeading = remember { linkedMapOf<Any, SonifyHeaderGroupSpec>() }
    val retainedTrailing = remember { linkedMapOf<Any, SonifyHeaderGroupSpec>() }

    Box(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }) {
        GlasmioBackdropProvider(backdrop) {
            val resolvedColors = ownerSpec.colors ?: LocalGlassColors.current
            CompositionLocalProvider(
                LocalGlassSurfaceBrightness provides 1f,
                LocalGlassSurfaceStyle provides GlassSurfaceStyle.Navigation,
                LocalGlassColors provides resolvedColors,
                LocalContentColor provides resolvedColors.content,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = topPadding)
                        .height(48.dp)
                ) {
                    HeaderSide(
                        from = sourceSpec.leading,
                        to = targetSpec.leading,
                        owner = ownerSpec.leading,
                        retained = retainedLeading,
                        progress = progress,
                        tracking = tracking,
                        interactive = interactive,
                        backdrop = backdrop,
                        overlay = overlay,
                        leading = true,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = leadingInset, end = trailingInset),
                    )
                    HeaderSide(
                        from = sourceSpec.trailing,
                        to = targetSpec.trailing,
                        owner = ownerSpec.trailing,
                        retained = retainedTrailing,
                        progress = progress,
                        tracking = tracking,
                        interactive = interactive,
                        backdrop = backdrop,
                        overlay = overlay,
                        leading = false,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(start = leadingInset, end = trailingInset),
                    )
                }

                // Active menu popup hosts bound to HeaderGroup's GlasmioMenuAnchorState.
                val activeOverlayActions = (ownerSpec.leading + ownerSpec.trailing)
                    .flatMap { it.actions }
                    .filter { it.overlay != null }
                activeOverlayActions.forEach { action ->
                    key("header-overlay", action.key, action.menuAnchor) {
                        val context = action.compositionContext
                        key(context) {
                            CompositionLocalProvider(context) {
                                CompositionLocalProvider(
                                    LocalGlassBackdrop provides backdrop,
                                    LocalBlurBackdrop provides backdrop,
                                    LocalSonifyHeaderBackdrop provides backdrop,
                                    LocalTitleBarMenuBackdrop provides backdrop,
                                    LocalTitleTopBandSource provides null,
                                    LocalTitleOverlayHost provides overlay,
                                ) {
                                    action.overlay?.invoke()
                                }
                            }
                        }
                    }
                }
            }
            TitleOverlayHostSlot(overlay)
        }
    }
}

private class HeaderLayer(
    var action: SonifyHeaderActionSpec,
    visible: Float,
) {
    var content = action.content
    var compositionContext = action.compositionContext
    val visibility = HeaderMotionTrack(visible)
    val x = HeaderMotionTrack(0f, positionTolerance = .1f, velocityTolerance = 1f)
    var width = 0
    var positioned = false
}

private class HeaderGroupPresentation {
    val width = HeaderMotionTrack(0f, positionTolerance = .1f, velocityTolerance = 1f)
    val presence = HeaderMotionTrack(0f)
    val pulse = HeaderMotionPulse()
    val kick = HeaderMotionTrack(0f, positionTolerance = .1f, velocityTolerance = 1f)
    var kickRequested = false
    var returnIn = 0f
    val layers = linkedMapOf<HeaderLayerKey, HeaderLayer>()
    val measuredWidths = mutableMapOf<HeaderLayerKey, Int>()
    var initialized = false
    var signature: List<HeaderLayerKey>? = null
    var lastTick = 0L
    var durationScale = 1f

    fun tick(now: Long, reduced: Boolean): Boolean {
        val dt = (if (lastTick == 0L) 0f else (now - lastTick) / 1e9f / durationScale.coerceAtLeast(.01f))
            .coerceIn(0f, 1f)
        lastTick = now
        if (durationScale == 0f) {
            (listOf(width, presence, kick) + layers.values.flatMap { listOf(it.visibility, it.x) })
                .forEach { it.snap(it.target) }
            pulse.snap()
            returnIn = 0f
        }
        width.advance(dt, reduced)
        presence.advance(dt, reduced)
        pulse.advance(dt, reduced)
        kick.advance(dt, reduced)
        if (returnIn > 0f) {
            returnIn -= dt
            if (returnIn <= 0f) {
                kick.target = 0f
                kick.spring = HeaderMotionSprings.returning
                kick.delay = 0f
            }
        }
        layers.values.forEach {
            it.visibility.advance(dt, reduced)
            it.x.advance(dt, reduced)
        }
        return layers.entries.removeAll { it.value.visibility.target == 0f && it.value.visibility.settled }
    }

    val settled
        get() = width.settled && presence.settled && pulse.settled && kick.settled &&
            returnIn <= 0f && layers.values.all { it.visibility.settled && it.x.settled }
}

@Composable
private fun HeaderSide(
    from: List<SonifyHeaderGroupSpec>,
    to: List<SonifyHeaderGroupSpec>,
    owner: List<SonifyHeaderGroupSpec>,
    retained: MutableMap<Any, SonifyHeaderGroupSpec>,
    progress: Float,
    tracking: Boolean,
    interactive: Boolean,
    backdrop: Backdrop,
    overlay: TitleOverlayHost,
    leading: Boolean,
    modifier: Modifier,
) {
    var retainedRevision by remember { mutableIntStateOf(0) }
    val origins = remember { mutableMapOf<Any, Int>() }
    retainedRevision
    (from + to).forEach { retained[it.key] = it }
    val orderedKeys = buildList {
        (owner + to + from).map { it.key }.distinct().forEach(::add)
        retained.keys.filterNot { it in this }.forEach(::add)
    }
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            orderedKeys.forEach { groupKey ->
                val fallback = retained.getValue(groupKey)
                key(groupKey) {
                    val old = from.firstOrNull { it.key == groupKey }
                    val new = to.firstOrNull { it.key == groupKey }
                    val activeOwner = owner.firstOrNull { it.key == groupKey }
                    HeaderGroup(
                        from = old,
                        to = new,
                        owner = activeOwner,
                        fallback = fallback,
                        progress = progress,
                        tracking = tracking,
                        interactive = interactive,
                        backdrop = backdrop,
                        overlay = overlay,
                        onGone = {
                            retained.remove(groupKey)
                            origins.remove(groupKey)
                            retainedRevision++
                        },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val children = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val childrenByKey = orderedKeys.zip(children).toMap()
        val gap = SonifyHeaderActionGap.roundToPx()
        val width = constraints.maxWidth
        fun positions(groups: List<SonifyHeaderGroupSpec>): Map<Any, Int> {
            val active = groups.filter { it.actions.isNotEmpty() }
            fun groupWidth(key: Any): Int = childrenByKey[key]?.width ?: 0
            val total = active.sumOf { groupWidth(it.key) } + gap * (active.size - 1).coerceAtLeast(0)
            var x = if (leading) 0 else width - total
            return active.associate { group ->
                (group.key to x).also { x += groupWidth(group.key) + gap }
            }
        }
        val activePositions = positions(owner)
        val oldPositions = positions(from)
        val newPositions = positions(to)
        val height = children.maxOfOrNull { it.height } ?: constraints.minHeight
        layout(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            orderedKeys.forEachIndexed { index, groupKey ->
                val x = if (tracking) {
                    val oldX = oldPositions[groupKey] ?: newPositions[groupKey] ?: origins[groupKey] ?: 0
                    val newX = newPositions[groupKey] ?: oldX
                    (oldX + (newX - oldX) * progress).roundToInt()
                } else {
                    // An outgoing group stays in its last screen position while dissolving.
                    activePositions[groupKey] ?: origins[groupKey] ?: oldPositions[groupKey] ?: 0
                }
                origins[groupKey] = x
                children[index].placeRelative(x, 0)
            }
        }
    }
}

@Composable
private fun HeaderGroup(
    from: SonifyHeaderGroupSpec?,
    to: SonifyHeaderGroupSpec?,
    owner: SonifyHeaderGroupSpec?,
    fallback: SonifyHeaderGroupSpec,
    progress: Float,
    tracking: Boolean,
    interactive: Boolean,
    backdrop: Backdrop,
    overlay: TitleOverlayHost,
    onGone: () -> Unit,
) {
    val state = remember { HeaderGroupPresentation() }
    var structureRevision by remember { mutableIntStateOf(0) }
    var motionRevision by remember { mutableIntStateOf(0) }
    var widthRevision by remember { mutableIntStateOf(0) }
    var placementRevision by remember { mutableIntStateOf(0) }
    var layoutRevision by remember { mutableIntStateOf(0) }

    val targetActions = to?.actions.orEmpty()
    val fromKeys = from?.actions.orEmpty().map { HeaderLayerKey(it.key, it.visualKey) }
    val toKeys = targetActions.map { HeaderLayerKey(it.key, it.visualKey) }
    val signature = if (progress == 0f && !tracking) fromKeys else toKeys
    val reduced = remember { mutableStateOf(false) }
    val changed = state.signature != signature
    if (changed) {
        if (state.signature != null) {
            state.pulse.trigger()
            state.kickRequested = true
        }
        state.signature = signature
    }

    (from?.actions.orEmpty() + targetActions).forEach { action ->
        val identity = HeaderLayerKey(action.key, action.visualKey)
        val desiredVisibility = (if (identity in fromKeys) 1f - progress else 0f) +
            (if (identity in toKeys) progress else 0f)
        val existing = state.layers[identity]
        if (existing != null) {
            existing.action = action
        } else if (desiredVisibility > 0f || identity !in state.measuredWidths) {
            state.layers[identity] = HeaderLayer(
                action = action,
                visible = if (!state.initialized && identity in fromKeys) 1f else 0f,
            )
        }
    }
    state.measuredWidths.keys.retainAll((fromKeys + toKeys + state.layers.keys).toSet())

    state.layers.forEach { (identity, layer) ->
        val start = if (identity in fromKeys) 1f else 0f
        val end = if (identity in toKeys) 1f else 0f
        val targetVisibility = start + (end - start) * progress
        if (targetVisibility > 0f) {
            // Stable visual identities stay wired to the latest owner's content, theme, and state.
            // Only an exiting layer freezes its foreground while its recorded pixels fade.
            val liveAction = owner?.actions?.firstOrNull {
                HeaderLayerKey(it.key, it.visualKey) == identity
            } ?: layer.action
            layer.content = liveAction.content
            layer.compositionContext = liveAction.compositionContext
        }
        layer.visibility.target = targetVisibility
        layer.visibility.spring = if (tracking) HeaderMotionSprings.interactive else HeaderMotionSprings.geometry
    }
    state.presence.target = (if (from != null) 1f else 0f) * (1f - progress) +
        (if (to != null) 1f else 0f) * progress
    state.presence.spring = if (tracking) HeaderMotionSprings.interactive else HeaderMotionSprings.geometry

    SideEffect {
        if (state.initialized && state.settled && state.presence.target == 0f && from == null && to == null) {
            onGone()
        }
    }

    LaunchedEffect(state, signature, progress, layoutRevision) {
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        state.durationScale = scale
        reduced.value = scale == 0f
        do {
            withFrameNanos { now ->
                val prevWidth = state.width.value.roundToInt()
                var prevXHash = 1
                state.layers.values.forEach { prevXHash = prevXHash * 31 + it.x.value.roundToInt() }
                val removed = state.tick(now, reduced.value)
                motionRevision++
                if (state.width.value.roundToInt() != prevWidth) widthRevision++
                var nextXHash = 1
                state.layers.values.forEach { nextXHash = nextXHash * 31 + it.x.value.roundToInt() }
                if (removed || nextXHash != prevXHash) placementRevision++
                if (removed || (state.initialized && state.settled && state.presence.target == 0f)) {
                    structureRevision++
                }
            }
        } while (!state.settled)
        state.lastTick = 0L
    }

    // Recompose only on layer membership or exit completion; continuous motion stays in draw/placement.
    structureRevision
    val activeSpec = owner ?: to ?: from ?: fallback
    val glassHosted = activeSpec.glassHosted
    val layerEntries = state.layers.toList()
    val hitActions = owner?.actions ?: activeSpec.actions
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val pointLimit = with(density) { 16.dp.toPx() }
    val height = with(density) { SonifyHeaderControlHeight.toPx() }
    val blurPadPx = with(density) { 32.dp.roundToPx() }
    val gapPx = with(density) { SonifyHeaderActionGap.toPx() }

    if (glassHosted) {
        val presentationBoundsProvider = remember(state, height) {
            {
                motionRevision
                Rect(0f, 0f, state.width.value.coerceAtLeast(0f), height)
            }
        }
        val presentationTransformProvider = remember(state, height, pointLimit, direction, reduced) {
            {
                motionRevision
                val presence = state.presence.value.coerceIn(0f, 1f)
                val sx = if (reduced.value) 1f else state.pulse.scale(state.width.value, pointLimit, true)
                val sy = if (reduced.value) 1f else state.pulse.scale(height, pointLimit, false)
                val appearScale = headerGroupAppearScale(presence, reduced.value)
                val xScale = sx * appearScale
                val yScale = sy * appearScale
                ToolbarActionTransform(
                    scaleX = xScale,
                    scaleY = yScale,
                    translationX = state.width.value * (1f - xScale) / 2f +
                        (if (reduced.value) 0f else state.kick.value * if (direction == LayoutDirection.Rtl) -1f else 1f),
                    translationY = height * (1f - yScale) / 2f,
                )
            }
        }

        GlasmioToolbarActionHost(
            modifier = Modifier
                .testTag("SonifyHeaderGroup:${fallback.key}")
                .graphicsLayer {
                    motionRevision
                    alpha = state.presence.value.coerceIn(0f, 1f)
                    // Preserve the 1.2x enlarged shell and navigation shadow outside the layout slot.
                    outsets = LayerOutsets(64.dp, 64.dp, 64.dp, 64.dp)
                },
            style = activeSpec.style,
            presentationBounds = presentationBoundsProvider,
            presentationTransform = presentationTransformProvider,
        ) {
            val toolbarGroup = LocalIosToolbarActionGroup.current
            val hostGlassColors = LocalGlassColors.current
            val visualCount = layerEntries.size
            Layout(
                content = {
                    layerEntries.forEach { (identity, layer) ->
                        key("vis", identity) {
                            val foreground = rememberGraphicsLayer()
                            val recorded = remember { booleanArrayOf(false) }
                            val visualProgress: () -> Float = remember(layer) {
                                { layer.visibility.value.coerceIn(0f, 1f) }
                            }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = SonifyHeaderControlHeight)
                                    .height(SonifyHeaderControlHeight)
                                    .graphicsLayer {
                                        motionRevision
                                        val member = toolbarGroup?.members?.firstOrNull()
                                        if (member != null) {
                                            val x = if (direction == LayoutDirection.Rtl) {
                                                state.width.value - layer.x.value - layer.width
                                            } else {
                                                layer.x.value
                                            }
                                            toolbarGroup.applyTransform(
                                                this,
                                                Rect(x, 0f, x + layer.width, height),
                                                toolbarGroup.pressTransform(member),
                                            )
                                        }
                                    }
                                    .graphicsLayer {
                                        motionRevision
                                        val p = layer.visibility.value
                                        scaleX = if (reduced.value) 1f else .2f + .8f * p
                                        scaleY = if (reduced.value) 1f else .2f + .8f * p
                                    }
                                    .drawWithContent {
                                        motionRevision
                                        val p = layer.visibility.value
                                        val alpha = p.coerceIn(0f, 1f)
                                        val blur = if (reduced.value) 0f else 10.dp.toPx() * (1f - p).coerceIn(0f, 1f)
                                        val pad = if (blur > .01f) blurPadPx else 0
                                        val targetSize = IntSize(
                                            size.width.roundToInt().coerceAtLeast(1) + pad * 2,
                                            size.height.roundToInt().coerceAtLeast(1) + pad * 2,
                                        )
                                        if (!recorded[0] || layer.visibility.target > 0f || foreground.size != targetSize) {
                                            foreground.clip = pad > 0
                                            foreground.record(size = targetSize) {
                                                if (pad > 0) {
                                                    drawContext.transform.translate(pad.toFloat(), pad.toFloat())
                                                    try {
                                                        this@drawWithContent.drawContent()
                                                    } finally {
                                                        drawContext.transform.translate(-pad.toFloat(), -pad.toFloat())
                                                    }
                                                } else {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                            recorded[0] = true
                                        }
                                        foreground.alpha = alpha
                                        foreground.renderEffect = if (blur > .01f) {
                                            createAnimatedBlurComposeRenderEffect(blur, Shader.TileMode.DECAL)
                                        } else {
                                            null
                                        }
                                        if (pad > 0) {
                                            drawContext.transform.translate(-pad.toFloat(), -pad.toFloat())
                                            try {
                                                drawLayer(foreground)
                                            } finally {
                                                drawContext.transform.translate(pad.toFloat(), pad.toFloat())
                                            }
                                        } else {
                                            drawLayer(foreground)
                                        }
                                    }
                                    .padding(horizontal = 10.dp)
                                    .clearAndSetSemantics {},
                                contentAlignment = Alignment.Center,
                            ) {
                                val context = layer.compositionContext
                                key(context) {
                                    CompositionLocalProvider(context) {
                                        CompositionLocalProvider(
                                            LocalGlassColors provides hostGlassColors,
                                            LocalContentColor provides hostGlassColors.content,
                                            LocalGlassContentColor provides hostGlassColors.content,
                                            LocalSfToolbarSymbols provides true,
                                            LocalIosToolbarActionGroup provides null,
                                            LocalGlassBackdrop provides backdrop,
                                            LocalSonifyHeaderBackdrop provides backdrop,
                                            LocalTitleBarMenuBackdrop provides backdrop,
                                            LocalTitleTopBandSource provides null,
                                            LocalTitleOverlayHost provides overlay,
                                            LocalSonifyHeaderActionActive provides true,
                                            LocalSonifyHeaderVisualProgress provides visualProgress,
                                        ) {
                                            layer.content()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    hitActions.forEach { action ->
                        key("hit", action.key) {
                            val ownsInteraction = interactive &&
                                owner?.actions?.any { it.key == action.key } == true
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (ownsInteraction) {
                                            action.menuAnchor?.let { anchor ->
                                                Modifier.glasmioMenuAnchor(
                                                    anchor,
                                                    action.onClick.takeIf { action.enabled },
                                                )
                                            } ?: Modifier
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(if (ownsInteraction) Modifier else Modifier.clearAndSetSemantics {}),
                                style = GlassSurfaceStyle.Navigation,
                                enabled = ownsInteraction && action.enabled,
                                onClick = if (ownsInteraction) action.onClick else null,
                            ) {
                                if (ownsInteraction && action.contentDescription != null) {
                                    Box(
                                        Modifier
                                            .matchParentSize()
                                            .semantics { contentDescription = action.contentDescription }
                                    )
                                }
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                widthRevision
                val visualPlaceables = layerEntries.mapIndexed { index, (identity, layer) ->
                    measurables[index].measure(
                        if (layer.visibility.target == 0f && layer.width > 0) {
                            Constraints.fixed(layer.width, height.roundToInt())
                        } else {
                            Constraints(maxWidth = constraints.maxWidth, maxHeight = height.roundToInt())
                        },
                    ).also {
                        layer.width = it.width
                        state.measuredWidths[identity] = it.width
                    }
                }
                val layoutChanged = updateHeaderGroupLayout(
                    state = state,
                    from = from,
                    to = to,
                    fromKeys = fromKeys,
                    toKeys = toKeys,
                    layerEntries = layerEntries,
                    progress = progress,
                    tracking = tracking,
                    gapPx = gapPx,
                )
                if (layoutChanged) layoutRevision++
                val hitPlaceables = hitActions.mapIndexed { index, action ->
                    val layer = state.layers[HeaderLayerKey(action.key, action.visualKey)]
                    val placeable = measurables[visualCount + index].measure(
                        Constraints.fixed(
                            (layer?.width ?: SonifyHeaderControlHeight.roundToPx()).coerceAtLeast(1),
                            height.roundToInt(),
                        ),
                    )
                    layer to placeable
                }
                layout(
                    state.width.value.roundToInt().coerceIn(0, constraints.maxWidth),
                    height.roundToInt(),
                ) {
                    placementRevision
                    visualPlaceables.forEachIndexed { index, placeable ->
                        val layer = layerEntries[index].second
                        placeable.placeRelative(layer.x.value.roundToInt(), 0)
                    }
                    hitPlaceables.forEach { (layer, placeable) ->
                        placeable.placeRelative((layer?.x?.value ?: 0f).roundToInt(), 0)
                    }
                }
            }
        }
    } else {
        // Non-glass / custom-surface group (e.g., Library VIP avatar or BarBlurEffect == false):
        // preserves self-styled chrome while running identical Glasmio group appear/pulse/kick/blur physics.
        val activeIds = owner?.actions.orEmpty().map { HeaderLayerKey(it.key, it.visualKey) }.toSet()
        Box(
            modifier = Modifier
                .testTag("SonifyHeaderGroup:${fallback.key}")
                .graphicsLayer {
                    motionRevision
                    val presence = state.presence.value.coerceIn(0f, 1f)
                    val sx = if (reduced.value) 1f else state.pulse.scale(state.width.value, pointLimit, true)
                    val sy = if (reduced.value) 1f else state.pulse.scale(height, pointLimit, false)
                    val appearScale = headerGroupAppearScale(presence, reduced.value)
                    alpha = presence
                    scaleX = sx * appearScale
                    scaleY = sy * appearScale
                    translationX = if (reduced.value) 0f else state.kick.value *
                        if (direction == LayoutDirection.Rtl) -1f else 1f
                    outsets = LayerOutsets(64.dp, 64.dp, 64.dp, 64.dp)
                },
        ) {
            Layout(
                content = {
                    layerEntries.forEach { (identity, layer) ->
                        key("custom", identity) {
                            val active = interactive && identity in activeIds
                            val foreground = rememberGraphicsLayer()
                            val recorded = remember { booleanArrayOf(false) }
                            val visualProgress: () -> Float = remember(layer) {
                                { layer.visibility.value.coerceIn(0f, 1f) }
                            }
                            Box(
                                modifier = Modifier
                                    .zIndex(if (active) 1f else 0f)
                                    .then(
                                        if (active) Modifier else Modifier
                                            .clearAndSetSemantics {}
                                            .pointerInput(Unit) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        awaitPointerEvent(PointerEventPass.Initial)
                                                            .changes.forEach { it.consume() }
                                                    }
                                                }
                                            },
                                    )
                                    .graphicsLayer {
                                        motionRevision
                                        val p = layer.visibility.value
                                        scaleX = if (reduced.value) 1f else .2f + .8f * p
                                        scaleY = if (reduced.value) 1f else .2f + .8f * p
                                    }
                                    .drawWithContent {
                                        motionRevision
                                        val p = layer.visibility.value
                                        val alpha = p.coerceIn(0f, 1f)
                                        val blur = if (reduced.value) 0f else 10.dp.toPx() * (1f - p).coerceIn(0f, 1f)
                                        if (blur <= .01f && alpha >= .999f) {
                                            recorded[0] = false
                                            drawContent()
                                            return@drawWithContent
                                        }
                                        val pad = if (blur > .01f) blurPadPx else 0
                                        val targetSize = IntSize(
                                            size.width.roundToInt().coerceAtLeast(1) + pad * 2,
                                            size.height.roundToInt().coerceAtLeast(1) + pad * 2,
                                        )
                                        if (!recorded[0] || layer.visibility.target > 0f || foreground.size != targetSize) {
                                            foreground.clip = pad > 0
                                            foreground.record(size = targetSize) {
                                                if (pad > 0) {
                                                    drawContext.transform.translate(pad.toFloat(), pad.toFloat())
                                                    try {
                                                        this@drawWithContent.drawContent()
                                                    } finally {
                                                        drawContext.transform.translate(-pad.toFloat(), -pad.toFloat())
                                                    }
                                                } else {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                            recorded[0] = true
                                        }
                                        foreground.alpha = alpha
                                        foreground.renderEffect = if (blur > .01f) {
                                            createAnimatedBlurComposeRenderEffect(blur, Shader.TileMode.DECAL)
                                        } else {
                                            null
                                        }
                                        if (pad > 0) {
                                            drawContext.transform.translate(-pad.toFloat(), -pad.toFloat())
                                            try {
                                                drawLayer(foreground)
                                            } finally {
                                                drawContext.transform.translate(pad.toFloat(), pad.toFloat())
                                            }
                                        } else {
                                            drawLayer(foreground)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val context = layer.compositionContext
                                key(context) {
                                    CompositionLocalProvider(context) {
                                        val glass = LocalTitleBarGlass.current
                                        CompositionLocalProvider(
                                            LocalTitleBarGlass provides glass?.let {
                                                TitleBarGlassContext(backdrop, it.backdropAlpha)
                                            },
                                            LocalTitleBarMenuBackdrop provides backdrop,
                                            LocalTitleTopBandSource provides null,
                                            LocalTitleOverlayHost provides overlay,
                                            LocalSonifyHeaderActionActive provides active,
                                            LocalSonifyHeaderVisualProgress provides visualProgress,
                                            LocalSonifyHeaderBackdrop provides backdrop,
                                        ) {
                                            layer.content()
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                widthRevision
                val placeables = layerEntries.mapIndexed { index, (identity, layer) ->
                    measurables[index].measure(
                        if (layer.visibility.target == 0f && layer.width > 0) {
                            Constraints.fixed(layer.width, height.roundToInt())
                        } else {
                            Constraints(maxWidth = constraints.maxWidth, maxHeight = height.roundToInt())
                        },
                    ).also {
                        layer.width = it.width
                        state.measuredWidths[identity] = it.width
                    }
                }
                val layoutChanged = updateHeaderGroupLayout(
                    state = state,
                    from = from,
                    to = to,
                    fromKeys = fromKeys,
                    toKeys = toKeys,
                    layerEntries = layerEntries,
                    progress = progress,
                    tracking = tracking,
                    gapPx = gapPx,
                )
                if (layoutChanged) layoutRevision++
                val measuredHeight = (placeables.maxOfOrNull { it.height } ?: height.roundToInt())
                    .coerceAtLeast(height.roundToInt())
                layout(
                    state.width.value.roundToInt().coerceIn(0, constraints.maxWidth),
                    measuredHeight,
                ) {
                    placementRevision
                    placeables.forEachIndexed { index, placeable ->
                        val layer = layerEntries[index].second
                        placeable.placeRelative(
                            layer.x.value.roundToInt(),
                            (measuredHeight - placeable.height) / 2,
                        )
                    }
                }
            }
        }
    }
}

private fun updateHeaderGroupLayout(
    state: HeaderGroupPresentation,
    from: SonifyHeaderGroupSpec?,
    to: SonifyHeaderGroupSpec?,
    fromKeys: List<HeaderLayerKey>,
    toKeys: List<HeaderLayerKey>,
    layerEntries: List<Pair<HeaderLayerKey, HeaderLayer>>,
    progress: Float,
    tracking: Boolean,
    gapPx: Float,
): Boolean {
    fun endpoint(keys: List<HeaderLayerKey>): Pair<Float, Map<Any, Float>> {
        var x = 0f
        val positions = linkedMapOf<Any, Float>()
        keys.forEachIndexed { index, identity ->
            positions[identity.action] = x
            x += state.measuredWidths[identity] ?: 0
            if (index < keys.lastIndex) x += gapPx
        }
        return x to positions
    }
    val (oldWidth, oldX) = endpoint(fromKeys)
    val (newWidth, newX) = endpoint(toKeys)
    if (state.kickRequested) {
        val offsets = oldX.keys.intersect(newX.keys).map { newX.getValue(it) - oldX.getValue(it) }
        state.kick.target = if (offsets.isEmpty()) 0f else offsets.average().toFloat() / 6f
        state.kick.spring = HeaderMotionSprings.kick
        state.kick.delay = .05f
        state.returnIn = .15f
        state.kickRequested = false
    }
    val targetWidth = when {
        from == null && to == null -> state.width.target
        from == null -> newWidth
        to == null -> oldWidth
        else -> oldWidth + (newWidth - oldWidth) * progress
    }
    var layoutChanged = state.width.target != targetWidth
    state.width.target = targetWidth
    state.width.spring = if (tracking) HeaderMotionSprings.interactive else HeaderMotionSprings.geometry
    layerEntries.forEach { (identity, layer) ->
        val start = oldX[identity.action] ?: newX[identity.action] ?: layer.x.target
        val end = newX[identity.action] ?: oldX[identity.action] ?: layer.x.target
        val targetX = start + (end - start) * progress
        layoutChanged = layoutChanged || layer.x.target != targetX
        layer.x.target = targetX
        layer.x.spring = if (tracking) HeaderMotionSprings.interactive else HeaderMotionSprings.geometry
        if (!layer.positioned) {
            layer.x.snap(layer.x.target)
            layer.positioned = true
        }
    }
    if (!state.initialized) {
        state.width.snap(targetWidth)
        val targetPresence = state.presence.target
        state.presence.snap(if (from == null) 0f else 1f)
        state.presence.target = targetPresence
        state.initialized = true
    }
    return layoutChanged
}
