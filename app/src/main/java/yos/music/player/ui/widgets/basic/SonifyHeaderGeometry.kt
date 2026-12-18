package yos.music.player.ui.widgets.basic

import androidx.compose.ui.unit.Dp

internal fun headerMotionProgress(progress: Float, tracking: Boolean): Float =
    if (tracking) progress.coerceIn(0f, 1f) else 1f

internal fun interpolateHeaderTopPadding(from: Dp, to: Dp, progress: Float): Dp =
    from + (to - from) * progress.coerceIn(0f, 1f)
