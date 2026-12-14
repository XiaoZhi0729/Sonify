package yos.music.player.ui.widgets.basic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.swipeBackExcluded
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NativeControlLensStyle
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.nativeControlLens
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.isRuntimeShaderSupported
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.warmupNativeSheetGlass
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioTabBarDefaults
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.LocalGlasmioTabBarPresentation
import kotlinx.coroutines.launch
import yos.music.player.ui.widgets.liquid.SonifyNavigationTabMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Composable
private fun <T> sonifyTabBarNaturalWidths(items: List<GlasmioTabItem<T>>): List<Dp> {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = IosTypography.body
    return remember(items, density, textMeasurer, labelStyle) {
        items.map { item ->
            val width = maxOf(
                textMeasurer.measure(
                    AnnotatedString(item.label),
                    labelStyle.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                ).size.width,
                textMeasurer.measure(
                    AnnotatedString(item.label),
                    labelStyle.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                ).size.width,
            )
            with(density) { width.toDp() } + 32.dp
        } + GlasmioTabBarDefaults.ActionWidth
    }
}

/**
 * 平板端 1:1 Glasmio 顶部胶囊导航条（复刻 `GlasmioTabBar` 并加入静止态 `TabBarIndicator` 离屏门禁）：
 * - 视觉、几何、SF 图标、按压鼓起弹簧与拖动放大水滴透镜 100% 沿用 Glasmio 原版；
 * - 未按压/拖动/切页弹簧运动（`!isLensActive`）时，跳过 3 层离屏 `TabBarIndicator` 透镜与隐藏 `labelsBackdrop` 行，
 *   直接绘制等价的静息选中胶囊与强调色标签，每帧直省 3 趟离屏 RenderPass（~0.9ms/帧）；
 *   触摸、拖动或切 Tab 的第 0 帧立即切入预热好的原生 `nativeControlLens` 水滴透镜。
 */
@Composable
fun <T> SonifyGlasmioTabBar(
    items: List<GlasmioTabItem<T>>,
    selectedKey: T,
    onSelected: (T) -> Unit,
    onReselect: ((T) -> Unit)?,
    onSearchClick: () -> Unit,
    searchKey: T,
    modifier: Modifier = Modifier,
    searchLabel: String = "Search",
    onSidebarToggle: (() -> Unit)? = null,
    sidebarToggleLabel: String = "Show Sidebar",
    backdrop: Backdrop = LocalGlassBackdrop.current,
    onSearchBoundsChanged: ((Rect) -> Unit)? = null,
) {
    require(items.none { it.key == searchKey }) { "The search key must not duplicate a tab key" }
    require(items.map { it.key }.distinct().size == items.size) { "Duplicate tab keys" }
    val colors = LocalGlassColors.current
    val appearance = LocalGlassAppearance.current
    val presentation = LocalGlasmioTabBarPresentation.current
    val isInteractive = presentation.interactive
    SideEffect { presentation.onMaterialEndpoint(colors, appearance) }
    val previewLayer = rememberGraphicsLayer()
    val previewDisplayLayer = rememberGraphicsLayer()
    val labelsBackdrop = rememberLayerBackdrop()
    val trackBackdrop = rememberLayerBackdrop()
    val indicatorBackdrop = rememberCombinedBackdrop(backdrop, trackBackdrop)
    val materialContext = rememberGlassMaterialContext()
    val innerShadows = rememberNavigationInnerShadows(appearance.usesBackdrop, renderScale = 0.5f)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val tabs = remember(items, searchKey, searchLabel) {
        items + GlasmioTabItem(searchKey, searchLabel, SfSymbol.Search)
    }
    val selectedIndex = tabs.indexOfFirst { it.key == selectedKey }
    val currentItems by rememberUpdatedState(tabs)
    val currentSelection by rememberUpdatedState(selectedIndex)
    val reselect by rememberUpdatedState(onReselect)
    val select by rememberUpdatedState<(T) -> Unit> { key ->
        if (key == searchKey) onSearchClick() else onSelected(key)
    }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val labelStyle = IosTypography.body.copy(fontWeight = FontWeight.SemiBold)
    val naturalWidths = sonifyTabBarNaturalWidths(items)
    val sidebarWidth = if (onSidebarToggle != null) GlasmioTabBarDefaults.ActionWidth else 0.dp
    val naturalWidth = naturalWidths.fold(GlasmioTabBarDefaults.ContentPadding * 2 + sidebarWidth) { total, width ->
        total + width
    }

    BoxWithConstraints(
        modifier
            .width(naturalWidth)
            .swipeBackExcluded()
            .height(GlasmioTabBarDefaults.Height)
            .graphicsLayer {
                alpha = if (presentation.capturesPreview) 1f else presentation.contentAlpha().coerceIn(0f, 1f)
            }
            .drawWithContent {
                if (presentation.capturesPreview) {
                    clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() }
                    presentation.onPreviewLayer(previewLayer, size.toIntSize())
                    if (presentation.drawsContentInPlace) {
                        val opacity = presentation.contentAlpha().coerceIn(0f, 1f)
                        if (opacity >= 1f) {
                            drawLayer(previewLayer)
                        } else if (opacity > 0f) {
                            previewDisplayLayer.record { drawLayer(previewLayer) }
                            previewDisplayLayer.alpha = opacity
                            drawLayer(previewDisplayLayer)
                        }
                    }
                } else if (presentation.drawsContentInPlace) {
                    drawContent()
                }
            }
            .then(if (isInteractive) Modifier.selectableGroup() else Modifier.clearAndSetSemantics { })
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                layout(child.width, child.height) {
                    child.placeWithLayer(0, 0, previewLayer)
                }
            }
            .onGloballyPositioned {
                coordinates = it
                presentation.onSurfaceBounds(it.boundsInWindow())
            },
    ) {
        val surfaceWidthPx = constraints.maxWidth.toFloat()
        val paddingPx = with(density) { GlasmioTabBarDefaults.ContentPadding.toPx() }
        val totalWidthPx = (surfaceWidthPx - paddingPx * 2f).coerceAtLeast(1f)
        val actionCount = if (onSidebarToggle != null) 2 else 1
        val actionWidthPx = minOf(with(density) { GlasmioTabBarDefaults.ActionWidth.toPx() }, totalWidthPx / actionCount)
        val sidebarWidthPx = if (onSidebarToggle != null) actionWidthPx else 0f
        val labelWidthsPx = naturalWidths.dropLast(1).map { with(density) { it.toPx() } }
        val labelSpace = (totalWidthPx - actionWidthPx * actionCount).coerceAtLeast(0.001f)
        val labelRatio = labelSpace / labelWidthsPx.sum().coerceAtLeast(1f)
        val widthsPx = labelWidthsPx.map { (it * labelRatio).coerceAtLeast(0.001f) } + actionWidthPx
        val lefts = widthsPx.runningFold(sidebarWidthPx, Float::plus).dropLast(1)
        val centers = widthsPx.indices.map { lefts[it] + widthsPx[it] / 2f }
        val currentWidths by rememberUpdatedState(widthsPx)
        val currentCenters by rememberUpdatedState(centers)
        val currentLefts by rememberUpdatedState(lefts)
        val currentLogicalX by rememberUpdatedState<(Offset) -> Float> { position ->
            if (isLtr) position.x - paddingPx else surfaceWidthPx - paddingPx - position.x
        }
        fun indexAt(x: Float): Int = currentLefts.indexOfLast { it <= x }.coerceAtLeast(0)
        val dragOffset = remember { Animatable(0f) }
        val animation = remember(scope, tabs.size, isLtr, density.density) {
            var touchAnchor = 0.5f
            var pressedIndex = -1
            SonifyNavigationTabMotion(
                animationScope = scope,
                isTopBar = true,
                density = density.density,
                initialCenterPx = centers[selectedIndex.coerceAtLeast(0)],
                initialWidthPx = widthsPx[selectedIndex.coerceAtLeast(0)],
                heightPx = with(density) { GlasmioTabBarDefaults.IndicatorHeight.toPx() },
                dragCoordinateSpace = { coordinates },
                onDragStarted = { position ->
                    val x = currentLogicalX(position)
                    val index = indexAt(x)
                    pressedIndex = index
                    val width = currentWidths[index]
                    touchAnchor = ((x - currentLefts[index]) / width).coerceIn(0f, 1f)
                    moveTo(currentCenters[index], width, tracking = true)
                },
                onDragStopped = { position, isTap ->
                    val index = indexAt(currentLogicalX(position))
                    moveTo(currentCenters[index], currentWidths[index])
                    if (index != currentSelection) {
                        select(currentItems[index].key)
                    } else if (isTap && index == pressedIndex) {
                        reselect?.invoke(currentItems[index].key)
                    }
                    scope.launch { dragOffset.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDragCancelled = {
                    val index = currentSelection.coerceAtLeast(0)
                    moveTo(currentCenters[index], currentWidths[index])
                    scope.launch { dragOffset.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { position, amount ->
                    val x = currentLogicalX(position)
                    val width = currentWidths[indexAt(x)]
                    val center = (x + (0.5f - touchAnchor) * width)
                        .coerceIn(currentCenters.first(), currentCenters.last())
                    moveTo(center, width, tracking = true)
                    scope.launch { dragOffset.snapTo(amount.x) }
                },
            )
        }
        val indicatorWidthPx by remember(animation) {
            derivedStateOf { animation.widthPx.roundToInt().coerceAtLeast(1) }
        }
        val lensActive by remember(appearance, animation, dragOffset) {
            derivedStateOf {
                appearance.usesRefraction && (animation.isLensActive || abs(dragOffset.value) > 0.5f)
            }
        }
        var previousSelection by remember(animation) { mutableIntStateOf(selectedIndex) }
        LaunchedEffect(animation, isInteractive, selectedIndex, centers, widthsPx) {
            val selectionChanged = previousSelection != selectedIndex
            previousSelection = selectedIndex
            val index = selectedIndex.coerceAtLeast(0)
            if (!isInteractive) {
                animation.cancelPress()
                animation.snapTo(centers[index], widthsPx[index])
                dragOffset.snapTo(0f)
            } else if (selectionChanged || !animation.isDragging) {
                if (selectionChanged || animation.isMoving) {
                    animation.moveTo(centers[index], widthsPx[index])
                } else {
                    animation.snapTo(centers[index], widthsPx[index])
                }
            }
        }
        val onUserSelected: (T) -> Unit = remember(animation) {
            { key ->
                animation.press()
                val onReselect = reselect
                if (onReselect != null && currentItems.getOrNull(currentSelection)?.key == key) {
                    onReselect(key)
                } else {
                    select(key)
                }
                animation.release()
            }
        }

        fun panelOffset(): Float {
            val fraction = (dragOffset.value / surfaceWidthPx).coerceIn(-1f, 1f)
            return paddingPx * fraction.sign * EaseOut.transform(abs(fraction))
        }
        val highlightCenterX by rememberUpdatedState<() -> Float> {
            val center = animation.centerPx
            (if (isLtr) paddingPx + center else surfaceWidthPx - paddingPx - center) + panelOffset()
        }
        val highlight = remember(scope, animation) {
            InteractiveHighlight(scope) { size, _ -> Offset(highlightCenterX(), size.height / 2f) }
        }
        LaunchedEffect(highlight, isInteractive) { if (!isInteractive) highlight.cancelPress() }
        val longDimension = with(density) { surfaceWidthPx.toDp().value }.coerceAtLeast(44f)
        val springProgress = if (longDimension < 120f) 0f else ((longDimension - 44f) / 116f).coerceIn(0f, 1f)
        val pressed = highlight.isPressed
        val puffSpring = remember(pressed, springProgress) {
            val response = if (pressed) 0.262 + (0.314 - 0.262) * springProgress
            else 0.4 + (0.36 - 0.4) * springProgress
            val damping = if (pressed) 0.625f else 0.375f + 0.225f * springProgress
            spring<Float>(damping, (4.0 * PI * PI / (response * response)).toFloat(), 0.001f)
        }
        val puff = animateFloatAsState(if (pressed) 1f else 0f, puffSpring, 0.001f, "Top tabs press")
        fun panelScale() = 1f + 16f * puff.value / longDimension
        val panelTransform = Modifier.graphicsLayer {
            translationX = panelOffset()
            scaleX = panelScale()
            scaleY = panelScale()
        }
        val capsuleShape = remember { { Capsule() } }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = panelOffset()
                    alpha = if (presentation.backgroundVisible()) 1f else 0f
                }
                .then(
                    if (appearance.usesBackdrop) {
                        Modifier.conditionalLayerBackdrop(
                            backdrop = trackBackdrop,
                            captureEnabled = lensActive,
                            reuseContent = true,
                        )
                    } else {
                        Modifier
                    },
                )
                .navigationGlassBackground(
                    backdrop = backdrop,
                    shape = capsuleShape,
                    containerColor = colors.container,
                    navigationMaterial = appearance.usesBackdrop,
                    innerShadows = innerShadows,
                    isDark = colors.isDark,
                    appearance = appearance,
                    materialContext = materialContext,
                    material = NavigationGlassMaterial.RegularLarge,
                    shadowMaterial = NavigationGlassMaterial.RegularSmall,
                    pressProgressState = animation.pressProgressState,
                    layerBlock = {
                        scaleX = panelScale()
                        scaleY = panelScale()
                    },
                )
                .then(highlight.modifier),
        )

        @Composable
        fun RowScope.Labels(interactive: Boolean) {
            if (onSidebarToggle != null) {
                Box(
                    Modifier
                        .weight(sidebarWidthPx)
                        .fillMaxHeight()
                        .then(
                            if (interactive && isInteractive) {
                                Modifier
                                    .semantics { contentDescription = sidebarToggleLabel }
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = onSidebarToggle,
                                    )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon(
                        "sidebar.left",
                        null,
                        modifier = Modifier.width(21.dp),
                        size = 16.dp,
                        inkHeight = 16.dp,
                        weight = FontWeight.SemiBold,
                        fitGlyphToBounds = false,
                        tint = colors.content,
                        mirrored = true,
                    )
                }
            }
            tabs.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(widthsPx[index])
                        .fillMaxHeight()
                        .then(
                            if (interactive) {
                                Modifier
                            } else {
                                Modifier.graphicsLayer {
                                    val scale = 1f + 0.16f * animation.pressProgress
                                    scaleX = scale
                                    scaleY = scale
                                }
                            },
                        )
                        .then(
                            if (interactive && item.key == searchKey && onSearchBoundsChanged != null) {
                                Modifier.onGloballyPositioned { onSearchBoundsChanged(it.boundsInWindow()) }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (interactive && isInteractive) {
                                Modifier
                                    .semantics { contentDescription = item.contentDescription }
                                    .selectable(
                                        selected,
                                        interactionSource = null,
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = { onUserSelected(item.key) },
                                    )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.key == searchKey) {
                        SfIcon(
                            SfSymbol.Search,
                            null,
                            size = 17.dp,
                            inkHeight = 17.dp,
                            weight = FontWeight.SemiBold,
                            fitGlyphToBounds = false,
                            tint = if (!interactive) {
                                colors.accent
                            } else if (selected) {
                                androidx.compose.ui.graphics.lerp(colors.accent, colors.content, animation.pressProgress)
                            } else {
                                colors.content
                            },
                        )
                    } else {
                        BasicText(
                            item.label,
                            style = if (interactive) labelStyle else labelStyle.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                            color = {
                                if (!interactive) {
                                    colors.accent
                                } else if (selected) {
                                    androidx.compose.ui.graphics.lerp(colors.accent, colors.content, animation.pressProgress)
                                } else {
                                    colors.content
                                }
                            },
                        )
                    }
                }
            }
        }

        // 静止态直接绘制零离屏层的选中胶囊底色（与 Glasmio 原生静息亮暗胶囊一致），仅按压/滑动/切页时启用 3 层水滴透镜
        val restingPillBehind = Modifier.drawBehind {
            if (selectedIndex < 0 || lensActive) return@drawBehind
            val inset = GlasmioTabBarDefaults.ContentPadding.toPx()
            val pillHeight = (size.height - inset * 2f).coerceAtLeast(0f)
            val pillWidth = animation.widthPx.coerceAtLeast(0f)
            val centerInContent = if (isLtr) {
                animation.centerPx
            } else {
                (size.width - inset * 2f) - animation.centerPx
            }
            val left = (inset + centerInContent - pillWidth / 2f).coerceIn(inset, (size.width - inset - pillWidth).coerceAtLeast(inset))
            val radius = pillHeight / 2f
            drawRoundRect(
                color = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                topLeft = Offset(left, inset),
                size = Size(pillWidth, pillHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }

        Row(
            Modifier
                .fillMaxSize()
                .then(panelTransform)
                .then(restingPillBehind)
                .padding(GlasmioTabBarDefaults.ContentPadding),
        ) {
            Labels(interactive = true)
        }

        if (selectedIndex >= 0 && lensActive) {
            Row(
                Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics { }
                    .alpha(0f)
                    .layerBackdrop(labelsBackdrop)
                    .drawWithContent {
                        if (drawContext.graphicsLayer === labelsBackdrop.graphicsLayer) drawContent()
                    }
                    .then(panelTransform)
                    .padding(GlasmioTabBarDefaults.ContentPadding),
            ) {
                Labels(interactive = false)
            }
        }

        if (selectedIndex >= 0 && lensActive) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .graphicsLayer {
                        val center = if (isLtr) paddingPx + animation.centerPx else surfaceWidthPx - paddingPx - animation.centerPx
                        val panelCenter = surfaceWidthPx / 2f
                        translationX = panelCenter + (center - panelCenter) * panelScale() + panelOffset() - size.width / 2f
                        translationY = GlasmioTabBarDefaults.ContentPadding.toPx()
                    }
                    .height(GlasmioTabBarDefaults.IndicatorHeight)
                    .clearAndSetSemantics { }
                    .layout { measurable, constraints ->
                        val width = indicatorWidthPx
                        val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                        layout(child.width, child.height) { child.place(0, 0) }
                    }
                    .testTag("LandscapeNavigationIndicator"),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val progress = animation.pressProgress
                            val width = (constraints.maxWidth + 16.dp.toPx() * progress).roundToInt().coerceAtLeast(1)
                            val height = (constraints.maxHeight + 16.dp.toPx() * progress).roundToInt().coerceAtLeast(1)
                            val child = measurable.measure(Constraints.fixed(width, height))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                child.place((constraints.maxWidth - width) / 2, (constraints.maxHeight - height) / 2)
                            }
                        }
                        .testTag("LandscapeNavigationLiftedLens")
                        .drawPlainBackdrop(
                            backdrop = indicatorBackdrop,
                            shape = capsuleShape,
                            effects = {
                                nativeControlLens(
                                    style = NativeControlLensStyle.TabBarIndicator,
                                    liftProgress = animation.pressProgress,
                                    isDark = colors.isDark,
                                    liftedContent = labelsBackdrop,
                                )
                            },
                            layerBlock = {
                                scaleX = panelScale() * animation.scaleX
                                scaleY = panelScale() * animation.scaleY
                                translationX = animation.flexOffsetPx * if (isLtr) 1f else -1f
                            },
                        ),
                )
            }
        }

        if (isInteractive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = with(density) { (paddingPx + sidebarWidthPx).toDp() },
                        end = GlasmioTabBarDefaults.ContentPadding,
                    )
                    .then(animation.gestureModifier(highlight)),
            )
        }

        if (selectedIndex >= 0 && appearance.usesRefraction && isRuntimeShaderSupported()) {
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
                                    isDark = colors.isDark,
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
                            effects = { warmupNativeSheetGlass(colors.isDark, appearance.resolvedGlassDiffusion) },
                        ),
                )
            }
        }
    }
}
