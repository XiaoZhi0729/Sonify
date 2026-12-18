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
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.runtime.withFrameNanos

/** A page composes its existing toolbar declarations; the navigation overlay owns their visuals. */
@Stable
internal class SonifyHeaderActionCollector {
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
}

internal val LocalSonifyHeaderActionCollector =
    staticCompositionLocalOf<SonifyHeaderActionCollector?> { null }

/**
 * Declares an existing native control without replacing its Glasmio rendering or gestures.
 * Use a stable [actionKey] for the same operation, and [visualKey] for a changing icon/avatar.
 */
@Composable
fun SonifyHeaderAction(
    actionKey: Any? = null,
    visualKey: Any,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val collector = LocalSonifyHeaderActionCollector.current
    if (collector == null) {
        content()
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
    val action = remember(actionKey, defaultKey, visualKey, context, contentDescription) {
        SonifyHeaderActionSpec(
            key = actionKey ?: defaultKey,
            visualKey = visualKey,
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
    leadingInset: Dp = 16.dp,
    trailingInset: Dp = 6.dp,
    topPadding: Dp = 5.dp,
): Boolean {
    val host = LocalSonifyHeaderHost.current ?: return false
    val owner = LocalSonifyHeaderOwner.current ?: return false
    val token = remember(owner.hostId, owner.slotId, owner.entryId) { Any() }
    val leadingCollector = remember(owner.hostId, owner.slotId) { SonifyHeaderActionCollector() }
    val trailingCollector = remember(owner.hostId, owner.slotId) { SonifyHeaderActionCollector() }
    HeaderDeclarations(leadingCollector, leading)
    HeaderDeclarations(trailingCollector, trailing)
    val spec = SonifyHeaderSpec(
        leadingCollector.actions(), trailingCollector.actions(), leadingInset, trailingInset, topPadding,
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
