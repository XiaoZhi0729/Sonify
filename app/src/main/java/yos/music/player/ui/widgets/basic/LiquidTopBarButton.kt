package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceBrightness
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.ui.GlasmioIconButton

/**
 * 顶栏液态玻璃圆钮（1:1 复刻 Glasmio `GlasmioIconButton` / iOS 27 导航圆钮）：
 * - 直接采用 Glasmio 原生 44dp 规格、原生自动光学配方、原生 `navigationGlassBoxShadow` 外投影/边缘与
 *   `nativeNavigationFlex` 按压弹性形变/高光，不再叠加旧 Backdrop 时期的手工描边、手工环影与外层裁切；
 * - 保留 [backdropAlpha] 与 [idleIconTint] 兼容特殊全屏 Hero 过渡场景。
 */
@Composable
fun LiquidTopBarButton(
    onClick: () -> Unit,
    backdrop: GlasmioBackdrop,
    icon: Painter,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    iconOffset: DpOffset = DpOffset.Zero,
    buttonHeight: Dp = 44.dp,
    backdropAlpha: () -> Float = { 1f },
    @Suppress("UNUSED_PARAMETER") shadowAlpha: () -> Float = { 1f },
    iconTint: Color = Color.Unspecified,
    idleIconTint: Color? = null,
    containerColor: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") draggable: Boolean = false,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val clickAction = remember(hapticFeedback) {
        {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
            currentOnClick()
        }
    }

    CompositionLocalProvider(
        LocalGlassSurfaceBrightness provides 1f,
        LocalGlassSurfaceStyle provides GlassSurfaceStyle.Navigation,
    ) {
        if (idleIconTint == null) {
            // 1:1 Glasmio 原生导航圆钮（GlasmioIconButton + nativeNavigationFlex）：
            // 优先经 LocalTitleTopBandSource（PositionIndependentSource 0.5x 顶带缓存）供源，
            // CirroNavHost 缩放转场期局部坐标恒定（0 失效、0 重绘），平板侧栏形变期按钮相对页根
            // 局部横坐标变化时按需刷新偏移，避免采到缓冲右外侧透明黑底。
            val topBandSource = LocalTitleTopBandSource.current
            val selfCoordsHolder = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
            val localOffsetRev = remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val lastLocalPos = remember { IntArray(2) { Int.MIN_VALUE } }
            val effectiveButtonBackdrop = LocalSonifyHeaderBackdrop.current ?: if (topBandSource != null) {
                rememberTitleTopBandCanvasBackdrop(
                    source = topBandSource,
                    selfCoords = { selfCoordsHolder[0] },
                    offsetRevision = { localOffsetRev.intValue },
                )
            } else {
                backdrop
            }
            GlasmioIconButton(
                onClick = clickAction,
                modifier = modifier
                    .onGloballyPositioned { coords ->
                        selfCoordsHolder[0] = coords
                        val root = topBandSource?.rootCoordinates?.get(0)
                        if (root != null && root.isAttached && coords.isAttached) {
                            val local = runCatching {
                                root.localPositionOf(coords, androidx.compose.ui.geometry.Offset.Zero)
                            }.getOrNull()
                            if (local != null) {
                                val lx = kotlin.math.round(local.x).toInt()
                                val ly = kotlin.math.round(local.y).toInt()
                                if (lx != lastLocalPos[0] || ly != lastLocalPos[1]) {
                                    lastLocalPos[0] = lx
                                    lastLocalPos[1] = ly
                                    localOffsetRev.intValue++
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        alpha = backdropAlpha().coerceIn(0f, 1f)
                    },
                backdrop = effectiveButtonBackdrop,
                navigationSurfaceColor = containerColor.takeIf { it != Color.Unspecified },
                nativeNavigationFlex = false,
                size = buttonHeight,
            ) {
                val resolvedTint = if (iconTint != Color.Unspecified) {
                    iconTint
                } else {
                    LocalGlassColors.current.content
                }
                Icon(
                    painter = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .size(iconSize)
                        .offset(iconOffset.x, iconOffset.y),
                    tint = resolvedTint,
                )
            }
        } else {
            // 仅在调用方需要「无圆底时裸图标反色 → 有圆底时切回 Glasmio 主题色」交叉淡化时启用，
            // 材质、投影、按压弹跳与高光均 100% 沿用 Glasmio 原生管线（严禁外层 clip 裁掉阴影）。
            val appearance = LocalGlassAppearance.current
            val materialContext = rememberGlassMaterialContext(
                sampleBackdrop = true,
                inheritLuminance = false,
            )
            val glassColors = materialContext.colors
            val innerShadows = rememberNavigationInnerShadows(enabled = appearance.usesBackdrop)
            val animationScope = rememberCoroutineScope()
            val interactiveHighlight = remember(animationScope) {
                InteractiveHighlight(animationScope = animationScope)
            }
            val pressProgressState = remember(interactiveHighlight) {
                derivedStateOf { interactiveHighlight.pressProgress }
            }
            val buttonShape = remember { { CircleShape } }
            val resolvedContainerColor = if (containerColor != Color.Unspecified) {
                containerColor
            } else {
                glassColors.container
            }
            val baseIconTint = if (iconTint != Color.Unspecified) iconTint else glassColors.content
            val topBandSource = LocalTitleTopBandSource.current
            val selfCoordsHolder = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
            val localOffsetRev = remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val lastLocalPos = remember { IntArray(2) { Int.MIN_VALUE } }
            val effectiveButtonBackdrop = LocalSonifyHeaderBackdrop.current ?: if (topBandSource != null) {
                rememberTitleTopBandCanvasBackdrop(
                    source = topBandSource,
                    selfCoords = { selfCoordsHolder[0] },
                    offsetRevision = { localOffsetRev.intValue },
                )
            } else {
                backdrop
            }

            Box(
                modifier = modifier
                    .size(buttonHeight)
                    .onGloballyPositioned { coords ->
                        selfCoordsHolder[0] = coords
                        val root = topBandSource?.rootCoordinates?.get(0)
                        if (root != null && root.isAttached && coords.isAttached) {
                            val local = runCatching {
                                root.localPositionOf(coords, androidx.compose.ui.geometry.Offset.Zero)
                            }.getOrNull()
                            if (local != null) {
                                val lx = kotlin.math.round(local.x).toInt()
                                val ly = kotlin.math.round(local.y).toInt()
                                if (lx != lastLocalPos[0] || ly != lastLocalPos[1]) {
                                    lastLocalPos[0] = lx
                                    lastLocalPos[1] = ly
                                    localOffsetRev.intValue++
                                }
                            }
                        }
                    }
                    .graphicsLayer {
                        applyGlassDragScale(
                            pressProgress = interactiveHighlight.pressProgress,
                            offset = interactiveHighlight.offset,
                            nativeButtonLift = true,
                            allowPressOvershoot = false,
                        )
                    }
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = clickAction,
                    )
                    .then(interactiveHighlight.gestureModifier),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = backdropAlpha().coerceIn(0f, 1f)
                        }
                        .navigationGlassBackground(
                            backdrop = effectiveButtonBackdrop,
                            shape = buttonShape,
                            containerColor = resolvedContainerColor,
                            navigationMaterial = true,
                            innerShadows = innerShadows,
                            isDark = materialContext.isDark,
                            materialContext = materialContext,
                            pressProgressState = pressProgressState,
                            appearance = appearance,
                            shadowAlpha = 1f,
                            material = null,
                        )
                        .then(interactiveHighlight.modifier),
                )
                Icon(
                    painter = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .size(iconSize)
                        .offset(iconOffset.x, iconOffset.y)
                        .graphicsLayer {
                            val presence = backdropAlpha().coerceIn(0f, 1f)
                            colorFilter = ColorFilter.tint(
                                androidx.compose.ui.graphics.lerp(idleIconTint, baseIconTint, presence)
                            )
                        },
                    tint = Color.White,
                )
            }
        }
    }
}
