package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlassColors
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle

/** Default leading group key matching Glasmio Demo's `"navigation"` group. */
internal const val SonifyHeaderLeadingGroupKey = "navigation"

/** Default trailing group key matching Glasmio Demo's `"primary"` group. */
internal const val SonifyHeaderTrailingGroupKey = "primary"

/** A page composes its existing toolbar declarations; the navigation overlay owns their visuals. */
@Stable
internal class SonifyHeaderActionCollector(
    private val defaultGroupKey: Any,
) {
    private data class Entry(val action: SonifyHeaderActionSpec, val x: Float, val order: Int)
    private val entries = mutableStateMapOf<Any, Entry>()
    private val readyState = mutableStateOf(false)
    private var nextOrder = 0

    val ready: Boolean get() = readyState.value

    fun markReady() { readyState.value = true }

    fun put(token: Any, action: SonifyHeaderActionSpec) {
        val old = entries[token]
        val entry = Entry(action, old?.x ?: Float.MAX_VALUE, old?.order ?: nextOrder++)
        if (old != entry) entries[token] = entry
    }

    fun position(token: Any, x: Float) {
        val old = entries[token] ?: return
        if (old.x != x) entries[token] = old.copy(x = x)
    }

    fun remove(token: Any) { entries.remove(token) }

    fun actions(): List<SonifyHeaderActionSpec> = entries.values
        .sortedWith(compareBy<Entry> { it.x }.thenBy { it.order })
        .map { it.action }

    /**
     * Collects ordered actions into Glasmio-compatible [SonifyHeaderGroupSpec] buckets.
     * Actions sharing a group key and hosting mode fuse into one shared liquid-glass capsule.
     */
    fun groups(): List<SonifyHeaderGroupSpec> {
        val ordered = actions()
        if (ordered.isEmpty()) return emptyList()
        data class BucketKey(val rawKey: Any, val glassHosted: Boolean)
        val buckets = linkedMapOf<BucketKey, MutableList<SonifyHeaderActionSpec>>()
        ordered.forEach { action ->
            val rawKey = action.groupKey ?: defaultGroupKey
            buckets.getOrPut(BucketKey(rawKey, action.glassHosted)) { mutableListOf() }.add(action)
        }
        val rawKeyCounts = buckets.keys.groupingBy { it.rawKey }.eachCount()
        return buckets.entries.map { (bucket, groupedActions) ->
            val resolvedKey: Any = if ((rawKeyCounts[bucket.rawKey] ?: 0) > 1) {
                Pair(bucket.rawKey, bucket.glassHosted)
            } else {
                bucket.rawKey
            }
            SonifyHeaderGroupSpec(
                key = resolvedKey,
                actions = groupedActions.distinctBy { it.key },
                style = groupedActions.first().groupStyle,
                glassHosted = bucket.glassHosted,
            )
        }
    }
}

internal val LocalSonifyHeaderActionCollector =
    staticCompositionLocalOf<SonifyHeaderActionCollector?> { null }

/**
 * Declares a page header control for the persistent [SonifyNavigationHeader].
 *
 * - Set [glassHosted] = `true` to host a pure foreground glyph/label inside Glasmio's shared
 *   `GlasmioToolbarActionHost` liquid-glass capsule (1:1 Glasmio 0.1.6 demo behavior: shared
 *   capsule width morph, `1.2 -> 1.0` shell appear/disappear counter-motion, `HeaderPulse`,
 *   unified press deformation, and whole-capsule menu anchor portal via [menuAnchor]).
 * - Keep [glassHosted] = `false` for self-styled controls (e.g. non-glass flat/frosted fallback
 *   mode or the colorful VIP profile avatar ring), which still receive Glasmio's exact group
 *   presence, pulse, kick, and padded animated blur transitions.
 */
@Composable
fun SonifyHeaderAction(
    actionKey: Any? = null,
    visualKey: Any,
    contentDescription: String? = null,
    groupKey: Any? = null,
    groupStyle: GlasmioToolbarActionStyle = GlasmioToolbarActionStyle.Merged,
    glassHosted: Boolean = false,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    menuAnchor: GlasmioMenuAnchorState? = null,
    overlay: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val collector = LocalSonifyHeaderActionCollector.current
    if (collector == null) {
        content()
        overlay?.invoke()
        return
    }
    val defaultKey = currentCompositeKeyHash
    val token = remember { Any() }
    val context = currentCompositionLocalContext
    val layoutDirection = LocalLayoutDirection.current
    // A new visual gets its own foreground. Retained outgoing specs keep the old pixels/content;
    // only the current visual keeps receiving callback and theme updates.
    val currentContent = remember(visualKey) { mutableStateOf(content) }
    SideEffect { currentContent.value = content }
    val currentOnClick = rememberUpdatedState(onClick)
    val currentOverlay = rememberUpdatedState(overlay)
    val hasOnClick = onClick != null
    val hasOverlay = overlay != null
    val stableOnClick: (() -> Unit)? = remember(hasOnClick) {
        if (hasOnClick) ({ currentOnClick.value?.invoke() }) else null
    }
    val stableOverlay: (@Composable () -> Unit)? = remember(hasOverlay) {
        if (hasOverlay) ({ currentOverlay.value?.invoke() }) else null
    }
    val action = remember(
        actionKey,
        defaultKey,
        visualKey,
        groupKey,
        groupStyle,
        glassHosted,
        stableOnClick,
        enabled,
        menuAnchor,
        stableOverlay,
        context,
        contentDescription,
    ) {
        SonifyHeaderActionSpec(
            key = actionKey ?: defaultKey,
            visualKey = visualKey,
            groupKey = groupKey,
            groupStyle = groupStyle,
            glassHosted = glassHosted,
            onClick = stableOnClick,
            enabled = enabled,
            menuAnchor = menuAnchor,
            overlay = stableOverlay,
            compositionContext = context,
            contentDescription = contentDescription,
        ) {
            CompositionLocalProvider(LocalSonifyHeaderActionCollector provides null) {
                currentContent.value()
            }
        }
    }
    SideEffect { collector.put(token, action) }
    DisposableEffect(collector, token) {
        onDispose { collector.remove(token) }
    }
    // Natural spacing makes conditional declarations retain their correct order. This row is
    // measured off screen by HeaderDeclarations and never draws or accepts a hit.
    Box(Modifier.size(54.dp).onGloballyPositioned {
        val x = it.positionInRoot().x
        collector.position(token, if (layoutDirection == LayoutDirection.Rtl) -x else x)
    })
}

private class HeaderMenuDismissal(var expanded: Boolean, var dismiss: () -> Unit)

/** Close the source page's menu even when an identical overflow control survives navigation. */
@Composable
internal fun DismissSonifyHeaderMenuOnOwnerChange(expanded: Boolean, onDismiss: () -> Unit) {
    val owner = LocalSonifyHeaderOwner.current
    val dismissal = remember(owner) { HeaderMenuDismissal(expanded, onDismiss) }
    SideEffect {
        dismissal.expanded = expanded
        dismissal.dismiss = onDismiss
    }
    DisposableEffect(dismissal) {
        onDispose { if (dismissal.expanded) dismissal.dismiss() }
    }
}

/**
 * Registers page-owned declarations with the persistent navigation header. Returns false in
 * previews/standalone windows so callers can render their original local toolbar instead.
 */
@Composable
fun RegisterSonifyHeader(
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    leadingInset: Dp = SonifyHeaderHorizontalPadding,
    trailingInset: Dp = SonifyHeaderHorizontalPadding,
    topPadding: Dp = 5.dp,
    colors: GlassColors? = null,
): Boolean {
    val host = LocalSonifyHeaderHost.current ?: return false
    val owner = LocalSonifyHeaderOwner.current ?: return false
    val token = remember(owner.hostId, owner.slotId, owner.entryId) { Any() }
    val leadingCollector = remember(owner.hostId, owner.slotId) {
        SonifyHeaderActionCollector(SonifyHeaderLeadingGroupKey)
    }
    val trailingCollector = remember(owner.hostId, owner.slotId) {
        SonifyHeaderActionCollector(SonifyHeaderTrailingGroupKey)
    }
    HeaderDeclarations(leadingCollector, leading)
    HeaderDeclarations(trailingCollector, trailing)
    val spec = SonifyHeaderSpec(
        leading = leadingCollector.groups(),
        trailing = trailingCollector.groups(),
        leadingInset = leadingInset,
        trailingInset = trailingInset,
        topPadding = topPadding,
        colors = colors,
    )
    val declarationsReady = leadingCollector.ready && trailingCollector.ready
    SideEffect {
        if (declarationsReady) host.register(owner, token, spec)
    }
    DisposableEffect(host, owner, token) {
        onDispose { host.unregister(owner, token) }
    }
    return true
}

@Composable
private fun HeaderDeclarations(
    collector: SonifyHeaderActionCollector,
    content: (@Composable RowScope.() -> Unit)?,
) {
    // The declaration children publish their actions from SideEffect. Wait through one frame
    // before publishing the enclosing page spec so navigation never observes a false empty group.
    LaunchedEffect(collector) {
        withFrameNanos { }
        collector.markReady()
    }
    Layout(
        modifier = Modifier.clearAndSetSemantics {}.drawWithContent {},
        content = {
            CompositionLocalProvider(LocalSonifyHeaderActionCollector provides collector) {
                Row { content?.invoke(this) }
            }
        },
    ) { measurables, _ ->
        val row = measurables.single().measure(Constraints())
        layout(0, 0) { row.place(0, 0) }
    }
}
