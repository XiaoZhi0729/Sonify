package yos.music.player.ui.widgets.basic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.GlassColors
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassPressHighlight
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LocalBottomControlContact
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NativeControlLensStyle
import io.github.neoruaa.glasmio.glass.nativeControlLens
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.navigationPanelCenterOffset
import io.github.neoruaa.glasmio.glass.navigationPressScale
import io.github.neoruaa.glasmio.glass.rememberBottomControlContactMember
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.ProvideGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.sampleBackdropLuminance
import io.github.neoruaa.glasmio.glass.warmupNativeSheetGlass
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight
import kotlinx.coroutines.launch
import yos.music.player.ui.widgets.liquid.SonifyNavigationTabMotion
import yos.music.player.ui.widgets.liquid.sonifyTabLensGeometry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Immutable
private data class SonifyStableGlassTabItems<T>(
    val values: List<GlasmioTabItem<T>>,
)

private data class SonifyNavSurfaceGeometry(
    val layoutSize: Size,
    val visualSize: Size,
    val compactInset: Float,
)

private val LocalSonifyDemoTabScale = staticCompositionLocalOf { { 1f } }

// Several layers share the same animated bounds. Remeasure only when a pixel changes.
private fun navigationPixelSize(size: () -> IntSize): Modifier {
    val pixels = derivedStateOf(size)
    return Modifier.layout { measurable, constraints ->
        val target = pixels.value
        val width = constraints.constrainWidth(target.width)
        val height = constraints.constrainHeight(target.height)
        val child = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { child.placeRelative(0, 0) }
    }
}

private val SonifyExpandedIconSize = 28.dp
private val SonifyExpandedItemHeight = 50.dp
private val SonifyExpandedItemMinWidth = 75.dp
private val SonifyIconClearance = 4.dp

private data class SonifyNavTabGeometry(val widthPx: Float, val stepPx: Float) {
    fun center(index: Float): Float = widthPx / 2f + index * stepPx

    fun labelMaxWidth(itemCount: Int, density: Density): Dp = with(density) {
        val available = if (itemCount > 1) minOf(widthPx, stepPx) else widthPx
        (available.toDp() - 4.dp).coerceAtLeast(1.dp)
    }
}

private fun sonifyNavTabGeometry(
    contentWidthPx: Float,
    itemCount: Int,
    minimumWidthPx: Float,
    protectedIconRadiusPx: Float,
): SonifyNavTabGeometry {
    val availableWidth = contentWidthPx.coerceAtLeast(1f)
    val maximumWidth = if (itemCount > 1) {
        (2f * (availableWidth - (itemCount - 1) * protectedIconRadiusPx) / (itemCount + 1))
            .coerceIn(1f, availableWidth)
    } else {
        availableWidth
    }
    val width = (availableWidth / itemCount)
        .coerceAtLeast(minimumWidthPx)
        .coerceAtMost(maximumWidth)
    val step = if (itemCount > 1) (availableWidth - width) / (itemCount - 1) else 0f
    return SonifyNavTabGeometry(width, step)
}

private val SonifyNavLabelStyle: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = IosTypography.caption.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
    )

private fun Modifier.sonifyNavContentPadding(vertical: () -> Dp): Modifier = layout { measurable, constraints ->
    val inset = vertical().roundToPx().coerceIn(0, constraints.maxHeight / 2)
    val placeable = measurable.measure(constraints.offset(vertical = -2 * inset))
    layout(placeable.width, constraints.maxHeight) { placeable.placeRelative(0, inset) }
}

private fun sonifyMorphSurfaceWidthPx(
    fullWidthPx: Float,
    compactWidthPx: Float,
    compactProgress: Float,
): Float = lerp(fullWidthPx, compactWidthPx, compactProgress.coerceIn(0f, 1f))

private fun sonifyNavPlatterPressScale(
    expandedWidth: Float,
    expandedHeight: Float,
    compactSize: Float,
    compactProgress: Float,
    pressProgress: Float,
): Float {
    fun liftPoints(shortDimension: Float, longDimension: Float): Float =
        if (longDimension < 120f) 16f else 16f - 12f * ((shortDimension - 44f) / 116f).coerceIn(0f, 1f)

    val expandedLength = maxOf(expandedWidth, expandedHeight)
    val expandedLift = liftPoints(minOf(expandedWidth, expandedHeight), expandedLength)
    val compactLift = liftPoints(compactSize, compactSize)
    val progress = compactProgress.coerceIn(0f, 1f)
    val liftProgress = progress * progress * (3f - 2f * progress)
    val length = lerp(expandedLength, compactSize, compactProgress)
    return navigationPressScale(length, lerp(expandedLift, compactLift, liftProgress), pressProgress)
}

private fun sonifyLensSourceColorFilter(
    colors: GlassColors,
    selectedFilter: State<ColorFilter>,
): State<ColorFilter>? =
    if (colors.accent.alpha == 1f && colors.content.alpha == 1f) null else selectedFilter

/**
 * 手机竖屏 1:1 Glasmio Demo 导航条（复刻 `GlasmioNavigationBar` + 静止态 `TabBarIndicator` 离屏门禁）：
 * - 100% 沿用 Glasmio `BottomNavigationContact` 共享外壳、紧凑液态融合、弹簧与抬升水滴透镜；
 * - 静止滚动期（未按压/拖动/切 Tab 弹簧运动）跳过 4 层超大离屏 `TabBarIndicator`（612×1033 / 640×1088 / 153×115×2）
 *   与隐藏 `tabsBackdrop` 录制行，每帧直省 ~1.6~1.8ms RenderThread 开销；
 *   按压、滑动或切换 Tab 首帧即无缝切入预热好的原生 `nativeControlLens` 水滴放大镜。
 */
@Composable
internal fun <T> SonifyDemoNavigationBar(
    items: List<GlasmioTabItem<T>>,
    selectedKey: T,
    onSelected: (T) -> Unit,
    onReselect: ((T) -> Unit)?,
    onExpand: () -> Unit,
    compactProgress: State<Float>,
    compactSize: Dp,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    onItemBoundsChanged: ((T, Rect) -> Unit)? = null,
    compactItem: GlasmioTabItem<T>? = null,
    onItemIconBoundsChanged: ((T, Rect) -> Unit)? = null,
) {
    require(items.isNotEmpty())
    val compactState = remember(compactProgress) {
        derivedStateOf { compactProgress.value.coerceIn(0f, 1f) }
    }
    val morphing by remember(compactProgress) {
        derivedStateOf { compactProgress.value != 0f && compactProgress.value != 1f }
    }
    val compactMode by remember(compactState) {
        derivedStateOf { compactState.value > 0f }
    }
    val onSelectedState = rememberUpdatedState(onSelected)
    val onReselectState = rememberUpdatedState(onReselect)
    val currentSelectedKey = rememberUpdatedState(selectedKey)
    val stableOnSelected: (T) -> Unit = remember {
        { key -> onSelectedState.value(key) }
    }
    val stableItems = remember(items) { SonifyStableGlassTabItems(items) }
    val tabItems = stableItems.values
    val selectedItemIndex = tabItems.indexOfFirst { it.key == selectedKey }
    val hasSelection = selectedItemIndex >= 0
    val selectedIndex = selectedItemIndex.coerceAtLeast(0)
    val selectedItem = tabItems[selectedIndex]
    val materialContext = rememberGlassMaterialContext()
    val colors = materialContext.colors
    val appearance = LocalGlassAppearance.current
    val isLight = !materialContext.isDark
    val navigationInnerShadows = rememberNavigationInnerShadows(appearance.usesBackdrop, renderScale = 0.5f)
    val containerColor = colors.container
    val tabsBackdrop = rememberLayerBackdrop()
    val ownBarBackdrop = rememberLayerBackdrop()
    val bottomContact = LocalBottomControlContact.current
    val sourceBackdrop = if (bottomContact == null) {
        rememberCombinedBackdrop(backdrop, ownBarBackdrop)
    } else {
        rememberCombinedBackdrop(backdrop, bottomContact.materialBackdrop)
    }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val viewConfiguration = LocalViewConfiguration.current
    val navigationViewConfiguration = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            override val minimumTouchTargetSize = DpSize(
                0.dp,
                viewConfiguration.minimumTouchTargetSize.height,
            )
        }
    }
    val animationScope = rememberCoroutineScope()
    val haptics = rememberTabBarHaptics()
    val onExpandState = rememberUpdatedState(onExpand)
    val selectedIndexState = rememberUpdatedState(selectedIndex)
    val selectedItemIndexState = rememberUpdatedState(selectedItemIndex)
    val tabItemsState = rememberUpdatedState(tabItems)
    val dragCoordinateSpace = remember { mutableStateOf<LayoutCoordinates?>(null) }

    ProvideGlassMaterialContext(materialContext) {
        BoxWithConstraints(
            modifier
                .height(NavigationBarSurfaceHeight)
                .onGloballyPositioned { dragCoordinateSpace.value = it },
            contentAlignment = Alignment.CenterStart,
        ) {
            val density = LocalDensity.current
            val fullWidthPx = constraints.maxWidth.toFloat()
            val compactWidthPx = with(density) { compactSize.toPx() }
            val compactInsetPx = with(density) { (NavigationBarSurfaceHeight - compactSize).toPx() / 2f }
            val expandedHeightPx = with(density) { NavigationBarSurfaceHeight.toPx() }
            val surfaceGeometry = remember(
                compactProgress, fullWidthPx, compactWidthPx, expandedHeightPx, compactInsetPx, density, compactSize,
            ) {
                derivedStateOf {
                    val progress = compactProgress.value
                    val layoutProgress = progress.coerceIn(0f, 1f)
                    SonifyNavSurfaceGeometry(
                        layoutSize = Size(
                            lerp(fullWidthPx, compactWidthPx, layoutProgress),
                            with(density) {
                                androidx.compose.ui.unit.lerp(NavigationBarSurfaceHeight, compactSize, layoutProgress).toPx()
                            },
                        ),
                        visualSize = Size(
                            lerp(fullWidthPx, compactWidthPx, progress).coerceAtLeast(1f),
                            lerp(expandedHeightPx, compactWidthPx, progress).coerceAtLeast(1f),
                        ),
                        compactInset = compactInsetPx * progress,
                    )
                }
            }
            val indicatorSettled by remember(compactState) {
                derivedStateOf { compactState.value >= 1f }
            }
            val surfaceSizeModifier = remember(surfaceGeometry) {
                navigationPixelSize {
                    val size = surfaceGeometry.value.layoutSize
                    IntSize(size.width.roundToInt(), size.height.roundToInt())
                }
            }
            val paddingPx = with(density) { 4.dp.toPx() }
            val expandedTabs = remember(fullWidthPx, paddingPx, density, tabItems.size) {
                sonifyNavTabGeometry(
                    contentWidthPx = fullWidthPx - paddingPx * 2f,
                    itemCount = tabItems.size,
                    minimumWidthPx = with(density) { SonifyExpandedItemMinWidth.toPx() },
                    protectedIconRadiusPx = with(density) {
                        SonifyExpandedIconSize.toPx() / 2f + SonifyIconClearance.toPx()
                    },
                )
            }
            val expandedTabWidthPx = expandedTabs.widthPx
            val labelMaxWidth = expandedTabs.labelMaxWidth(tabItems.size, density)
            val compactInnerWidthPx = (compactWidthPx - paddingPx * 2f).coerceAtLeast(1f)
            val indicatorHeightPx = with(density) { SonifyExpandedItemHeight.toPx() }
            val currentExpandedTabs = rememberUpdatedState(expandedTabs)
            val currentFullWidthPx = rememberUpdatedState(fullWidthPx)
            val currentPaddingPx = rememberUpdatedState(paddingPx)
            val offsetAnimation = remember { Animatable(0f) }
            val selectionPressOrigin = remember { mutableStateOf(true) }

            fun logicalTouchX(position: Offset): Float =
                (if (isLtr) position.x else currentFullWidthPx.value - position.x) - currentPaddingPx.value

            fun touchedIndex(logicalX: Float): Int {
                val geometry = currentExpandedTabs.value
                return ((logicalX - geometry.widthPx / 2f) / geometry.stepPx.coerceAtLeast(1f))
                    .fastRoundToInt().fastCoerceIn(0, tabItemsState.value.lastIndex)
            }

            val selectionMotion = remember(animationScope, tabItems.size, isLtr, density.density, indicatorHeightPx, haptics) {
                var touchAnchor = 0f
                var pressedIndex = -1
                var lastHoveredIndex = -1
                var dragCrossedTab = false
                fun settlePlatter() {
                    animationScope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                }
                SonifyNavigationTabMotion(
                    animationScope = animationScope,
                    isTopBar = false,
                    density = density.density,
                    initialCenterPx = expandedTabs.center(selectedIndex.toFloat()),
                    initialWidthPx = expandedTabWidthPx,
                    heightPx = indicatorHeightPx,
                    dragCoordinateSpace = { dragCoordinateSpace.value },
                    onDragStarted = { position ->
                        selectionPressOrigin.value = compactState.value < 0.05f
                        val geometry = currentExpandedTabs.value
                        val logicalX = logicalTouchX(position)
                        pressedIndex = touchedIndex(logicalX)
                        lastHoveredIndex = pressedIndex
                        dragCrossedTab = false
                        val center = geometry.center(pressedIndex.toFloat())
                        touchAnchor = ((logicalX - center) / geometry.widthPx).coerceIn(-0.5f, 0.5f)
                        moveTo(center, geometry.widthPx)
                    },
                    onDragStopped = { position, isTap ->
                        val compact = compactState.value >= 0.74f
                        val target = if (compact) selectedIndexState.value else touchedIndex(logicalTouchX(position))
                        val geometry = currentExpandedTabs.value
                        moveTo(geometry.center(target.toFloat()), geometry.widthPx)
                        if (compact) {
                            haptics.click()
                            onExpandState.value()
                        } else if (target != selectedItemIndexState.value) {
                            if (!dragCrossedTab) {
                                haptics.click()
                            } else if (target != lastHoveredIndex) {
                                haptics.step()
                            }
                            stableOnSelected(tabItemsState.value[target].key)
                        } else if (isTap && pressedIndex == target) {
                            val reselect = onReselectState.value
                            if (reselect != null) {
                                haptics.click()
                                reselect(tabItemsState.value[target].key)
                            }
                        }
                        lastHoveredIndex = -1
                        dragCrossedTab = false
                        settlePlatter()
                    },
                    onDragCancelled = {
                        lastHoveredIndex = -1
                        dragCrossedTab = false
                        val geometry = currentExpandedTabs.value
                        moveTo(geometry.center(selectedIndexState.value.toFloat()), geometry.widthPx)
                        settlePlatter()
                    },
                    onDrag = { position, displacement ->
                        if (compactState.value < 0.74f) {
                            val geometry = currentExpandedTabs.value
                            val logicalX = logicalTouchX(position)
                            val hoveredIndex = touchedIndex(logicalX)
                            if (lastHoveredIndex >= 0 && hoveredIndex != lastHoveredIndex) {
                                lastHoveredIndex = hoveredIndex
                                dragCrossedTab = true
                                haptics.step()
                            }
                            val center = (logicalX - touchAnchor * geometry.widthPx)
                                .coerceIn(geometry.center(0f), geometry.center(tabItemsState.value.lastIndex.toFloat()))
                            moveTo(center, geometry.widthPx, tracking = true)
                            animationScope.launch { offsetAnimation.snapTo(displacement.x) }
                        }
                    },
                )
            }
            val onUserSelected: (T) -> Unit = remember(selectionMotion, compactState, stableOnSelected, haptics) {
                { key ->
                    selectionPressOrigin.value = compactState.value < 0.05f
                    selectionMotion.press()
                    val reselect = onReselectState.value
                    if (key == currentSelectedKey.value && reselect != null) {
                        haptics.click()
                        reselect(key)
                    } else {
                        if (key != currentSelectedKey.value) {
                            haptics.click()
                        }
                        stableOnSelected(key)
                    }
                    selectionMotion.release()
                }
            }
            val previousExpandedTabs = remember(selectionMotion) { mutableStateOf(expandedTabs) }
            LaunchedEffect(selectedIndex, expandedTabs, selectionMotion) {
                val center = expandedTabs.center(selectedIndex.toFloat())
                if (previousExpandedTabs.value != expandedTabs) {
                    previousExpandedTabs.value = expandedTabs
                    selectionMotion.snapTo(center, expandedTabWidthPx)
                } else if (!selectionMotion.isDragging) {
                    selectionPressOrigin.value = compactState.value < 0.05f
                    selectionMotion.moveTo(center, expandedTabWidthPx)
                }
            }
            val innerGlassVisibilityState = remember(compactState) {
                derivedStateOf { (1f - compactState.value).coerceIn(0f, 1f) }
            }
            val indicatorSizeModifier = remember(
                compactState, selectionMotion, compactInnerWidthPx, compactWidthPx, compactSize, density,
            ) {
                navigationPixelSize {
                    val progress = compactState.value
                    val settled = progress >= 1f
                    val width = if (settled) compactWidthPx else lerp(selectionMotion.widthPx, compactInnerWidthPx, progress)
                    val height = if (settled) compactSize else androidx.compose.ui.unit.lerp(
                        SonifyExpandedItemHeight, compactSize - 8.dp, progress,
                    )
                    IntSize(width.roundToInt(), with(density) { height.roundToPx() })
                }
            }
            val selectionFeedbackEnabled = remember(compactState, selectionPressOrigin) {
                derivedStateOf { selectionPressOrigin.value && compactState.value < 0.05f }
            }
            val selectionPressProgressState = remember(selectionMotion, selectionFeedbackEnabled) {
                derivedStateOf { if (selectionFeedbackEnabled.value) selectionMotion.pressProgress else 0f }
            }
            val interactiveHighlight = remember(
                animationScope, isLtr, fullWidthPx, compactWidthPx, paddingPx, selectionMotion,
            ) {
                InteractiveHighlight(
                    animationScope = animationScope,
                    position = { size, _ ->
                        val progress = compactState.value
                        val expandedTabCenter = selectionMotion.centerPx
                        val tabCenter = if (isLtr) {
                            paddingPx + expandedTabCenter
                        } else {
                            fullWidthPx - paddingPx - expandedTabCenter
                        }
                        val morphCenter = lerp(tabCenter, compactWidthPx / 2f, progress)
                        val fraction = (offsetAnimation.value / fullWidthPx).fastCoerceIn(-1f, 1f)
                        val currentPanelOffset = paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
                        Offset(x = morphCenter + currentPanelOffset, y = size.height / 2f)
                    },
                )
            }
            val commonTransform = remember(surfaceGeometry, fullWidthPx, isLtr) {
                Modifier.graphicsLayer {
                    val geometry = surfaceGeometry.value
                    val fraction = (offsetAnimation.value / fullWidthPx).fastCoerceIn(-1f, 1f)
                    translationX = geometry.compactInset * if (isLtr) 1f else -1f
                    translationX += paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
                    scaleX = geometry.visualSize.width / size.width.coerceAtLeast(1f)
                    scaleY = geometry.visualSize.height / size.height.coerceAtLeast(1f)
                    transformOrigin = TransformOrigin(if (isLtr) 0f else 1f, 0.5f)
                }
            }
            val tabContentAlpha = remember {
                { (1f - compactState.value).coerceIn(0f, 1f) }
            }
            val pressProgressState = selectionMotion.pressProgressState
            val expandedWidth = fullWidthPx / density.density
            val platterLength = if (compactMode) compactSize.value else maxOf(expandedWidth, NavigationBarSurfaceHeight.value)
            val flexSpringProgress = if (platterLength < 120f) 0f else ((platterLength - 44f) / 116f).coerceIn(0f, 1f)
            val puffPressSpring = remember(flexSpringProgress) {
                val response = 0.262 + (0.314 - 0.262) * flexSpringProgress
                spring<Float>(0.625f, (4.0 * PI * PI / (response * response)).toFloat(), 0.001f)
            }
            val puffReleaseSpring = remember(flexSpringProgress) {
                val response = 0.4 + (0.36 - 0.4) * flexSpringProgress
                spring<Float>(
                    lerp(0.375f, 0.6f, flexSpringProgress),
                    (4.0 * PI * PI / (response * response)).toFloat(),
                    0.001f,
                )
            }
            val pressed = interactiveHighlight.isPressed
            val platterPuff = animateFloatAsState(
                targetValue = if (pressed) 1f else 0f,
                animationSpec = if (pressed) puffPressSpring else puffReleaseSpring,
                visibilityThreshold = 0.001f,
                label = "SonifyNavigationPlatterPress",
            )
            val selectedIconColorFilterState: State<ColorFilter> = remember(
                compactState, selectionPressProgressState, colors.accent, colors.content,
            ) {
                derivedStateOf {
                    val compactTint = androidx.compose.ui.graphics.lerp(
                        colors.accent,
                        colors.content,
                        compactState.value,
                    )
                    ColorFilter.tint(
                        androidx.compose.ui.graphics.lerp(
                            compactTint,
                            colors.content,
                            selectionPressProgressState.value,
                        ),
                    )
                }
            }
            val hiddenSelectedIconColorFilterState = sonifyLensSourceColorFilter(
                colors, selectedIconColorFilterState,
            )
            val lensSourceAccentFilter = remember(colors.accent) {
                ColorFilter.tint(colors.accent)
            }
            val lensSourceAccentModifier = remember(lensSourceAccentFilter) {
                Modifier.graphicsLayer(colorFilter = lensSourceAccentFilter)
            }
            val visibleTabContentScale = remember { { 1f } }
            val lensSourceTabContentScale = remember(selectionPressProgressState) {
                { lerp(1f, 1.16f, selectionPressProgressState.value) }
            }
            val selectedContentLateScaleProvider: () -> Float = remember { { 1f } }
            val panelPressScale = remember(platterPuff, compactProgress, expandedWidth, compactSize) {
                derivedStateOf {
                    sonifyNavPlatterPressScale(
                        expandedWidth = expandedWidth,
                        expandedHeight = NavigationBarSurfaceHeight.value,
                        compactSize = compactSize.value,
                        compactProgress = compactProgress.value,
                        pressProgress = platterPuff.value,
                    )
                }
            }
            val pressLayerBlock: GraphicsLayerScope.() -> Unit = remember(panelPressScale) {
                {
                    scaleX = panelPressScale.value
                    scaleY = panelPressScale.value
                }
            }
            val navigationSurfaceSize = remember { mutableStateOf(Size.Zero) }
            val navigationVisualBounds: (Size) -> Rect = remember(
                panelPressScale, surfaceGeometry, fullWidthPx, isLtr, offsetAnimation, paddingPx,
            ) {
                { size ->
                    val scale = panelPressScale.value
                    val geometry = surfaceGeometry.value
                    val physicalWidth = geometry.visualSize.width
                    val physicalHeight = geometry.visualSize.height
                    val fraction = (offsetAnimation.value / fullWidthPx).fastCoerceIn(-1f, 1f)
                    val inset = geometry.compactInset
                    val left = if (isLtr) inset else size.width - physicalWidth - inset
                    val offset = paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
                    val centerX = left + physicalWidth / 2f + offset
                    Rect(
                        centerX - physicalWidth * scale / 2f,
                        (size.height - physicalHeight * scale) / 2f,
                        centerX + physicalWidth * scale / 2f,
                        (size.height + physicalHeight * scale) / 2f,
                    )
                }
            }
            val contactMember = rememberBottomControlContactMember(
                materialPressProgress = { pressProgressState.value },
                visualBounds = navigationVisualBounds,
                sourceSize = { surfaceGeometry.value.visualSize },
                highlight = { size ->
                    val position = interactiveHighlight.highlightPosition(size)
                    GlassPressHighlight(
                        interactiveHighlight.pressProgress,
                        Offset(position.x / size.width.coerceAtLeast(1f), position.y / size.height.coerceAtLeast(1f)),
                    )
                },
            )
            val sharesContactSurface = contactMember?.sharesSurface == true
            val morphLuminanceModifier = remember(
                backdrop, materialContext.luminanceState, morphing, sharesContactSurface, navigationVisualBounds,
                navigationSurfaceSize,
            ) {
                val luminance = materialContext.luminanceState
                if (morphing && !sharesContactSurface && luminance != null) {
                    Modifier.sampleBackdropLuminance(
                        backdrop = backdrop,
                        luminanceState = luminance,
                        sampleBounds = {
                            val size = navigationSurfaceSize.value
                            if (size.isEmpty()) Rect.Zero else navigationVisualBounds(size)
                        },
                    )
                } else {
                    Modifier
                }
            }
            val capsuleShape = remember { { Capsule() } }
            val navigationGlassModifier = if (sharesContactSurface) {
                Modifier.graphicsLayer(pressLayerBlock)
            } else {
                remember(
                    backdrop, containerColor, isLight, navigationInnerShadows,
                    pressProgressState, pressLayerBlock, appearance, materialContext,
                ) {
                    Modifier.navigationGlassBackground(
                        backdrop = backdrop,
                        shape = capsuleShape,
                        containerColor = containerColor,
                        navigationMaterial = appearance.usesBackdrop,
                        innerShadows = navigationInnerShadows,
                        isDark = materialContext.isDark,
                        materialContext = materialContext,
                        pressProgressState = pressProgressState,
                        layerBlock = pressLayerBlock,
                        appearance = appearance,
                    )
                }
            }
            val hiddenLayerBackdropModifier = remember(tabsBackdrop) {
                Modifier.layerBackdrop(tabsBackdrop).drawWithContent {
                    if (drawContext.graphicsLayer === tabsBackdrop.graphicsLayer) drawContent()
                }
            }
            val hiddenSourceSizeModifier = remember(compactState, fullWidthPx, compactWidthPx, compactSize, density) {
                navigationPixelSize {
                    val progress = compactState.value
                    IntSize(
                        sonifyMorphSurfaceWidthPx(fullWidthPx, compactWidthPx, progress).roundToInt(),
                        with(density) {
                            lerp(NavigationBarSurfaceHeight.toPx(), compactSize.toPx(), progress).roundToInt()
                        },
                    )
                }
            }
            val indicatorPositionLayerBlock: GraphicsLayerScope.() -> Unit = remember(
                compactState, offsetAnimation, selectionMotion, panelPressScale, isLtr,
                fullWidthPx, compactWidthPx, paddingPx, compactInnerWidthPx, compactInsetPx, compactProgress,
            ) {
                {
                    val progress = compactState.value
                    val currentWidth = sonifyMorphSurfaceWidthPx(fullWidthPx, compactWidthPx, progress)
                    val expandedTabCenter = selectionMotion.centerPx
                    val tabCenter = if (isLtr) {
                        paddingPx + expandedTabCenter
                    } else {
                        fullWidthPx - paddingPx - expandedTabCenter
                    }
                    val indicatorWidth = if (progress >= 1f) {
                        compactWidthPx
                    } else {
                        lerp(selectionMotion.widthPx, compactInnerWidthPx, progress)
                    }
                    if (progress >= 1f) {
                        val compactOffset = (currentWidth - compactWidthPx).coerceAtLeast(0f) / 2f
                        translationX = compactOffset * if (isLtr) 1f else -1f
                    } else {
                        val targetIndicatorLeft = lerp(
                            tabCenter - indicatorWidth / 2f,
                            compactWidthPx / 2f - indicatorWidth / 2f,
                            progress,
                        )
                        val indicatorLeft = if (progress == 0f) {
                            targetIndicatorLeft
                        } else {
                            targetIndicatorLeft.coerceIn(
                                paddingPx,
                                (currentWidth - paddingPx - indicatorWidth).coerceAtLeast(paddingPx),
                            )
                        }
                        val surfaceBaseLeft = if (isLtr) 0f else fullWidthPx - currentWidth
                        val directionalBase = if (isLtr) 0f else fullWidthPx - indicatorWidth
                        val fraction = (offsetAnimation.value / fullWidthPx).fastCoerceIn(-1f, 1f)
                        translationX = surfaceBaseLeft + indicatorLeft - directionalBase +
                            paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
                        translationX += navigationPanelCenterOffset(
                            indicatorLeft + indicatorWidth / 2f,
                            currentWidth / 2f,
                            panelPressScale.value,
                        )
                    }
                    translationX += compactInsetPx * compactProgress.value * if (isLtr) 1f else -1f
                }
            }
            val indicatorBackdropLayerBlock: GraphicsLayerScope.() -> Unit = remember(
                selectionMotion, innerGlassVisibilityState, selectionFeedbackEnabled, panelPressScale, isLtr,
            ) {
                {
                    val flex = selectionFeedbackEnabled.value
                    scaleX = panelPressScale.value * if (flex) selectionMotion.scaleX else 1f
                    scaleY = panelPressScale.value * if (flex) selectionMotion.scaleY else 1f
                    translationX = if (flex && isLtr) selectionMotion.flexOffsetPx
                    else if (flex) -selectionMotion.flexOffsetPx else 0f
                    alpha = innerGlassVisibilityState.value
                }
            }
            val selectedTabPanelScale: () -> Float = remember(panelPressScale) { { panelPressScale.value } }

            CompositionLocalProvider(
                LocalSonifyDemoTabScale provides visibleTabContentScale,
                LocalViewConfiguration provides navigationViewConfiguration,
            ) {
                Box(
                    modifier = Modifier
                        .then(surfaceSizeModifier)
                        .then(morphLuminanceModifier)
                        .onGloballyPositioned {
                            navigationSurfaceSize.value = it.size.toSize()
                            contactMember?.updateCoordinates(it)
                        },
                ) {
                    key(morphing && !sharesContactSurface) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .then(commonTransform)
                                .then(
                                    if (appearance.usesBackdrop && !sharesContactSurface) {
                                        Modifier.layerBackdrop(
                                            backdrop = ownBarBackdrop,
                                            reuseContent = true,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .then(navigationGlassModifier)
                                .then(if (sharesContactSurface) Modifier else interactiveHighlight.modifier),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .then(surfaceSizeModifier)
                        .then(commonTransform)
                        .then(if (compactMode) Modifier.clearAndSetSemantics {} else Modifier)
                        .padding(horizontal = 4.dp)
                        .sonifyNavContentPadding { 4.dp }
                        .clip(Capsule()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Box(Modifier.fillMaxSize().graphicsLayer(pressLayerBlock)) {
                            SonifyDemoFullTabContent(
                                items = stableItems,
                                selectedKey = selectedKey,
                                onSelected = onUserSelected,
                                enabled = !compactMode,
                                alpha = tabContentAlpha,
                                selectedColorFilter = selectedIconColorFilterState,
                                hideSelectedItem = true,
                                expandedTabWidthPx = expandedTabWidthPx,
                                labelMaxWidth = labelMaxWidth,
                                compactTabWidthPx = compactInnerWidthPx / tabItems.size,
                                compactProgress = compactState,
                                onItemBoundsChanged = onItemBoundsChanged,
                                onItemIconBoundsChanged = onItemIconBoundsChanged,
                            )
                        }
                        if (hasSelection || compactMode) {
                            SonifyMorphingSelectedNavigationItem(
                                item = selectedItem,
                                compactProgress = compactState,
                                fullWidthPx = fullWidthPx,
                                compactWidthPx = compactWidthPx,
                                itemCount = tabItems.size,
                                selectedIndex = selectedIndex,
                                isLtr = isLtr,
                                horizontalInsetPx = paddingPx,
                                expandedTabWidthPx = expandedTabWidthPx,
                                selectedContentLateScale = selectedContentLateScaleProvider,
                                labelAlpha = tabContentAlpha,
                                selectedIconColorFilter = selectedIconColorFilterState,
                                contentColor = colors.content,
                                panelScale = selectedTabPanelScale,
                                iconAlpha = if (compactItem != null) tabContentAlpha else null,
                                onIconBoundsChanged = onItemIconBoundsChanged?.let { callback ->
                                    { bounds -> callback(selectedItem.key, bounds) }
                                },
                            )
                        }
                        if (compactItem != null) {
                            SonifyMorphingSelectedNavigationItem(
                                item = compactItem,
                                compactProgress = compactState,
                                fullWidthPx = fullWidthPx,
                                compactWidthPx = compactWidthPx,
                                itemCount = tabItems.size,
                                selectedIndex = 0,
                                isLtr = isLtr,
                                horizontalInsetPx = paddingPx,
                                expandedTabWidthPx = expandedTabWidthPx,
                                selectedContentLateScale = selectedContentLateScaleProvider,
                                labelAlpha = { 0f },
                                iconAlpha = { compactState.value },
                                selectedIconColorFilter = null,
                                contentColor = colors.content,
                                panelScale = selectedTabPanelScale,
                            )
                        }
                    }
                }
            }

            // 隐藏选中内容源行 + 原生 TabBarIndicator 透镜（1:1 Glasmio 管线，静止与运动态一致）
            if (hasSelection && !indicatorSettled && appearance.usesRefraction) {
                CompositionLocalProvider(
                    LocalSonifyDemoTabScale provides lensSourceTabContentScale,
                    LocalViewConfiguration provides navigationViewConfiguration,
                ) {
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .alpha(0f)
                            .then(hiddenLayerBackdropModifier)
                            .then(hiddenSourceSizeModifier)
                            .then(commonTransform)
                            .graphicsLayer(pressLayerBlock)
                            .padding(horizontal = 4.dp)
                            .sonifyNavContentPadding { 4.dp },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(lensSourceAccentModifier),
                        ) {
                            SonifyDemoFullTabContent(
                                items = stableItems,
                                selectedKey = selectedKey,
                                onSelected = onUserSelected,
                                enabled = false,
                                alpha = tabContentAlpha,
                                selectedColorFilter = selectedIconColorFilterState,
                                hideSelectedItem = true,
                                expandedTabWidthPx = expandedTabWidthPx,
                                labelMaxWidth = labelMaxWidth,
                                compactTabWidthPx = compactInnerWidthPx / tabItems.size,
                                compactProgress = compactState,
                                selectedContentSource = true,
                            )
                            SonifyMorphingSelectedNavigationItem(
                                item = selectedItem,
                                compactProgress = compactState,
                                fullWidthPx = fullWidthPx,
                                compactWidthPx = compactWidthPx,
                                itemCount = tabItems.size,
                                selectedIndex = selectedIndex,
                                isLtr = isLtr,
                                horizontalInsetPx = paddingPx,
                                expandedTabWidthPx = expandedTabWidthPx,
                                selectedContentLateScale = selectedContentLateScaleProvider,
                                labelAlpha = tabContentAlpha,
                                selectedIconColorFilter = hiddenSelectedIconColorFilterState,
                                contentColor = colors.content,
                                selectedContentSource = true,
                            )
                        }
                    }
                }
            }

            if (hasSelection && !indicatorSettled) {
                CompositionLocalProvider(LocalViewConfiguration provides navigationViewConfiguration) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer(indicatorPositionLayerBlock)
                            .then(indicatorSizeModifier),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .sonifyTabLensGeometry {
                                    if (appearance.usesRefraction) selectionPressProgressState.value else 0f
                                }
                                .drawPlainBackdrop(
                                    backdrop = if (appearance.usesRefraction) sourceBackdrop else emptyBackdrop(),
                                    shape = capsuleShape,
                                    effects = {
                                        if (appearance.usesRefraction) {
                                            nativeControlLens(
                                                style = NativeControlLensStyle.TabBarIndicator,
                                                liftProgress = selectionPressProgressState.value,
                                                isDark = !isLight,
                                                liftedContent = tabsBackdrop,
                                            )
                                        }
                                    },
                                    layerBlock = indicatorBackdropLayerBlock,
                                    onDrawSurface = {
                                        if (!appearance.usesRefraction) {
                                            val indicatorBaseColor = if (isLight) {
                                                Color.Black.copy(alpha = 0.10f)
                                            } else {
                                                Color.White.copy(alpha = 0.10f)
                                            }
                                            drawRect(
                                                androidx.compose.ui.graphics.lerp(
                                                    indicatorBaseColor,
                                                    containerColor,
                                                    compactState.value,
                                                ),
                                                alpha = 1f - compactState.value,
                                            )
                                        }
                                    },
                                ),
                        )
                    }
                }
            }

            if (!compactMode) {
                CompositionLocalProvider(LocalViewConfiguration provides navigationViewConfiguration) {
                    Box(
                        Modifier
                            .then(surfaceSizeModifier)
                            .then(commonTransform)
                            .then(selectionMotion.gestureModifier(interactiveHighlight)),
                    )
                }
            }
            if (compactMode) {
                CompositionLocalProvider(LocalViewConfiguration provides navigationViewConfiguration) {
                    Box(
                        Modifier
                            .then(surfaceSizeModifier)
                            .then(commonTransform)
                            .then(interactiveHighlight.gestureModifier)
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    haptics.click()
                                    onExpandState.value()
                                },
                            )
                            .semantics(mergeDescendants = true) {
                                contentDescription = (compactItem ?: selectedItem).contentDescription
                                selected = hasSelection && compactItem == null
                            },
                    )
                }
            }
            if (hasSelection && appearance.usesRefraction && isRuntimeShaderSupported()) {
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
                                shape = capsuleShape,
                                effects = {
                                    nativeControlLens(
                                        style = NativeControlLensStyle.TabBarIndicator,
                                        liftProgress = 0.5f,
                                        isDark = !isLight,
                                        liftedContent = emptyBackdrop(),
                                    )
                                },
                            ),
                    )
                    Box(
                        Modifier
                            .size(24.dp, 24.dp)
                            .clearAndSetSemantics { }
                            .graphicsLayer { alpha = 0.004f }
                            .drawPlainBackdrop(
                                backdrop = emptyBackdrop(),
                                shape = { ContinuousRoundedRectangle(8.dp) },
                                samplingScale = { _, _ -> 0.5f },
                                effects = { warmupNativeSheetGlass(!isLight, appearance.resolvedGlassDiffusion) },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> SonifyDemoFullTabContent(
    items: SonifyStableGlassTabItems<T>,
    selectedKey: T,
    onSelected: (T) -> Unit,
    enabled: Boolean,
    alpha: () -> Float,
    selectedColorFilter: State<ColorFilter>,
    expandedTabWidthPx: Float,
    labelMaxWidth: Dp,
    compactTabWidthPx: Float,
    compactProgress: State<Float>,
    hideSelectedItem: Boolean = false,
    selectedContentSource: Boolean = false,
    onItemBoundsChanged: ((T, Rect) -> Unit)? = null,
    onItemIconBoundsChanged: ((T, Rect) -> Unit)? = null,
) {
    val scale = LocalSonifyDemoTabScale.current
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            items.values.forEachIndexed { index, item ->
                val selected = item.key == selectedKey
                Layout(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(
                            if (selectedContentSource || !enabled) {
                                Modifier
                            } else {
                                Modifier
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = { onSelected(item.key) },
                                    )
                                    .semantics { this.selected = selected }
                            },
                        )
                        .then(
                            if (onItemBoundsChanged != null) {
                                Modifier.onGloballyPositioned { coordinates ->
                                    onItemBoundsChanged(item.key, coordinates.boundsInWindow())
                                }
                            } else {
                                Modifier
                            },
                        ),
                    content = {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(Capsule())
                                .graphicsLayer {
                                    this.alpha = if (selected && hideSelectedItem) 0f else alpha()
                                    val contentScale = scale()
                                    scaleX = contentScale
                                    scaleY = contentScale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            SonifyDemoNavTabContent(
                                item = item,
                                selected = selected,
                                labelMaxWidth = labelMaxWidth,
                                selectedColorFilter = if (selected && hideSelectedItem) null else selectedColorFilter,
                                selectedContentSource = selectedContentSource,
                                onIconBoundsChanged = if (!selectedContentSource && !(selected && hideSelectedItem)) {
                                    onItemIconBoundsChanged?.let { callback -> { bounds -> callback(item.key, bounds) } }
                                } else {
                                    null
                                },
                            )
                        }
                    },
                ) { measurables, constraints ->
                    val visualWidth = lerp(expandedTabWidthPx, compactTabWidthPx, compactProgress.value)
                        .roundToInt().coerceAtLeast(1)
                    val placeable = measurables.single().measure(
                        Constraints.fixed(visualWidth, constraints.maxHeight),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val offset = when (index) {
                            0 -> 0
                            items.values.lastIndex -> constraints.maxWidth - visualWidth
                            else -> (constraints.maxWidth - visualWidth) / 2
                        }
                        placeable.placeRelative(offset, 0)
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val itemWidth = lerp(expandedTabWidthPx, compactTabWidthPx, compactProgress.value)
            .roundToInt().coerceIn(1, constraints.maxWidth.coerceAtLeast(1))
        val step = if (measurables.size > 1) {
            (constraints.maxWidth - itemWidth).toFloat() / (measurables.size - 1)
        } else {
            0f
        }
        val starts = IntArray(measurables.size)
        val placeables = measurables.mapIndexed { index, measurable ->
            val visualStart = (index * step).roundToInt()
            val slotStart = if (index == 0) 0 else {
                (itemWidth / 2f + (index - 0.5f) * step).roundToInt()
            }
            val slotEnd = if (index == measurables.lastIndex) constraints.maxWidth else {
                (itemWidth / 2f + (index + 0.5f) * step).roundToInt()
            }
            val hitStart = maxOf(slotStart, visualStart)
            val hitEnd = minOf(slotEnd, visualStart + itemWidth)
            starts[index] = hitStart
            measurable.measure(
                Constraints.fixed((hitEnd - hitStart).coerceAtLeast(0), constraints.maxHeight),
            )
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(starts[index], 0)
            }
        }
    }
}

@Composable
private fun <T> SonifyDemoNavTabContent(
    item: GlasmioTabItem<T>,
    selected: Boolean,
    labelMaxWidth: Dp,
    selectedColorFilter: State<ColorFilter>? = null,
    selectedIconTint: Color? = null,
    labelAlpha: (() -> Float)? = null,
    rasterizeBeforeScale: Boolean = false,
    selectedContentSource: Boolean = false,
    iconAlpha: (() -> Float)? = null,
    onIconBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    SfIcon(
        symbol = item.symbol,
        contentDescription = item.contentDescription,
        tint = if (selected) selectedIconTint ?: colors.accent else colors.content,
        size = SonifyExpandedIconSize,
        fontSize = 16.sp,
        weight = FontWeight.Medium,
        fontFeatureSettings = "'ss16' 1",
        fitGlyphToBounds = false,
        modifier = Modifier
            .then(
                if (labelAlpha != null) Modifier.sonifyNavTabIconPadding(labelAlpha)
                else Modifier.padding(top = 3.dp),
            )
            .then(
                if (onIconBoundsChanged != null) {
                    Modifier.onGloballyPositioned { onIconBoundsChanged(it.boundsInWindow()) }
                } else {
                    Modifier
                },
            )
            .then(if (iconAlpha != null) Modifier.graphicsLayer { alpha = iconAlpha() } else Modifier)
            .then(
                if (selected && (selectedColorFilter != null || rasterizeBeforeScale)) {
                    Modifier.graphicsLayer {
                        colorFilter = selectedColorFilter?.value
                        if (rasterizeBeforeScale) compositingStrategy = CompositingStrategy.Offscreen
                    }
                } else {
                    Modifier
                },
            ),
    )
    Text(
        text = item.label,
        color = colors.content,
        style = SonifyNavLabelStyle,
        fontWeight = if (selectedContentSource) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = labelMaxWidth)
            .then(if (labelAlpha != null) Modifier.sonifyCollapseVertically(labelAlpha) else Modifier)
            .padding(top = 1.dp, bottom = 4.dp)
            .then(
                if (labelAlpha != null || (selected && selectedColorFilter != null) || rasterizeBeforeScale) {
                    Modifier.graphicsLayer {
                        if (labelAlpha != null) alpha = labelAlpha().coerceIn(0f, 1f)
                        if (selected) selectedColorFilter?.let { colorFilter = it.value }
                        if (rasterizeBeforeScale) compositingStrategy = CompositingStrategy.Offscreen
                    }
                } else {
                    Modifier
                },
            ),
    )
}

private fun Modifier.sonifyNavTabIconPadding(labelAlpha: () -> Float): Modifier = layout { measurable, constraints ->
    val topPadding = (3.dp * labelAlpha().coerceIn(0f, 1f)).roundToPx()
    val placeable = measurable.measure(constraints.offset(vertical = -topPadding))
    layout(
        constraints.constrainWidth(placeable.width),
        constraints.constrainHeight(placeable.height + topPadding),
    ) {
        placeable.placeRelative(0, topPadding)
    }
}

private fun Modifier.sonifyCollapseVertically(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val height = (placeable.height * fraction().coerceIn(0f, 1f))
        .roundToInt()
        .coerceIn(constraints.minHeight, constraints.maxHeight)
    layout(placeable.width, height) { placeable.placeRelative(0, 0) }
}

@Composable
private fun <T> BoxScope.SonifyMorphingSelectedNavigationItem(
    item: GlasmioTabItem<T>,
    compactProgress: State<Float>,
    fullWidthPx: Float,
    compactWidthPx: Float,
    itemCount: Int,
    selectedIndex: Int,
    isLtr: Boolean,
    horizontalInsetPx: Float,
    expandedTabWidthPx: Float,
    selectedContentLateScale: () -> Float,
    labelAlpha: () -> Float,
    selectedIconColorFilter: State<ColorFilter>?,
    contentColor: Color,
    panelScale: () -> Float = { 1f },
    selectedContentSource: Boolean = false,
    iconAlpha: (() -> Float)? = null,
    onIconBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val sharedTabScale = LocalSonifyDemoTabScale.current
    val density = LocalDensity.current
    val expandedTabs = remember(fullWidthPx, horizontalInsetPx, expandedTabWidthPx, itemCount) {
        val contentWidth = fullWidthPx - 2f * horizontalInsetPx
        SonifyNavTabGeometry(
            widthPx = expandedTabWidthPx,
            stepPx = if (itemCount > 1) (contentWidth - expandedTabWidthPx) / (itemCount - 1) else 0f,
        )
    }
    val selectedTabWidthModifier = remember(
        density, expandedTabs, compactWidthPx, horizontalInsetPx, itemCount, compactProgress,
    ) {
        Modifier.layout { measurable, constraints ->
            val width = with(density) {
                lerp(
                    expandedTabs.widthPx,
                    (compactWidthPx - 2f * horizontalInsetPx) / itemCount,
                    compactProgress.value.coerceIn(0f, 1f),
                )
                    .coerceAtLeast(SonifyExpandedIconSize.toPx())
                    .toDp()
                    .roundToPx()
            }
            val constrainedWidth = constraints.constrainWidth(width)
            val placeable = measurable.measure(
                constraints.copy(minWidth = constrainedWidth, maxWidth = constrainedWidth),
            )
            layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
        }
    }
    Box(
        modifier = Modifier
            .clearAndSetSemantics {}
            .align(Alignment.Center)
            .fillMaxSize()
            .graphicsLayer {
                val progress = compactProgress.value.coerceIn(0f, 1f)
                val expandedContentWidth = fullWidthPx - 2f * horizontalInsetPx
                val compactContentWidth = compactWidthPx - 2f * horizontalInsetPx
                val currentSurfaceWidth = sonifyMorphSurfaceWidthPx(fullWidthPx, compactWidthPx, progress)
                val currentContentWidth = currentSurfaceWidth - 2f * horizontalInsetPx
                val expandedTabCenter = expandedTabs.center(selectedIndex.toFloat())
                val expandedCenter = if (isLtr) expandedTabCenter else expandedContentWidth - expandedTabCenter
                val compactCenter = compactContentWidth / 2f
                val targetCenter = lerp(expandedCenter, compactCenter, progress)
                val tabScale = panelScale()
                translationX = targetCenter - currentContentWidth / 2f +
                    navigationPanelCenterOffset(targetCenter, currentContentWidth / 2f, tabScale)
                val scale = sharedTabScale() * selectedContentLateScale() * tabScale
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .then(selectedTabWidthModifier)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SonifyDemoNavTabContent(
                item = item,
                selected = true,
                labelMaxWidth = expandedTabs.labelMaxWidth(itemCount, density),
                selectedColorFilter = selectedIconColorFilter,
                selectedIconTint = contentColor,
                labelAlpha = labelAlpha,
                rasterizeBeforeScale = true,
                selectedContentSource = selectedContentSource,
                iconAlpha = iconAlpha,
                onIconBoundsChanged = onIconBoundsChanged,
            )
        }
    }
}
