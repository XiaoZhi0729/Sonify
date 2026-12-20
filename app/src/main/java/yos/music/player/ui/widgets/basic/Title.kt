package yos.music.player.ui.widgets.basic

import android.annotation.SuppressLint
import yos.music.player.observeBottomChromePageScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCirc
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import yos.music.player.ui.widgets.basic.statusBarsPadding
import yos.music.player.ui.widgets.mochi.MochiIndexBar
import yos.music.player.ui.widgets.mochi.MochiRefreshIndicator
import yos.music.player.ui.widgets.mochi.mochiRefreshHold
import yos.music.player.ui.widgets.mochi.rememberMochiRefreshState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.widgets.basic.rawStatusBarsTopPx
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope as GlasmioBackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop as GlasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop as rememberGlasmioCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop as rememberGlasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop as glasmioDrawBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop as glasmioDrawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur as glasmioBlur
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.PageGradient
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.frostedTopBarBorderColor
import yos.music.player.ui.widgets.liquid.frostedTopBarIconTint
import yos.music.player.ui.widgets.liquid.frostedTopBarSurfaceColor

/*@OptIn(ExperimentalCupertinoApi::class)
@Composable
fun NewTitle(
    modifier: Modifier = Modifier,
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val state = rememberLazyListState()
    CupertinoScaffold(
        modifier = modifier,
        topBar = {
            CupertinoTopAppBar(
                title = {
                Text(text = title)
                },
                navigationIcon = {
                        CupertinoIcon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onBack?.invoke()
                            })
                },
                actions = {
                    if (rightIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(
                                        bounded = false
                                    ),
                                    onClick = onRightIcon!!
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = rightIcon,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize(),
                                tint = Color.Black withNight Color.White
                            )
                        }
                    }
                }
            )
        }
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize()
        ) {
            content()
        }
    }
}*/

/*@Composable
fun Title(
    title: String,
    subTitle: String? = null,
    individualScroll: Boolean,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    content: @Composable () -> Unit
) =
    BaseTitle(
        title = title,
        subTitle = subTitle,
        individualScroll = true,
        onBack = onBack,
        rightIcon = rightIcon,
        onRightIcon = onRightIcon,
        content as Any
    )*/

import yos.music.player.ui.widgets.basic.statusBarsHeight

@Composable
fun Title(
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    bottomPadding: Dp = 134.dp,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    // 大标题水平 padding：默认 20dp（主页/资料库/搜索等一级 Tab 与详情页内容体系）；
    // 设置系页面用 ListHeader(32dp) 分组标题，传 32.dp 与之对齐。
    titleHorizontalPadding: Dp = 20.dp,
    // 启动浮现的第几块（null = 不参与）。只作用于**大标题文案本身**：
    // 整页那个 layerBackdrop 录制层不能加 alpha，否则会给它多建一层离屏缓冲。
    revealIndex: Int? = null,
    // 外部持有 listState（滚动加载更多等场景需要观察滚动位置）；默认内部自建
    listState: LazyListState = rememberLazyListState(),
    // 下拉刷新（opt-in）：传 onRefresh 才启用；未传时列表路径逐像素不变
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    userScrollEnabled: Boolean = true,
    // 仅横向轨道/含实时玻璃卡片的页面（如主页 Discovery）显式传 true 保持定宽裁切；
    // 资料库、搜索与网格页默认 false，使卡片与搜索框随侧栏形变逐帧丝滑缩放（配合硬件圆角快路径保持 120Hz）。
    stableWidthDuringSidebarMorph: Boolean = false,
    content: LazyListScope.() -> Unit
) =
    BaseTitle(
        title = title,
        subTitle = subTitle,
        onBack = onBack,
        rightIcon = rightIcon,
        onRightIcon = onRightIcon,
        rightBarIcon = rightBarIcon,
        leftBarIcon = leftBarIcon,
        grid = false,
        listState = listState,
        bottomPadding = bottomPadding,
        extraTopPadding = extraTopPadding,
        topRightIcon = topRightIcon,
        onTopRightIcon = onTopRightIcon,
        titleHorizontalPadding = titleHorizontalPadding,
        revealIndex = revealIndex,
        onRefresh = onRefresh,
        refreshing = refreshing,
        indexBarLabels = indexBarLabels,
        onIndexSelect = onIndexSelect,
        userScrollEnabled = userScrollEnabled,
        stableWidthDuringSidebarMorph = stableWidthDuringSidebarMorph,
        content = content
    )

@Composable
fun TitleWithLazyVerticalGrid(
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    minItemSize: Dp = DiscoveryGridMinItemSize,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    // 外部持有 gridState（滚动加载更多等场景需要观察滚动位置）；默认内部自建
    gridState: LazyGridState = rememberLazyGridState(),
    // 下拉刷新（opt-in）：传 onRefresh 才启用；未传时网格路径逐像素不变
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    stableWidthDuringSidebarMorph: Boolean = false,
    content: LazyGridScope.() -> Unit
) =
    BaseTitle(
        title = title,
        subTitle = subTitle,
        onBack = onBack,
        rightIcon = rightIcon,
        onRightIcon = onRightIcon,
        rightBarIcon = rightBarIcon,
        leftBarIcon = leftBarIcon,
        minItemSize = minItemSize,
        grid = true,
        extraTopPadding = extraTopPadding,
        topRightIcon = topRightIcon,
        onTopRightIcon = onTopRightIcon,
        gridState = gridState,
        onRefresh = onRefresh,
        refreshing = refreshing,
        indexBarLabels = indexBarLabels,
        onIndexSelect = onIndexSelect,
        stableWidthDuringSidebarMorph = stableWidthDuringSidebarMorph,
        content = content
    )

@Composable
private fun BaseTitle(
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    minItemSize: Dp = DiscoveryGridMinItemSize,
    grid: Boolean,
    bottomPadding: Dp = 134.dp,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    // 外部持有 listState（滚动加载更多等场景需要观察滚动位置）；默认内部自建
    listState: LazyListState = rememberLazyListState(),
    titleHorizontalPadding: Dp = 20.dp,
    // 启动浮现的第几块（null = 不参与）
    revealIndex: Int? = null,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    userScrollEnabled: Boolean = true,
    stableWidthDuringSidebarMorph: Boolean = false,
    content: Any
) {
    if (grid) {
        BaseTitleGrid(
            title = title,
            subTitle = subTitle,
            onBack = onBack,
            rightIcon = rightIcon,
            onRightIcon = onRightIcon,
            rightBarIcon = rightBarIcon,
            leftBarIcon = leftBarIcon,
            minItemSize = minItemSize,
            extraTopPadding = extraTopPadding,
            topRightIcon = topRightIcon,
            onTopRightIcon = onTopRightIcon,
            gridState = gridState,
            onRefresh = onRefresh,
            refreshing = refreshing,
            indexBarLabels = indexBarLabels,
            onIndexSelect = onIndexSelect,
            stableWidthDuringSidebarMorph = stableWidthDuringSidebarMorph,
            content = content as LazyGridScope.() -> Unit
        )
    } else {
        BaseTitleList(
            title = title,
            subTitle = subTitle,
            onBack = onBack,
            rightIcon = rightIcon,
            onRightIcon = onRightIcon,
            rightBarIcon = rightBarIcon,
            leftBarIcon = leftBarIcon,
            bottomPadding = bottomPadding,
            extraTopPadding = extraTopPadding,
            topRightIcon = topRightIcon,
            onTopRightIcon = onTopRightIcon,
            titleHorizontalPadding = titleHorizontalPadding,
            listState = listState,
            revealIndex = revealIndex,
            onRefresh = onRefresh,
            refreshing = refreshing,
            indexBarLabels = indexBarLabels,
            onIndexSelect = onIndexSelect,
            userScrollEnabled = userScrollEnabled,
            stableWidthDuringSidebarMorph = stableWidthDuringSidebarMorph,
            content = content as LazyListScope.() -> Unit
        )
    }
}

/**
 * 列表背后的页面底色。列表/网格自身是透明的，顶栏模糊的采样层需要一层不透明底色
 * 作种子（否则采样为空、模糊「似有似无」），该色**必须与页面实际背景一致**：
 * 设置页是分组灰 secondary，其余页是白/黑。不一致时顶栏会与页面出现明显色差。
 * 未提供时按主题取白/黑（与 MaterialTheme.colorScheme.background 一致）。
 */
val LocalTitlePageColor = compositionLocalOf<Color?> { null }

/**
 * 顶栏模糊的 tint 色：页面底色，或（封面取色渐变激活时）渐变的平均色。
 *
 * 必须走平均色而不是顶端色：顶栏下方覆盖的是渐变的顶部若干百分比，而模糊采样会
 * 把顶栏附近整段内容都揉进来，用平均色更接近模糊后的实际观感，顶栏与页面之间不会
 * 出现一条可见的色差带。
 */
@Composable
private fun titleBarPageColor(): Color {
    val fallback = LocalTitlePageColor.current ?: MaterialTheme.colorScheme.background
    val gradient = LocalPageGradient.current ?: return fallback
    return gradient.averageColor(fallback)
}

/**
 * 顶栏模糊的采样源：带不透明底色的层背景。
 * 先用 drawRect 铺满 3× 尺寸的底色作种子，再 drawContent；列表/网格本身透明，
 * 故不会透出黑底。参考页（BaseTitleGrid/BaseTitleList）与自带滚动列表的详情页共用。
 *
 * [pageColorOverride] 供「底色不是由 [LocalTitlePageColor] 提供」的场景显式传色
 * （如在 CompositionLocalProvider 之前就要创建 backdrop）。null 时行为不变。
 *
 * [blit] 见 [rememberLayerBackdrop] 的 blitRecordedContent：录制层直接上屏，省掉第二遍
 * drawContent。**仅当 seed 色恒等于页面真实背景色时才可开启**，否则两者像素不同——
 * 典型反例是底色走 animateColorAsState 的页面（种子用目标色，背景是动画中间值，
 * 过渡期会被这层盖成纯色）。纯色底页面可安全开启。
 *
 * [gradient] 非空时种子改用整屏纵向渐变（封面取色）。**渐变一律走绘制期读取**，
 * 不进 `remember` 的键：否则交叉淡化每推进一档就新建一个 LayerBackdrop，顶栏模糊
 * 采样被反复重置。渐变画在与底色同一层里，[blit] 的前提（种子 == 真实像素）
 * 依然成立，故不受影响。
 */
/**
 * Glasmio 原生页面采样层：种子层画 3× 尺寸的页面底色或封面纵向渐变（绘制期读取），
 * 再叠加节点内容；供 `BaseTitleGrid` / `BaseTitleList` 及后续已迁移页面直接使用。
 */
@Composable
fun rememberGlasmioTitleBackdrop(
    pageColorOverride: Color? = null,
    gradient: PageGradient? = null,
): GlasmioLayerBackdrop {
    val pageColor = pageColorOverride
        ?: LocalTitlePageColor.current
        ?: MaterialTheme.colorScheme.background
    val pageColorState = rememberUpdatedState(pageColor)
    val onDraw: ContentDrawScope.() -> Unit = remember(gradient) {
        {
            val active = gradient?.current()
            if (active != null) {
                drawRect(
                    brush = active.tripleCanvasBrush,
                    size = Size(size.width * 3f, size.height * 3f),
                    topLeft = Offset(-size.width, -size.height)
                )
            } else {
                drawRect(
                    color = pageColorState.value,
                    size = Size(size.width * 3f, size.height * 3f),
                    topLeft = Offset(-size.width, -size.height)
                )
            }
            drawContent()
        }
    }
    return rememberGlasmioLayerBackdrop(onDraw = onDraw)
}

@SuppressLint("RestrictedApi")
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun BaseTitleGrid(
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    minItemSize: Dp = DiscoveryGridMinItemSize,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    stableWidthDuringSidebarMorph: Boolean = false,
    content: LazyGridScope.() -> Unit
) {
    val state = gridState
    val refresh = rememberMochiRefreshState(refreshing, onRefresh)
    // 平板顶部居中 GlasmioTabBar 激活时，为二级页大标题补足 14dp 顶距（总计 statusBars + 76dp），
    // 对齐 Glasmio Demo 的 72dp 顶部留白，避免与顶部胶囊和下拉刷新指示器视觉紧贴或重叠。
    val topTabBarActive = LocalSonifyTopTabBarActive.current
    val fullPaneWidthPx = LocalSonifyFullPaneWidthPx.current
    val effectiveExtraTopPadding =
        if (topTabBarActive && extraTopPadding < 14.dp) 14.dp else extraTopPadding
    // Nexio 式二态折叠：大标题触及栏缘前不透明、没入后小标题才出现、松手吸附到两端
    val collapse = rememberTitleCollapse(state, effectiveExtraTopPadding)

    val effectiveRightBarIcon: @Composable (RowScope.() -> Unit)? =
        rightBarIcon ?: if (topRightIcon != null && onTopRightIcon != null) {
            {
                TitleBarIcon(
                    icon = topRightIcon,
                    onBack = onTopRightIcon
                )
            }
        } else null

    val pageGradient = LocalPageGradient.current
    val pageColor = LocalTitlePageColor.current ?: MaterialTheme.colorScheme.background
    val pageColorState = rememberUpdatedState(pageColor)
    // 使用默认 DefaultOnDraw + reuseContent = true：整页仅执行一遍录制并直接复用上屏。
    val titleBackdrop = rememberGlasmioLayerBackdrop()
    val registeredCleanBackdrop = rememberRegisteredActiveContentBackdrop(titleBackdrop)
    val overlayHost = remember { TitleOverlayHost() }
    val hasRecordedBackdrop = remember(titleBackdrop) { BooleanArray(1) }
    val pageFrozen = yos.music.player.ui.navigation.cirro.LocalCirroPageFrozen.current
    val captureEnabled by remember(collapse, overlayHost, effectiveRightBarIcon, onBack, leftBarIcon, registeredCleanBackdrop, pageFrozen) {
        derivedStateOf {
            val needed = registeredCleanBackdrop ||
                collapse.showBarBackground.value ||
                overlayHost.slots.isNotEmpty() ||
                (SettingsLibrary.BarBlurEffect && (onBack != null || effectiveRightBarIcon != null || leftBarIcon != null)) ||
                (!SettingsLibrary.BarBlurEffect && effectiveRightBarIcon != null)
            needed &&
                !(yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning && hasRecordedBackdrop[0]) &&
                !(pageFrozen() && hasRecordedBackdrop[0])
        }
    }
    val statusBarTopPx = rawStatusBarsTopPx()
    val density = LocalDensity.current
    val topBandCaptureHeight = remember(statusBarTopPx, density) {
        // 顶栏最大采样深度 = 状态栏 + 54dp 顶栏 + 34dp 渐进模糊尾 + 10dp 半径 + 20dp 安全裕量
        with(density) { statusBarTopPx.toDp() + 118.dp }
    }
    val maxCaptureHeight by remember(overlayHost, topBandCaptureHeight, registeredCleanBackdrop) {
        derivedStateOf {
            // 注册为纯净页面源时保持 Dp.Unspecified，走 LayerBackdropNode 单层 reuseContent 快路径
            // 并同时覆盖底部 240dp 区域供底栏/迷你播放器切片采样。
            if (registeredCleanBackdrop || overlayHost.needsFullBackdrop) Dp.Unspecified else topBandCaptureHeight
        }
    }

    // 录制子树（LazyVerticalGrid）外只提供页面级引用与弹层宿主，严禁把 GlasmioBackdropProvider
    // 套在录制源自身子树上，避免列表内控件误采 titleBackdrop 触发 RenderNode 自引用循环。
    val topBandSource = rememberSonifyTitleTopBandSource(backdrop = titleBackdrop)
    CompositionLocalProvider(
        LocalTitlePageGlasmioBackdrop provides titleBackdrop,
        LocalTitleOverlayHost provides overlayHost,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { topBandSource.rootCoordinates[0] = it }
        ) {
            val sidebarMorphing = LocalSonifySidebarMorphing.current
            val morphWidthModifier = if (stableWidthDuringSidebarMorph && fullPaneWidthPx > 0) {
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val measureWidth = if (sidebarMorphing()) {
                            maxOf(constraints.maxWidth, fullPaneWidthPx)
                        } else {
                            constraints.maxWidth
                        }
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = measureWidth,
                                maxWidth = measureWidth,
                            )
                        )
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
            } else {
                Modifier
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(morphWidthModifier)
            ) {
                LazyVerticalGrid(
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer()
                        .titleCollapseTouchTracker(collapse)
                        .recordTitleTopBand(
                            source = topBandSource,
                            backdrop = titleBackdrop,
                            maxHeight = topBandCaptureHeight,
                            active = { captureEnabled },
                            fullPaneWidthPx = fullPaneWidthPx,
                        )
                        .conditionalLayerBackdrop(
                            backdrop = titleBackdrop,
                            captureEnabled = captureEnabled,
                            maxCaptureHeight = maxCaptureHeight,
                            reuseContent = true,
                        )
                        .trackBackdropPosition(titleBackdrop)
                        .drawBehind {
                            val active = pageGradient?.current()
                            if (active != null) {
                                drawRect(brush = active.brush)
                            } else {
                                drawRect(color = pageColorState.value)
                            }
                            if (captureEnabled) {
                                hasRecordedBackdrop[0] = true
                            }
                        }
                        .overScrollVertical(offsetObserver = refresh.offsetObserver)
                        .observeBottomChromePageScroll(state),
                    flingBehavior = rememberOverscrollFlingBehavior { state },
                    columns = GridCells.Adaptive(minSize = minItemSize),
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 54.dp + effectiveExtraTopPadding
                    )
                ) {
                    item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.mochiRefreshHold(refresh)) {
                            Spacer(modifier = Modifier.statusBarsHeight())
                            TitleItem(
                                title,
                                subTitle,
                                rightIcon,
                                onRightIcon,
                                collapse.largeTitleAlpha,
                                true
                            )
                        }
                    }
                    content()
                    item("navbar", span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(modifier = Modifier.navigationBarsHeight(134.dp))
                    }
                }
            }

            if (onRefresh != null) {
                // 锚点 = 列表内容上沿（首项顶边）；刷新中下滚时跟着首项上移淡出
                MochiRefreshIndicator(
                    refresh,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 54.dp + effectiveExtraTopPadding),
                    scrollAway = {
                        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
                        else Float.MAX_VALUE
                    },
                )
            }

            // 覆盖层（顶栏与弹层宿主）位于录制子树之外，安全下发 GlasmioBackdropProvider。
            // 通过 topBandSource（内置 PositionIndependentSource CanvasBackdrop）向顶栏渐进模糊与圆钮供源，
            // 转场与侧栏形变期实现真正 0 失效与 0 图层重绘，同时下拉菜单仍通过 titleBackdrop 采样全页。
            GlasmioBackdropProvider(titleBackdrop) {
                CompositionLocalProvider(LocalTitleTopBandSource provides topBandSource) {
                    TitleBar(
                        title = title,
                        onBack = onBack,
                        showSmallTitle = collapse.showSmallTitle,
                        backdrop = titleBackdrop,
                        barBackgroundVisible = collapse.showBarBackground,
                        rightBarIcon = effectiveRightBarIcon,
                        leftBarIcon = leftBarIcon
                    )
                }

                val indexSelect = onIndexSelect
                if (indexBarLabels.isNotEmpty() && indexSelect != null) {
                    MochiIndexBar(
                        labels = indexBarLabels,
                        onSelect = indexSelect,
                        onDragActiveChange = { active -> collapse.touchActive.value = active },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 54.dp, bottom = 110.dp, end = 2.dp)
                    )
                }

                // 页面级弹层宿主：渲染在列表与顶栏之上（设置页下拉玻璃弹层）
                TitleOverlayHostSlot(overlayHost)
            }
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun BaseTitleList(
    title: String,
    subTitle: String? = null,
    onBack: (() -> Unit)? = null,
    rightIcon: ImageVector? = null,
    onRightIcon: (() -> Unit)? = null,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    bottomPadding: Dp = 134.dp,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    // 外部持有 listState（滚动加载更多等场景需要观察滚动位置）；默认内部自建
    listState: LazyListState = rememberLazyListState(),
    titleHorizontalPadding: Dp = 20.dp,
    // 启动浮现的第几块（null = 不参与）。只作用于大标题文案本身。
    revealIndex: Int? = null,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    userScrollEnabled: Boolean = true,
    stableWidthDuringSidebarMorph: Boolean = false,
    content: LazyListScope.() -> Unit
) {
    val state = listState
    val refresh = rememberMochiRefreshState(refreshing, onRefresh)
    // 平板顶部居中 GlasmioTabBar 激活时，为二级页大标题补足 14dp 顶距（总计 statusBars + 76dp），
    // 对齐 Glasmio Demo 的 72dp 顶部留白，避免与顶部胶囊和下拉刷新指示器视觉紧贴或重叠。
    val topTabBarActive = LocalSonifyTopTabBarActive.current
    val fullPaneWidthPx = LocalSonifyFullPaneWidthPx.current
    val effectiveExtraTopPadding =
        if (topTabBarActive && extraTopPadding < 14.dp) 14.dp else extraTopPadding
    // Nexio 式二态折叠：大标题触及栏缘前不透明、没入后小标题才出现、松手吸附到两端
    val collapse = rememberTitleCollapse(state, effectiveExtraTopPadding)

    val effectiveRightBarIcon: @Composable (RowScope.() -> Unit)? =
        rightBarIcon ?: if (topRightIcon != null && onTopRightIcon != null) {
            {
                TitleBarIcon(
                    icon = topRightIcon,
                    onBack = onTopRightIcon
                )
            }
        } else null

    val pageGradient = LocalPageGradient.current
    val pageColor = LocalTitlePageColor.current ?: MaterialTheme.colorScheme.background
    val pageColorState = rememberUpdatedState(pageColor)
    // 使用默认 DefaultOnDraw + reuseContent = true：整页仅执行一遍录制并直接复用上屏。
    val titleBackdrop = rememberGlasmioLayerBackdrop()
    val registeredCleanBackdrop = rememberRegisteredActiveContentBackdrop(titleBackdrop)
    val overlayHost = remember { TitleOverlayHost() }
    val hasRecordedBackdrop = remember(titleBackdrop) { BooleanArray(1) }
    val pageFrozen = yos.music.player.ui.navigation.cirro.LocalCirroPageFrozen.current
    val captureEnabled by remember(collapse, overlayHost, effectiveRightBarIcon, onBack, leftBarIcon, registeredCleanBackdrop, pageFrozen) {
        derivedStateOf {
            val needed = registeredCleanBackdrop ||
                collapse.showBarBackground.value ||
                overlayHost.slots.isNotEmpty() ||
                (SettingsLibrary.BarBlurEffect && (onBack != null || effectiveRightBarIcon != null || leftBarIcon != null)) ||
                (!SettingsLibrary.BarBlurEffect && effectiveRightBarIcon != null)
            needed &&
                !(yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning && hasRecordedBackdrop[0]) &&
                !(pageFrozen() && hasRecordedBackdrop[0])
        }
    }
    val statusBarTopPx = rawStatusBarsTopPx()
    val density = LocalDensity.current
    val topBandCaptureHeight = remember(statusBarTopPx, density) {
        // 顶栏最大采样深度 = 状态栏 + 54dp 顶栏 + 34dp 渐进模糊尾 + 10dp 半径 + 20dp 安全裕量
        with(density) { statusBarTopPx.toDp() + 118.dp }
    }
    val maxCaptureHeight by remember(overlayHost, topBandCaptureHeight, registeredCleanBackdrop) {
        derivedStateOf {
            // 注册为纯净页面源时保持 Dp.Unspecified，走 LayerBackdropNode 单层 reuseContent 快路径
            // 并同时覆盖底部 240dp 区域供底栏/迷你播放器切片采样。
            if (registeredCleanBackdrop || overlayHost.needsFullBackdrop) Dp.Unspecified else topBandCaptureHeight
        }
    }

    val topBandSource = rememberSonifyTitleTopBandSource(backdrop = titleBackdrop)
    CompositionLocalProvider(
        LocalTitlePageGlasmioBackdrop provides titleBackdrop,
        LocalTitleOverlayHost provides overlayHost,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { topBandSource.rootCoordinates[0] = it }
        ) {
            val sidebarMorphing = LocalSonifySidebarMorphing.current
            val morphWidthModifier = if (stableWidthDuringSidebarMorph && fullPaneWidthPx > 0) {
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val measureWidth = if (sidebarMorphing()) {
                            maxOf(constraints.maxWidth, fullPaneWidthPx)
                        } else {
                            constraints.maxWidth
                        }
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = measureWidth,
                                maxWidth = measureWidth,
                            )
                        )
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(0, 0)
                        }
                    }
            } else {
                Modifier
            }
            // 必须包在独立的父 Box 上而非直接挂在 LazyColumn 自身：
            // Compose 的 LayoutNode.remeasure 仅在 LayoutNode 边界命中约束缓存；
            // 包在父 Box 上后，子 LazyColumn 在整个 400ms 侧栏形变期收到的永远是完全一致的
            // Constraints.fixed(fullPaneWidthPx, H)，直接走 0ms 约束快路径，彻底跳过全树重测。
            Box(
                Modifier
                    .fillMaxSize()
                    .then(morphWidthModifier)
            ) {
                LazyColumn(
                    state = state,
                    userScrollEnabled = userScrollEnabled,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer()
                        .titleCollapseTouchTracker(collapse)
                        .recordTitleTopBand(
                            source = topBandSource,
                            backdrop = titleBackdrop,
                            maxHeight = topBandCaptureHeight,
                            active = { captureEnabled },
                            fullPaneWidthPx = fullPaneWidthPx,
                        )
                        .conditionalLayerBackdrop(
                            backdrop = titleBackdrop,
                            captureEnabled = captureEnabled,
                            maxCaptureHeight = maxCaptureHeight,
                            reuseContent = true,
                        )
                        .trackBackdropPosition(titleBackdrop)
                        .drawBehind {
                            val active = pageGradient?.current()
                            if (active != null) {
                                drawRect(brush = active.brush)
                            } else {
                                drawRect(color = pageColorState.value)
                            }
                            if (captureEnabled) {
                                hasRecordedBackdrop[0] = true
                            }
                        }
                        .overScrollVertical(offsetObserver = refresh.offsetObserver)
                        .observeBottomChromePageScroll(state),
                    flingBehavior = rememberOverscrollFlingBehavior { state },
                    contentPadding = PaddingValues(
                        top = 54.dp + effectiveExtraTopPadding,
                    )
                ) {
                    item("title", contentType = "title_header") {
                        Column(
                            (if (revealIndex != null)
                                yos.music.player.ui.launch.launchRevealModifier(revealIndex)
                            else Modifier).mochiRefreshHold(refresh)
                        ) {
                            Spacer(modifier = Modifier.statusBarsHeight())
                            TitleItem(
                                title,
                                subTitle,
                                rightIcon,
                                onRightIcon,
                                collapse.largeTitleAlpha,
                                false,
                                titleHorizontalPadding
                            )
                        }
                    }
                    content()
                    item("navbar", contentType = "navbar_spacer") {
                        Spacer(modifier = Modifier.navigationBarsHeight(bottomPadding))
                    }
                }
            }

            if (onRefresh != null) {
                MochiRefreshIndicator(
                    refresh,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 54.dp + effectiveExtraTopPadding),
                    scrollAway = {
                        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
                        else Float.MAX_VALUE
                    },
                )
            }

            GlasmioBackdropProvider(titleBackdrop) {
                CompositionLocalProvider(LocalTitleTopBandSource provides topBandSource) {
                    TitleBar(
                        title = title,
                        onBack = onBack,
                        showSmallTitle = collapse.showSmallTitle,
                        backdrop = titleBackdrop,
                        barBackgroundVisible = collapse.showBarBackground,
                        rightBarIcon = effectiveRightBarIcon,
                        leftBarIcon = leftBarIcon
                    )
                }

                val indexSelect = onIndexSelect
                if (indexBarLabels.isNotEmpty() && indexSelect != null) {
                    MochiIndexBar(
                        labels = indexBarLabels,
                        onSelect = indexSelect,
                        onDragActiveChange = { active -> collapse.touchActive.value = active },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 54.dp, bottom = 110.dp, end = 2.dp)
                    )
                }

                // 页面级弹层宿主：渲染在列表与顶栏之上（设置页下拉玻璃弹层）
                TitleOverlayHostSlot(overlayHost)
            }
        }
    }
}

/**
 * 大标题透明度：随首个 item 滚出视口从 1 衰减到 0（与参考页同公式）。
 * 自带滚动列表的详情页把首 item 当作标题区，即可获得同样的折叠节奏。
 */
@Composable
fun rememberAlpha(state: LazyListState): State<Float> {
    return remember(state) {
        derivedStateOf {
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull()
            if (item == null || item.index != 0) return@derivedStateOf 0f
            val currentOffsetY = item.offset
            val height = item.size
            when {
                currentOffsetY + height <= 0 -> 0f
                else -> (1f + ((currentOffsetY.toFloat() / height) * 1.8f)).coerceAtLeast(0f)
            }
        }
    }
}

/**
 * 小标题可见性：大标题完全滚出后显示，且列表非空时。
 */
@Composable
fun rememberShowSmallTitle(alpha: State<Float>, state: LazyListState): State<Boolean> {
    return remember(alpha, state) {
        derivedStateOf {
            alpha.value <= 0f && state.layoutInfo.visibleItemsInfo.isNotEmpty()
        }
    }
}

/**
 * 顶栏背景（模糊+渐变）与玻璃圆钮遮罩的可见性：列表向下滚动超过极小阈值（默认 4dp）即显示，
 * 避免轻触列表微小抖动误触发；与 [rememberShowSmallTitle] 解耦，不影响小标题出现时机。
 */
@Composable
fun rememberBarBackgroundVisible(
    state: LazyListState,
    threshold: Dp = 4.dp
): State<Boolean> {
    val thresholdPx = with(LocalDensity.current) { threshold.roundToPx() }
    return remember(state, thresholdPx) {
        derivedStateOf {
            shouldShowBarBackground(
                firstVisibleItemIndex = state.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
                thresholdPx = thresholdPx
            )
        }
    }
}

/** [rememberTitleCollapse] 的产出：三个绘制期状态。 */
class TitleCollapseState(
    /** 大标题透明度：触及顶栏下缘前恒为 1，之后在玻璃下溶解，完全没入时为 0。 */
    val largeTitleAlpha: State<Float>,
    /** 顶栏背景（模糊+渐变）可见性：列表发生任何滚动即为 true，回到顶部为 false。 */
    val showBarBackground: State<Boolean>,
    /** 小标题可见性：大标题完全没入顶栏后才为 true（两个标题从不同时出现）。 */
    val showSmallTitle: State<Boolean>,
    /** 手指是否按在列表上（[titleCollapseTouchTracker] 写入，吸附暂停判断用）。 */
    internal val touchActive: MutableState<Boolean> = mutableStateOf(false)
)

/**
 * 挂在折叠列表上：跟踪手指按下/抬起写入 [TitleCollapseState.touchActive]。
 * 不消费任何事件，对滚动/点击透明。
 */
fun Modifier.titleCollapseTouchTracker(state: TitleCollapseState): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            awaitFirstDown(
                requireUnconsumed = false,
                pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
            )
            state.touchActive.value = true
            // 等所有指针抬起（本版本 awaitAllPointersUp 为 internal，手写等价逻辑）
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (event.changes.all { !it.pressed }) break
            }
            state.touchActive.value = false
        }
    }

/**
 * 大标题折叠逻辑（NexioSchedule CollapsibleTopAppBar 式二态收敛）：
 *
 * - 大标题保持不透明直到顶部触及顶栏下缘，之后在顶栏玻璃下溶解，完全没入时小标题才出现
 *   ——两个标题从不同时可见，也不再有"半透明大标题悬停"的中间态；
 * - 顶栏背景在列表发生任何滚动时即出现（Nexio 顶栏常驻的等价行为），大标题从玻璃下
 *   穿过，而不是裸露着滑过状态栏；
 * - 滚动停止后若停在过渡区内（既没完全展开也没完全收起），自动吸附到更近的端点
 *   （Nexio settleAppBar：折叠比例 <0.5 弹回展开，否则收起）。
 *
 * 几何约定：Base 页首个 item = 状态栏占位 Spacer + 大标题文本；静止时 item offset 为 0，
 * 文本底边触及顶栏底缘（offset = -zone）记为折叠进度 1。
 * [extraTopPadding] 是列表 contentPadding 在 54dp 之外额外下移的大标题间距：
 * 该距离内大标题还在栏外自由区，必须保持完全不透明。
 */
@Composable
fun rememberTitleCollapse(state: LazyListState, extraTopPadding: Dp = 0.dp): TitleCollapseState =
    rememberTitleCollapseImpl(
        scrollable = state,
        firstItemInfo = {
            state.layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.index == 0 }
                ?.let { Pair(it.offset, it.size) }
        },
        isLayoutReady = { state.layoutInfo.totalItemsCount > 0 },
        extraTopPadding = extraTopPadding
    )

@Composable
fun rememberTitleCollapse(state: LazyGridState, extraTopPadding: Dp = 0.dp): TitleCollapseState =
    rememberTitleCollapseImpl(
        scrollable = state,
        firstItemInfo = {
            state.layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.index == 0 }
                ?.let { Pair(it.offset.y, it.size.height) }
        },
        isLayoutReady = { state.layoutInfo.totalItemsCount > 0 },
        extraTopPadding = extraTopPadding
    )

@Composable
private fun rememberTitleCollapseImpl(
    scrollable: ScrollableState,
    firstItemInfo: () -> Pair<Int, Int>?,
    isLayoutReady: () -> Boolean,
    extraTopPadding: Dp
): TitleCollapseState {
    val density = LocalDensity.current
    // 与 TitleItem 内部 Spacer(statusBarsHeight()) 同源（RawWindowInsets raw 读数），保证几何一致
    val statusPx = rawStatusBarsTopPx()
    val extraPx = with(density) { extraTopPadding.roundToPx() }
    val currentFirstItem by rememberUpdatedState(firstItemInfo)
    val currentLayoutReady by rememberUpdatedState(isLayoutReady)
    val touchActive = remember { mutableStateOf(false) }

    // 三个对外状态必须与 ui 在同一个 remember(key) 里创建：statusPx 首帧是 0、
    // insets 派发后才变 152，key 变化会重建 ui；若外层 derivedStateOf 不跟着重建，
    // 会永久引用旧 ui（旧 statusPx/zone），小标题永远差一截到不了折叠态。
    val states = remember(scrollable, extraPx, statusPx) {
        val uiState = derivedStateOf {
            calculateTitleCollapse(
                firstItemInfo = currentFirstItem(),
                isLayoutReady = currentLayoutReady(),
                extraPx = extraPx,
                statusPx = statusPx
            )
        }
        Triple(
            derivedStateOf { uiState.value.alpha },
            derivedStateOf { uiState.value.bar },
            derivedStateOf { uiState.value.small }
        )
    }
    val largeTitleAlpha = states.first
    val showBarBackground = states.second
    val showSmallTitle = states.third

    // 松手吸附（Nexio settleAppBar 等价）：过渡区内停住时滚向更近的端点。
    // 触发用「offset 稳定 50ms」而不是等 isScrollInProgress=false——惯性衰减动画有
    // 数百毫秒的亚像素隐形尾巴，视觉已停但状态仍算滚动中，等它会延迟数秒。
    // 吸附动画用 dispatchRawDelta 直写（不经滚动锁）：animateScrollBy 会排在仍在
    // 运行的衰减动画后面，锁等待同样造成延迟。手指按住时暂停吸附（touchActive），
    // 抬起后由 ③ 兜底重评估。
    LaunchedEffect(scrollable, extraPx, statusPx) {
        var snapJob: Job? = null
        var snapTarget = Float.NaN
        val fingerDown = touchActive

        fun evaluate() {
            val info = currentFirstItem()
            if (info == null) {
                snapJob?.cancel(); snapJob = null; snapTarget = Float.NaN
                return
            }
            val zone = (extraPx + info.second - statusPx).coerceAtLeast(1)
            val raw = -info.first.toFloat() / zone
            if (raw <= 0.005f || raw >= 1f) {
                snapJob?.cancel(); snapJob = null; snapTarget = Float.NaN
                return
            }
            val target = if (raw < 0.5f) 0f else -zone.toFloat()
            if (snapJob != null && snapTarget == target) return // 已在吸向同一端
            snapJob?.cancel()
            snapTarget = target
            snapJob = launch {
                try {
                    val start = info.first.toFloat()
                    val duration = 180_000_000L
                    var t = withFrameNanos { it }
                    val t0 = t
                    var last = start
                    while (t - t0 < duration) {
                        t = withFrameNanos { it }
                        val p = ((t - t0).toFloat() / duration).coerceIn(0f, 1f)
                        // EaseOutCubic：先快后缓，收尾不顿挫
                        val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                        val pos = start + (target - start) * eased
                        // 符号约定与 animateScrollBy 一致：正 delta = 向前滚 = offset 减小。
                        // 传反了会把列表往回推，与下一轮吸附来回拉锯形成振荡。
                        scrollable.dispatchRawDelta(last - pos)
                        last = pos
                    }
                    scrollable.dispatchRawDelta(last - target)
                } finally {
                    snapTarget = Float.NaN
                }
            }
        }

        // ① 视觉静止 50ms 即吸附（≈120Hz 下 3-4 帧无位移，手指按住时暂缓）。
        // 不能为 0：需要确认惯性确实停了，否则惯性中途就抢滚。
        launch {
            // Keep one timer per burst. Each offset change only moves the deadline.
            var stable: Job? = null
            var deadline = 0L
            snapshotFlow { currentFirstItem()?.first }
                .collect {
                    deadline = android.os.SystemClock.uptimeMillis() + 50L
                    if (stable?.isActive == true) return@collect
                    stable = launch {
                        while (true) {
                            val remaining = deadline - android.os.SystemClock.uptimeMillis()
                            if (remaining <= 0L) break
                            delay(remaining)
                        }
                        if (!fingerDown.value) evaluate()
                    }
                }
        }
        // ② 惯性状态结束兜底重评估（含抬起；与 ① 谁先到都幂等）
        snapshotFlow { scrollable.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) evaluate()
            }
    }

    return remember(states, touchActive) {
        TitleCollapseState(largeTitleAlpha, showBarBackground, showSmallTitle, touchActive)
    }
}

/**
 * TitleBar 向顶栏图标按钮透传 Glasmio 玻璃采样源与滚动联动的透明度。
 * TitleBarIcon 在调用方组合（如 NormalMusic 的 rightBarIcon），拿不到 TitleBar
 * 内部作用域，故经 CompositionLocal 透传；TitleBar 调用 rightBarIcon() 时 provide。
 */
internal class TitleBarGlassContext(
    val backdrop: GlasmioBackdrop,
    val backdropAlpha: () -> Float,
)

internal val LocalTitleBarGlass = compositionLocalOf<TitleBarGlassContext?> { null }

/**
 * 顶栏「更多」下拉菜单的 Glasmio 采样源：「页面原始内容 + 顶栏材质表面」的组合层。
 *
 * 与 [LocalTitleBarGlass] 分开两条的**唯一原因**是开关语义不同：那条同时充当
 * 「这颗钮是不是液态玻璃圆钮」的开关（[TitleBarIcon] 据此选 42dp 玻璃钮或磨砂圆钮），
 * 只能在「工具栏液态玻璃」开启时 provide；本条在两种开关状态下都下发给顶栏菜单。
 */
internal val LocalTitleBarMenuBackdrop = compositionLocalOf<GlasmioBackdrop?> { null }

/**
 * 顶栏采样源（页面 Hero / 封面）的刷新世代信号。
 */
internal val LocalTitleBackdropContentEpoch = compositionLocalOf<(() -> Int)?> { null }

/**
 * Glasmio 原生页面级采样源：供 `Title` 页及其覆盖层弹层（`LiquidDropdown` / `ListPopup` /
 * `TitleBarGlassMenu`）直接采样页面内容层。
 */
val LocalTitlePageGlasmioBackdrop = compositionLocalOf<GlasmioLayerBackdrop?> { null }

/**
 * 页面级弹层宿主：设置页下拉弹层渲染在 Title 页根 Box 顶层，与页面同窗口同帧。
 * androidx Popup 是独立子窗口：窗口创建/首帧合成的延迟会把展开弹簧的起步截断
 * （弹出来时动画已跑过半，观感生硬），返回键与触摸也走独立输入通道。
 * 对照 NexioSchedule 的 root Scaffold 弹层宿主（renderInRootScaffold）同思路。
 */
@Stable
class TitleOverlaySlot {
    internal val content = mutableStateOf<(@Composable () -> Unit)?>(null)
}

@Stable
class TitleOverlayHost {
    internal val slots = mutableStateMapOf<Any, TitleOverlaySlot>()

    /**
     * 需要整屏 backdrop 采样的活跃弹层（如展开中的顶栏玻璃菜单、列表行下拉菜单）。
     *
     * 区分「已注册 slot」与「需要整屏采样」的原因：
     * `TitleBarGlassMenu` 收起态也会常驻在 [slots]（42dp 顶栏按钮本体住在弹层宿主里），
     * 此时它仅落在顶栏高度内，页面可以保留顶栏 band clipRect 避免全屏录制开销；
     * 仅当菜单展开/退场动画中，或列表行任意位置弹出下拉菜单时，才放开 clipRect 做整屏录制。
     */
    internal val fullBackdropKeys = mutableStateMapOf<Any, Boolean>()

    val needsFullBackdrop: Boolean
        get() = fullBackdropKeys.isNotEmpty()

    /** 注册弹层内容；slot 对象保持稳定，内容通过可观察 State 更新。 */
    fun set(
        key: Any,
        needsFullBackdrop: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        val slot = slots[key] ?: TitleOverlaySlot().also { slots[key] = it }
        slot.content.value = content
        if (needsFullBackdrop) {
            if (fullBackdropKeys[key] != true) {
                fullBackdropKeys[key] = true
            }
        } else if (fullBackdropKeys.containsKey(key)) {
            fullBackdropKeys.remove(key)
        }
    }

    fun remove(key: Any) {
        slots.remove(key)
        fullBackdropKeys.remove(key)
    }
}

val LocalTitleOverlayHost = compositionLocalOf<TitleOverlayHost?> { null }

/** 独立作用域读取 slots：弹层注册/注销只重组这一层，不牵动页面内容。 */
@Composable
internal fun TitleOverlayHostSlot(host: TitleOverlayHost) {
    Box(Modifier.fillMaxSize()) {
        host.slots.forEach { (slotKey, slot) ->
            key(slotKey) { slot.content.value?.invoke() }
        }
    }
}

@Composable
fun TitleBarIcon(
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    iconSize: Dp = 23.dp,
    contentDescription: String? = null,
    onBack: (() -> Unit)? = null,
    // 扁平分支（未开「工具栏液态玻璃」）的图标着色；默认主题红。
    // 玻璃分支无需此参数：LiquidTopBarButton 用固定表面色 + 页面提取色 tint。
    contentColor: Color? = null,
    actionKey: Any? = null,
    visualKey: Any? = null,
) {
    val resolvedPainter = painter ?: icon?.let { rememberVectorPainter(it) } ?: return
    val glass = LocalTitleBarGlass.current
    if (LocalSonifyHeaderActionCollector.current != null) {
        if (glass != null) {
            val hapticFeedback = LocalHapticFeedback.current
            val currentOnBack = rememberUpdatedState(onBack)
            SonifyHeaderAction(
                actionKey = actionKey ?: icon?.name ?: contentDescription ?: currentCompositeKeyHash,
                visualKey = visualKey ?: icon?.name ?: painter ?: "icon",
                contentDescription = contentDescription,
                glassHosted = true,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                    currentOnBack.value?.invoke()
                },
            ) {
                Icon(
                    painter = resolvedPainter,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = LocalGlassColors.current.content,
                )
            }
        } else {
            SonifyHeaderAction(
                actionKey = actionKey ?: icon?.name ?: contentDescription ?: currentCompositeKeyHash,
                visualKey = visualKey ?: icon?.name ?: painter ?: "icon",
                contentDescription = contentDescription,
                glassHosted = false,
            ) {
                TitleBarIcon(
                    modifier, icon, painter, iconSize, contentDescription, onBack, contentColor,
                    actionKey, visualKey,
                )
            }
        }
        return
    }
    if (glass != null) {
        // 独立回退（预览/无持久化宿主）：直接渲染 Glasmio 44dp 圆钮，由外层 GlasmioToolbarActionGroup 管间距与融合。
        Box(modifier = modifier) {
            LiquidTopBarButton(
                onClick = { onBack?.invoke() },
                backdrop = glass.backdrop,
                icon = resolvedPainter,
                contentDescription = contentDescription,
                iconSize = iconSize,
                backdropAlpha = glass.backdropAlpha,
                idleIconTint = null,
                draggable = true,
            )
        }
    } else {
        val isLightTheme = !isFlamingoInDarkMode()
        val pageBackdrop: GlasmioBackdrop? = LocalSonifyHeaderBackdrop.current
            ?: LocalTitlePageGlasmioBackdrop.current
        val frostedScale = frostedBlurScale
        val surfaceColor = frostedTopBarSurfaceColor(isLightTheme)
        val borderColor = frostedTopBarBorderColor(isLightTheme)
        val iconTint = frostedTopBarIconTint(isLightTheme)
        val frostedEffects: GlasmioBackdropEffectScope.() -> Unit =
            remember(frostedScale) {
                {
                    val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale
                    if (radiusPx > 0.01f) glasmioBlur(radiusPx)
                }
            }
        val circleShapeProvider = remember { { CircleShape } }
        val frostedSurfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
            remember(surfaceColor) {
                {
                    drawRect(surfaceColor)
                }
            }
        val backdropModifier = if (pageBackdrop != null) {
            Modifier.glasmioDrawBackdrop(
                backdrop = pageBackdrop,
                shape = circleShapeProvider,
                effects = frostedEffects,
                highlight = null,
                shadow = null,
                onDrawSurface = frostedSurfaceDraw,
            )
        } else {
            Modifier.background(surfaceColor, CircleShape)
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .then(backdropModifier)
                .border(TitleBarFrostedBorderWidth, borderColor, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onBack?.invoke()
                }
                .then(modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = resolvedPainter,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = iconTint
            )
        }
    }
}

@Composable
private fun TitleBarBackButton(
    onBack: () -> Unit,
    backdrop: GlasmioBackdrop,
    glassAlpha: () -> Float,
    barVisible: State<Boolean>,
    alwaysShowButtonGlass: Boolean,
    backIconTint: Color?,
) {
    val backIcon = painterResource(R.drawable.ic_back)
    val description = stringResource(R.string.artist_detail_back)
    if (SettingsLibrary.BarBlurEffect) {
        LiquidTopBarButton(
            onClick = onBack,
            backdrop = backdrop,
            icon = backIcon,
            contentDescription = description,
            iconSize = 18.dp,
            iconOffset = DpOffset((-2).dp, 0.dp),
            backdropAlpha = glassAlpha,
            idleIconTint = null,
            draggable = true,
        )
    } else {
        val showFlatPill = alwaysShowButtonGlass && !barVisible.value
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(
                    if (showFlatPill) Modifier.clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f)) else Modifier
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = backIcon,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
                tint = if (showFlatPill) Color.White
                    else (backIconTint ?: MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * 顶栏：滚动离屏后浮现小标题（18.5sp Bold）+ Glasmio 渐进模糊/磨砂背景 + 返回按钮。
 * 参考页由 BaseTitleList/BaseTitleGrid 调用；自带滚动列表的详情页可直接复用
 * （需自行准备 [showSmallTitle] 与 [backdrop]，见 rememberShowSmallTitle/rememberGlasmioTitleBackdrop）。
 */
@Composable
fun TitleBar(
    title: String,
    onBack: (() -> Unit)?,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    showSmallTitle: State<Boolean>,
    backdrop: GlasmioBackdrop,
    barBackgroundVisible: State<Boolean>? = null,
    backIconTint: Color? = null,
    alwaysShowButtonGlass: Boolean = false,
    backdropContentEpoch: (() -> Int)? = null,
) {
    val barVisible = barBackgroundVisible ?: showSmallTitle
    // iOS 27 / Glasmio 1:1 规范：开启液态玻璃时，顶栏圆钮常驻浮起为 GlasmioIconButton
    val buttonGlassVisible = SettingsLibrary.BarBlurEffect || alwaysShowButtonGlass || barVisible.value
    val glassBackdropAlpha = remember { Animatable(if (buttonGlassVisible) 1f else 0f) }
    LaunchedEffect(buttonGlassVisible) {
        val target = if (buttonGlassVisible) 1f else 0f
        glassBackdropAlpha.animateTo(target, tween(150))
    }
    // 1:1 对齐 Glasmio Demo（GlasmioNavigationHeader）：顶栏圆钮直接采样页面内容层 backdrop，
    // 不再通过 exportedBackdrop + CombinedBackdrop 二次导出 1280x406/2800x259 顶栏层，
    // 消除每个顶栏圆钮额外触发的嵌套 RenderNode prepareTree 遍历与整宽 FBO 开销。
    val sharedButtons = RegisterSonifyHeader(
        leading = {
            if (onBack != null) {
                val backDescription = stringResource(R.string.artist_detail_back)
                if (SettingsLibrary.BarBlurEffect) {
                    val backIcon = painterResource(R.drawable.ic_back)
                    val hapticFeedback = LocalHapticFeedback.current
                    val currentOnBack = rememberUpdatedState(onBack)
                    SonifyHeaderAction(
                        actionKey = "navigation-back",
                        visualKey = "navigation-back",
                        contentDescription = backDescription,
                        groupKey = SonifyHeaderLeadingGroupKey,
                        glassHosted = true,
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                            currentOnBack.value()
                        },
                    ) {
                        Icon(
                            painter = backIcon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(18.dp)
                                .offset(x = (-2).dp),
                            tint = LocalGlassColors.current.content,
                        )
                    }
                } else {
                    SonifyHeaderAction(
                        actionKey = "navigation-back",
                        visualKey = "navigation-back",
                        contentDescription = backDescription,
                        groupKey = SonifyHeaderLeadingGroupKey,
                        glassHosted = false,
                    ) {
                        TitleBarBackButton(
                            onBack, backdrop, { glassBackdropAlpha.value }, barVisible,
                            alwaysShowButtonGlass, backIconTint,
                        )
                    }
                }
            } else {
                leftBarIcon?.invoke(this)
            }
        },
        trailing = {
            val rowScope = this
            CompositionLocalProvider(
                LocalTitleBarGlass provides if (SettingsLibrary.BarBlurEffect) {
                    TitleBarGlassContext(backdrop) { glassBackdropAlpha.value }
                } else null,
                LocalTitleBarMenuBackdrop provides backdrop,
                LocalTitleBackdropContentEpoch provides backdropContentEpoch,
            ) {
                rightBarIcon?.invoke(rowScope)
            }
        },
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = false, onClick = {})
    ) {
        AnimatedVisibility(
            visible = barVisible.value,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120))
        ) {
            val topBandSource = LocalTitleTopBandSource.current
            val barBlurBackdrop = if (topBandSource != null) {
                rememberTitleTopBandCanvasBackdrop(topBandSource, selfCoords = null)
            } else {
                backdrop
            }
            Spacer(
                modifier = Modifier
                    .then(
                        if (SettingsLibrary.BarBlurEffect) {
                            val pageColor = titleBarPageColor()
                            titleBarProgressiveBlur(
                                backdrop = barBlurBackdrop,
                                tintColor = pageColor,
                                exportedBackdrop = null,
                            )
                        } else {
                            val pageColor = titleBarPageColor()
                            val rectShape = remember { { androidx.compose.ui.graphics.RectangleShape } }
                            val frostedScale = frostedBlurScale
                            val frostedEffects: GlasmioBackdropEffectScope.() -> Unit =
                                remember(frostedScale) {
                                    {
                                        val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale
                                        if (radiusPx > 0.01f) glasmioBlur(radiusPx)
                                    }
                                }
                            val frostedSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
                                remember(pageColor) {
                                    { drawRect(pageColor.copy(alpha = 0.7f)) }
                                }
                            Modifier.glasmioDrawPlainBackdrop(
                                backdrop = barBlurBackdrop,
                                shape = rectShape,
                                effects = frostedEffects,
                                exportedBackdrop = null,
                                onDrawSurface = frostedSurface,
                            )
                        }
                    )
                    .fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
            ) {
                Box(Modifier.height(48.dp), contentAlignment = Alignment.CenterStart) {
                    if (onBack != null && !sharedButtons) {
                        // start 16dp：圆钮左缘与设置页卡片（RoundColumn）左缘对齐。
                        Box(Modifier.padding(start = 16.dp)) {
                            TitleBarBackButton(
                                onBack, backdrop, { glassBackdropAlpha.value }, barVisible,
                                alwaysShowButtonGlass, backIconTint,
                            )
                        }
                    }

                    if (leftBarIcon != null && onBack == null && !sharedButtons) {
                        Row(
                            Modifier.padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            leftBarIcon()
                        }
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 70.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val topTabBarActive = LocalSonifyTopTabBarActive.current
                        AnimatedVisibility(
                            visible = showSmallTitle.value && !topTabBarActive,
                            enter = fadeIn(animationSpec = tween(120, easing = EaseOut)) +
                                    expandVertically(
                                        expandFrom = Alignment.Top,
                                        clip = false,
                                        animationSpec = tween(120, easing = EaseOut)
                                    ),
                            exit = fadeOut(animationSpec = tween(120, easing = EaseInCirc)) +
                                    shrinkVertically(
                                        shrinkTowards = Alignment.Top,
                                        clip = false,
                                        animationSpec = tween(120, easing = EaseInCirc)
                                    )
                        ) {
                            Text(
                                text = title,
                                fontSize = 18.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (rightBarIcon != null && !sharedButtons) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(end = SonifyHeaderHorizontalPadding),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            if (SettingsLibrary.BarBlurEffect) {
                                CompositionLocalProvider(
                                    LocalTitleBarGlass provides TitleBarGlassContext(
                                        backdrop = backdrop,
                                        backdropAlpha = { glassBackdropAlpha.value },
                                    ),
                                    LocalTitleBarMenuBackdrop provides backdrop,
                                    LocalTitleBackdropContentEpoch provides backdropContentEpoch,
                                ) {
                                    GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                        rightBarIcon()
                                    }
                                }
                            } else {
                                CompositionLocalProvider(
                                    LocalTitleBarMenuBackdrop provides backdrop,
                                    LocalTitleBackdropContentEpoch provides backdropContentEpoch,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(SonifyHeaderActionGap),
                                    ) {
                                        rightBarIcon()
                                    }
                                }
                            }
                        }
                    }
                }

                if (!SettingsLibrary.BarBlurEffect) {
                    AnimatedVisibility(
                        visible = barVisible.value,
                        enter = fadeIn(animationSpec = tween(120, easing = EaseOut)),
                        exit = fadeOut(animationSpec = tween(120, easing = EaseInCirc))
                    ) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(0.12f)
                                .height(1.dp)
                                .background(Color.Black withNight Color.White)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleItem(
    title: String,
    subTitle: String?,
    rightIcon: ImageVector?,
    onRightIcon: (() -> Unit)?,
    alpha: State<Float>,
    grid: Boolean = false,
    titleHorizontalPadding: Dp = 20.dp
) {
    Row(
        Modifier
            .padding(horizontal = if (grid) 0.dp else titleHorizontalPadding)
            .padding(bottom = if (grid) 0.dp else 12.dp, top = 8.dp)
            .graphicsLayer {
                //compositingStrategy = CompositingStrategy.Offscreen
                this.alpha = alpha.value
            }) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Text(
                text = title,
                fontSize = 35.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 40.sp
            )
            if (subTitle != null) {
                Text(
                    text = subTitle,
                    color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.5f).color,
                    modifier = Modifier.padding(horizontal = 2.5.dp)
                )
            }
        }

        if (rightIcon != null) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterVertically),
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clickable(
                            enabled = onRightIcon != null,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onRightIcon ?: {}
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = rightIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun rememberIndexScrollOffsetPx(): Int {
    // LazyColumn / LazyVerticalGrid 的 contentPadding(top = 54.dp) 已抵消顶栏自身高度，
    // 这里只需补偿状态栏高度，否则会多留 54.dp 空白并触发大标题自动吸附回弹。
    return rawStatusBarsTopPx()
}

suspend fun LazyListState.scrollToIndexedItem(itemIndex: Int, topBarHeightPx: Int) {
    val safeIndex = itemIndex.coerceAtLeast(0)
    if (safeIndex == 0) {
        scrollToItem(0)
    } else {
        scrollToItem(safeIndex, scrollOffset = -topBarHeightPx)
    }
}

suspend fun LazyGridState.scrollToIndexedItem(itemIndex: Int, topBarHeightPx: Int) {
    val safeIndex = itemIndex.coerceAtLeast(0)
    if (safeIndex == 0) {
        scrollToItem(0)
    } else {
        scrollToItem(safeIndex, scrollOffset = -topBarHeightPx)
    }
}
