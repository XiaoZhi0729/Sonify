package yos.music.player.ui.widgets.dropdown

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

internal fun cascadingSubmenuFrame(
    source: Rect,
    target: Rect,
    anchorPivot: Offset,
    openingPivot: Float,
    geometry: Float,
): Rect {
    val widthChange = target.width - source.width
    val heightChange = target.height - source.height
    val movingPivot = openingPivot.coerceIn(0f, 1f) * geometry
    val left = source.left + (target.left - source.left) * geometry -
        widthChange * (anchorPivot.x - 0.5f) * movingPivot
    val top = source.top + (target.top - source.top) * geometry -
        heightChange * anchorPivot.y * movingPivot
    return Rect(
        Offset(left, top),
        Size(
            (source.width + widthChange * geometry).coerceAtLeast(1f),
            (source.height + heightChange * geometry).coerceAtLeast(1f),
        ),
    )
}
