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
import com.kyant.backdrop.Backdrop as LegacyBackdrop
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
import yos.music.player.ui.widgets.liquid.rememberGlasmioBackdrop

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
            // 1:1 Glasmio 原生导航圆钮（GlasmioIconButton + nativeNavigationFlex）
            GlasmioIconButton(
                onClick = clickAction,
                modifier = modifier.graphicsLayer {
                    alpha = backdropAlpha().coerceIn(0f, 1f)
                },
                backdrop = backdrop,
                navigationSurfaceColor = containerColor.takeIf { it != Color.Unspecified },
                nativeNavigationFlex = true,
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

            Box(
                modifier = modifier
                    .size(buttonHeight)
                    .graphicsLayer {
                        applyGlassDragScale(
                            pressProgress = interactiveHighlight.pressProgress,
                            offset = interactiveHighlight.offset,
                            nativeButtonLift = true,
                            allowPressOvershoot = true,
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
                            backdrop = backdrop,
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

/**
 * 过渡期旧 Backdrop 桥接重载：供尚未切换至 Glasmio `LayerBackdrop` 的页面（`ArtistDetail`）
 * 无缝过渡；Phase 5/6 收口后移除。
 */
@Composable
fun LiquidTopBarButton(
    onClick: () -> Unit,
    backdrop: LegacyBackdrop,
    icon: Painter,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    iconOffset: DpOffset = DpOffset.Zero,
    buttonHeight: Dp = 44.dp,
    backdropAlpha: () -> Float = { 1f },
    shadowAlpha: () -> Float = { 1f },
    iconTint: Color = Color.Unspecified,
    idleIconTint: Color? = null,
    containerColor: Color = Color.Unspecified,
    draggable: Boolean = false,
    @Suppress("UNUSED_PARAMETER") freezeSample: (() -> Boolean)? = null,
) {
    val bridgedBackdrop = rememberGlasmioBackdrop(backdrop)
    LiquidTopBarButton(
        onClick = onClick,
        backdrop = bridgedBackdrop,
        icon = icon,
        contentDescription = contentDescription,
        modifier = modifier,
        iconSize = iconSize,
        iconOffset = iconOffset,
        buttonHeight = buttonHeight,
        backdropAlpha = backdropAlpha,
        shadowAlpha = shadowAlpha,
        iconTint = iconTint,
        idleIconTint = idleIconTint,
        containerColor = containerColor,
        draggable = draggable,
    )
}
