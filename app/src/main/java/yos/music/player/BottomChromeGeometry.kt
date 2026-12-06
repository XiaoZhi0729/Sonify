package yos.music.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** Device class stays stable when a phone rotates into a wide window. */
internal fun supportsCompactBottomChrome(smallestScreenWidthDp: Int): Boolean =
    smallestScreenWidthDp < 600

internal fun bottomChromeCompactHeight(expanded: Dp, phone: Boolean, landscape: Boolean): Dp =
    if (phone && landscape) minOf(expanded, 50.dp) else expanded

/** Collapsed player bounds, independent of the player's own opening progress. */
internal fun bottomChromeMiniRect(
    width: Float,
    height: Float,
    expandedNavigationWidth: Float,
    expandedNavigationHeight: Float,
    navigationInset: Float,
    miniHeight: Float,
    split: Boolean,
    gap: Float,
    compactGap: Float,
    progress: Float,
    compactHeight: Float = miniHeight,
    splitBarFraction: Float = 0.30f,
    bottomBarVisibility: Float = 1f,
): Rect {
    val w = width.coerceAtLeast(0f)
    val h = height.coerceAtLeast(0f)
    val p = progress.coerceIn(0f, 1f)
    val navVis = bottomBarVisibility.coerceIn(0f, 1f)
    val regionInset = w * .035f
    val compactInset = (regionInset + compactHeight + compactGap)
        .coerceAtMost((w - 1f).coerceAtLeast(0f) / 2f)
    val expandedLeft = if (split) regionInset else if (expandedNavigationWidth <= 0f) 0f else
        ((w - expandedNavigationWidth) / 2f).coerceAtLeast(0f)
    val expandedRight = if (split) {
        regionInset + (w * .93f * splitBarFraction + gap * 3f) * navVis
    } else expandedLeft
    val left = lerp(expandedLeft, compactInset, p)
    val right = (w - lerp(expandedRight, compactInset, p)).coerceAtLeast(left)
    val expandedBottom = h - navigationInset - if (split) 0f else (expandedNavigationHeight + gap) * navVis
    val bottom = lerp(expandedBottom, h - navigationInset, p)
    return Rect(left, bottom - lerp(miniHeight, compactHeight, p), right, bottom)
}
