package yos.music.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** Device class stays stable when a phone rotates into a wide window. */
internal fun supportsCompactBottomChrome(smallestScreenWidthDp: Int): Boolean =
    smallestScreenWidthDp < 600

internal fun isTabletNavigationMode(smallestScreenWidthDp: Int): Boolean =
    !supportsCompactBottomChrome(smallestScreenWidthDp)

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
    compactEdgeInset: Float = 0f,
    contentStartInset: Float = 0f,
    miniMaxWidth: Float = Float.POSITIVE_INFINITY,
): Rect {
    val w = width.coerceAtLeast(0f)
    val h = height.coerceAtLeast(0f)
    val p = progress.coerceIn(0f, 1f)
    val navVis = bottomBarVisibility.coerceIn(0f, 1f)
    val paneLeft = contentStartInset.coerceIn(0f, (w - 1f).coerceAtLeast(0f))
    val paneWidth = (w - paneLeft).coerceAtLeast(0f)
    val regionInset = paneWidth * .035f
    val edgeInset = compactEdgeInset.coerceAtLeast(0f)
    val compactInset = (regionInset + edgeInset + compactHeight + compactGap)
        .coerceAtMost((paneWidth - 1f).coerceAtLeast(0f) / 2f)
    val expandedLeft: Float
    val expandedRight: Float
    when {
        split -> {
            expandedLeft = paneLeft + regionInset
            val splitRightInset = regionInset + (paneWidth * .93f * splitBarFraction + gap * 3f) * navVis
            expandedRight = (w - splitRightInset).coerceAtLeast(expandedLeft)
        }
        expandedNavigationWidth > 0f -> {
            val targetWidth = minOf(expandedNavigationWidth, miniMaxWidth, paneWidth)
            expandedLeft = paneLeft + ((paneWidth - targetWidth) / 2f).coerceAtLeast(0f)
            expandedRight = (expandedLeft + targetWidth).coerceAtMost(w)
        }
        miniMaxWidth.isFinite() || paneLeft > 0f -> {
            val targetWidth = minOf(paneWidth * .93f, miniMaxWidth)
            expandedLeft = paneLeft + ((paneWidth - targetWidth) / 2f).coerceAtLeast(0f)
            expandedRight = (expandedLeft + targetWidth).coerceAtMost(w)
        }
        else -> {
            expandedLeft = paneLeft
            expandedRight = w
        }
    }
    val compactLeft = paneLeft + compactInset
    val compactRight = (w - compactInset).coerceAtLeast(compactLeft)
    val left = lerp(expandedLeft, compactLeft, p)
    val right = lerp(expandedRight, compactRight, p).coerceAtLeast(left)
    val expandedBottom = h - navigationInset - if (split) 0f else (expandedNavigationHeight + gap) * navVis
    val compactBottom = h - navigationInset - edgeInset
    val bottom = lerp(expandedBottom, compactBottom, p)
    return Rect(left, bottom - lerp(miniHeight, compactHeight, p), right, bottom)
}

/**
 * 计算打开迷你播放器时底栏的总下沉行程（px）。
 *
 * 与 MeiloX 对齐：在底栏自身含手势栏占位高度之上额外增加 [extraClearancePx]（默认 16dp，
 * 对应 MeiloX 的 2 * NavigationBarBottomMargin），使底栏与外投影在播放器完全铺满前提前沉出视口。
 */
internal fun bottomBarPlayerSinkTravelPx(
    barHeightPx: Float,
    extraClearancePx: Float,
): Float = barHeightPx.coerceAtLeast(0f) + extraClearancePx.coerceAtLeast(0f)

/** 按播放器展开进度 [progress] 计算当前底栏垂直下沉偏移（px）。 */
internal fun bottomBarPlayerSinkOffsetPx(
    progress: Float,
    barHeightPx: Float,
    extraClearancePx: Float,
): Float = bottomBarPlayerSinkTravelPx(barHeightPx, extraClearancePx) * progress.coerceIn(0f, 1f)

/**
 * 判断正在下沉的底栏是否仍需提交到布局/绘制树。
 *
 * 当播放器已全屏遮挡（[occluded]）或底栏已滑出屏幕底部超过 [detachClearancePx]（默认 2dp）时，
 * 返回 false 跳过 `placeable.place`，立即将底栏及其玻璃 backdrop 节点从 HWUI `prepareTree` 摘除。
 */
internal fun shouldPlaceSinkingBottomBar(
    slidePx: Int,
    barHeightPx: Int,
    detachClearancePx: Int,
    occluded: Boolean,
): Boolean {
    if (occluded) return false
    if (barHeightPx <= 0) return true
    return slidePx < barHeightPx + detachClearancePx.coerceAtLeast(0)
}

/** 底部渐隐遮罩随播放器展开同步淡出系数，与顶栏 `SonifyNavigationHeader` 保持一致。 */
internal fun bottomScrimPlayerAlpha(progress: Float): Float =
    (1f - progress.coerceIn(0f, 1f)).coerceIn(0f, 1f)
