package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import yos.music.player.bottomChromeFade
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.liquid.LiquidBottomTab
import yos.music.player.ui.widgets.liquid.LiquidBottomTabs
import yos.music.player.ui.widgets.liquid.LiquidCompactNavigationButton
import yos.music.player.ui.widgets.liquid.LiquidHorizontalBottomTab
import yos.music.player.ui.widgets.liquid.LocalLiquidBottomTabDirectAccent
import yos.music.player.ui.widgets.liquid.rememberGlasmioBackdrop
import kotlin.math.roundToInt

@Stable
data class NavItem(val label: String, val iconResId: Int)

// 覆盖 Glasmio 原生 navigationGlassDropShadow 外投影与抬升形变的离屏留边
private val NavigationShadowOutset = 52.dp
private val VerticalBottomBarHeight = 58.dp
internal val HorizontalBottomBarHeight = 46.dp

/** Give the group-alpha layer room for out-of-bounds ink while preserving the tab layout. */
private fun Modifier.bottomNavigationLayerOutset(outset: Dp): Modifier = layout { measurable, constraints ->
    val edge = outset.roundToPx()
    val child = measurable.measure(constraints.offset(horizontal = edge * 2, vertical = edge * 2))
    layout(
        constraints.constrainWidth(child.width - edge * 2),
        constraints.constrainHeight(child.height - edge * 2),
    ) {
        child.place(-edge, -edge)
    }
}

private class BoundsRef(var value: Rect? = null)

private fun Modifier.bottomChromeEndpointInvalidation(phase: State<Int>): Modifier =
    this then BottomChromeEndpointInvalidationElement(phase)

private data class BottomChromeEndpointInvalidationElement(
    val phase: State<Int>
) : ModifierNodeElement<BottomChromeEndpointInvalidationNode>() {
    override fun create() = BottomChromeEndpointInvalidationNode(phase)

    override fun update(node: BottomChromeEndpointInvalidationNode) {
        if (node.phase !== phase) {
            node.phase = phase
            node.observePhase()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "bottomChromeEndpointInvalidation"
        properties["phase"] = phase
    }
}

private class BottomChromeEndpointInvalidationNode(
    var phase: State<Int>
) : Modifier.Node(), DrawModifierNode, ObserverModifierNode {
    override fun onAttach() {
        observePhase()
    }

    fun observePhase() {
        observeReads { phase.value }
    }

    override fun onObservedReadsChanged() {
        observePhase()
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        phase.value
        drawContent()
    }
}

@Composable
private fun BottomNavigatorSemanticsGate(
    chromeProgress: () -> Float,
    content: @Composable () -> Unit
) {
    val interactive by remember(chromeProgress) {
        derivedStateOf { chromeProgress() < 0.5f }
    }
    Box(
        if (interactive) Modifier.fillMaxWidth()
        else Modifier.fillMaxWidth().clearAndSetSemantics {}
    ) {
        content()
    }
}

@Composable
fun BottomNavigator(
    initialIndex: Int,
    externalIndex: () -> Int,
    onIndexChange: (Int) -> Unit,
    onTabReselected: (Int) -> Unit = {},
    items: List<NavItem>,
    modifier: Modifier,
    backdrop: GlasmioBackdrop,
    enableInteractiveHighlight: Boolean = true,
    /** 底栏玻璃的三个子项，逐一对应消融位 navcontainer / navhidden / navtab。 */
    containerGlassEnabled: Boolean = true,
    hiddenProducerEnabled: Boolean = true,
    tabGlassEnabled: Boolean = true,
    /** 容器玻璃面的提取色 tint（见 LiquidBottomTabs.containerTintProvider）。 */
    containerTintProvider: (() -> Color)? = null,
    /** 退场动画期冻结背景玻璃采样，直接复用已缓存纹理。 */
    freezeSample: (() -> Boolean)? = null,
    /** One chrome progress, read only in layout/layer/draw; 0 = full, 1 = compact. */
    chromeProgress: () -> Float = { 0f },
    /** Final compact mini-player bounds, in window coordinates. */
    compactTargetBounds: () -> Rect? = { null },
    /** Full, untransformed navigation bounds; never reports the compact controls. */
    onExpandedNavigationBounds: (Rect) -> Unit = {},
    /** 手机横屏紧凑横排模式（图标在左、文字在右，46dp 胶囊高度）。 */
    horizontalTabLayout: Boolean = false,
) {
    if (items.isEmpty()) return

    // 单一状态源：selectedIndex 由底栏自身持有，
    // 路由变化通过 externalIndex 在 LaunchedEffect 中异步回投，
    // 拖动/点击/路由三者不竞争同一帧。
    var selectedIndex by rememberSaveable(items) {
        mutableIntStateOf(initialIndex.coerceIn(0, items.lastIndex))
    }
    LaunchedEffect(externalIndex(), items) {
        val target = externalIndex()
        // target < 0 表示当前路由不属于任何主 Tab（二级页/设置等），
        // 保持来处高亮不变，与底栏点击行为互不干扰
        if (target in items.indices && target != selectedIndex) {
            selectedIndex = target
        } else if (selectedIndex !in items.indices) {
            selectedIndex = 0
        }
    }
    val dark = isFlamingoInDarkMode()
    // 玻璃容器启用自适应亮度时（LocalGlassContentColor 非 null），Tab 图标/文字
    // 跟随背后亮度黑↔白；否则保持主题静态色
    val contentColor = LocalGlassContentColor.current ?: if (dark) Color.White else Color.Black
    val accentColor = MaterialTheme.colorScheme.primary

    val selectTab: (Int) -> Unit = { index ->
        if (chromeProgress() < 0.5f && selectedIndex != index) {
            selectedIndex = index
            onIndexChange(index)
        } else if (chromeProgress() < 0.5f) {
            // iOS 惯例：再点当前 Tab 回到该 Tab 根页面（逃生门）
            onTabReselected(index)
        }
    }

    // 关闭"工具栏液态玻璃"时，底栏退化为"无玻璃材质的磨砂胶囊"：保留胶囊几何与
    // 拖动/点击，去掉折射/透镜/色散，blur(12dp) 磨砂面 + 共用白高光/内阴影延伸层
    // （与迷你播放器关玻璃材质对齐），选中 Tab 改用主题强调色图标标识。
    val solidCapsule = !SettingsLibrary.BarBlurEffect
    val expandedBoundsRef = remember { BoundsRef() }
    val latestBoundsCallback = rememberUpdatedState(onExpandedNavigationBounds)
    val latestCompactTargetBounds = rememberUpdatedState(compactTargetBounds)
    val endpointPhase = remember(chromeProgress) {
        derivedStateOf(structuralEqualityPolicy()) {
            val p = chromeProgress()
            when {
                p <= 0f -> 0
                p >= 1f -> 2
                else -> 1
            }
        }
    }
    val layerOutset = NavigationShadowOutset + 16.dp
    val transformLayer: GraphicsLayerScope.() -> Unit = remember(chromeProgress, latestCompactTargetBounds) {
        {
            val progress = chromeProgress().coerceIn(0f, 1f)
            alpha = 1f - progress
            val source = expandedBoundsRef.value
            val target = latestCompactTargetBounds.value()
            if (source != null && target != null && source.width > 0f && source.height > 0f) {
                scaleX = lerp(1f, target.width / source.width, progress)
                scaleY = lerp(1f, target.height / source.height, progress)
                translationX = (target.center.x - source.center.x) * progress
                translationY = (target.center.y - source.center.y) * progress
            } else {
                scaleX = 1f
                scaleY = 1f
                translationX = 0f
                translationY = 0f
            }
        }
    }
    val labelFadeModifier = remember(chromeProgress) {
        Modifier.bottomChromeFade(CompositingStrategy.ModulateAlpha) {
            (1f - chromeProgress() * 4f).coerceIn(0f, 1f)
        }
    }

    // This wrapper keeps the full navigation measurement used by player anchors and the
    // tab-drag state. Only its child is transformed; split layouts retain their original width.
    Column(
        modifier
            .fillMaxWidth()
            .testTag("bottom_chrome_full")
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                val bounds = Rect(
                    position.x,
                    position.y,
                    position.x + coordinates.size.width,
                    position.y + coordinates.size.height
                )
                expandedBoundsRef.value = bounds
                latestBoundsCallback.value(bounds)
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .bottomNavigationLayerOutset(layerOutset)
                .bottomChromeEndpointInvalidation(endpointPhase)
                .drawWithContent {
                    if (chromeProgress() < 1f) drawContent()
                }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        val progress = chromeProgress().coerceIn(0f, 1f)
                        if (progress < 1f) {
                            if (progress <= 0f) placeable.place(0, 0)
                            else placeable.placeWithLayer(0, 0, layerBlock = transformLayer)
                        }
                    }
                }
                .padding(layerOutset)
                .testTag("bottom_chrome_full_visual")
                .pointerInput(chromeProgress) {
                    // Only active when placed (p < 1f); consumes while p >= 0.5f without mutating
                    // the outer layout/layer modifier chain across the 0.5f handoff threshold.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (chromeProgress() >= 0.5f) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
        ) {
            BottomNavigatorSemanticsGate(chromeProgress = chromeProgress) {
                LiquidBottomTabs(
                    selectedTabIndex = { selectedIndex },
                    onTabSelected = { index ->
                        if (chromeProgress() < 0.5f && selectedIndex != index) {
                            selectedIndex = index
                            onIndexChange(index)
                        }
                    },
                    // 玻璃高亮胶囊叠在选中 Tab 上方并拦截点击，
                    // "再点当前 Tab"由胶囊手势层的 onTap 上报，事件到不了下面的按钮
                    onTabReselected = {
                        if (chromeProgress() < 0.5f) onTabReselected(selectedIndex)
                    },
                    backdrop = backdrop,
                    tabsCount = items.size,
                    modifier = Modifier.fillMaxWidth(),
                    barHeight = if (horizontalTabLayout) HorizontalBottomBarHeight else VerticalBottomBarHeight,
                    enableInteractiveHighlight = enableInteractiveHighlight,
                    solidCapsule = solidCapsule,
                    containerGlassEnabled = containerGlassEnabled,
                    hiddenProducerEnabled = hiddenProducerEnabled,
                    tabGlassEnabled = tabGlassEnabled,
                    containerTintProvider = containerTintProvider,
                    freezeSample = freezeSample
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        // 纯色胶囊或玻璃静止态（未按压/拖动/切 Tab 动画）直接用强调色绘制当前选中图标/文字。
                        val useDirectAccent = solidCapsule || LocalLiquidBottomTabDirectAccent.current()
                        val tint = if (useDirectAccent && selected) accentColor else contentColor
                        if (horizontalTabLayout) {
                            LiquidHorizontalBottomTab(onClick = { selectTab(index) }) {
                                Icon(
                                    painter = painterResource(item.iconResId),
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    item.label,
                                    color = tint,
                                    fontSize = 13.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = labelFadeModifier,
                                )
                            }
                        } else {
                            LiquidBottomTab(onClick = { selectTab(index) }) {
                                Icon(
                                    painter = painterResource(item.iconResId),
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    item.label,
                                    color = tint,
                                    fontSize = 12.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = labelFadeModifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 过渡期旧 `com.kyant.backdrop.Backdrop` 重载（Phase 4.3 / 5.5 完成后移除）。 */
@Composable
fun BottomNavigator(
    initialIndex: Int,
    externalIndex: () -> Int,
    onIndexChange: (Int) -> Unit,
    onTabReselected: (Int) -> Unit = {},
    items: List<NavItem>,
    modifier: Modifier,
    backdrop: LegacyBackdrop,
    enableInteractiveHighlight: Boolean = true,
    containerGlassEnabled: Boolean = true,
    hiddenProducerEnabled: Boolean = true,
    tabGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    chromeProgress: () -> Float = { 0f },
    compactTargetBounds: () -> Rect? = { null },
    onExpandedNavigationBounds: (Rect) -> Unit = {},
    horizontalTabLayout: Boolean = false,
) {
    BottomNavigator(
        initialIndex = initialIndex,
        externalIndex = externalIndex,
        onIndexChange = onIndexChange,
        onTabReselected = onTabReselected,
        items = items,
        modifier = modifier,
        backdrop = rememberGlasmioBackdrop(backdrop),
        enableInteractiveHighlight = enableInteractiveHighlight,
        containerGlassEnabled = containerGlassEnabled,
        hiddenProducerEnabled = hiddenProducerEnabled,
        tabGlassEnabled = tabGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
        chromeProgress = chromeProgress,
        compactTargetBounds = compactTargetBounds,
        onExpandedNavigationBounds = onExpandedNavigationBounds,
        horizontalTabLayout = horizontalTabLayout,
    )
}

/**
 * Independent full-width overlay for compact actions. Bounds providers use window coordinates;
 * the overlay may be wider than the full navigation in split layouts.
 */
@Composable
fun CompactBottomNavigation(
    items: List<NavItem>,
    backdrop: GlasmioBackdrop,
    chromeProgress: () -> Float,
    compactOriginIndex: () -> Int,
    onCompactSelected: (Int) -> Unit,
    expandedNavigationBounds: () -> Rect?,
    modifier: Modifier = Modifier,
    compactButtonSize: Dp = 43.dp,
    enabled: Boolean = true,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    selectedIndex: () -> Int = compactOriginIndex,
    compactRightIndex: () -> Int = { items.lastIndex },
) {
    if (items.isEmpty()) return
    val dark = isFlamingoInDarkMode()
    val contentColor = LocalGlassContentColor.current ?: if (dark) Color.White else Color.Black
    val accentColor = MaterialTheme.colorScheme.primary
    val solidCapsule = !SettingsLibrary.BarBlurEffect
    val searchIndex = compactRightIndex().coerceIn(0, items.lastIndex)
    val rawOriginIndex = compactOriginIndex().coerceIn(0, items.lastIndex)
    val originIndex = if (items.size >= 2 && rawOriginIndex == searchIndex) {
        items.indices.firstOrNull { it != searchIndex } ?: 0
    } else {
        rawOriginIndex
    }
    val currentIndex = selectedIndex()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // Auto compositing clips an alpha<1 layer to its measured bounds. Give the fade
    // layer room for Shadow.Default's full blur and the +6dp press response.
    val fadeOutset = NavigationShadowOutset + 6.dp
    val compactFadeModifier = remember(chromeProgress) {
        Modifier.bottomChromeFade { chromeProgress().coerceIn(0f, 1f) }
    }
    var overlayBounds by remember { mutableStateOf<Rect?>(null) }
    val interactive by remember(chromeProgress, enabled) {
        derivedStateOf { enabled && chromeProgress() >= 0.5f }
    }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(compactButtonSize)
            .testTag("bottom_chrome_compact")
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                overlayBounds = Rect(
                    position.x,
                    position.y,
                    position.x + coordinates.size.width,
                    position.y + coordinates.size.height
                )
            }
            .drawWithContent {
                if (chromeProgress() > 0f) drawContent()
            },
        content = {
            listOf(originIndex, searchIndex).forEachIndexed { position, index ->
                val item = items[index]
                LiquidCompactNavigationButton(
                    onClick = { onCompactSelected(index) },
                    backdrop = backdrop,
                    enabled = interactive,
                    solidCapsule = solidCapsule,
                    containerGlassEnabled = containerGlassEnabled,
                    containerTintProvider = containerTintProvider,
                    freezeSample = freezeSample,
                    modifier = Modifier
                        .testTag(if (position == 0) "bottom_chrome_compact_origin" else "bottom_chrome_compact_search")
                        .then(if (interactive) Modifier else Modifier.clearAndSetSemantics {})
                        .bottomNavigationLayerOutset(fadeOutset)
                        .then(compactFadeModifier)
                        .padding(fadeOutset)
                ) {
                    Icon(
                        painter = painterResource(item.iconResId),
                        contentDescription = item.label,
                        tint = if (index == currentIndex) accentColor else contentColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val diameter = compactButtonSize.roundToPx()
            .coerceAtMost(constraints.maxWidth / 2)
            .coerceAtLeast(0)
        val buttons = measurables.map { it.measure(Constraints.fixed(diameter, diameter)) }
        val width = constraints.maxWidth
        val height = constraints.constrainHeight(diameter)
        val tabPadding = 4.dp.toPx()
        layout(width, height) {
            val progress = chromeProgress().coerceIn(0f, 1f)
            if (progress > 0f) {
                val source = expandedNavigationBounds()
                val overlay = overlayBounds
                val tabWidth = source?.let { (it.width - tabPadding * 2f) / items.size }
                buttons.forEachIndexed { position, button ->
                    // Physical left/right destinations match the mini-player's two flanks;
                    // only the originating full-tab slots are mirrored in RTL.
                    val endX = if (position == 0) 0f else (width - diameter).toFloat()
                    val endY = (height - diameter).toFloat()
                    val index = if (position == 0) originIndex else searchIndex
                    val slot = if (isLtr) index else items.lastIndex - index
                    val startX = if (source != null && overlay != null && tabWidth != null) {
                        source.left + tabPadding + (slot + 0.5f) * tabWidth -
                            overlay.left - diameter / 2f
                    } else endX
                    val startY = if (source != null && overlay != null) {
                        source.center.y - overlay.top - diameter / 2f
                    } else endY
                    button.place(
                        lerp(startX, endX, progress).roundToInt(),
                        lerp(startY, endY, progress).roundToInt()
                    )
                }
            }
        }
    }
}

/** 过渡期旧 `com.kyant.backdrop.Backdrop` 重载（Phase 4.3 完成后移除）。 */
@Composable
fun CompactBottomNavigation(
    items: List<NavItem>,
    backdrop: LegacyBackdrop,
    chromeProgress: () -> Float,
    compactOriginIndex: () -> Int,
    onCompactSelected: (Int) -> Unit,
    expandedNavigationBounds: () -> Rect?,
    modifier: Modifier = Modifier,
    compactButtonSize: Dp = 43.dp,
    enabled: Boolean = true,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    selectedIndex: () -> Int = compactOriginIndex,
    compactRightIndex: () -> Int = { items.lastIndex },
) {
    CompactBottomNavigation(
        items = items,
        backdrop = rememberGlasmioBackdrop(backdrop),
        chromeProgress = chromeProgress,
        compactOriginIndex = compactOriginIndex,
        onCompactSelected = onCompactSelected,
        expandedNavigationBounds = expandedNavigationBounds,
        modifier = modifier,
        compactButtonSize = compactButtonSize,
        enabled = enabled,
        containerGlassEnabled = containerGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
        selectedIndex = selectedIndex,
        compactRightIndex = compactRightIndex,
    )
}
