package yos.music.player.ui.widgets.basic

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Standard horizontal page inset matching Glasmio's `IosPageHorizontalPadding`. */
internal val SonifyHeaderHorizontalPadding: Dp = 16.dp

/** Gap between actions inside a header group and between adjacent groups (1:1 Glasmio 0.1.6). */
internal val SonifyHeaderActionGap: Dp = 8.dp

/** Standard circular/capsule control height in the header toolbar (1:1 Glasmio 0.1.6). */
internal val SonifyHeaderControlHeight: Dp = 44.dp

internal fun headerMotionProgress(progress: Float, tracking: Boolean): Float =
    if (tracking) progress.coerceIn(0f, 1f) else 1f

internal fun interpolateHeaderTopPadding(from: Dp, to: Dp, progress: Float): Dp =
    from + (to - from) * progress.coerceIn(0f, 1f)
