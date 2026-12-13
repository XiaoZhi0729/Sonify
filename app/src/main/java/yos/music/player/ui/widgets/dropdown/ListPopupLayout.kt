// Copyright 2025, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package yos.music.player.ui.widgets.dropdown

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// 进场：fraction spring 0.77/220，锚点迁移 spring 0.77/420（比尺寸更快到 1）
private val FractionEnterAnimSpec = spring<Float>(dampingRatio = 0.77f, stiffness = 220f, visibilityThreshold = 0.0001f)
// 退场：fraction spring 0.85/650，锚点迁移 tween(340, CubicBezierEasing(0,0,0,1))
private val FractionExitAnimSpec = spring<Float>(dampingRatio = 0.85f, stiffness = 650f, visibilityThreshold = 0.0001f)
private val OriginEnterAnimSpec = spring<Float>(dampingRatio = 0.77f, stiffness = 420f, visibilityThreshold = 0.0001f)
private val OriginExitAnimSpec = tween<Float>(340, easing = CubicBezierEasing(0.0f, 0.0f, 0.0f, 1.0f))
// 预测性返回取消后回到展开态
private val BackCancelAnimSpec = tween<Float>(150)
private val DimEnterAnimSpec = tween<Float>(durationMillis = 200, easing = SinOutEasing)
private val DimExitAnimSpec = tween<Float>(durationMillis = 300, easing = SinOutEasing)
private val LocalMinPopupHeight = 50.dp

/**
 * 弹窗玻璃盒为容纳 spring 过冲而额外撑出的余量（与 ListPopupContent 的 overshootRoom 一致）。
 * placeable 会因此每边比真实面板大一份，定位时需扣掉。
 */
private val PopupOvershootRoom = 14.dp

/** 弹窗外层为阴影预留的留白（与 ListPopupContent 的 shadowPadding 一致） */
private val PopupShadowPadding = 24.dp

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
 * 下拉弹窗相对锚点的补偿量。
 *
 * **必须是 [Dp]，不能写死 px**：px 是设备相关的，同一个数值在 3x 机型上等于 8dp，
 * 在 4x 机型上只有 6dp（差 2dp），在 2.75x 上是 8.7dp —— 换机就错位。
 * 下面两个值就是原先 `24`/`18` px 在 3x 机型上的等效 dp，视觉不变。
 */
private val LiquidDropdownAnchorOffsetX = 7.dp
private val LiquidDropdownAnchorOffsetY = 5.dp

/**
 * 自定义下拉定位提供者（带偏移量）。
 *
 * 偏移量以 [Dp] 声明、在组合期按当前 [LocalDensity] 换算成 px，
 * 因此在任何 density / fontScale 下都与设计值一致。
 *
 * @param anchorOffsetX 水平补偿（弹窗右缘向右让出的量）
 * @param anchorOffsetY 竖直补偿（弹窗上缘相对锚点上缘的让出量）
 */
@Composable
fun liquidDropdownPositionProvider(
    anchorOffsetX: Dp = LiquidDropdownAnchorOffsetX,
    anchorOffsetY: Dp = LiquidDropdownAnchorOffsetY,
): PopupPositionProvider {
    val density = LocalDensity.current
    val offsetXDelta = with(density) { anchorOffsetX.roundToPx() }
    val offsetYDelta = with(density) { anchorOffsetY.roundToPx() }

    return remember(offsetXDelta, offsetYDelta) {
        object : PopupPositionProvider {
            private val margins = PaddingValues(horizontal = 0.dp, vertical = 0.dp)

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

/**
 * 弹窗布局的核心逻辑。
 *
 * @param show 是否显示弹窗
 * @param popupHost 弹窗容器
 * @param popupModifier 弹窗修饰符
 * @param popupPositionProvider 弹窗位置提供者
 * @param alignment 弹窗对齐方式
 * @param enableWindowDim 是否启用背景变暗
 * @param onDismissRequest 关闭弹窗的回调
 * @param onDismissFinished 关闭动画完成后的回调
 * @param maxHeight 弹窗最大高度
 * @param minWidth 弹窗最小宽度
 * @param content 弹窗内容
 */
@Composable
fun ListPopupLayout(
    show: Boolean,
    popupHost: @Composable (visible: Boolean, content: @Composable () -> Unit) -> Unit,
    popupModifier: Modifier = Modifier,
    popupPositionProvider: PopupPositionProvider = liquidDropdownPositionProvider(),
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.Start,
    enableWindowDim: Boolean = true,
    onDismissRequest: (() -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    maxHeight: Dp? = null,
    minWidth: Dp = ListPopupDefaults.MinWidth,
    liquidGlassBackdrop: LegacyBackdrop? = null,
    glasmioBackdrop: GlasmioBackdrop? = null,
    onFractionProgress: ((Float) -> Unit)? = null,
    collapseSize: IntSize? = null,
    collapseExtra: DpSize = DpSize.Zero,
    collapseContent: (@Composable () -> Unit)? = null,
    dragSelectState: DropdownPanelDragSelectState? = null,
    recedeFraction: (() -> Float)? = null,
    bottomInset: Dp = 0.dp,
    surfaceAlpha: Float? = null,
    zIndex: Float = 0f,
    forceWindowHost: Boolean = false,
    sourcePortal: io.github.neoruaa.glasmio.glass.ToolbarMenuPortal? = null,
    content: @Composable () -> Unit,
) {
    var parentBounds by remember { mutableStateOf(IntRect.Zero) }

    Spacer(
        modifier = Modifier
            .onGloballyPositioned { childCoordinates ->
                childCoordinates.parentLayoutCoordinates?.let { parentLayoutCoordinates ->
                    val positionInWindow = parentLayoutCoordinates.positionInWindow()
                    parentBounds = IntRect(
                        left = positionInWindow.x.toInt(),
                        top = positionInWindow.y.toInt(),
                        right = positionInWindow.x.toInt() + parentLayoutCoordinates.size.width,
                        bottom = positionInWindow.y.toInt() + parentLayoutCoordinates.size.height,
                    )
                }
            },
    )

    if (parentBounds == IntRect.Zero) return

    SonifyLiquidMorphMenu(
        show = show,
        onDismissRequest = { onDismissRequest?.invoke() },
        onDismissFinished = { onDismissFinished?.invoke() },
        backdrop = liquidGlassBackdrop,
        glasmioBackdrop = glasmioBackdrop,
        anchorBoundsInWindow = parentBounds,
        positionProvider = popupPositionProvider,
        alignment = alignment,
        sourceHasGlassBackground = false,
        sourcePortal = sourcePortal,
        bottomInset = bottomInset,
        maxHeight = maxHeight,
        minWidth = minWidth,
        dragSelectState = dragSelectState,
        recedeFraction = recedeFraction,
        surfaceAlpha = surfaceAlpha,
        zIndex = zIndex,
        forceWindowHost = forceWindowHost,
        onMorphFraction = onFractionProgress,
        content = content,
    )
}
