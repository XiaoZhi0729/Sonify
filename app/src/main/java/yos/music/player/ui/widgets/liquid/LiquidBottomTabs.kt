package yos.music.player.ui.widgets.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.NativeControlLensStyle
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.nativeControlLens
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.ProvideGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.shadow.Shadow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import yos.music.player.code.utils.others.GlassDiagnostics
import yos.music.player.code.utils.others.GlassProbe
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.isFlamingoInDarkMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private val BottomBarHeight = 58.dp
private val BottomBarInnerPadding = 4.dp
private val BottomBarIndicatorHeight = 50.dp

/**
 * 判定底栏静止态门禁纯函数（保留供既有单测 [LiquidBottomTabsIdleGateTest] 验证）。
 */
internal fun shouldActivateBottomTabGlassIndicator(
    solidCapsule: Boolean,
    containerGlassEnabled: Boolean,
    hiddenProducerEnabled: Boolean,
    tabGlassEnabled: Boolean,
    isPressed: Boolean,
    pressProgress: Float,
    velocity: Float,
    scaleX: Float,
    scaleY: Float,
    animatedValue: Float,
    currentIndex: Int,
    selectedIndex: Int,
    panelOffset: Float,
): Boolean {
    if (solidCapsule) return false
    if (!containerGlassEnabled || !hiddenProducerEnabled || !tabGlassEnabled) return true
    return isPressed ||
        pressProgress > 0.001f ||
        abs(velocity) > 0.001f ||
        abs(scaleX - 1f) > 0.001f ||
        abs(scaleY - 1f) > 0.001f ||
        abs(animatedValue - currentIndex.toFloat()) > 0.001f ||
        abs(animatedValue - selectedIndex.toFloat()) > 0.001f ||
        abs(panelOffset) > 0.01f
}

/**
 * Sonify 底部液态玻璃导航条（按 D7 & D8 迁移至 Glasmio 0.1.6 原生管线）：
 * - 外壳 1:1 采用 Glasmio `navigationGlassBackground` + `layerBackdrop(ownBarBackdrop, reuseContent = true)`，
 *   去除旧 Backdrop 手工描边/外层裁切/双层自定义材质；
 * - 选中指示器 1:1 采用 Glasmio `nativeControlLens(NativeControlLensStyle.TabBarIndicator)` + 独立
 *   `tabsBackdrop` 选中内容源（避免双重折射）+ `SonifyNavigationTabMotion` UIKit 四组弹簧与 `_UIFlexInteraction` 弹性形变；
 * - 保留 Sonify 定制布局高度（58dp）、迷你播放器过渡联动、动态 `containerTintProvider` 与磨砂胶囊回退。
 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    onTabReselected: () -> Unit = {},
    backdrop: GlasmioBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    enableInteractiveHighlight: Boolean = true,
    /** 无玻璃材质的磨砂胶囊回退（关闭「工具栏液态玻璃」时启用）。 */
    solidCapsule: Boolean = false,
    /** 底栏容器玻璃开关（消融位 navcontainer）。 */
    containerGlassEnabled: Boolean = true,
    /** 隐形选中内容源行开关（消融位 navhidden）。 */
    hiddenProducerEnabled: Boolean = true,
    /** Tab 透镜玻璃开关（消融位 navtab）。 */
    tabGlassEnabled: Boolean = true,
    /** 容器玻璃面的动态提取色 tint（绘制期通过 Glasmio `overlayColorProvider` 无重组合成）。 */
    containerTintProvider: (() -> Color)? = null,
    @Suppress("UNUSED_PARAMETER") freezeSample: (() -> Boolean)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val materialContext = rememberGlassMaterialContext()
    val colors = materialContext.colors
    val appearance = LocalGlassAppearance.current
    val isDark = materialContext.isDark
    val isLight = !isDark
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor = colors.container
    val solidCapsuleColor =
        if (isLight) Color.White.copy(0.85f) else Color(0xFF1C1C1E).copy(0.55f)

    val useNativeTabLens =
        !solidCapsule && tabGlassEnabled && hiddenProducerEnabled && appearance.usesRefraction && isRuntimeShaderSupported()
    val navigationInnerShadows = rememberNavigationInnerShadows(
        enabled = appearance.usesBackdrop && !solidCapsule && containerGlassEnabled,
        renderScale = 0.5f,
    )

    GlassDiagnostics.state(
        "bottom_tabs_gate",
        "solid=$solidCapsule container=$containerGlassEnabled tab=$tabGlassEnabled hidden=$hiddenProducerEnabled " +
            "navContainer=${GlassProbe.current.navContainerGlass} navSample=${GlassProbe.current.navContainerSample} " +
            "navTab=${GlassProbe.current.navTabGlass} barBlur=${SettingsLibrary.BarBlurEffect}",
    )

    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)
    val tabsBackdrop = rememberLayerBackdrop()
    val ownBarBackdrop = rememberLayerBackdrop()
    val sourceBackdrop = if (containerGlassEnabled) {
        rememberCombinedBackdrop(backdrop, ownBarBackdrop)
    } else {
        backdrop
    }

    val dragCoordinateSpace = remember { mutableStateOf<LayoutCoordinates?>(null) }

    ProvideGlassMaterialContext(materialContext) {
        BoxWithConstraints(
            modifier = modifier
                .height(BottomBarHeight)
                .onGloballyPositioned { dragCoordinateSpace.value = it },
            contentAlignment = Alignment.CenterStart,
        ) {
            val safeTabsCount = tabsCount.coerceAtLeast(1)
            val maxTabIndex = (safeTabsCount - 1).coerceAtLeast(0)
            val density = LocalDensity.current
            val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
            val fullWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val paddingPx = with(density) { BottomBarInnerPadding.toPx() }
            val indicatorHeightPx = with(density) { BottomBarIndicatorHeight.toPx() }
            val tabWidth = ((fullWidthPx - paddingPx * 2f) / safeTabsCount).coerceAtLeast(1f)

            GlassDiagnostics.state(
                "bottom_tabs_layout",
                "width=${constraints.maxWidth} height=${constraints.maxHeight} tabs=$safeTabsCount " +
                    "tabsBackdrop=${System.identityHashCode(tabsBackdrop)}",
            )

            val animationScope = rememberCoroutineScope()
            val latestSelectedTabIndex = rememberUpdatedState(selectedTabIndex)
            val latestOnTabSelected = rememberUpdatedState(onTabSelected)
            val latestOnTabReselected = rememberUpdatedState(onTabReselected)
            val currentFullWidthPx = rememberUpdatedState(fullWidthPx)
            val currentTabWidthPx = rememberUpdatedState(tabWidth)
            val currentPaddingPx = rememberUpdatedState(paddingPx)

            val offsetAnimation = remember { Animatable(0f) }
            val panelOffset by remember(density, fullWidthPx, paddingPx) {
                derivedStateOf {
                    val fraction = (offsetAnimation.value / fullWidthPx).fastCoerceIn(-1f, 1f)
                    paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }

            fun logicalTouchX(position: Offset): Float =
                (if (isLtr) position.x else currentFullWidthPx.value - position.x) - currentPaddingPx.value

            fun tabCenterPx(index: Float, width: Float = currentTabWidthPx.value): Float =
                (index + 0.5f) * width

            fun touchedIndex(logicalX: Float): Int {
                val width = currentTabWidthPx.value.coerceAtLeast(1f)
                return ((logicalX - width / 2f) / width).fastRoundToInt().fastCoerceIn(0, maxTabIndex)
            }

            val selectionMotion = remember(animationScope, safeTabsCount, isLtr, density.density, indicatorHeightPx) {
                var touchAnchor = 0f
                var pressedIndex = -1
                var offsetJob: Job? = null
                fun settlePlatter() {
                    offsetJob?.cancel()
                    offsetJob = animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                }
                val initialIndex = latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex)
                SonifyNavigationTabMotion(
                    animationScope = animationScope,
                    isTopBar = false,
                    density = density.density,
                    initialCenterPx = tabCenterPx(initialIndex.toFloat(), tabWidth),
                    initialWidthPx = tabWidth,
                    heightPx = indicatorHeightPx,
                    dragCoordinateSpace = { dragCoordinateSpace.value },
                    onDragStarted = { position ->
                        val width = currentTabWidthPx.value
                        val logicalX = logicalTouchX(position)
                        pressedIndex = touchedIndex(logicalX)
                        val center = tabCenterPx(pressedIndex.toFloat(), width)
                        touchAnchor = ((logicalX - center) / width).coerceIn(-0.5f, 0.5f)
                        moveTo(center, width)
                    },
                    onDragStopped = { position, isTap ->
                        val width = currentTabWidthPx.value
                        val target = touchedIndex(logicalTouchX(position))
                        moveTo(tabCenterPx(target.toFloat(), width), width)
                        val currentSelected = latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex)
                        if (target != currentSelected) {
                            latestOnTabSelected.value(target)
                        } else if (isTap && pressedIndex == target) {
                            latestOnTabReselected.value()
                        }
                        settlePlatter()
                    },
                    onDragCancelled = {
                        val width = currentTabWidthPx.value
                        val currentSelected = latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex)
                        moveTo(tabCenterPx(currentSelected.toFloat(), width), width)
                        settlePlatter()
                    },
                    onDrag = { position, displacement ->
                        val width = currentTabWidthPx.value
                        val minCenter = tabCenterPx(0f, width)
                        val maxCenter = tabCenterPx(maxTabIndex.toFloat(), width)
                        val center = (logicalTouchX(position) - touchAnchor * width)
                            .coerceIn(minCenter, maxCenter)
                        moveTo(center, width, tracking = true)
                        offsetJob?.cancel()
                        offsetJob = animationScope.launch {
                            offsetAnimation.snapTo(displacement.x)
                        }
                    },
                )
            }

            // 宽度或 Tab 数变化时瞬间对齐，路由外部切换时弹簧滑向新 Tab
            val previousTabWidth = remember(selectionMotion) { mutableStateOf(tabWidth) }
            LaunchedEffect(selectionMotion, tabWidth, maxTabIndex) {
                if (previousTabWidth.value != tabWidth) {
                    previousTabWidth.value = tabWidth
                    val idx = latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex)
                    selectionMotion.snapTo(tabCenterPx(idx.toFloat(), tabWidth), tabWidth)
                }
                snapshotFlow { latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex) }
                    .collectLatest { index ->
                        if (!selectionMotion.isDragging) {
                            selectionMotion.moveTo(tabCenterPx(index.toFloat(), tabWidth), tabWidth)
                        }
                    }
            }

            val interactiveHighlight = remember(
                animationScope,
                isLtr,
                fullWidthPx,
                paddingPx,
                selectionMotion,
            ) {
                InteractiveHighlight(
                    animationScope = animationScope,
                    position = { size, _ ->
                        val tabCenter = if (isLtr) {
                            paddingPx + selectionMotion.centerPx
                        } else {
                            fullWidthPx - paddingPx - selectionMotion.centerPx
                        }
                        Offset(
                            x = tabCenter + panelOffset,
                            y = size.height / 2f,
                        )
                    },
                )
            }

            // 1:1 Glasmio 外壳按压鼓起弹簧（puffPressSpring / puffReleaseSpring）
            val expandedWidthDp = fullWidthPx / density.density
            val platterLengthDp = maxOf(expandedWidthDp, BottomBarHeight.value)
            val flexSpringProgress = if (platterLengthDp < 120f) 0f else ((platterLengthDp - 44f) / 116f).coerceIn(0f, 1f)
            val puffPressSpring = remember(flexSpringProgress) {
                val response = .262 + (.314 - .262) * flexSpringProgress
                spring<Float>(.625f, (4.0 * PI * PI / (response * response)).toFloat(), .001f)
            }
            val puffReleaseSpring = remember(flexSpringProgress) {
                val response = .4 + (.36 - .4) * flexSpringProgress
                spring<Float>(
                    lerp(.375f, .6f, flexSpringProgress),
                    (4.0 * PI * PI / (response * response)).toFloat(),
                    .001f,
                )
            }
            val pressed = interactiveHighlight.isPressed
            val platterPuff = animateFloatAsState(
                targetValue = if (pressed) 1f else 0f,
                animationSpec = if (pressed) puffPressSpring else puffReleaseSpring,
                visibilityThreshold = .001f,
                label = "SonifyNavigationPlatterPress",
            )
            val panelPressScale = remember(platterPuff, expandedWidthDp) {
                derivedStateOf {
                    sonifyNavigationPlatterPressScale(
                        expandedWidthDp = expandedWidthDp,
                        expandedHeightDp = BottomBarHeight.value,
                        pressProgress = platterPuff.value,
                    )
                }
            }
            val pressLayerBlock: GraphicsLayerScope.() -> Unit = remember(panelPressScale) {
                {
                    if (GlassProbe.current.navContainerLayer) {
                        val scale = panelPressScale.value
                        scaleX = scale
                        scaleY = scale
                    }
                }
            }
            val panelTranslationLayer: GraphicsLayerScope.() -> Unit = remember(density, fullWidthPx, paddingPx) {
                { translationX = panelOffset }
            }

            val containerCapsuleShape = remember { { Capsule() } }
            val frostedScale = frostedBlurScale
            val containerFallbackDraw: DrawScope.() -> Unit = remember(containerColor) {
                {
                    drawRect(containerColor)
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) drawRect(tint)
                    }
                }
            }
            val fallbackIndicatorBehind = remember(
                selectionMotion,
                isLight,
                isLtr,
                fullWidthPx,
                paddingPx,
                useNativeTabLens,
            ) {
                Modifier.drawBehind {
                    if (useNativeTabLens) return@drawBehind
                    val inset = BottomBarInnerPadding.toPx()
                    val pillHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                    val pillWidth = selectionMotion.widthPx.coerceAtLeast(0f)
                    val maxX = (size.width - inset * 2f - pillWidth).coerceAtLeast(0f)
                    val centerInContent = if (isLtr) {
                        selectionMotion.centerPx
                    } else {
                        (size.width - inset * 2f) - selectionMotion.centerPx
                    }
                    val x = inset + (centerInContent - pillWidth / 2f).coerceIn(0f, maxX)
                    val corner = CornerRadius(pillHeight / 2f, pillHeight / 2f)
                    val pillTopLeft = Offset(x, inset)
                    val pillSize = Size(pillWidth, pillHeight)
                    drawRoundRect(
                        color = if (isLight) Color.Black.copy(0.10f) else Color.White.copy(0.10f),
                        topLeft = pillTopLeft,
                        size = pillSize,
                        cornerRadius = corner,
                    )
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) {
                            drawRoundRect(
                                color = tint,
                                topLeft = pillTopLeft,
                                size = pillSize,
                                cornerRadius = corner,
                            )
                        }
                    }
                }
            }

            val hiddenLayerBackdropModifier = remember(tabsBackdrop) {
                Modifier.layerBackdrop(tabsBackdrop).drawWithContent {
                    // 仅在 LayerBackdrop 录制离屏内容时绘制，主画布完全零开销。
                    if (drawContext.graphicsLayer === tabsBackdrop.graphicsLayer) drawContent()
                }
            }
            val lensSourceAccentFilter = remember(accentColor) { ColorFilter.tint(accentColor) }
            val visibleTabContentScale = remember { { 1f } }
            val lensSourceTabContentScale = remember(selectionMotion) {
                { lerp(1f, 1.16f, selectionMotion.pressProgress) }
            }
            val directAccentProvider = remember(useNativeTabLens) { { !useNativeTabLens } }

            // Layer 1: 玻璃底板外壳（严禁在外层加 .clip(Capsule()) 以保留原生 navigationGlassDropShadow）
            key(solidCapsule, containerGlassEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BottomBarHeight)
                        .graphicsLayer(panelTranslationLayer)
                        .then(
                            when {
                                solidCapsule -> Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = containerCapsuleShape,
                                    effects = { blur(12.dp.toPx() * frostedScale) },
                                    shadow = { if (GlassProbe.current.navContainerShadow) Shadow.Default else null },
                                    layerBlock = pressLayerBlock,
                                    onDrawSurface = {
                                        drawRect(solidCapsuleColor)
                                        latestContainerTintProvider.value?.invoke()?.let { tint ->
                                            if (tint.alpha > 0.005f) drawRect(tint)
                                        }
                                    },
                                )
                                !containerGlassEnabled -> Modifier
                                    .graphicsLayer(pressLayerBlock)
                                    .clip(Capsule())
                                    .drawBehind(containerFallbackDraw)
                                else -> Modifier
                                    .then(
                                        if (useNativeTabLens) Modifier.layerBackdrop(ownBarBackdrop, reuseContent = true)
                                        else Modifier,
                                    )
                                    .navigationGlassBackground(
                                        backdrop = backdrop,
                                        shape = containerCapsuleShape,
                                        containerColor = containerColor,
                                        navigationMaterial = appearance.usesBackdrop,
                                        innerShadows = navigationInnerShadows,
                                        isDark = isDark,
                                        materialContext = materialContext,
                                        pressProgressState = selectionMotion.pressProgressState,
                                        layerBlock = pressLayerBlock,
                                        appearance = appearance,
                                        shadowAlpha = if (GlassProbe.current.navContainerShadow) 1f else 0f,
                                        sampleBackdrop = GlassProbe.current.navContainerSample,
                                        overlayColorProvider = containerTintProvider,
                                    )
                            },
                        )
                        .then(if (enableInteractiveHighlight) interactiveHighlight.modifier else Modifier),
                )
            }

            // Layer 2: 可见普通态 Tab 行
            CompositionLocalProvider(
                LocalGlassContentColor provides null,
                LocalLiquidBottomTabScale provides visibleTabContentScale,
                LocalLiquidBottomTabDirectAccent provides directAccentProvider,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BottomBarHeight)
                        .graphicsLayer(panelTranslationLayer)
                        .graphicsLayer(pressLayerBlock)
                        .then(fallbackIndicatorBehind)
                        .padding(BottomBarInnerPadding)
                        .clip(Capsule()),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }

            // Layer 3: 独立隐藏选中内容源（仅在原生 TabBarIndicator 透镜启用时组合，避免双重折射）
            if (useNativeTabLens) {
                CompositionLocalProvider(
                    LocalGlassContentColor provides null,
                    LocalLiquidBottomTabScale provides lensSourceTabContentScale,
                    LocalLiquidBottomTabDirectAccent provides { false },
                ) {
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .alpha(0f)
                            .then(hiddenLayerBackdropModifier)
                            .fillMaxWidth()
                            .height(BottomBarHeight)
                            .graphicsLayer(panelTranslationLayer)
                            .graphicsLayer(pressLayerBlock)
                            .padding(BottomBarInnerPadding)
                            .graphicsLayer(colorFilter = lensSourceAccentFilter),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                }
            }

            // Layer 4: 1:1 Glasmio TabBarIndicator 原生控件透镜（静止期为原生 iOS 27 亮暗矩阵胶囊，按压/拖动升起为水滴放大镜）
            if (useNativeTabLens) {
                val indicatorBackdropLayerBlock: GraphicsLayerScope.() -> Unit = remember(
                    selectionMotion,
                    panelPressScale,
                    isLtr,
                ) {
                    {
                        scaleX = panelPressScale.value * selectionMotion.scaleX
                        scaleY = panelPressScale.value * selectionMotion.scaleY
                        translationX = if (isLtr) selectionMotion.flexOffsetPx else -selectionMotion.flexOffsetPx
                    }
                }
                Box(
                    modifier = Modifier
                        .align(AbsoluteAlignment.CenterLeft)
                        .graphicsLayer {
                            val tabCenter = if (isLtr) {
                                paddingPx + selectionMotion.centerPx
                            } else {
                                fullWidthPx - paddingPx - selectionMotion.centerPx
                            }
                            val panelCenter = fullWidthPx / 2f
                            translationX =
                                panelCenter + (tabCenter - panelCenter) * panelPressScale.value +
                                    panelOffset - size.width / 2f
                        }
                        .height(BottomBarIndicatorHeight)
                        .layout { measurable, constraints ->
                            val w = selectionMotion.widthPx.roundToInt().coerceAtLeast(1)
                            val child = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(child.width, child.height) { child.place(0, 0) }
                        }
                        .clearAndSetSemantics {},
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .sonifyTabLensGeometry { selectionMotion.pressProgress }
                            .drawPlainBackdrop(
                                backdrop = sourceBackdrop,
                                shape = containerCapsuleShape,
                                effects = {
                                    nativeControlLens(
                                        style = NativeControlLensStyle.TabBarIndicator,
                                        liftProgress = selectionMotion.pressProgress,
                                        isDark = isDark,
                                        liftedContent = tabsBackdrop,
                                    )
                                },
                                layerBlock = indicatorBackdropLayerBlock,
                            ),
                    )
                }
            }

            // Layer 5: 整条静止手势命中层（任意 Tab 按下即刻抬起透镜并支持全栏横向滑动切页）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BottomBarHeight)
                    .graphicsLayer(panelTranslationLayer)
                    .then(
                        selectionMotion.gestureModifier(
                            highlight = if (enableInteractiveHighlight) interactiveHighlight else null,
                        ),
                    ),
            )

            // Layer 6: 首次挂载 2 帧预热 TabBarIndicator Vulkan 管线，消除首次冷触摸卡顿
            if (useNativeTabLens) {
                var warmed by remember { mutableStateOf(false) }
                if (!warmed) {
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        withFrameNanos { warmed = true }
                    }
                    Box(
                        Modifier
                            .size(8.dp, 8.dp)
                            .clearAndSetSemantics { }
                            .graphicsLayer { alpha = 0.004f }
                            .drawPlainBackdrop(
                                backdrop = emptyBackdrop(),
                                shape = containerCapsuleShape,
                                effects = {
                                    nativeControlLens(
                                        style = NativeControlLensStyle.TabBarIndicator,
                                        liftProgress = 0.5f,
                                        isDark = isDark,
                                        liftedContent = emptyBackdrop(),
                                    )
                                },
                            ),
                    )
                }
            }
        }
    }
}

/** 过渡期旧 `com.kyant.backdrop.Backdrop` 重载（Phase 4.3 / 5.5 调用方迁移完成后移除）。 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    onTabReselected: () -> Unit = {},
    backdrop: LegacyBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    enableInteractiveHighlight: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    hiddenProducerEnabled: Boolean = true,
    tabGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidBottomTabs(
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        onTabReselected = onTabReselected,
        backdrop = rememberGlasmioBackdrop(backdrop),
        tabsCount = tabsCount,
        modifier = modifier,
        enableInteractiveHighlight = enableInteractiveHighlight,
        solidCapsule = solidCapsule,
        containerGlassEnabled = containerGlassEnabled,
        hiddenProducerEnabled = hiddenProducerEnabled,
        tabGlassEnabled = tabGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
        content = content,
    )
}

/**
 * 紧凑态底栏左右圆形按钮（1:1 复刻 Glasmio `navigationGlassBackground` + `applyGlassDragScale` + 原生投影）。
 */
@Composable
fun LiquidCompactNavigationButton(
    onClick: () -> Unit,
    backdrop: GlasmioBackdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    @Suppress("UNUSED_PARAMETER") freezeSample: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val materialContext = rememberGlassMaterialContext()
    val colors = materialContext.colors
    val appearance = LocalGlassAppearance.current
    val isDark = materialContext.isDark
    val isLight = !isDark
    val containerColor = colors.container
    val solidCapsuleColor =
        if (isLight) Color.White.copy(0.85f) else Color(0xFF1C1C1E).copy(0.55f)
    val navigationInnerShadows = rememberNavigationInnerShadows(
        enabled = appearance.usesBackdrop && !solidCapsule && containerGlassEnabled,
        renderScale = 0.5f,
    )

    val interactionSource = remember { MutableInteractionSource() }
    val hapticFeedback = LocalHapticFeedback.current
    val animationScope = rememberCoroutineScope()
    val latestOnClick = rememberUpdatedState(onClick)
    val latestEnabled = rememberUpdatedState(enabled)
    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)
    val performClick = remember(hapticFeedback) {
        {
            if (latestEnabled.value) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                latestOnClick.value()
            }
        }
    }
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val pressProgressState = remember(interactiveHighlight) {
        derivedStateOf { interactiveHighlight.pressProgress }
    }
    val buttonLayerBlock: GraphicsLayerScope.() -> Unit = remember(interactiveHighlight) {
        {
            applyGlassDragScale(
                pressProgress = interactiveHighlight.pressProgress,
                offset = interactiveHighlight.offset,
                nativeButtonLift = true,
                allowPressOvershoot = true,
            )
        }
    }
    val containerCapsuleShape = remember { { Capsule() } }
    val frostedScale = frostedBlurScale
    val containerFallbackDraw: DrawScope.() -> Unit = remember(containerColor) {
        {
            drawRect(containerColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }

    ProvideGlassMaterialContext(materialContext) {
        key(solidCapsule, containerGlassEnabled) {
            Box(
                modifier = modifier
                    .then(
                        when {
                            solidCapsule -> Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = containerCapsuleShape,
                                effects = { blur(12.dp.toPx() * frostedScale) },
                                shadow = { if (GlassProbe.current.navContainerShadow) Shadow.Default else null },
                                layerBlock = buttonLayerBlock,
                                onDrawSurface = {
                                    drawRect(solidCapsuleColor)
                                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                                        if (tint.alpha > 0.005f) drawRect(tint)
                                    }
                                },
                            )
                            !containerGlassEnabled -> Modifier
                                .graphicsLayer(buttonLayerBlock)
                                .clip(Capsule())
                                .drawBehind(containerFallbackDraw)
                            else -> Modifier.navigationGlassBackground(
                                backdrop = backdrop,
                                shape = containerCapsuleShape,
                                containerColor = containerColor,
                                navigationMaterial = appearance.usesBackdrop,
                                innerShadows = navigationInnerShadows,
                                isDark = isDark,
                                materialContext = materialContext,
                                pressProgressState = pressProgressState,
                                layerBlock = buttonLayerBlock,
                                appearance = appearance,
                                shadowAlpha = if (GlassProbe.current.navContainerShadow) 1f else 0f,
                                sampleBackdrop = GlassProbe.current.navContainerSample,
                                overlayColorProvider = containerTintProvider,
                            )
                        },
                    )
                    .then(if (enabled) interactiveHighlight.modifier else Modifier)
                    .then(
                        // Disabled clickable 节点在 Compose 中依然会拦截 down，全宽底栏持有手势时彻底移除输入节点
                        if (enabled) {
                            Modifier
                                .semantics {
                                    onClick { performClick(); true }
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = performClick,
                                )
                                .then(interactiveHighlight.gestureModifier)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}

/** 过渡期旧 `com.kyant.backdrop.Backdrop` 重载（Phase 4.3 / 5.5 调用方迁移完成后移除）。 */
@Composable
fun LiquidCompactNavigationButton(
    onClick: () -> Unit,
    backdrop: LegacyBackdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    LiquidCompactNavigationButton(
        onClick = onClick,
        backdrop = rememberGlasmioBackdrop(backdrop),
        modifier = modifier,
        enabled = enabled,
        solidCapsule = solidCapsule,
        containerGlassEnabled = containerGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
        content = content,
    )
}
