package yos.music.player.ui.widgets.basic

import android.content.ClipData
import android.content.ClipboardManager
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import kotlinx.coroutines.delay
import yos.music.player.R
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.ui.widgets.mochi.LocalMochiToast
import yos.music.player.ui.widgets.mochi.MochiToastState

internal enum class SongNameField(@param:StringRes val actionLabel: Int, val placeholder: String) {
    Title(R.string.nowplaying_copy_title, defaultTitle),
    Artist(R.string.nowplaying_copy_artist, defaultArtistsName),
}

internal data class SongNameCopyRequest(
    val owner: Any,
    val text: String,
    val label: String,
    val bounds: Rect,
    val backdrop: Backdrop?,
    val toast: MochiToastState?,
)

internal class SongNameCopyState {
    var active by mutableStateOf<SongNameCopyRequest?>(null)
        private set
    var displayed by mutableStateOf<SongNameCopyRequest?>(null)
        private set

    fun open(request: SongNameCopyRequest) {
        displayed = request
        active = request
    }

    fun dismiss(owner: Any) {
        if (active?.owner === owner) active = null
    }

    fun clearDismissed(request: SongNameCopyRequest) {
        if (active == null && displayed === request) displayed = null
    }
}

private val LocalSongNameCopyState = staticCompositionLocalOf<SongNameCopyState?> { null }

@Composable
internal fun SongNameCopyPopoverHost(content: @Composable () -> Unit) {
    val state = remember { SongNameCopyState() }
    CompositionLocalProvider(LocalSongNameCopyState provides state) {
        Box(propagateMinConstraints = true) {
            content()
            SongNameCopyPopover(state)
        }
    }
}

@Composable
private fun SongNameCopyPopover(state: SongNameCopyState) {
    val request = state.displayed ?: return
    val visible = state.active === request
    LaunchedEffect(request, visible) {
        if (!visible) {
            // Retain the text and glass source until the popover's exit spring finishes.
            delay(600)
            state.clearDismissed(request)
        }
    }

    val context = LocalContext.current
    val copyLabel = stringResource(R.string.nowplaying_copy_action)
    val copied = stringResource(R.string.tip_copied)
    val colors = LocalGlassColors.current
    val appearance = LocalGlassAppearance.current
    val backdrop = request.backdrop ?: rememberCanvasBackdrop(MaterialTheme.colorScheme.background)
    CompositionLocalProvider(
        LocalGlassAppearance provides appearance.copy(adaptiveColorScheme = true),
        // Glasmio adapts its semantic ink colors when the sampled backdrop changes brightness.
        LocalGlassColors provides defaultGlassColors(colors.isDark, colors.accent),
    ) {
        GlasmioPopover(
            visible = visible,
            onDismissRequest = { state.dismiss(request.owner) },
            preferBelowAnchor = true,
            adaptToSheet = false,
            title = request.label,
            backdrop = backdrop,
            anchorBoundsInWindow = request.bounds,
            anchor = {},
        ) {
            val ink = LocalContentColor.current
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = request.text,
                    color = ink,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                VerticalDivider(modifier = Modifier.height(14.dp), color = ink.copy(alpha = 0.38f))
                Text(
                    text = copyLabel,
                    color = ink,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(
                        enabled = visible,
                        role = Role.Button,
                        onClickLabel = request.label,
                    ) copy@{
                        if (state.active !== request) return@copy
                        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@copy
                        clipboard.setPrimaryClip(ClipData.newPlainText(request.label, request.text))
                        state.dismiss(request.owner)
                        request.toast?.show(title = copied)
                    },
                )
            }
        }
    }
}

@Composable
internal fun rememberSongNameCopyTrigger(
    text: String?,
    field: SongNameField,
    enabled: Boolean = true,
    sourceKey: Any? = null,
): SongNameCopyTrigger? {
    val state = LocalSongNameCopyState.current ?: return null
    if (!enabled || text.isNullOrBlank() || text == field.placeholder) return null
    val label = stringResource(field.actionLabel)
    val backdrop = LocalTitlePageGlasmioBackdrop.current
    val haptics = LocalHapticFeedback.current
    val toast = LocalMochiToast.current
    val trigger = remember(state, text, label, backdrop, haptics, toast, sourceKey) {
        SongNameCopyTrigger(state, text, label, backdrop, haptics, toast)
    }
    DisposableEffect(trigger) {
        onDispose(trigger::dismiss)
    }
    return trigger
}

@Composable
internal fun Modifier.copySongName(
    text: String?,
    field: SongNameField,
    onTap: () -> Unit,
    enabled: Boolean = true,
    sourceKey: Any? = null,
): Modifier {
    val trigger = rememberSongNameCopyTrigger(text, field, enabled, sourceKey) ?: return this
    val tap by rememberUpdatedState(onTap)
    return this.then(trigger.anchorModifier).pointerInput(trigger) {
        detectTapGestures(onTap = { tap() }, onLongPress = { trigger.open() })
    }
}

internal class SongNameCopyTrigger(
    private val state: SongNameCopyState,
    private val text: String,
    private val label: String,
    private val backdrop: Backdrop?,
    private val haptics: HapticFeedback,
    private val toast: MochiToastState?,
) {
    private val owner = Any()
    private var coordinates: LayoutCoordinates? = null
    private var viewport: LayoutCoordinates? = null

    val viewportModifier = Modifier.onGloballyPositioned { viewport = it }
    val anchorModifier = Modifier
        .onGloballyPositioned { coordinates = it }
        .semantics(mergeDescendants = true) { onLongClick(label, ::open) }

    fun open(): Boolean {
        val textBounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: return false
        val viewportBounds = viewport?.takeIf { it.isAttached }?.boundsInWindow()
        val bounds = viewportBounds?.intersect(textBounds) ?: textBounds
        if (bounds.isEmpty) return false
        state.open(SongNameCopyRequest(owner, text, label, bounds, backdrop, toast))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        return true
    }

    fun dismiss() = state.dismiss(owner)
}
