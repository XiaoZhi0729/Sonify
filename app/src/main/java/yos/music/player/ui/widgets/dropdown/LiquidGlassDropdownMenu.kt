package yos.music.player.ui.widgets.dropdown

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as onSemanticsClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceBrightness
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.ToolbarMenuPortal
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.frostedTopBarBorderColor
import yos.music.player.ui.widgets.liquid.frostedTopBarIconTint
import yos.music.player.ui.widgets.liquid.frostedTopBarSurfaceColor

/** 外层为阴影预留的内缩；外部按"占位槽真实位置"摆放本控件时需要减掉它 */
val LiquidGlassDropdownShadowPadding = 24.dp

private val DefaultOnDrawBackdrop: androidx.compose.ui.graphics.drawscope.DrawScope.(androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) -> Unit = {
    it()
}

/** 收起态圆形按钮直径（1:1 对齐 Glasmio `GlassDimensions.iconButtonSize = 44.dp`） */
private val ButtonDiameter = 44.dp

/** 面板自适应宽度区间 */
private val TitleMenuMinWidth = 200.dp
private val TitleMenuMaxWidth = 280.dp

/**
 * 顶栏菜单定位提供者：右缘对齐顶栏圆钮右缘、顶缘对齐圆钮顶缘（下方空间不足时自动上翻）。
 */
@Composable
private fun titleBarDropdownPositionProvider(): PopupPositionProvider = remember {
    object : PopupPositionProvider {
        private val margins = PaddingValues(0.dp)

        override fun calculatePosition(
            anchorBounds: IntRect,
            windowBounds: IntRect,
            layoutDirection: LayoutDirection,
            popupContentSize: IntSize,
            popupMargin: IntRect,
            alignment: PopupPositionProvider.Align,
        ): PopupPositionResult {
            val offsetX = (anchorBounds.right - popupContentSize.width).coerceIn(
                windowBounds.left,
                (windowBounds.right - popupContentSize.width).coerceAtLeast(windowBounds.left),
            )
            val spaceBelow = windowBounds.bottom - anchorBounds.top
            val spaceAbove = anchorBounds.bottom - windowBounds.top
            val showBelow = spaceBelow >= popupContentSize.height || spaceBelow >= spaceAbove
            val rawY = if (showBelow) anchorBounds.top else anchorBounds.bottom - popupContentSize.height
            val offsetY = rawY.coerceIn(
                windowBounds.top,
                (windowBounds.bottom - popupContentSize.height).coerceAtLeast(windowBounds.top),
            )
            return PopupPositionResult(
                offset = IntOffset(offsetX, offsetY),
                showBelow = showBelow,
                showAbove = !showBelow,
            )
        }

        override fun getMargins(): PaddingValues = margins
    }
}

/**
 * 右上角「更多」液态玻璃按钮 + 双水滴融合下拉菜单：
 * - 收起态：42dp 顶栏液态玻璃圆钮（与 [yos.music.player.ui.widgets.basic.LiquidTopBarButton] 同源材质，
 *   保留滚动渐显 `materialAlpha`、无底色自适应 `idleIconTint`、Cirro 转场 `freezeSample` 与封面取色 `accentTint`）；
 * - 展开/收起态：无缝交接给 [SonifyLiquidMorphMenu]（`sourceHasGlassBackground = true`），以 C++ NEON 高斯 SDF
 *   双水滴融合 + iOS 27 `RegularMedium` 光学折射 + 前景 Portal 扭曲 + 速度弹性形变呈现；
 * - 完整支持点击、长按不松手滑选、200~264dp 自适应宽 + 超高自动滚动、预测性返回与关闭液态玻璃的磨砂回退。
 */
@Composable
fun LiquidGlassDropdownMenu(
    show: Boolean,
    modifier: Modifier = Modifier,
    glasmioBackdrop: GlasmioBackdrop? = null,
    fraction: Animatable<Float, *> = remember { Animatable(0f) },
    onDismiss: (() -> Unit)? = null,
    onBackProgress: ((Float) -> Unit)? = null,
    onBackCancelled: (() -> Unit)? = null,
    triggerIcon: ImageVector? = null,
    triggerIconSize: Dp = 23.dp,
    triggerContentDescription: String? = null,
    onExpand: (() -> Unit)? = null,
    offsetPx: () -> Offset = { Offset.Zero },
    materialAlpha: Float = 1f,
    contentColor: Color? = null,
    @Suppress("UNUSED_PARAMETER") idleIconTint: Color? = null,
    @Suppress("UNUSED_PARAMETER") freezeSample: (() -> Boolean)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isLightTheme = !isDropdownDarkTheme()
    val isDark = !isLightTheme
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val glassOn = isDropdownGlassEnabled()
    val frostedScale = frostedBlurScale
    val appearance = LocalGlassAppearance.current
    val materialContext = rememberGlassMaterialContext(
        sampleBackdrop = glassOn,
        inheritLuminance = false,
    )
    val glassColors = materialContext.colors
    val innerShadows = rememberNavigationInnerShadows(enabled = glassOn)
    val pageGlasmioBackdrop = yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop.current
    val resolvedGlasmioBackdrop: GlasmioBackdrop = when {
        glasmioBackdrop != null -> glasmioBackdrop
        pageGlasmioBackdrop != null -> pageGlasmioBackdrop
        else -> remember { emptyBackdrop() }
    }
    val frostedSurfaceColor = frostedTopBarSurfaceColor(isLightTheme)
    val frostedBorderColor = frostedTopBarBorderColor(isLightTheme)
    val triggerIconTint = when {
        glassOn -> glassColors.content
        else -> contentColor ?: frostedTopBarIconTint(isLightTheme)
    }

    val dragSelectState = remember { DropdownPanelDragSelectState() }
    val triggerGesture = remember(dragSelectState) { DropdownTriggerGestureState(dragSelectState) }
    val expandAction: () -> Unit = {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
        onExpand?.invoke()
    }

    // 追踪 44dp 按钮在窗口中的精确矩形，供双水滴 Morph 起点使用
    var buttonBoundsInWindow by remember { mutableStateOf(IntRect.Zero) }
    // 是否正由 Morph 弹层接管绘制（待首帧完成测量且 Morph 引擎初始化后原子接管，完全收起回位后交还静息圆钮）
    var morphActive by remember { mutableStateOf(false) }

    // 录制收起态图标像素到 GPU Layer，Morph 期间作为源水滴前景平滑融出与回弹
    val iconPortalLayer = rememberGraphicsLayer()
    val buttonPx = with(density) { ButtonDiameter.toPx() }
    val triggerPortal = remember(iconPortalLayer, buttonPx) {
        ToolbarMenuPortal(
            layer = iconPortalLayer,
            sourceBounds = Rect(0f, 0f, buttonPx, buttonPx),
        )
    }

    val buttonHighlight = remember(coroutineScope) {
        InteractiveHighlight(animationScope = coroutineScope)
    }
    val pressProgressState = remember(buttonHighlight) {
        derivedStateOf { buttonHighlight.pressProgress }
    }
    val buttonShape = remember { CircleShape }
    val buttonShapeProvider = remember(buttonShape) { { buttonShape } }
    val collapsedVisible = !morphActive
    val materialVisible = if (glassOn) materialAlpha else 1f
    val buttonDragLayerBlock: GraphicsLayerScope.() -> Unit = {
        if (glassOn && collapsedVisible) {
            applyGlassDragScale(
                pressProgress = buttonHighlight.pressProgress,
                offset = buttonHighlight.offset,
                nativeButtonLift = true,
                allowPressOvershoot = true,
            )
        }
    }

    val topBandSource = yos.music.player.ui.widgets.basic.LocalTitleTopBandSource.current
    val sidebarMorphing = yos.music.player.ui.widgets.basic.LocalSonifySidebarMorphing.current
    val buttonCoordsHolder = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val localOffsetRev = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val lastLocalPos = remember { IntArray(2) { Int.MIN_VALUE } }
    val triggerButtonBackdrop = if (topBandSource != null) {
        yos.music.player.ui.widgets.basic.rememberTitleTopBandCanvasBackdrop(
            source = topBandSource,
            offsetRevision = { localOffsetRev.intValue },
        ) {
            buttonCoordsHolder[0]
        }
    } else {
        resolvedGlasmioBackdrop
    }

    CompositionLocalProvider(
        LocalGlassSurfaceBrightness provides 1f,
        LocalGlassSurfaceStyle provides GlassSurfaceStyle.Navigation,
    ) {
    Box(
        modifier = modifier.padding(LiquidGlassDropdownShadowPadding),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    val o = offsetPx()
                    translationX = o.x
                    translationY = o.y
                    alpha = if (collapsedVisible) 1f else 0f
                }
                .size(ButtonDiameter)
                .onGloballyPositioned { coords ->
                    buttonCoordsHolder[0] = coords
                    val root = topBandSource?.rootCoordinates?.get(0)
                    if (root != null && root.isAttached && coords.isAttached) {
                        val local = runCatching {
                            root.localPositionOf(coords, Offset.Zero)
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
                    if (!sidebarMorphing() || !collapsedVisible) {
                        val pos = coords.positionInWindow()
                        val bounds = IntRect(
                            left = pos.x.toInt(),
                            top = pos.y.toInt(),
                            right = pos.x.toInt() + coords.size.width,
                            bottom = pos.y.toInt() + coords.size.height,
                        )
                        if (bounds.width > 0 && bounds.height > 0 && bounds != buttonBoundsInWindow) {
                            buttonBoundsInWindow = bounds
                        }
                    }
                }
                .then(if (collapsedVisible && glassOn) buttonHighlight.gestureModifier else Modifier),
        ) {
            key(glassOn) {
                if (glassOn) {
                    // 1:1 Glasmio 原生导航圆钮材质、外投影与按压弹性（layerBlock 直传进 navigationGlassBackground，与 GlasmioIconButton 一致）
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = materialVisible }
                            .navigationGlassBackground(
                                backdrop = triggerButtonBackdrop,
                                shape = buttonShapeProvider,
                                containerColor = glassColors.container,
                                navigationMaterial = true,
                                innerShadows = innerShadows,
                                isDark = materialContext.isDark,
                                containerAlphaMultiplier = 1.25f,
                                materialContext = materialContext,
                                pressProgressState = pressProgressState,
                                appearance = appearance,
                                material = null,
                                shadowAlpha = 1f,
                                layerBlock = buttonDragLayerBlock,
                            )
                            .then(buttonHighlight.modifier),
                    )
                } else {
                    val frostedEffects: BackdropEffectScope.() -> Unit = remember(frostedScale) {
                        {
                            val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale.coerceIn(0f, 2f)
                            if (radiusPx > 0.01f) blur(radiusPx)
                        }
                    }
                    val frostedSurfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
                        remember(frostedSurfaceColor) {
                            { drawRect(frostedSurfaceColor) }
                        }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(buttonShape)
                            .drawBackdrop(
                                backdrop = resolvedGlasmioBackdrop,
                                shape = buttonShapeProvider,
                                effects = frostedEffects,
                                highlight = null,
                                shadow = null,
                                onDrawBackdrop = DefaultOnDrawBackdrop,
                                onDrawSurface = frostedSurfaceDraw,
                            )
                            .border(TitleBarFrostedBorderWidth, frostedBorderColor, buttonShape),
                    )
                }
            }

            if (triggerIcon != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer(buttonDragLayerBlock)
                        .clip(CircleShape)
                        .drawWithContent {
                            if (collapsedVisible && size.width > 0f && size.height > 0f) {
                                iconPortalLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(iconPortalLayer)
                            } else if (collapsedVisible) {
                                drawContent()
                            }
                        }
                        .then(
                            if (onExpand != null) {
                                Modifier
                                    .dropdownTriggerGesture(
                                        state = triggerGesture,
                                        expanded = { show },
                                        onTap = expandAction,
                                        onExpand = expandAction,
                                    )
                                    .semantics {
                                        role = Role.Button
                                        onSemanticsClick {
                                            expandAction()
                                            true
                                        }
                                    }
                            } else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = triggerIcon,
                        contentDescription = triggerContentDescription,
                        modifier = Modifier.size(triggerIconSize),
                        tint = triggerIconTint,
                    )
                }
            }
        }
    }
    }

    // 统一双水滴液态玻璃展开层（独立注册到同窗口 OverlayHost，zIndex=2f 压在顶栏圆钮之上，零跨窗闪帧）
    SonifyLiquidMorphMenu(
        show = show,
        onDismissRequest = { onDismiss?.invoke() },
        onDismissFinished = {
            morphActive = false
            coroutineScope.launch { fraction.snapTo(0f) }
        },
        glasmioBackdrop = resolvedGlasmioBackdrop,
        anchorBoundsInWindow = buttonBoundsInWindow,
        positionProvider = titleBarDropdownPositionProvider(),
        alignment = PopupPositionProvider.Align.End,
        sourceHasGlassBackground = true,
        sourceMaterial = null,
        sourceFrostRadius = null,
        sourcePortal = triggerPortal,
        minWidth = TitleMenuMinWidth,
        contentPadding = PaddingValues(0.dp),
        dragSelectState = dragSelectState,
        zIndex = 2f,
        onMorphActiveChanged = { active -> morphActive = active },
        onMorphFraction = { progress ->
            coroutineScope.launch { fraction.snapTo(progress) }
        },
    ) {
        val scrollState = rememberScrollState()
        val activeDragSelect = LocalDropdownPanelDragSelect.current
        LaunchedEffect(scrollState, activeDragSelect) {
            snapshotFlow { scrollState.maxValue <= 1 }
                .collect { fits -> activeDragSelect?.fitsOnScreen = fits }
        }
        Column(
            modifier = Modifier
                .widthIn(min = TitleMenuMinWidth, max = TitleMenuMaxWidth)
                .width(IntrinsicSize.Max)
                .verticalScroll(scrollState)
                .padding(vertical = 8.dp),
            content = content,
        )
    }
}

/**
 * 顶栏菜单里的一行：不挂 clickable，命中 + 执行 + 高亮统一由面板手势层驱动，
 * 支持按住不松手跨行滑选与自适应宽度。
 */
@Composable
fun LiquidGlassDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (() -> Unit)? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val isLightTheme = !isDropdownDarkTheme()
    val textColor = if (isLightTheme) Color(0xFF1A1A1A) else Color(0xFFE8E4DE)
    val rowShape = squircle(17.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(rowShape)
            .dropdownPanelEntry(enabled = enabled, highlightShape = rowShape, action = onClick)
            .semantics {
                role = Role.Button
                onSemanticsClick {
                    if (enabled) {
                        onClick()
                        true
                    } else {
                        false
                    }
                }
            }
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 14.dp, vertical = 10.5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                icon()
                Spacer(modifier = Modifier.size(10.dp))
            }
            Text(
                text = text,
                fontSize = 15.6.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                Spacer(modifier = Modifier.size(6.dp))
                trailing()
            }
            Spacer(modifier = Modifier.size(8.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_checkmark),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
            )
        }
    }
}
