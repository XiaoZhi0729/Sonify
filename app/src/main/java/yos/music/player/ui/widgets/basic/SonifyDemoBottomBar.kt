package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.BottomNavigationContact
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.LocalBottomControlContact
import io.github.neoruaa.glasmio.glass.LocalBottomControlContactMemberActive
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.CompactBottomControlIconSize
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight
import kotlin.math.roundToInt

/**
 * 手机竖屏 1:1 Glasmio Demo 底栏（复刻 `GlasmioNavigationBarWithTrailingItem` + `BottomNavigationContact`）：
 * - [detachTrailingItem] = `false`（默认）：静止态保持整条合并胶囊（所有 Tab 在一条 58dp 液态玻璃胶囊内），
 *   滚动收缩时通过 Glasmio 原生 `BottomNavigationContact(mergedProgress = compactProgress)` 呈现完整的
 *   iOS 27 液态拉丝分离动效，左右分出两个 [compactSize] 圆钮并居中留出迷你播放器空位；
 * - [detachTrailingItem] = `true`：静止态即按 Demo 分离样式将末尾 Tab（默认搜索）拆成右侧独立圆形按钮。
 */
@Composable
fun <T> SonifyDemoBottomBar(
    items: List<GlasmioTabItem<T>>,
    trailingItem: GlasmioTabItem<T>?,
    selectedKey: T,
    onSelected: (T) -> Unit,
    onReselect: ((T) -> Unit)?,
    onExpand: () -> Unit,
    compactProgress: State<Float>,
    modifier: Modifier = Modifier,
    compactItem: GlasmioTabItem<T>? = null,
    detachTrailingItem: Boolean = false,
    compactSize: Dp = CompactBottomControlSize,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    onItemBoundsChanged: ((T, Rect) -> Unit)? = null,
) {
    if (items.isEmpty() && trailingItem == null) return

    ProvideSonifyNavigationIcons {
        if (trailingItem == null || items.isEmpty()) {
            val singleItems = if (items.isNotEmpty()) items else listOf(trailingItem!!)
            SonifyDemoNavigationBar(
                items = singleItems,
                selectedKey = selectedKey,
                onSelected = onSelected,
                onReselect = onReselect,
                onExpand = onExpand,
                compactProgress = compactProgress,
                compactSize = compactSize,
                backdrop = backdrop,
                compactItem = compactItem,
                onItemBoundsChanged = onItemBoundsChanged,
                modifier = modifier.fillMaxWidth(),
            )
            return@ProvideSonifyNavigationIcons
        }

        val mainItems = remember(items, trailingItem, detachTrailingItem) {
            if (detachTrailingItem) items else items + trailingItem
        }
        val auxiliaryActive = remember(compactProgress, detachTrailingItem) {
            derivedStateOf { detachTrailingItem || compactProgress.value > 0f }
        }
        val auxiliaryContactActive = remember(auxiliaryActive) { { auxiliaryActive.value } }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val haptics = rememberTabBarHaptics()
        var hostOrigin by remember { mutableStateOf(Offset.Zero) }
        var sourceIconBounds by remember { mutableStateOf<Rect?>(null) }
        val sourceIconCenter = remember {
            derivedStateOf { sourceIconBounds?.center?.minus(hostOrigin) }
        }
        val resolvedCompactItem = compactItem
            ?: if (!detachTrailingItem && selectedKey == trailingItem.key) items.first() else null

        key(detachTrailingItem) {
        BottomNavigationContact(
            backdrop = backdrop,
            modifier = modifier,
            mergedProgress = if (detachTrailingItem) null else compactProgress,
        ) {
            Layout(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { hostOrigin = it.positionInWindow() },
                content = {
                    SonifyDemoNavigationBar(
                        items = mainItems,
                        selectedKey = selectedKey,
                        onSelected = onSelected,
                        onReselect = onReselect,
                        onExpand = onExpand,
                        compactProgress = compactProgress,
                        compactSize = compactSize,
                        backdrop = backdrop,
                        modifier = Modifier.zIndex(1f),
                        compactItem = resolvedCompactItem,
                        onItemBoundsChanged = { key, bounds ->
                            if (key != trailingItem.key || detachTrailingItem || compactProgress.value <= 0f) {
                                onItemBoundsChanged?.invoke(key, bounds)
                            }
                        },
                        onItemIconBoundsChanged = { key, bounds ->
                            if (key == trailingItem.key && compactProgress.value <= 0f) {
                                sourceIconBounds = bounds
                            }
                        },
                    )
                    CompositionLocalProvider(LocalBottomControlContactMemberActive provides auxiliaryContactActive) {
                        SonifyFloatingTrailingControl(
                            compactProgress = compactProgress,
                            onClick = {
                                if (selectedKey == trailingItem.key) {
                                    if (onReselect != null) {
                                        haptics.click()
                                        onReselect(trailingItem.key)
                                    } else {
                                        onSelected(trailingItem.key)
                                    }
                                } else {
                                    haptics.click()
                                    onSelected(trailingItem.key)
                                }
                            },
                            backdrop = backdrop,
                            compactSize = compactSize,
                            modifier = Modifier
                                .zIndex(2f)
                                .graphicsLayer {
                                    alpha = if (detachTrailingItem) 1f else compactProgress.value.coerceIn(0f, 1f)
                                },
                            itemSelected = trailingItem.key == selectedKey,
                            itemActive = auxiliaryActive.value,
                            itemContentDescription = trailingItem.contentDescription,
                            onBoundsChanged = { bounds -> onItemBoundsChanged?.invoke(trailingItem.key, bounds) },
                        ) {
                            SfIcon(
                                symbol = trailingItem.symbol,
                                contentDescription = trailingItem.contentDescription,
                                tint = LocalGlassColors.current.let {
                                    if (trailingItem.key == selectedKey) it.accent else it.content
                                },
                                size = CompactBottomControlIconSize,
                                fontSize = 16.sp,
                                weight = FontWeight.Medium,
                                fontFeatureSettings = "'ss16' 1",
                                fitGlyphToBounds = false,
                                modifier = Modifier.graphicsLayer {
                                    if (!detachTrailingItem) {
                                        translationY = ((sourceIconCenter.value?.y ?: (size.height / 2f)) -
                                            NavigationBarSurfaceHeight.toPx() / 2f) * (1f - compactProgress.value)
                                    }
                                },
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val width = constraints.maxWidth
                val height = NavigationBarSurfaceHeight.roundToPx()
                val auxiliaryWidth = height
                val gap = 8.dp.roundToPx()
                val mainWidth = if (detachTrailingItem) {
                    (width - auxiliaryWidth - gap).coerceAtLeast(1)
                } else {
                    width
                }
                val main = measurables[0].measure(Constraints.fixed(mainWidth, height))
                val auxiliary = measurables[1].measure(Constraints.fixed(auxiliaryWidth, height))
                layout(width, height) {
                    main.place(if (isLtr) 0 else width - mainWidth, 0)
                    val targetX = if (isLtr) width - auxiliaryWidth else 0
                    if (detachTrailingItem) {
                        auxiliary.place(targetX, 0)
                    } else {
                        val progress = compactProgress.value.coerceIn(0f, 1f)
                        if (progress > 0f) {
                            val center = sourceIconCenter.value?.x ?: if (isLtr) {
                                width * (mainItems.lastIndex + 0.5f) / mainItems.size
                            } else {
                                width * 0.5f / mainItems.size
                            }
                            val sourceX = center - auxiliaryWidth / 2f
                            auxiliary.place((sourceX + (targetX - sourceX) * progress).roundToInt(), 0)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SonifyFloatingTrailingControl(
    compactProgress: State<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop,
    compactSize: Dp = CompactBottomControlSize,
    itemSelected: Boolean? = null,
    itemActive: Boolean = true,
    itemContentDescription: String? = null,
    onBoundsChanged: ((Rect) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val contact = LocalBottomControlContact.current
    Box(
        modifier
            .size(NavigationBarSurfaceHeight)
            .then(contact?.takeIf { it.capturesLensSource.value }?.neighborRecordingModifier ?: Modifier)
            .then(
                if (!itemActive) {
                    Modifier.clearAndSetSemantics {}
                } else if (itemSelected != null) {
                    Modifier.clearAndSetSemantics {
                        role = Role.Tab
                        selected = itemSelected
                        itemContentDescription?.let { contentDescription = it }
                        onClick { onClick(); true }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        GlasmioIconButton(
            onClick = onClick,
            enabled = itemActive,
            backdrop = backdrop,
            style = GlassSurfaceStyle.Navigation,
            nativeNavigationFlex = true,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val side = NavigationBarSurfaceHeight -
                        (NavigationBarSurfaceHeight - compactSize) * compactProgress.value
                    val pixels = if (side.isSpecified) side.roundToPx().coerceAtLeast(0) else Constraints.Infinity
                    val childConstraints = if (pixels == Constraints.Infinity) {
                        constraints
                    } else {
                        Constraints.fixed(
                            constraints.constrainWidth(pixels),
                            constraints.constrainHeight(pixels),
                        )
                    }
                    val child = measurable.measure(childConstraints)
                    layout(child.width, child.height) { child.placeRelative(0, 0) }
                }
                .onGloballyPositioned { coordinates ->
                    if (itemActive) onBoundsChanged?.invoke(coordinates.boundsInWindow())
                },
            morphProgress = compactProgress,
            morphCaptureWidth = NavigationBarSurfaceHeight,
        ) {
            content()
        }
    }
}
