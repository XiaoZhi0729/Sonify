package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.floor
import kotlin.math.max

/**
 * 在平板分栏宿主页内直接读取稳定目标窗格宽度（跳过 `BoxWithConstraints` 子组合，
 * 避免侧栏 120Hz 形变期逐帧触发 `SubcomposeLayout` 重组与卡片/文本重排）；
 * 手机端或未就绪时回退 `BoxWithConstraints` 保持原有行为 100% 一致。
 */
@Composable
internal fun AdaptiveWidthContainer(
    modifier: Modifier = Modifier,
    content: @Composable (containerWidth: Dp) -> Unit,
) {
    val stableWidth = LocalSonifyStablePaneWidthDp.current
    if (stableWidth.isSpecified) {
        Box(modifier) {
            content(stableWidth)
        }
    } else {
        BoxWithConstraints(modifier) {
            content(maxWidth)
        }
    }
}

/** The smallest square cover size used by discovery card rails. */
val DiscoveryMinImageSize = 150.dp

/**
 * 独立封面网格允许卡片比首页横排更紧凑：包含 40dp 水平边距与 15dp 列间距时，
 * 页宽达到 295dp 仍保持双列；更窄的极端显示缩放窗口才退回单列。
 */
val DiscoveryGridMinItemSize = 120.dp

/**
 * Calculates a card size for a horizontal rail without allowing the cover to
 * become smaller than [minImageSize]. The available width is divided into the
 * largest possible number of cards, then the remaining space is shared evenly.
 */
data class AdaptiveImageLayout(
    val itemCount: Int,
    val itemSize: Dp,
    val pageSize: Dp
)

fun calculateAdaptiveImageLayout(
    containerWidth: Dp,
    startPadding: Dp = 0.dp,
    endPadding: Dp = 0.dp,
    minImageSize: Dp = DiscoveryMinImageSize,
    spacing: Dp = 10.dp
): AdaptiveImageLayout {
    val safeMinImageSize = minImageSize.coerceAtLeast(1.dp)
    val safeSpacing = spacing.coerceAtLeast(0.dp)
    val availableWidth = (containerWidth - startPadding - endPadding).coerceAtLeast(0.dp)
    val itemCount = max(
        1,
        floor((availableWidth.value + safeSpacing.value) / (safeMinImageSize.value + safeSpacing.value))
            .toInt()
    )
    val itemSize = if (itemCount == 1) {
        safeMinImageSize
    } else {
        ((availableWidth.value - (itemCount - 1) * safeSpacing.value) / itemCount)
            .coerceAtLeast(safeMinImageSize.value)
            .dp
    }
    return AdaptiveImageLayout(
        itemCount = itemCount,
        itemSize = itemSize,
        pageSize = itemSize + safeSpacing
    )
}
