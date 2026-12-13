package yos.music.player.ui.widgets.basic

import android.graphics.BlurMaskFilter
import android.graphics.Path
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.graphics.toColorInt
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.normalizeGlassDiffusion
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.liquid.InteractiveHighlight
import yos.music.player.ui.widgets.liquid.glassDiffusion
import yos.music.player.ui.widgets.liquid.rememberGlasmioBackdrop
import kotlin.math.ceil

/**
 * 顶栏液态玻璃圆钮（Glasmio `NavigationGlassMaterial.RegularSmall` 材质）：
 * 42dp 圆，基于 Glasmio 原生液态玻璃与内影渲染，配合绘制期滚动联动 `backdropAlpha` / `shadowAlpha`、
 * `idleIconTint` 交叉淡化与按压放大 / 拖动微倾（≤5%）触觉反馈。
 * `draggable = true` 时按住可拖动：高光跟手、按钮朝手指方向微倾、松手回弹；
 * 此模式下点击改由 `InteractiveHighlight.onTap` 承接，`clickable` 仅保留语义角色。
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
    buttonHeight: Dp = 42.dp,
    backdropAlpha: () -> Float = { 1f },
    shadowAlpha: () -> Float = { 1f },
    iconTint: Color = Color.Unspecified,
    /**
     * **无圆形玻璃底时**（顶栏未滚动，`backdropAlpha ≈ 0`）的图标色。
     *
     * 圆底由材质层按 `backdropAlpha` 淡出，而图标是它的兄弟节点、不跟着淡：
     * 滚动前那颗钮只剩一个图标悬在页面裸背景上。背景不是主题白/黑的页面
     * （专辑/歌单/艺人页是封面提取色）上，传入页面文字色可在绘制期平滑交叉淡化。
     */
    idleIconTint: Color? = null,
    containerColor: Color = Color.Unspecified,
    draggable: Boolean = false,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val isLightTheme = !isFlamingoInDarkMode()
    val isDark = !isLightTheme
    val glassColors = LocalGlassColors.current
    val currentDiffusion = normalizeGlassDiffusion(glassDiffusion)
    val buttonAppearance = remember(currentDiffusion) {
        GlassAppearance(
            liquidGlassEnabled = true,
            reduceTransparency = false,
            adaptiveColorScheme = false,
            glassDiffusion = currentDiffusion,
        )
    }
    val innerShadows = rememberNavigationInnerShadows(enabled = true)
    // 页面若有封面提取色则通过 Glasmio materialTint 柔和着色，与顶栏菜单收起态圆钮同源。
    val accentTint = LocalTitleBarAccentTint.current
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedContainerColor = if (containerColor != Color.Unspecified) containerColor else glassColors.container
    val resolvedContentColor =
        if (isLightTheme) Color.Black.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f)
    val shadowColor = if (isLightTheme) "#06000000".toColorInt() else "#20000000".toColorInt()
    val interactionSource = remember { MutableInteractionSource() }
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            // draggable 时手势层会吃掉指针事件、clickable 收不到点击，
            // 未拖动即抬起由 onTap 承接点击（含触感），与 LiquidBottomTabs 同机制
            onTap = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                currentOnClick()
            }
        )
    }

    val shadowLayer = rememberGraphicsLayer()
    val shadowCache = remember {
        object {
            var recorded = false
            var w = -1f
            var h = -1f
            var density = Float.NaN
            var spreadBucket = -1
            var color = 0
            var light = false
            var pad = 0f
        }
    }

    Box(
        modifier = modifier
            // 按压缩放 + 拖动倾斜作用在整个按钮（投影/玻璃/图标同一图层）
            .graphicsLayer {
                val progress = interactiveHighlight.pressProgress
                val scale = 1f + 6f.dp.toPx() / buttonHeight.toPx() * progress
                scaleX = scale
                scaleY = scale
                val pressOffset = interactiveHighlight.offset
                translationX = size.minDimension * 0.05f * pressOffset.x / size.maxDimension
                translationY = size.minDimension * 0.05f * pressOffset.y / size.maxDimension
            }
            .size(buttonHeight)
            .drawWithCache {
                val path = Path()
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                var lastBlur = -1f
                onDrawBehind {
                    val spread = shadowAlpha()
                    if (spread > 0.01f) {
                        val spreadBucket = (spread.coerceIn(0f, 1f) * 255f).toInt()
                        val canReuse = shadowCache.recorded &&
                            shadowCache.w == size.width &&
                            shadowCache.h == size.height &&
                            shadowCache.density == density &&
                            shadowCache.spreadBucket == spreadBucket &&
                            shadowCache.color == shadowColor &&
                            shadowCache.light == isLightTheme
                        if (!canReuse) {
                            val blurRadius = (10f * density * spread).coerceAtLeast(0.1f)
                            val shadowSpread = (if (isLightTheme) 1f else 2f) * density * spread
                            val shadowOffsetY = if (isLightTheme) 3.5f * density * spread else 0f
                            val outerRadius = size.minDimension / 2f + shadowSpread
                            val innerRadius = size.minDimension / 2f
                            path.rewind()
                            path.addCircle(center.x, center.y + shadowOffsetY, outerRadius, Path.Direction.CW)
                            path.addCircle(center.x, center.y, innerRadius, Path.Direction.CCW)
                            paint.color = android.graphics.Color.argb(
                                (android.graphics.Color.alpha(shadowColor) * 3.2f).coerceAtMost(255f).toInt(),
                                android.graphics.Color.red(shadowColor),
                                android.graphics.Color.green(shadowColor),
                                android.graphics.Color.blue(shadowColor)
                            )
                            if (blurRadius != lastBlur) {
                                lastBlur = blurRadius
                                paint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                            }
                            val pad = ceil(blurRadius * 2.5f + shadowSpread + shadowOffsetY + 2f * density)
                            val layerW = ceil(size.width + pad * 2f).toInt().coerceAtLeast(1)
                            val layerH = ceil(size.height + pad * 2f).toInt().coerceAtLeast(1)
                            shadowLayer.compositingStrategy = CompositingStrategy.Offscreen
                            shadowLayer.record(IntSize(layerW, layerH)) {
                                drawIntoCanvas { canvas ->
                                    canvas.save()
                                    canvas.translate(pad, pad)
                                    canvas.nativeCanvas.drawPath(path, paint)
                                    canvas.restore()
                                }
                            }
                            shadowCache.recorded = true
                            shadowCache.w = size.width
                            shadowCache.h = size.height
                            shadowCache.density = density
                            shadowCache.spreadBucket = spreadBucket
                            shadowCache.color = shadowColor
                            shadowCache.light = isLightTheme
                            shadowCache.pad = pad
                        }
                        translate(-shadowCache.pad, -shadowCache.pad) {
                            drawLayer(shadowLayer)
                        }
                    } else if (shadowCache.recorded) {
                        shadowLayer.compositingStrategy = CompositingStrategy.Auto
                        shadowCache.recorded = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val buttonShape = remember { { CircleShape } }
        val pressOverlay: DrawScope.() -> Unit = remember(interactiveHighlight) {
            {
                val progress = interactiveHighlight.pressProgress
                if (progress > 0.001f) {
                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                }
            }
        }
        Box(
            modifier = Modifier
                .size(buttonHeight)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    role = Role.Button,
                    // draggable 模式下点击唯一走 InteractiveHighlight.onTap，避免双触发。
                    onClick = {
                        if (!draggable) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                            currentOnClick()
                        }
                    }
                )
                .graphicsLayer {
                    // 保持 layerBlock == null 让 Glasmio DrawBackdropNode 复用烘焙层，
                    // 滚动联动淡入挂在外置 graphicsLayer 上。
                    alpha = backdropAlpha()
                }
                .navigationGlassBackground(
                    backdrop = backdrop,
                    shape = buttonShape,
                    containerColor = resolvedContainerColor,
                    navigationMaterial = true,
                    innerShadows = innerShadows,
                    isDark = isDark,
                    pressOverlay = pressOverlay,
                    layerBlock = null,
                    appearance = buttonAppearance,
                    shadowAlpha = 0f,
                    material = NavigationGlassMaterial.RegularSmall,
                    materialTint = accentTint?.takeIf { it.alpha > 0.005f },
                )
                .then(interactiveHighlight.modifier)
                .then(if (draggable) interactiveHighlight.gestureModifier else interactiveHighlight.pressOnlyModifier)
                .zIndex(0f)
        )
        // 图标着色：需要自适应时按 backdropAlpha 在「无底的页面色」与「有底的主题色」
        // 之间绘制期混色（见 idleIconTint 注释）。用 ColorFilter.tint 挂在绘制期求值，
        // 不经过 Icon 的 tint 参数，避免逐帧重组。
        val baseIconTint = if (iconTint != Color.Unspecified) iconTint else resolvedContentColor
        val idleTint = idleIconTint
        val iconModifier = Modifier
            .size(iconSize)
            .offset(iconOffset.x, iconOffset.y)
            .zIndex(1f)
            .then(
                if (idleTint != null) {
                    Modifier.graphicsLayer {
                        // 圆底消失 = 图标直接压在页面背景上 → 用页面文字色
                        val presence = backdropAlpha().coerceIn(0f, 1f)
                        colorFilter = ColorFilter.tint(
                            androidx.compose.ui.graphics.lerp(idleTint, baseIconTint, presence)
                        )
                    }
                } else Modifier
            )
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = iconModifier,
            tint = if (idleTint != null) Color.White else baseIconTint
        )
    }
}

/**
 * 过渡期旧 Backdrop 桥接重载：供尚未切换至 Glasmio `LayerBackdrop` 的页面（`Title` / `ArtistDetail`）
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
    buttonHeight: Dp = 42.dp,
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
