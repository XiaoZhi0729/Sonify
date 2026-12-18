package yos.music.player.ui.pages

internal data class PlayerBottomDockGeometry(
    val firstCenter: Float,
    val centerSpacing: Float,
    val outputMaxWidth: Float,
)

/**
 * Centers the auxiliary controls without stretching their spacing on a wide player.
 * All lengths use the caller's unit; the output control occupies the penultimate slot.
 * Its label may grow only into space left clear by adjacent visual button boxes.
 */
internal fun playerBottomDockGeometry(
    width: Float,
    itemCount: Int,
    itemSize: Float,
    preferredCenterSpacing: Float,
    outputPreferredMaxWidth: Float,
    minimumGap: Float,
): PlayerBottomDockGeometry {
    if (itemCount <= 0) return PlayerBottomDockGeometry(0f, 0f, 0f)

    val availableWidth = width.nonNegativeFinite()
    val outputWidthLimit = minOf(availableWidth, outputPreferredMaxWidth.nonNegativeFinite())
    if (itemCount == 1) {
        return PlayerBottomDockGeometry(availableWidth / 2f, 0f, outputWidthLimit)
    }

    val visualItemSize = itemSize.nonNegativeFinite().coerceAtMost(availableWidth)
    val spacing = minOf(
        preferredCenterSpacing.nonNegativeFinite(),
        (availableWidth - visualItemSize) / (itemCount - 1),
    )
    val firstCenter = (availableWidth - spacing * (itemCount - 1)) / 2f
    val outputCenter = firstCenter + spacing * (itemCount - 2)
    val spaceToEdge = minOf(outputCenter, availableWidth - outputCenter).coerceAtLeast(0f)
    val spaceToNeighbor = (
        spacing - visualItemSize / 2f - minimumGap.nonNegativeFinite()
    ).coerceAtLeast(0f)

    return PlayerBottomDockGeometry(
        firstCenter = firstCenter,
        centerSpacing = spacing,
        outputMaxWidth = minOf(outputWidthLimit, 2f * spaceToEdge, 2f * spaceToNeighbor),
    )
}

private fun Float.nonNegativeFinite(): Float = takeIf { it.isFinite() && it > 0f } ?: 0f
