package yos.music.player.ui.widgets.dropdown

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import yos.music.player.ui.widgets.basic.LocalTitleBarGlass
import yos.music.player.ui.widgets.basic.LocalTitleBarMenuBackdrop
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderActionActive
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderActionCollector
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop
import yos.music.player.ui.widgets.basic.SonifyHeaderAction
import yos.music.player.ui.widgets.basic.DismissSonifyHeaderMenuOnOwnerChange

/**
 * 顶栏「更多」的**本体化玻璃菜单**（照抄 NexioSchedule 1.6.5 CourseScheduleApp.kt:711-914
 * MorePopupMenus 的接线）。
 *
 * 关键结构（原版如此，勿自创）：
 * 1. 顶栏槽里只放一个 **42dp 占位 Box**（不可见，仅上报槽顶/槽右 = 收起态按钮应在的位置）；
 * 2. 菜单本体（收起态就是那颗 42dp 玻璃钮）住在**全屏弹层**里：`Box(fillMaxSize +
 *    graphicsLayer{clip=false; translation = 槽位 - 24dp 阴影留白})`，`TopEnd` 对齐；
 * 3. 点外关闭由**调用方手写全屏透明 scrim**（垫在菜单之下）；
 * 4. 槽位未测量时的 fallback：statusBarsTop - 20dp 或 17dp。
 *
 * 收起态与展开态是**同一个控件**（容器变换）：42dp 圆在 fraction 0→1 之间长成
 * 200dp × 自然高的面板，这就是 1.6.5「更多」按钮的全部动画来源。
 *
 * @param modifier 作用在顶栏占位槽上（调用方原有的 end padding 套在这里）
 */
@Composable
fun TitleBarGlassMenu(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    triggerIcon: ImageVector,
    triggerContentDescription: String? = null,
    modifier: Modifier = Modifier,
    fraction: Animatable<Float, *> = remember { Animatable(0f) },
    offsetPx: () -> Offset = { Offset.Zero },
    glasmioBackdrop: GlasmioBackdrop? = null,
    // 收起态那张面在「工具栏液态玻璃」关闭时的图标色（页面底色 ≠ App 主题色的页面，
    // 如在线专辑/歌单详情，传页面文字色）。玻璃开启时图标恒为黑/白 85%，
    // 材质与底栏胶囊同源（固定表面色 + 页面提取色 tint），本参数不参与。
    contentColor: Color? = null,
    // 圆底未出现时收起态图标的颜色（同返回键的 idleIconTint）：页面底色不是主题白/黑时
    // 传页面文字色，否则固定黑/白会与封面底色融为一体。
    idleIconTint: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalSonifyHeaderActionCollector.current != null) {
        SonifyHeaderAction(
            actionKey = "overflow",
            visualKey = triggerIcon.name,
            contentDescription = triggerContentDescription,
        ) {
            TitleBarGlassMenu(
                expanded, onExpand, onDismiss, triggerIcon, triggerContentDescription, modifier,
                fraction, offsetPx, glasmioBackdrop, contentColor, idleIconTint, content,
            )
        }
        return
    }
    val actionActive = LocalSonifyHeaderActionActive.current
    val dismiss = rememberUpdatedState(onDismiss)
    DismissSonifyHeaderMenuOnOwnerChange(expanded, onDismiss)
    if (!actionActive) {
        LaunchedEffect(expanded) { if (expanded) dismiss.value() }
        // Keep the exact closed native control as the outgoing foreground. Its menu/portal is
        // intentionally absent; the header layer owns the fade, blur and input suppression.
        val shadowPadding = LiquidGlassDropdownShadowPadding
        val glass = LocalTitleBarGlass.current
        Box(modifier.size(44.dp)) {
            LiquidGlassDropdownMenu(
                show = false,
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .offset(-shadowPadding, -shadowPadding),
                glasmioBackdrop = LocalSonifyHeaderBackdrop.current ?: glasmioBackdrop
                    ?: LocalTitleBarMenuBackdrop.current ?: LocalTitlePageGlasmioBackdrop.current,
                triggerIcon = triggerIcon,
                triggerContentDescription = triggerContentDescription,
                onExpand = {},
                materialAlpha = if (isDropdownGlassEnabled()) glass?.backdropAlpha?.invoke() ?: 1f else 1f,
                contentColor = contentColor,
                idleIconTint = idleIconTint,
            ) {}
        }
        return
    }
    // 槽位：收起态按钮应有的位置。同页宿主机（host != null）下优先用 localBoundingBoxOf
    // 相对弹层坐标求值：天然免疫 Cirro 卡片缩放引起的 root 坐标逐帧漂移与状态回写；
    // 仅无宿主走 Popup 子窗口时回退 boundsInRoot()。
    val host = LocalTitleOverlayHost.current
    val slotTopPx = remember { mutableFloatStateOf(0f) }
    val slotRightPx = remember { mutableFloatStateOf(0f) }
    val relTopPx = remember { mutableFloatStateOf(Float.NaN) }
    val relRightDeltaPx = remember { mutableFloatStateOf(Float.NaN) }
    val coordHolder = remember {
        object {
            var slotCoords: LayoutCoordinates? = null
            var layerCoords: LayoutCoordinates? = null
            fun syncRelative() {
                val s = slotCoords?.takeIf { it.isAttached } ?: return
                val l = layerCoords?.takeIf { it.isAttached } ?: return
                val rel = runCatching { l.localBoundingBoxOf(s, clipBounds = false) }.getOrNull() ?: return
                val newTop = rel.top
                val newRightDelta = rel.right - l.size.width.toFloat()
                if (relTopPx.floatValue.isNaN() || kotlin.math.abs(relTopPx.floatValue - newTop) > 0.25f) {
                    relTopPx.floatValue = newTop
                }
                if (relRightDeltaPx.floatValue.isNaN() || kotlin.math.abs(relRightDeltaPx.floatValue - newRightDelta) > 0.25f) {
                    relRightDeltaPx.floatValue = newRightDelta
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .onPlaced { coordinates ->
                if (host != null) {
                    coordHolder.slotCoords = coordinates
                    coordHolder.syncRelative()
                }
            }
            .onGloballyPositioned { coordinates ->
                if (host != null) {
                    coordHolder.slotCoords = coordinates
                    coordHolder.syncRelative()
                } else {
                    val bounds = coordinates.boundsInRoot()
                    if (kotlin.math.abs(slotTopPx.floatValue - bounds.top) > 0.25f) {
                        slotTopPx.floatValue = bounds.top
                    }
                    if (kotlin.math.abs(slotRightPx.floatValue - bounds.right) > 0.25f) {
                        slotRightPx.floatValue = bounds.right
                    }
                }
            }
    )

    // 顶栏材质透明度：玻璃开启时随滚动渐隐渐显；关闭时恒为 1f（常显半透明磨砂圆钮）
    val glassOn = isDropdownGlassEnabled()
    val barGlass = LocalTitleBarGlass.current
    val materialAlpha = if (!glassOn) 1f else if (barGlass != null) barGlass.backdropAlpha() else 1f
    val pageGlasmioBackdrop: GlasmioBackdrop? = LocalTitlePageGlasmioBackdrop.current
    val explicitBackdrop: GlasmioBackdrop? = LocalSonifyHeaderBackdrop.current ?: glasmioBackdrop
    // 采样源优先级（从高到低）：
    // - 液态玻璃开启：调用方显式传的 backdrop > 顶栏玻璃上下文 > 顶栏菜单采样源 > 页面内容层；
    // - 液态玻璃关闭：直接采样页面原始内容层（避免在已模糊的 barSurfaceBackdrop 上二次叠糊，
    //   使按钮与面板保持与顶栏完全一致的 14dp × frostedBlurScale 单次模糊，跨过顶栏底边也无接缝）。
    val resolvedGlasmioBackdrop: GlasmioBackdrop? = if (glassOn) {
        explicitBackdrop
            ?: barGlass?.backdrop
            ?: LocalTitleBarMenuBackdrop.current
            ?: pageGlasmioBackdrop
    } else {
        explicitBackdrop ?: pageGlasmioBackdrop
    }
    val density = LocalDensity.current
    val shadowPaddingPx = with(density) { LiquidGlassDropdownShadowPadding.toPx() }
    val fallbackAnchorTopPx = with(density) { 17.dp.toPx() }

    val onExpandState = rememberUpdatedState(onExpand)
    val onDismissState = rememberUpdatedState(onDismiss)

    val layer: @Composable () -> Unit = {
        TitleBarMenuLayer(
            expanded = expanded,
            onDismiss = { onDismissState.value() },
            useRelativeCoords = host != null,
            relTopPx = { relTopPx.floatValue },
            relRightDeltaPx = { relRightDeltaPx.floatValue },
            onLayerPositioned = { coords ->
                coordHolder.layerCoords = coords
                coordHolder.syncRelative()
            },
            slotTopPx = { slotTopPx.floatValue },
            slotRightPx = { slotRightPx.floatValue },
            shadowPaddingPx = shadowPaddingPx,
            fallbackAnchorTopPx = fallbackAnchorTopPx,
        ) {
            LiquidGlassDropdownMenu(
                show = expanded,
                glasmioBackdrop = resolvedGlasmioBackdrop,
                fraction = fraction,
                onDismiss = { onDismissState.value() },
                onBackProgress = {},
                onBackCancelled = {},
                triggerIcon = triggerIcon,
                triggerContentDescription = triggerContentDescription,
                onExpand = {
                    onExpandState.value()
                },
                offsetPx = offsetPx,
                materialAlpha = materialAlpha,
                contentColor = contentColor,
                idleIconTint = idleIconTint,
                content = content,
            )
        }
    }

    val menuExpandedOrAnimating by remember(fraction) {
        derivedStateOf { fraction.value > 0.001f }
    }
    val needsFullBackdrop = expanded || menuExpandedOrAnimating

    if (host != null) {
        val slotKey = remember(host) { Any() }
        val currentLayer by rememberUpdatedState(layer)
        SideEffect {
            host.set(slotKey, needsFullBackdrop = needsFullBackdrop) { currentLayer() }
        }
        DisposableEffect(slotKey) {
            onDispose { host.remove(slotKey) }
        }
    } else {
        val currentLayer by rememberUpdatedState(layer)
        Popup(
            alignment = Alignment.TopStart,
            offset = IntOffset.Zero,
            properties = PopupProperties(
                focusable = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            currentLayer()
        }
    }
}

internal fun isTitleBarMenuCoordsReady(
    useRelativeCoords: Boolean,
    relTopPx: Float,
    relRightDeltaPx: Float,
    slotTopPx: Float,
): Boolean = if (useRelativeCoords) {
    !relTopPx.isNaN() && !relRightDeltaPx.isNaN()
} else {
    slotTopPx > 0f
}

/**
 * 全屏菜单层（原版 MorePopupMenus 的 Box 结构逐条对应）：
 * 外层 Box(fillMaxSize) → scrim（展开时）+ 平移层（槽顶 - 阴影留白，TopEnd 对齐）。
 */
@Composable
private fun TitleBarMenuLayer(
    expanded: Boolean,
    onDismiss: () -> Unit,
    useRelativeCoords: Boolean,
    relTopPx: () -> Float,
    relRightDeltaPx: () -> Float,
    onLayerPositioned: (LayoutCoordinates) -> Unit,
    slotTopPx: () -> Float,
    slotRightPx: () -> Float,
    shadowPaddingPx: Float,
    fallbackAnchorTopPx: Float,
    content: @Composable () -> Unit,
) {
    val layerTopPx = remember { mutableFloatStateOf(0f) }
    val layerRightPx = remember { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPlaced { coordinates ->
                if (useRelativeCoords) {
                    onLayerPositioned(coordinates)
                }
            }
            .onGloballyPositioned { coordinates ->
                if (useRelativeCoords) {
                    onLayerPositioned(coordinates)
                } else {
                    val bounds = coordinates.boundsInRoot()
                    if (kotlin.math.abs(layerTopPx.floatValue - bounds.top) > 0.25f) {
                        layerTopPx.floatValue = bounds.top
                    }
                    if (kotlin.math.abs(layerRightPx.floatValue - bounds.right) > 0.25f) {
                        layerRightPx.floatValue = bounds.right
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = false
                    if (useRelativeCoords) {
                        val rt = relTopPx()
                        val rr = relRightDeltaPx()
                        translationY = (if (!rt.isNaN()) rt else fallbackAnchorTopPx) - shadowPaddingPx
                        translationX = if (!rr.isNaN()) rr + shadowPaddingPx else 0f
                    } else {
                        val measuredTop = slotTopPx()
                        // 占位槽未测量时退回原版 fallback
                        val anchorTop = if (measuredTop > 0f) measuredTop else fallbackAnchorTopPx
                        translationY = anchorTop - layerTopPx.floatValue - shadowPaddingPx
                        // 收起态 42dp 钮的右缘对齐占位槽右缘：菜单外层自带 24dp 阴影留白
                        val measuredRight = slotRightPx()
                        translationX = if (measuredRight > 0f) {
                            measuredRight - layerRightPx.floatValue + shadowPaddingPx
                        } else {
                            0f
                        }
                    }
                },
            contentAlignment = Alignment.TopEnd,
        ) {
            content()
        }
    }
}
