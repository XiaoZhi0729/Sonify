package yos.music.player.ui.widgets.basic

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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.widgets.basic.rawStatusBarsTopPx
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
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
    minItemSize: Dp = DiscoveryMinImageSize,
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
    minItemSize: Dp = DiscoveryMinImageSize,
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
 * 顶栏液态玻璃圆钮（返回键 / 「更多」）的表面 tint：**封面提取色**，由页面下发。
 *
 * 与底栏胶囊完全同一套范式（见 `LiquidBottomTabs.containerTintProvider`）：表面色是
 * 固定白 / `#1C1C1E` 半透明，tint 画在表面色之上、描边高光之下，浓度与 HSV 整形
 * 都交给 [yos.music.player.ui.navigation.accentTintOf]（明度/饱和度被钳在安全区间，
 * 所以无论封面是纯黑还是纯白，白色表面色都透得出来，固定的黑/白图标色不会糊）。
 *
 * 未提供时（无提取色的页面，如设置页、本地音乐）不叠 tint，等价于纯固定表面色，
 * 与底栏在无染色页上的表现一致。
 */
val LocalTitleBarAccentTint = compositionLocalOf<Color?> { null }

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
@Composable
fun rememberTitleBackdrop(
    pageColorOverride: Color? = null,
    blit: Boolean = false,
    gradient: PageGradient? = null
): LayerBackdrop {
    val pageColor = pageColorOverride
        ?: LocalTitlePageColor.current
        ?: MaterialTheme.colorScheme.background
    val pageColorState = rememberUpdatedState(pageColor)
    val onDraw: ContentDrawScope.() -> Unit = remember(gradient) {
        {
            // 渐变优先：绘制期取当前值，交叉淡化推进只失效重绘，不重建 backdrop。
            // pageColor 同理经 State 在绘制期读取，底色渐变动画期间不重建 LayerBackdrop。
            //
            // 种子层是 3× 尺寸、录制后被裁到节点范围，可见的只有画布中间三分之一，
            // 所以必须用 tripleCanvasBrush（把整条渐变映射到 1/3–2/3），否则页面
            // 只能看到渐变的中段。上下各三分之一用首尾色平铺，不露空白。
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
    // blit 保持调用方的值：种子层就是屏幕上可见的页面底色，渐变画在同一层里，
    // 因此「种子 == 真实像素」这条前提在渐变激活时依然成立，blit 依旧安全。
    return rememberLayerBackdrop(onDraw = onDraw, blitRecordedContent = blit)
}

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
    minItemSize: Dp = DiscoveryMinImageSize,
    extraTopPadding: Dp = 0.dp,
    topRightIcon: ImageVector? = null,
    onTopRightIcon: (() -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    indexBarLabels: List<String> = emptyList(),
    onIndexSelect: ((Int) -> Unit)? = null,
    content: LazyGridScope.() -> Unit
) {
    val state = gridState
    val refresh = rememberMochiRefreshState(refreshing, onRefresh)
    // Nexio 式二态折叠：大标题触及栏缘前不透明、没入后小标题才出现、松手吸附到两端
    val collapse = rememberTitleCollapse(state, extraTopPadding)
    val showIndexBar = indexBarLabels.isNotEmpty() && onIndexSelect != null

    // 默认右上角图标：用于一级 Tab 页面（Home / Discovery / Library / Search）。
    // 当调用方没有自定义 rightBarIcon 但传了 topRightIcon + onTopRightIcon 时，
    // 自动用 TitleBarIcon（液态玻璃圆钮：42dp 底 + 23dp 图标，页面顶部平底、
    // 滚动后毛玻璃+投影，材质见 LiquidTopBarButton）渲染。
    // 该图标渲染在 TitleBar 顶部（与大标题上方），不受大标题 37dp 下移影响。
    val effectiveRightBarIcon: @Composable (RowScope.() -> Unit)? =
        rightBarIcon ?: if (topRightIcon != null && onTopRightIcon != null) {
            {
                TitleBarIcon(
                    icon = topRightIcon,
                    onBack = onTopRightIcon
                )
            }
        } else null

    // blit=true：Base 页底色恒为 LocalTitlePageColor（无 provider 时即主题白/黑，与
    // shell 的 colorScheme.background 严格相等），种子色与真实背景逐像素一致，
    // 录制层可直接上屏，省掉整页内容的第二遍绘制。
    //
    // 封面取色渐变激活时（LocalPageGradient 非空）种子改画渐变；渐变与底色画在
    // 同一层里，blit 前提依旧成立（见 rememberTitleBackdrop 文档）。
    val pageGradient = LocalPageGradient.current
    val titleBackdrop = rememberTitleBackdrop(blit = true, gradient = pageGradient)
    val overlayHost = remember { TitleOverlayHost() }
    val titleBackdropEnabled = remember(collapse, overlayHost, effectiveRightBarIcon, titleBackdrop, state) {
        {
            // 卡片转场期间底页静止缩放且顶栏已持有采样画面时冻结双遍录制，
            // 用户在返回期通过共享手势主动拖动底页（state.isScrollInProgress）时立即恢复实时采样。
            val frozenForCallerTransition =
                yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning &&
                    titleBackdrop.contentVersion > 0 &&
                    !state.isScrollInProgress &&
                    overlayHost.slots.isEmpty()
            !frozenForCallerTransition && (
                collapse.showBarBackground.value ||
                    overlayHost.slots.isNotEmpty() ||
                    (!SettingsLibrary.BarBlurEffect && effectiveRightBarIcon != null)
            )
        }
    }
    val statusBarTopPx = rawStatusBarsTopPx()
    val titleBackdropClipRect = remember<androidx.compose.ui.graphics.drawscope.DrawScope.() -> androidx.compose.ui.geometry.Rect?>(
        overlayHost,
        statusBarTopPx,
    ) {
        {
            if (overlayHost.slots.isNotEmpty()) null
            else androidx.compose.ui.geometry.Rect(
                0f,
                0f,
                size.width,
                // 顶栏最大采样深度 = 状态栏 + 54dp 顶栏 + 24dp 渐进模糊尾 + 14dp 半径 = 状态栏 + 92dp；
                // 留 +20dp 安全裕量（状态栏 + 112dp），避免把下方未进入顶栏的列表行拖进采样条带。
                (statusBarTopPx + 112.dp.toPx()).coerceAtMost(size.height)
            )
        }
    }

    CompositionLocalProvider(
        LocalTitlePageBackdrop provides titleBackdrop,
        LocalTitleOverlayHost provides overlayHost,
    ) {
        Box(Modifier.fillMaxSize()) {
            val gridContent: @Composable () -> Unit = {
                LazyVerticalGrid(
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        .titleCollapseTouchTracker(collapse)
                        .layerBackdrop(
                            titleBackdrop,
                            enabled = titleBackdropEnabled,
                            clipRect = titleBackdropClipRect
                        )
                        .overScrollVertical(offsetObserver = refresh.offsetObserver)
                        .observeBottomChromePageScroll(state),
                    flingBehavior = rememberOverscrollFlingBehavior { state },
                    columns = GridCells.Adaptive(minSize = minItemSize),
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp/*, bottom = 18.dp*/,
                        top = 54.dp + extraTopPadding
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

            gridContent()
            if (onRefresh != null) {
                // 锚点 = 列表内容上沿（首项顶边）；刷新中下滚时跟着首项上移淡出
                MochiRefreshIndicator(
                    refresh,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 54.dp + extraTopPadding),
                    scrollAway = {
                        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
                        else Float.MAX_VALUE
                    },
                )
            }

            TitleBar(
                title = title,
                onBack = onBack,
                showSmallTitle = collapse.showSmallTitle,
                backdrop = titleBackdrop,
                barBackgroundVisible = collapse.showBarBackground,
                rightBarIcon = effectiveRightBarIcon,
                leftBarIcon = leftBarIcon
            )

            if (showIndexBar) {
                MochiIndexBar(
                    labels = indexBarLabels,
                    onSelect = onIndexSelect!!,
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
    content: LazyListScope.() -> Unit
) {
    val state = listState
    val refresh = rememberMochiRefreshState(refreshing, onRefresh)
    // Nexio 式二态折叠：大标题触及栏缘前不透明、没入后小标题才出现、松手吸附到两端
    val collapse = rememberTitleCollapse(state, extraTopPadding)
    val showIndexBar = indexBarLabels.isNotEmpty() && onIndexSelect != null

    // 默认右上角图标：用于一级 Tab 页面（Home / Discovery / Library / Search）。
    // 当调用方没有自定义 rightBarIcon 但传了 topRightIcon + onTopRightIcon 时，
    // 自动用 TitleBarIcon（液态玻璃圆钮：42dp 底 + 23dp 图标，页面顶部平底、
    // 滚动后毛玻璃+投影，材质见 LiquidTopBarButton）渲染。
    // 该图标渲染在 TitleBar 顶部（与大标题上方），不受大标题 37dp 下移影响。
    val effectiveRightBarIcon: @Composable (RowScope.() -> Unit)? =
        rightBarIcon ?: if (topRightIcon != null && onTopRightIcon != null) {
            {
                TitleBarIcon(
                    icon = topRightIcon,
                    onBack = onTopRightIcon
                )
            }
        } else null

    // blit=true：Base 页底色恒为 LocalTitlePageColor（无 provider 时即主题白/黑，与
    // shell 的 colorScheme.background 严格相等），种子色与真实背景逐像素一致，
    // 录制层可直接上屏，省掉整页内容的第二遍绘制。
    //
    // 封面取色渐变激活时（LocalPageGradient 非空）种子改画渐变；渐变与底色画在
    // 同一层里，blit 前提依旧成立（见 rememberTitleBackdrop 文档）。
    val pageGradient = LocalPageGradient.current
    val titleBackdrop = rememberTitleBackdrop(blit = true, gradient = pageGradient)
    val overlayHost = remember { TitleOverlayHost() }
    val titleBackdropEnabled = remember(collapse, overlayHost, effectiveRightBarIcon, titleBackdrop, state) {
        {
            // 卡片转场期间底页静止缩放且顶栏已持有采样画面时冻结双遍录制，
            // 用户在返回期通过共享手势主动拖动底页（state.isScrollInProgress）时立即恢复实时采样。
            val frozenForCallerTransition =
                yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning &&
                    titleBackdrop.contentVersion > 0 &&
                    !state.isScrollInProgress &&
                    overlayHost.slots.isEmpty()
            !frozenForCallerTransition && (
                collapse.showBarBackground.value ||
                    overlayHost.slots.isNotEmpty() ||
                    (!SettingsLibrary.BarBlurEffect && effectiveRightBarIcon != null)
            )
        }
    }
    val statusBarTopPx = rawStatusBarsTopPx()
    val titleBackdropClipRect = remember<androidx.compose.ui.graphics.drawscope.DrawScope.() -> androidx.compose.ui.geometry.Rect?>(
        overlayHost,
        statusBarTopPx,
    ) {
        {
            if (overlayHost.slots.isNotEmpty()) null
            else androidx.compose.ui.geometry.Rect(
                0f,
                0f,
                size.width,
                // 顶栏最大采样深度 = 状态栏 + 54dp 顶栏 + 24dp 渐进模糊尾 + 14dp 半径 = 状态栏 + 92dp；
                // 留 +20dp 安全裕量（状态栏 + 112dp），避免把下方未进入顶栏的列表行拖进采样条带。
                (statusBarTopPx + 112.dp.toPx()).coerceAtMost(size.height)
            )
        }
    }

    CompositionLocalProvider(
        LocalTitlePageBackdrop provides titleBackdrop,
        LocalTitleOverlayHost provides overlayHost,
    ) {
        Box(Modifier.fillMaxSize()) {
            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    state = state,
                    userScrollEnabled = userScrollEnabled,
                    modifier = Modifier
                        .fillMaxSize()
                        .titleCollapseTouchTracker(collapse)
                        .layerBackdrop(
                            titleBackdrop,
                            enabled = titleBackdropEnabled,
                            clipRect = titleBackdropClipRect
                        )
                        .overScrollVertical(offsetObserver = refresh.offsetObserver)
                        .observeBottomChromePageScroll(state),
                    flingBehavior = rememberOverscrollFlingBehavior { state },
                    contentPadding = PaddingValues(
                        top = 54.dp + extraTopPadding,
                    )
                ) {
                    item("title") {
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
                    item("navbar") {
                        Spacer(modifier = Modifier.navigationBarsHeight(bottomPadding))
                    }
                }
            }

            listContent()
            if (onRefresh != null) {
                MochiRefreshIndicator(
                    refresh,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 54.dp + extraTopPadding),
                    scrollAway = {
                        if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
                        else Float.MAX_VALUE
                    },
                )
            }

            TitleBar(
                title = title,
                onBack = onBack,
                showSmallTitle = collapse.showSmallTitle,
                backdrop = titleBackdrop,
                barBackgroundVisible = collapse.showBarBackground,
                rightBarIcon = effectiveRightBarIcon,
                leftBarIcon = leftBarIcon
            )

            if (showIndexBar) {
                MochiIndexBar(
                    labels = indexBarLabels,
                    onSelect = onIndexSelect!!,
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

/**
 * 大标题透明度：随首个 item 滚出视口从 1 衰减到 0（与参考页同公式）。
 * 自带滚动列表的详情页把首 item 当作标题区，即可获得同样的折叠节奏。
 */
@Composable
fun rememberAlpha(state: LazyListState): State<Float> {
    return remember("BaseTitle_alpha") {
        derivedStateOf {
            val currentOffsetY =
                state.layoutInfo.visibleItemsInfo.find { it.index == 0 }?.offset ?: -1
            val height = state.layoutInfo.visibleItemsInfo.find { it.index == 0 }?.size ?: -1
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
    return remember("BaseTitle_showSmallTitle") {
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
            state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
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
            state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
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
    // 触发用「offset 稳定 150ms」而不是等 isScrollInProgress=false——惯性衰减动画有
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
        var stable: Job? = null
        launch {
            snapshotFlow { currentFirstItem()?.first }
                .collect {
                    stable?.cancel()
                    stable = launch {
                        delay(50)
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

    return TitleCollapseState(largeTitleAlpha, showBarBackground, showSmallTitle, touchActive)
}

/**
 * TitleBar 向顶栏图标按钮透传的玻璃参数：采样源 + 滚动联动的两个透明度。
 * TitleBarIcon 在调用方组合（如 NormalMusic 的 rightBarIcon），拿不到 TitleBar
 * 内部作用域，故经 CompositionLocal 透传；TitleBar 调用 rightBarIcon() 时 provide。
 */
internal class TitleBarGlassContext(
    val backdrop: Backdrop,
    val backdropAlpha: () -> Float,
    val shadowAlpha: () -> Float,
    val freezeSample: (() -> Boolean)? = null,
)

internal val LocalTitleBarGlass = compositionLocalOf<TitleBarGlassContext?> { null }

/**
 * 顶栏「更多」下拉菜单的采样源：「页面原始内容 + 顶栏材质表面」的组合层。
 *
 * 与 [LocalTitleBarGlass] 分开两条的**唯一原因**是开关语义不同：那条同时充当
 * 「这颗钮是不是液态玻璃圆钮」的开关（[TitleBarIcon] 据此选 42dp 玻璃钮或 28dp
 * 扁平圆钮），只能在「工具栏液态玻璃」开启时 provide；本条的消费者是
 * [yos.music.player.ui.widgets.dropdown.TitleBarGlassMenu]，两种开关状态下都应该
 * 采到「顶栏已经模糊 + 叠过页面底色」的表面 —— 关闭玻璃时顶栏本身退化为均匀
 * 14dp 模糊 + 0.7 页面色，同样把结果导出进 barSurfaceBackdrop，这里照样组合。
 *
 * 顶栏材质节点住在 AnimatedVisibility 里：滚回顶部后节点卸载，但导出层
 * **不会**留下过期快照 —— detach 时 [com.kyant.backdrop.backdrops.LayerBackdrop]
 * 的 layerCoordinates 被清空，采样直接 return（DrawBackdropNode.onDetach），
 * 组合结果此时退化为纯页面内容。
 *
 * 类型是 [Backdrop] 而非 LayerBackdrop：下发的是 [rememberCombinedBackdrop] 的组合层。
 */
internal val LocalTitleBarMenuBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 顶栏采样源（页面 Hero / 封面）的刷新世代信号：当封面或渐进模糊在转场中途到达并触发
 * `LayerBackdrop` 单帧补录时，递增该世代以同帧唤醒独立图层中的顶栏玻璃圆钮重采一次。
 */
internal val LocalTitleBackdropContentEpoch = compositionLocalOf<(() -> Int)?> { null }

/**
 * 设置页玻璃弹层（LiquidDropdown）的采样源：Title 页滚动内容层背景。
 * 弹层用它对背后的列表内容做 vibrancy+blur 玻璃化；无上下文时弹层走近实色兜底。
 */
val LocalTitlePageBackdrop = compositionLocalOf<LayerBackdrop?> { null }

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
    contentColor: Color? = null
) {
    val resolvedPainter = painter ?: icon?.let { rememberVectorPainter(it) } ?: return
    val glass = LocalTitleBarGlass.current
    if (glass != null) {
        // 液态玻璃圆钮（NexioSchedule LiquidTopBarButton 材质）：页面在顶部时是
        // 半透明平底圆，滚动后变毛玻璃 + 投影；尺寸从 28dp 增至 42dp、图标 19→23dp。
        // 图标着色沿用 Nexio 原版（浅色黑 85% / 深色白 85%），如需主题红改
        // LiquidTopBarButton 的 iconTint 调用处即可。
        Box(
            modifier = Modifier
                .padding(end = 10.dp)
                .then(modifier)
        ) {
            LiquidTopBarButton(
                onClick = { onBack?.invoke() },
                backdrop = glass.backdrop,
                icon = resolvedPainter,
                contentDescription = contentDescription,
                iconSize = iconSize,
                backdropAlpha = glass.backdropAlpha,
                shadowAlpha = glass.shadowAlpha,
                // 同返回键：圆底未出现时图标压在页面背景上，用页面文字色自适应
                idleIconTint = contentColor,
                draggable = true,
                freezeSample = glass.freezeSample,
            )
        }
    } else {
        val isLightTheme = !isFlamingoInDarkMode()
        val pageBackdrop = LocalTitlePageBackdrop.current
        val accentTint = LocalTitleBarAccentTint.current
        val frostedScale = frostedBlurScale
        val surfaceColor = frostedTopBarSurfaceColor(isLightTheme)
        val borderColor = frostedTopBarBorderColor(isLightTheme)
        val iconTint = frostedTopBarIconTint(isLightTheme)
        val frostedEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(frostedScale) {
                { blur(TitleBarFrostedBlurDp.toPx() * frostedScale) }
            }
        val pageTransition = yos.music.player.ui.navigation.cirro.LocalPageTransitionState.current
        val freezeFrostedSample: (() -> Boolean)? = remember(pageTransition, pageBackdrop) {
            if (pageBackdrop != null) {
                {
                    (pageTransition?.isTransitioning?.value == true ||
                        yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning) &&
                        pageBackdrop.contentVersion > 0
                }
            } else null
        }
        val circleShapeProvider = remember { { CircleShape } }
        val frostedSurfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
            remember(surfaceColor, accentTint) {
                {
                    drawRect(surfaceColor)
                    if (accentTint != null && accentTint.alpha > 0.005f) {
                        drawRect(accentTint)
                    }
                }
            }
        val backdropModifier = if (pageBackdrop != null) {
            Modifier.drawBackdrop(
                backdrop = pageBackdrop,
                shape = circleShapeProvider,
                effects = frostedEffects,
                highlight = null,
                shadow = null,
                onDrawSurface = frostedSurfaceDraw,
                freezeSample = freezeFrostedSample,
            )
        } else {
            Modifier.background(surfaceColor, CircleShape)
        }
        Box(
            modifier = Modifier
                // TitleBar 内容区已在外层 Box(629 行)做过 statusBarsPadding，
                // 此处再加会让 accompanist inset 二次扣高、按钮变形，见 TitleBar 注释。
                .padding(end = 10.dp)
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

/**
 * 顶栏：滚动离屏后浮现小标题（18.5sp Bold）+ 模糊/纯色背景 + 返回按钮。
 * 参考页由 BaseTitleList/BaseTitleGrid 调用；自带滚动列表的详情页可直接复用
 * （需自行准备 [showSmallTitle] 与 [backdrop]，见 rememberShowSmallTitle/rememberTitleBackdrop）。
 */
@Composable
fun TitleBar(
    title: String,
    onBack: (() -> Unit)?,
    rightBarIcon: @Composable (RowScope.() -> Unit)? = null,
    /**
     * 顶栏左侧槽位（与 [rightBarIcon] 同一行、同一高度，只是靠左）。
     *
     * 一级 Tab 页（资料库）在无返回键时用它放账号头像：位置与「更多」圆钮齐平对称，
     * 不占大标题那行，因此大标题 37dp 下移与滚动折叠全都不受影响。
     * 有 [onBack] 时该槽位不渲染（返回键优先，避免两个控件叠在左端）。
     */
    leftBarIcon: @Composable (RowScope.() -> Unit)? = null,
    showSmallTitle: State<Boolean>,
    // 页面内容录制层（见 rememberTitleBackdrop）。必须是 LayerBackdrop：顶栏材质要把
    // 自己的绘制结果导出成第二个层，供栏内玻璃圆钮采样。
    backdrop: LayerBackdrop,
    // 顶栏背景（模糊+渐变）与玻璃按钮的可见时机。默认与小标题同拍；
    // Base 页传入"任何滚动即出现"的状态（Nexio 式常驻顶栏），让大标题从玻璃下穿过。
    barBackgroundVisible: State<Boolean>? = null,
    // 关闭「工具栏液态玻璃」时的返回键着色。默认仍是主题红（primary），
    // 页面底色不是主题色的页面（如在线专辑详情的封面色底）传入自身文字色。
    // 玻璃分支无需此参数：LiquidTopBarButton 自带固定高对比度玻璃底。
    backIconTint: Color? = null,
    // 全屏封面详情页（Hero 出血到状态栏背后）：即使未滚动也保持顶栏圆钮玻璃底可见，
    // 避免纯图标落在封面高亮或杂色角落时难以辨认。
    alwaysShowButtonGlass: Boolean = false,
    // 页面采样源的刷新世代回调（可选）：转场中途若底层 Hero 到位并补录了 backdrop，
    // 读该回调可同帧唤醒玻璃圆钮单次重采，常规静止/转场帧保持零开销冻结。
    backdropContentEpoch: (() -> Int)? = null,
) {
    val barVisible = barBackgroundVisible ?: showSmallTitle
    val buttonGlassVisible = alwaysShowButtonGlass || barVisible.value
    val glassBackdropAlpha = remember { Animatable(if (buttonGlassVisible) 1f else 0f) }
    val glassShadowAlpha = remember { Animatable(if (buttonGlassVisible) 1f else 0f) }
    LaunchedEffect(buttonGlassVisible) {
        val target = if (buttonGlassVisible) 1f else 0f
        launch { glassBackdropAlpha.animateTo(target, tween(150)) }
        launch { glassShadowAlpha.animateTo(target, tween(150)) }
    }
    // 顶栏玻璃圆钮的采样源 = 页面原始内容 + 顶栏材质表面。
    // 顶栏材质把自己的绘制结果（模糊 / 页面底色 / 尾部淡出）导出进 barSurfaceBackdrop，
    // 圆钮再采样两者的组合：钮内画面与它背后真正的顶栏表面一致，而不是栏下原始内容
    // （只采样原始内容会让钮内比周围更清晰、且缺顶栏底色）。
    // 两个层都必须在 AnimatedVisibility 之外创建：材质节点会随进出场挂载/卸载，
    // 而圆钮始终持有这个采样源。
    val barSurfaceBackdrop = rememberLayerBackdrop()
    val barGlassBackdrop = rememberCombinedBackdrop(backdrop, barSurfaceBackdrop)
    val pageTransition = yos.music.player.ui.navigation.cirro.LocalPageTransitionState.current
    val freezeGlassSample: () -> Boolean = remember(pageTransition, backdrop, backdropContentEpoch) {
        {
            backdropContentEpoch?.invoke()
            (pageTransition?.isTransitioning?.value == true ||
                yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning) &&
                backdrop.contentVersion > 0
        }
    }
    val backIcon = painterResource(id = R.drawable.ic_back)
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
            Spacer(
                modifier = Modifier
                    .then(
                        if (SettingsLibrary.BarBlurEffect) {
                            // 顶栏表面色 = 页面底色：设置页是分组灰、其余页白/黑。
                            // 若这里仍写死近白，灰底设置页的顶栏会被染白而与背景脱节。
                            val pageColor = titleBarPageColor()
                            // 真·渐进模糊：半径随 Y 从 12dp 连续收到 0，并向栏下多延伸
                            // 40dp 作为淡出尾巴（见 titleBarProgressiveBlur）。
                            // 这样淡出不会被顶栏底边裁断，过渡长度也更接近原参考实现。
                            titleBarProgressiveBlur(
                                backdrop = backdrop,
                                tintColor = pageColor,
                                exportedBackdrop = barSurfaceBackdrop,
                                freezeSample = freezeGlassSample,
                            )
                        } else {
                            // 关闭"工具栏液态玻璃"：顶栏退化为均匀模糊——采样顶栏下方内容做
                            // 恒定半径模糊，并叠一层半透明页面底色，取代原先的纯色块。
                            // 走的是本库的 drawPlainBackdrop + blur，与底栏/迷你条的
                            // drawBackdrop 材质同一套 backdrop 链路（都不是 Haze）。
                            //
                            // exportedBackdrop 与玻璃分支同等传：栏内玻璃控件（顶栏「更多」
                            // 下拉菜单）要采样「模糊 + 0.7 底色」之后的表面，而不是栏下原始
                            // 内容。导出内容 = drawBackdropLayer + onDrawSurface，不含节点自身
                            // 内容（见 DrawBackdropNode.drawCardContents）。
                            val pageColor = titleBarPageColor()
                            val rectShape = remember { { androidx.compose.ui.graphics.RectangleShape } }
                            val frostedScale = frostedBlurScale
                            val frostedEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
                                remember(frostedScale) {
                                    { blur(TitleBarFrostedBlurDp.toPx() * frostedScale) }
                                }
                            val frostedSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
                                remember(pageColor) {
                                    { drawRect(pageColor.copy(alpha = 0.7f)) }
                                }
                            Modifier.drawPlainBackdrop(
                                backdrop = backdrop,
                                shape = rectShape,
                                effects = frostedEffects,
                                exportedBackdrop = barSurfaceBackdrop,
                                onDrawSurface = frostedSurface,
                                freezeSample = freezeGlassSample,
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
                    if (onBack != null) {
                        // start 16dp：圆钮左缘与设置页卡片（RoundColumn）左缘对齐。
                        Box(Modifier.padding(start = 16.dp)) {
                            if (SettingsLibrary.BarBlurEffect) {
                                // 返回键为液态玻璃圆钮（NexioSchedule 材质）：42dp 圆 +
                                // ic_back 18dp、x -2dp 光学偏移（25dp 实测过大，用户反馈缩小）；
                                // 按住可拖动（高光跟手 + 倾斜 + 松手回弹）。图标着色见 LiquidTopBarButton。
                                LiquidTopBarButton(
                                    onClick = onBack,
                                    // 采样"页面内容 + 顶栏材质表面"的组合层，
                                    // 而不是栏下原始内容，见 barGlassBackdrop 注释。
                                    backdrop = barGlassBackdrop,
                                    icon = backIcon,
                                    contentDescription = null,
                                    iconSize = 18.dp,
                                    iconOffset = DpOffset((-2).dp, 0.dp),
                                    backdropAlpha = { glassBackdropAlpha.value },
                                    shadowAlpha = { glassShadowAlpha.value },
                                    // 圆底未出现（未滚动）时图标直接压在页面背景上：
                                    // 用页面文字色，否则固定黑/白会与封面底色融为一体。
                                    // 与关闭玻璃分支的扁平图标同色（backIconTint）。
                                    idleIconTint = backIconTint,
                                    draggable = true,
                                    freezeSample = freezeGlassSample,
                                )
                            } else {
                                // 关闭"工具栏液态玻璃"后不再有玻璃圆底/边缘光，退回纯图标；
                                // 全屏封面页在未滚动（压在封面上）时补一层半透明护底圆，确保任意封面可读。
                                val showFlatPill = alwaysShowButtonGlass && !barVisible.value
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .then(
                                            if (showFlatPill) {
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.28f))
                                            } else Modifier
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onBack
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = backIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (showFlatPill) Color.White else (backIconTint ?: MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }

                    // 左侧槽位：与右侧「更多」同一行、同一垂直中心，只是靠最左。
                    // 有返回键时不渲染（返回键已占左端）。
                    // 不写 fillMaxSize：只占内容宽度，避免盖住中间小标题的命中区。
                    if (leftBarIcon != null && onBack == null) {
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
                        AnimatedVisibility(
                            visible = showSmallTitle.value,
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

                    if (rightBarIcon != null) {
                        Row(Modifier.fillMaxSize().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            // 采样源两种开关状态都下发（见 LocalTitleBarMenuBackdrop）：
                            // 关闭"工具栏液态玻璃"时顶栏照样把「14dp 模糊 + 0.7 页面色」
                            // 导出进 barSurfaceBackdrop，「更多」菜单因此采到模糊后的表面。
                            // LocalTitleBarGlass 仍只在开启时 provide —— 它是
                            // TitleBarIcon 的玻璃钮开关，放开会让扁平圆钮变成 42dp 玻璃钮。
                            if (SettingsLibrary.BarBlurEffect) {
                                CompositionLocalProvider(
                                    LocalTitleBarGlass provides TitleBarGlassContext(
                                        backdrop = barGlassBackdrop,
                                        backdropAlpha = { glassBackdropAlpha.value },
                                        shadowAlpha = { glassShadowAlpha.value },
                                        freezeSample = freezeGlassSample,
                                    ),
                                    LocalTitleBarMenuBackdrop provides barGlassBackdrop,
                                    LocalTitleBackdropContentEpoch provides backdropContentEpoch,
                                ) {
                                    rightBarIcon()
                                }
                            } else {
                                CompositionLocalProvider(
                                    LocalTitleBarMenuBackdrop provides barGlassBackdrop,
                                    LocalTitleBackdropContentEpoch provides backdropContentEpoch,
                                ) {
                                    rightBarIcon()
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
