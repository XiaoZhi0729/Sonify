// Copyright 2025, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package yos.music.player.ui.widgets.dropdown

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import yos.music.player.ui.widgets.basic.resolveDropdownIntrinsicListWidth

// =====================================================================
// 工具函数
// =====================================================================

/**
 * 将对齐方向根据布局方向（LTR/RTL）进行解析。
 * 在RTL布局下，Start和End会互换，TopStart和TopEnd会互换，依此类推。
 */
private fun PopupPositionProvider.Align.resolve(layoutDirection: LayoutDirection): PopupPositionProvider.Align {
    if (layoutDirection == LayoutDirection.Ltr) return this
    return when (this) {
        PopupPositionProvider.Align.Start -> PopupPositionProvider.Align.End
        PopupPositionProvider.Align.End -> PopupPositionProvider.Align.Start
        PopupPositionProvider.Align.TopStart -> PopupPositionProvider.Align.TopEnd
        PopupPositionProvider.Align.TopEnd -> PopupPositionProvider.Align.TopStart
        PopupPositionProvider.Align.BottomStart -> PopupPositionProvider.Align.BottomEnd
        PopupPositionProvider.Align.BottomEnd -> PopupPositionProvider.Align.BottomStart
    }
}

/**
 * 安全创建TransformOrigin，处理NaN和负值情况。
 * 如果值无效则返回0，否则返回原始值。
 */
internal fun safeTransformOrigin(x: Float, y: Float): TransformOrigin {
    val safeX = if (x.isNaN() || x < 0f) 0f else x
    val safeY = if (y.isNaN() || y < 0f) 0f else y
    return TransformOrigin(safeX, safeY)
}

/**
 * 从 [PopupPositionResult] 和实际偏移量推导 [PopupLayoutPosition] 和本地 [TransformOrigin]。
 * 在 composition 和 layout 阶段均可调用，保证方向和锚点始终一致。
 */
internal fun resolvePopupAnchors(
    positionResult: PopupPositionResult,
    calculatedOffset: IntOffset,
    popupContentSize: IntSize,
    parentBounds: IntRect,
    alignment: PopupPositionProvider.Align,
    layoutDirection: LayoutDirection,
): Pair<PopupLayoutPosition, TransformOrigin> {
    val isRightAligned = when (alignment.resolve(layoutDirection)) {
        PopupPositionProvider.Align.End,
        PopupPositionProvider.Align.TopEnd,
        PopupPositionProvider.Align.BottomEnd,
        -> true
        else -> false
    }
    val distLeft = abs(calculatedOffset.x - parentBounds.left)
    val distRight = abs((calculatedOffset.x + popupContentSize.width) - parentBounds.right)
    val rightAligned = if (popupContentSize.width > 0) distRight < distLeft else isRightAligned

    val layoutPos = PopupLayoutPosition(
        showBelow = positionResult.showBelow,
        showAbove = positionResult.showAbove,
        isRightAligned = rightAligned,
    )
    val origin = TransformOrigin(
        pivotFractionX = if (rightAligned) 1f else 0f,
        pivotFractionY = if (positionResult.showAbove) 1f else 0f,
    )
    return layoutPos to origin
}

// =====================================================================
// 常量 - 用于ListPopupColumn的测量策略
// =====================================================================

/** 计算宽度时考虑的最大子项数量 */
private const val MAX_ITEMS_FOR_WIDTH = 8

/** 计算高度时考虑的最大子项数量 */
private const val MAX_ITEMS_FOR_HEIGHT = 8

// =====================================================================
// ListPopupColumn - 弹窗内容列组件
// =====================================================================

/**
 * 弹窗内容列，自动将宽度对齐到最宽的子项。
 *
 * 功能说明：
 * - 自动计算宽度：取前8个子项的最大固有宽度，限制在200dp~288dp之间
 * - 支持垂直滚动
 * - 使用自定义MeasurePolicy进行精确的宽度控制
 */
@Composable
fun ListPopupColumn(
    onFitsOnScreen: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()

    val measurePolicy = remember {
        object : MeasurePolicy {
            override fun MeasureScope.measure(
                measurables: List<Measurable>,
                constraints: Constraints,
            ): MeasureResult {
                // 宽度范围：200dp ~ 288dp
                val minPx = 200.dp.roundToPx()
                val maxPx = 288.dp.roundToPx()
                val widthCount = min(MAX_ITEMS_FOR_WIDTH, measurables.size)
                var maxIntrinsic = 0
                for (i in 0 until widthCount) {
                    val w = measurables[i].maxIntrinsicWidth(constraints.maxHeight)
                    if (w > maxIntrinsic) maxIntrinsic = w
                }
                val parentMin = constraints.minWidth
                val parentMax = constraints.maxWidth
                val upper = maxOf(maxPx, parentMin).coerceAtMost(parentMax)
                val lower = maxOf(minPx, parentMin).coerceAtMost(upper)
                val listWidth = maxIntrinsic.coerceIn(lower, upper)

                // 使用计算出的宽度测量所有子项
                val childConstraints = constraints.copy(minWidth = listWidth, maxWidth = listWidth, minHeight = 0)

                val placeables = ArrayList<Placeable>(measurables.size)
                var listHeight = 0
                for (i in measurables.indices) {
                    val p = measurables[i].measure(childConstraints)
                    placeables.add(p)
                    listHeight += p.height
                }

                return layout(listWidth, listHeight) {
                    var currentY = 0
                    for (i in placeables.indices) {
                        val p = placeables[i]
                        p.placeRelative(0, currentY)
                        currentY += p.height
                    }
                }
            }

            override fun IntrinsicMeasureScope.minIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int,
            ): Int {
                val minPx = 200.dp.roundToPx()
                val maxPx = 288.dp.roundToPx()
                val widthCount = min(MAX_ITEMS_FOR_WIDTH, measurables.size)
                var maxIntrinsic = 0
                for (i in 0 until widthCount) {
                    val w = measurables[i].maxIntrinsicWidth(Int.MAX_VALUE)
                    if (w > maxIntrinsic) maxIntrinsic = w
                }
                val listWidth = resolveDropdownIntrinsicListWidth(
                    maxIntrinsicWidth = maxIntrinsic,
                    minPx = minPx,
                    maxPx = maxPx,
                    availableWidthPx = width,
                )

                val heightCount = min(MAX_ITEMS_FOR_HEIGHT, measurables.size)
                var height = 0
                for (i in 0 until heightCount) {
                    height += measurables[i].minIntrinsicHeight(listWidth)
                }
                return height
            }
        }
    }

    Layout(
        content = content,
        modifier = Modifier
            .focusGroup()
            .height(IntrinsicSize.Min)
            .verticalScroll(state = scrollState),
        measurePolicy = measurePolicy,
    )

    // 上报是否需要滚动。用 snapshotFlow 而非 onSizeChanged：maxValue 还会在
    // 「内容没变、只是被 maxHeight 压缩」时变化，那次 onSizeChanged 不触发。
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.maxValue <= 1 }
            .collect { onFitsOnScreen(it) }
    }
}

// =====================================================================
// PopupPositionProvider - 弹窗位置提供者接口
// =====================================================================

/**
 * 弹窗位置计算结果，包含偏移量和展开方向。
 */
@Immutable
data class PopupPositionResult(
    val offset: IntOffset,
    val showBelow: Boolean,
    val showAbove: Boolean,
)

@Stable
interface PopupPositionProvider {
    fun calculatePosition(
        anchorBounds: IntRect,
        windowBounds: IntRect,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
        popupMargin: IntRect,
        alignment: Align,
    ): PopupPositionResult

    fun getMargins(): PaddingValues

    enum class Align {
        Start,
        End,
        TopStart,
        TopEnd,
        BottomStart,
        BottomEnd,
    }
}

// =====================================================================
// ListPopupDefaults - 弹窗默认配置
// =====================================================================

object ListPopupDefaults {
    val FractionEnterAnimationSpec = spring(dampingRatio = 0.78f, stiffness = 232f, visibilityThreshold = 0.0001f)
    val FractionExitAnimationSpec = spring(dampingRatio = 0.78f, stiffness = 400f, visibilityThreshold = 0.0001f)
    val FractionAnimationSpec = FractionEnterAnimationSpec
    val AlphaEnterAnimationSpec = tween<Float>(durationMillis = 120)
    val AlphaExitAnimationSpec = tween<Float>(durationMillis = 320)
    val DimEnterAnimationSpec = tween<Float>(durationMillis = 200, easing = SinOutEasing)
    val DimExitAnimationSpec = tween<Float>(durationMillis = 300, easing = SinOutEasing)
    val ResetAnimationSpec = spring(dampingRatio = 0.82f, stiffness = 362.5f, visibilityThreshold = 0.0001f)

    val MinWidth = 200.dp
    val MinPopupHeight = 50.dp

    val DropdownAnchorOffsetX = 27.34.dp
    val DropdownAnchorOffsetY = 31.33.dp

    @Composable
    fun dropdownPositionProvider(
        verticalMargin: Dp = 0.dp,
        horizontalMargin: Dp = 0.dp,
        anchorOffsetX: Dp = DropdownAnchorOffsetX,
        anchorOffsetY: Dp = DropdownAnchorOffsetY,
    ): PopupPositionProvider {
        val density = LocalDensity.current
        val offsetXDelta = with(density) { anchorOffsetX.roundToPx() }
        val offsetYDelta = with(density) { anchorOffsetY.roundToPx() }

        return remember(verticalMargin, horizontalMargin, offsetXDelta, offsetYDelta) {
            object : PopupPositionProvider {
                private val margins = PaddingValues(horizontal = horizontalMargin, vertical = verticalMargin)

                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowBounds: IntRect,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                    popupMargin: IntRect,
                    alignment: PopupPositionProvider.Align,
                ): PopupPositionResult {
                    val offsetX = if (alignment.resolve(layoutDirection) == PopupPositionProvider.Align.End) {
                        anchorBounds.right - popupContentSize.width - popupMargin.right + offsetXDelta
                    } else {
                        anchorBounds.left + popupMargin.left + offsetXDelta
                    }

                    val spaceBelow = windowBounds.bottom - anchorBounds.bottom
                    val spaceAbove = anchorBounds.top - windowBounds.top
                    val offsetY: Int
                    val showBelow: Boolean
                    val showAbove: Boolean
                    if (spaceBelow > popupContentSize.height) {
                        offsetY = anchorBounds.top - offsetYDelta
                        showBelow = true
                        showAbove = false
                    } else if (spaceAbove > popupContentSize.height) {
                        offsetY = anchorBounds.bottom - popupContentSize.height + offsetYDelta
                        showBelow = false
                        showAbove = true
                    } else {
                        offsetY = anchorBounds.top + anchorBounds.height / 2 - popupContentSize.height / 2
                        showBelow = false
                        showAbove = false
                    }

                    val clampedOffset = IntOffset(
                        x = offsetX.coerceIn(
                            windowBounds.left,
                            (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(windowBounds.left),
                        ),
                        y = offsetY.coerceIn(
                            (windowBounds.top + popupMargin.top).coerceAtMost(windowBounds.bottom - popupContentSize.height - popupMargin.bottom),
                            windowBounds.bottom - popupContentSize.height - popupMargin.bottom,
                        ),
                    )
                    return PopupPositionResult(clampedOffset, showBelow, showAbove)
                }

                override fun getMargins(): PaddingValues = margins
            }
        }
    }

    val ContextMenuPositionProvider = object : PopupPositionProvider {
        override fun calculatePosition(
            anchorBounds: IntRect,
            windowBounds: IntRect,
            layoutDirection: LayoutDirection,
            popupContentSize: IntSize,
            popupMargin: IntRect,
            alignment: PopupPositionProvider.Align,
        ): PopupPositionResult {
            val offsetX: Int
            val offsetY: Int
            val showBelow: Boolean
            val showAbove: Boolean
            when (alignment.resolve(layoutDirection)) {
                PopupPositionProvider.Align.TopStart -> {
                    offsetX = anchorBounds.left + popupMargin.left
                    offsetY = anchorBounds.bottom + popupMargin.top
                    showBelow = true
                    showAbove = false
                }
                PopupPositionProvider.Align.TopEnd -> {
                    offsetX = anchorBounds.right - popupContentSize.width - popupMargin.right
                    offsetY = anchorBounds.bottom + popupMargin.top
                    showBelow = true
                    showAbove = false
                }
                PopupPositionProvider.Align.BottomStart -> {
                    offsetX = anchorBounds.left + popupMargin.left
                    offsetY = anchorBounds.top - popupContentSize.height - popupMargin.bottom
                    showBelow = false
                    showAbove = true
                }
                PopupPositionProvider.Align.BottomEnd -> {
                    offsetX = anchorBounds.right - popupContentSize.width - popupMargin.right
                    offsetY = anchorBounds.top - popupContentSize.height - popupMargin.bottom
                    showBelow = false
                    showAbove = true
                }
                else -> {
                    offsetX = if (alignment.resolve(layoutDirection) == PopupPositionProvider.Align.End) {
                        anchorBounds.right - popupContentSize.width - popupMargin.right
                    } else {
                        anchorBounds.left + popupMargin.left
                    }
                    val spaceBelow = windowBounds.bottom - anchorBounds.bottom
                    val spaceAbove = anchorBounds.top - windowBounds.top
                    if (spaceBelow > popupContentSize.height) {
                        offsetY = anchorBounds.bottom + popupMargin.bottom
                        showBelow = true
                        showAbove = false
                    } else if (spaceAbove > popupContentSize.height) {
                        offsetY = anchorBounds.top - popupContentSize.height - popupMargin.top
                        showBelow = false
                        showAbove = true
                    } else {
                        offsetY = anchorBounds.top + anchorBounds.height / 2 - popupContentSize.height / 2
                        showBelow = false
                        showAbove = false
                    }
                }
            }
            val clampedOffset = IntOffset(
                x = offsetX.coerceIn(
                    windowBounds.left,
                    (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(windowBounds.left),
                ),
                y = offsetY.coerceIn(
                    (windowBounds.top + popupMargin.top).coerceAtMost(windowBounds.bottom - popupContentSize.height - popupMargin.bottom),
                    windowBounds.bottom - popupContentSize.height - popupMargin.bottom,
                ),
            )
            return PopupPositionResult(clampedOffset, showBelow, showAbove)
        }

        override fun getMargins(): PaddingValues = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
    }
}

// =====================================================================
// 布局位置描述
// =====================================================================

@Immutable
data class PopupLayoutPosition(
    val showBelow: Boolean,
    val showAbove: Boolean,
    val isRightAligned: Boolean,
)
