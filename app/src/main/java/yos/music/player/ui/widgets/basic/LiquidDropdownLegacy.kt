package yos.music.player.ui.widgets.basic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import yos.music.player.ui.widgets.dropdown.DropdownPanelDragSelectState
import yos.music.player.ui.widgets.dropdown.PopupPositionProvider
import yos.music.player.ui.widgets.dropdown.SonifyLiquidMorphMenu
import yos.music.player.ui.widgets.dropdown.SonifyMenuOverlayScope
import yos.music.player.ui.widgets.dropdown.SonifyMenuResolvedLayout
import yos.music.player.ui.widgets.dropdown.centeredDropdownPositionProvider
import yos.music.player.ui.widgets.dropdown.liquidDropdownPositionProvider
import yos.music.player.ui.widgets.dropdown.stackBelowAnchorPositionProvider

/**
 * 弹层动画进度：[fraction] 是揭示进度（与面板同源），[position] 是本次展开**实际**的朝向，
 * 供触发元件联动位移/淡出使用。
 */
data class LiquidDropdownProgress(
    val fraction: Float,
    val position: LiquidDropdownLayoutPosition,
    val pivotX: Float = 1f,
)

/** 弹层放置方向：决定裁剪揭示方向与缩放锚点角 */
data class LiquidDropdownLayoutPosition(
    val showBelow: Boolean = true,
    val showAbove: Boolean = false,
    val isRightAligned: Boolean = true,
)

enum class LiquidDropdownPlacement {
    /** 覆盖锚点行展开（默认，一级菜单） */
    OverlayAnchor,

    /** 紧贴锚点行下方展开（二级堆叠子面板） */
    StackBelowAnchor,
}

/**
 * 液态玻璃下拉弹层入口（已全量委托至 Glasmio 驱动的 [SonifyLiquidMorphMenu]）。
 *
 * 保留既有公开参数签名与锚点联动契约（[LiquidDropdownProgress]、[LiquidDropdownFollowState]、
 * [liquidDropdownHeightCap]），内部已彻底剥离旧 `com.kyant.backdrop` 渲染管线。
 */
@Composable
fun LiquidDropdownLayout(
    expanded: Boolean,
    anchorBounds: IntRect,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit = {},
    glasmioBackdrop: GlasmioBackdrop? = null,
    alignCenterHorizontally: Boolean = false,
    surfaceAlpha: Float? = null,
    placement: LiquidDropdownPlacement = LiquidDropdownPlacement.OverlayAnchor,
    zIndex: Float = 0f,
    recedeFraction: (() -> Float)? = null,
    backEnabled: Boolean = true,
    sourceAnchorState: GlasmioMenuAnchorState? = null,
    onFractionProgress: ((LiquidDropdownProgress) -> Unit)? = null,
    dragSelectState: DropdownPanelDragSelectState? = null,
    overlayContent: (@Composable BoxScope.(SonifyMenuOverlayScope) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val positionProvider = when {
        placement == LiquidDropdownPlacement.StackBelowAnchor -> stackBelowAnchorPositionProvider()
        alignCenterHorizontally -> centeredDropdownPositionProvider()
        else -> liquidDropdownPositionProvider()
    }
    val alignment = when {
        placement == LiquidDropdownPlacement.StackBelowAnchor || alignCenterHorizontally ->
            PopupPositionProvider.Align.Start
        else ->
            PopupPositionProvider.Align.End
    }

    var latestLayout by remember { mutableStateOf<SonifyMenuResolvedLayout?>(null) }

    SonifyLiquidMorphMenu(
        show = expanded,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        glasmioBackdrop = glasmioBackdrop,
        anchorBoundsInWindow = anchorBounds,
        positionProvider = positionProvider,
        alignment = alignment,
        alignCenterHorizontally = alignCenterHorizontally,
        sourceHasGlassBackground = false,
        sourceAnchorState = sourceAnchorState,
        bottomInset = LocalBottomOverlayHeight.current,
        dragSelectState = dragSelectState,
        recedeFraction = recedeFraction,
        surfaceAlpha = surfaceAlpha,
        zIndex = zIndex,
        backEnabled = backEnabled,
        // 播放页背景含实时流光动画，落定后以 30fps 节流采样底图，面板交互与滑选仍跑满高刷
        settledRefreshIntervalMs = 33L,
        onLayoutResolved = { resolved -> latestLayout = resolved },
        overlayContent = overlayContent,
        onMorphFraction = onFractionProgress?.let { callback ->
            { progress ->
                val layout = latestLayout
                val pos = LiquidDropdownLayoutPosition(
                    showBelow = layout?.showBelow ?: true,
                    showAbove = layout?.opensAbove ?: false,
                    isRightAligned = layout?.isRightAligned
                        ?: (!alignCenterHorizontally && placement != LiquidDropdownPlacement.StackBelowAnchor),
                )
                val pivotX = when {
                    alignCenterHorizontally -> 0.5f
                    pos.isRightAligned -> 1f
                    else -> 0f
                }
                callback(
                    LiquidDropdownProgress(
                        fraction = progress,
                        position = pos,
                        pivotX = pivotX,
                    ),
                )
            }
        },
        content = content,
    )
}

// =====================================================================
// 锚点联动：触发元件随弹层揭示进度让位或收缩下沉淡出
// =====================================================================

private const val FollowHideThreshold = 0.15f
private const val FollowShowThreshold = 0.2f
private val FollowAlphaAnimSpec = tween<Float>(durationMillis = 180)
private val FollowSlideX = 100.dp
private val FollowSlideY = 45.dp

class LiquidDropdownFollowState internal constructor(
    internal val shiftPx: Float,
    internal val openScale: Float,
) {
    internal val fraction = mutableFloatStateOf(0f)
    internal val directionY = mutableFloatStateOf(0f)
    internal val pivotX = mutableFloatStateOf(1f)
    internal val hidden = Animatable(0f)

    fun onProgress(progress: LiquidDropdownProgress) {
        fraction.floatValue = progress.fraction
        directionY.floatValue = when {
            progress.position.showBelow -> 1f
            progress.position.showAbove -> -1f
            else -> 0f
        }
        pivotX.floatValue = progress.pivotX
    }

    internal fun reset() {
        fraction.floatValue = 0f
    }
}

fun Modifier.liquidDropdownAnchorFollow(state: LiquidDropdownFollowState): Modifier =
    graphicsLayer {
        val reveal = state.fraction.floatValue
        val slideAway = state.directionY.floatValue > 0.5f &&
            state.pivotX.floatValue >= 0.99f
        if (slideAway) {
            translationX = -FollowSlideX.toPx() * reveal
            translationY = FollowSlideY.toPx() * reveal
            alpha = (1f - reveal).coerceIn(0f, 1f)
        } else {
            val scale = 1f - (1f - state.openScale) * reveal
            scaleX = scale
            scaleY = scale
            translationY = state.directionY.floatValue * state.shiftPx * reveal
            alpha = 1f - state.hidden.value
        }
    }

@Composable
fun rememberLiquidDropdownFollowState(
    shift: Dp = 6.dp,
    openScale: Float = 0.9f,
    active: Boolean = true,
): LiquidDropdownFollowState {
    val density = LocalDensity.current
    val state = remember(shift, openScale, density) {
        LiquidDropdownFollowState(
            shiftPx = with(density) { shift.toPx() },
            openScale = openScale.coerceIn(0.5f, 1f),
        )
    }
    val needsObserver by remember(state, active) {
        derivedStateOf {
            active || state.hidden.value > 0.001f || state.fraction.floatValue > 0.001f
        }
    }
    if (needsObserver) {
        LaunchedEffect(state) {
            var prevFraction = state.fraction.floatValue
            var visible = state.hidden.value < 0.5f
            var animJob: Job? = null
            snapshotFlow { state.fraction.floatValue }.collect { current ->
                val isEntering = current >= prevFraction
                prevFraction = current
                val newVisible =
                    if (isEntering) current < FollowHideThreshold else current < FollowShowThreshold
                if (newVisible != visible) {
                    visible = newVisible
                    animJob?.cancel()
                    animJob = launch {
                        state.hidden.animateTo(
                            targetValue = if (newVisible) 0f else 1f,
                            animationSpec = FollowAlphaAnimSpec,
                        )
                    }
                }
            }
        }
    }
    return state
}

@Composable
fun liquidDropdownHeightCap(
    anchorBounds: IntRect,
    placement: LiquidDropdownPlacement = LiquidDropdownPlacement.OverlayAnchor,
    fallback: Dp = 420.dp,
): Dp {
    if (anchorBounds == IntRect.Zero) return fallback
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val containerPx = windowInfo.containerSize.height.toFloat()
    val windowPx = if (containerPx > 0f) {
        containerPx
    } else {
        with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    }
    val usablePx = when (placement) {
        LiquidDropdownPlacement.StackBelowAnchor ->
            (windowPx - anchorBounds.bottom).coerceAtLeast(0f)

        LiquidDropdownPlacement.OverlayAnchor -> {
            val spaceBelow = (windowPx - anchorBounds.top).coerceAtLeast(0f)
            val spaceAbove = anchorBounds.bottom.toFloat().coerceAtLeast(0f)
            maxOf(spaceBelow, spaceAbove)
        }
    }
    return with(density) { usablePx.toDp() }
        .minus(40.dp)
        .coerceAtLeast(150.dp)
}
