package yos.music.player.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.zIndex
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.BackEventCompat
import androidx.compose.runtime.getValue
import androidx.navigationevent.NavigationEvent
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import yos.music.player.code.utils.others.GlassProbe

val LocalHouseActive = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

@Composable
fun AppTabsShell(
    selectedHouse: HouseId,
    homeController: NavHostController,
    libraryController: NavHostController,
    searchController: NavHostController,
    favoritesController: NavHostController,
    galleryController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
    probe: GlassProbe = GlassProbe.Default,
    // 封面取色渐变源：由外壳算好传入，各 Tab 根页各自 opt-in（见 PageGradientRoot）。
    // 只在根页生效，二级页（艺人页/专辑页/歌单页）继续用各自的提取色。
    trackGradient: TrackBackdropGradient? = null,
    // 平板侧栏展开/收起变形动画期间为 true：延迟隐藏 Tab（alpha == 0）的宽度重测，
    // 避免不可见房子随 paneWidth 每帧触发 BoxWithConstraints / LazyVerticalGrid 子组合。
    sidebarMorphing: () -> Boolean = { false },
    // 汇报是否正处于 200ms Tab 交叉淡化期（任一房子 alpha 严格位于 (0, 1)），
    // 供宿主在交叉淡化期临时回退到外层 navBackdrop 以保持双页融合采样无损。
    houseTransitioningState: androidx.compose.runtime.MutableState<Boolean>? = null,
) {
    val homeAlphaState = animateFloatAsState(
        targetValue = if (selectedHouse == HouseId.Home) 1f else 0f,
        animationSpec = tween(200),
        label = "home-house-alpha"
    )
    val libraryAlphaState = animateFloatAsState(
        targetValue = if (selectedHouse == HouseId.Library) 1f else 0f,
        animationSpec = tween(200),
        label = "library-house-alpha"
    )
    val searchAlphaState = animateFloatAsState(
        targetValue = if (selectedHouse == HouseId.Search) 1f else 0f,
        animationSpec = tween(200),
        label = "search-house-alpha"
    )
    val favoritesAlphaState = animateFloatAsState(
        targetValue = if (selectedHouse == HouseId.Favorites) 1f else 0f,
        animationSpec = tween(200),
        label = "favorites-house-alpha"
    )
    val galleryAlphaState = animateFloatAsState(
        targetValue = if (selectedHouse == HouseId.Gallery) 1f else 0f,
        animationSpec = tween(200),
        label = "gallery-house-alpha"
    )
    if (houseTransitioningState != null) {
        val targetHome = rememberUpdatedState(if (selectedHouse == HouseId.Home) 1f else 0f)
        val targetLib = rememberUpdatedState(if (selectedHouse == HouseId.Library) 1f else 0f)
        val targetSearch = rememberUpdatedState(if (selectedHouse == HouseId.Search) 1f else 0f)
        val targetFav = rememberUpdatedState(if (selectedHouse == HouseId.Favorites) 1f else 0f)
        val targetGallery = rememberUpdatedState(if (selectedHouse == HouseId.Gallery) 1f else 0f)
        val anyTransitioning by remember(
            homeAlphaState,
            libraryAlphaState,
            searchAlphaState,
            favoritesAlphaState,
            galleryAlphaState,
        ) {
            derivedStateOf {
                homeAlphaState.value != targetHome.value ||
                    libraryAlphaState.value != targetLib.value ||
                    searchAlphaState.value != targetSearch.value ||
                    favoritesAlphaState.value != targetFav.value ||
                    galleryAlphaState.value != targetGallery.value
            }
        }
        androidx.compose.runtime.SideEffect {
            if (houseTransitioningState.value != anyTransitioning) {
                houseTransitioningState.value = anyTransitioning
            }
        }
    }

    // ---------- 系统返回隔离（侧滑串栈 bug 的修复，详见 HouseBackDispatcherOwner） ----------
    // 各个 house 各持一个私有 NavigationEventDispatcher；house 内所有 BackHandler（含
    // NavHost 内置那条、弹层）都注册到自己的 dispatcher。系统返回只经下面这条 bridge
    // 转发进当前 house —— 隐藏 house 的栈再深也吃不到返回事件。
    val context = LocalContext.current
    val homeBackOwner = remember { HouseBackDispatcherOwner { (context as? ComponentActivity)?.finish() } }
    val libraryBackOwner = remember { HouseBackDispatcherOwner { (context as? ComponentActivity)?.finish() } }
    val searchBackOwner = remember { HouseBackDispatcherOwner { (context as? ComponentActivity)?.finish() } }
    val favoritesBackOwner = remember { HouseBackDispatcherOwner { (context as? ComponentActivity)?.finish() } }
    val galleryBackOwner = remember { HouseBackDispatcherOwner { (context as? ComponentActivity)?.finish() } }
    val activeBackOwner = when (selectedHouse) {
        HouseId.Home -> homeBackOwner
        HouseId.Library -> libraryBackOwner
        HouseId.Search -> searchBackOwner
        HouseId.Favorites -> favoritesBackOwner
        HouseId.Gallery -> galleryBackOwner
    }
    // bridge 常开：house 内有 enabled 回调（弹层开着或返回栈深>1）→ 转发；house 为空
    // （已在根且无弹层）→ owner 的 onBackCompletedFallback 兜底退出 Activity。
    // 常开不影响优先级更靠后的 activity 级回调（展开播放器、根 NavHost）——它们注册
    // 在本 bridge 之后，系统派发先于本 bridge。
    // 预测性返回：house 内有宿主声明需要跟手进度（predictiveClaims > 0，如 Mochi 专区展开页）时，
    // 逐帧转发 started/progress/cancelled；否则只在松手确认时转发 completed，其它页面行为不变。
    val currentBackOwner by rememberUpdatedState(activeBackOwner)
    PredictiveBackHandler(enabled = true) { events ->
        val owner = currentBackOwner
        val forward = owner.predictiveClaims > 0
        var started = false
        try {
            events.collect { ev ->
                if (!forward) return@collect
                val edge = when (ev.swipeEdge) {
                    BackEventCompat.EDGE_LEFT -> NavigationEvent.EDGE_LEFT
                    BackEventCompat.EDGE_RIGHT -> NavigationEvent.EDGE_RIGHT
                    else -> NavigationEvent.EDGE_NONE
                }
                val ne = NavigationEvent(edge, ev.progress, ev.touchX, ev.touchY)
                if (!started) {
                    started = true
                    owner.dispatchBackStarted(ne)
                } else {
                    owner.dispatchBackProgressed(ne)
                }
            }
            if (started) owner.dispatchBackCompleted() else owner.dispatchBack()
        } catch (c: CancellationException) {
            if (started) owner.dispatchBackCancelled()
            throw c
        }
    }

    Box(modifier) {
        CompositionLocalProvider(LocalTrackGradientSource provides trackGradient) {
            HouseLayer(
                alphaState = homeAlphaState,
                active = selectedHouse == HouseId.Home,
                drawWhenHidden = probe.houseLayersDrawWhenHidden,
                modulateAlpha = probe.houseModulateAlpha,
                backOwner = homeBackOwner,
                sidebarMorphing = sidebarMorphing,
            ) {
                CompositionLocalProvider(
                    LocalArtistNavigator provides rememberArtistNavigator(homeController)
                ) {
                    HomeNavHost(homeController, navigator)
                }
            }
            HouseLayer(
                alphaState = libraryAlphaState,
                active = selectedHouse == HouseId.Library,
                drawWhenHidden = probe.houseLayersDrawWhenHidden,
                modulateAlpha = probe.houseModulateAlpha,
                backOwner = libraryBackOwner,
                sidebarMorphing = sidebarMorphing,
            ) {
                CompositionLocalProvider(
                    LocalArtistNavigator provides rememberArtistNavigator(libraryController)
                ) {
                    LibraryNavHost(libraryController, navigator)
                }
            }
            HouseLayer(
                alphaState = searchAlphaState,
                active = selectedHouse == HouseId.Search,
                drawWhenHidden = probe.houseLayersDrawWhenHidden,
                modulateAlpha = probe.houseModulateAlpha,
                backOwner = searchBackOwner,
                sidebarMorphing = sidebarMorphing,
            ) {
                CompositionLocalProvider(
                    LocalArtistNavigator provides rememberArtistNavigator(searchController)
                ) {
                    SearchNavHost(searchController, navigator)
                }
            }
            HouseLayer(
                alphaState = favoritesAlphaState,
                active = selectedHouse == HouseId.Favorites,
                drawWhenHidden = probe.houseLayersDrawWhenHidden,
                modulateAlpha = probe.houseModulateAlpha,
                backOwner = favoritesBackOwner,
                sidebarMorphing = sidebarMorphing,
            ) {
                CompositionLocalProvider(
                    LocalArtistNavigator provides rememberArtistNavigator(favoritesController)
                ) {
                    FavoritesNavHost(favoritesController, navigator)
                }
            }
            // 首次进入才创建画廊导航图，此后保留返回栈和位置，页面自行卸载重内容。
            val galleryOpened = rememberSaveable { mutableStateOf(false) }
            if (selectedHouse == HouseId.Gallery || galleryOpened.value) {
                androidx.compose.runtime.SideEffect { galleryOpened.value = true }
                HouseLayer(
                    alphaState = galleryAlphaState,
                    active = selectedHouse == HouseId.Gallery,
                    drawWhenHidden = probe.houseLayersDrawWhenHidden,
                    modulateAlpha = probe.houseModulateAlpha,
                    backOwner = galleryBackOwner,
                    sidebarMorphing = sidebarMorphing,
                ) {
                    CompositionLocalProvider(
                        LocalArtistNavigator provides rememberArtistNavigator(galleryController)
                    ) {
                        GalleryNavHost(galleryController, navigator)
                    }
                }
            }
        }
    }
}

@Composable
private fun HouseLayer(
    alphaState: State<Float>,
    active: Boolean,
    drawWhenHidden: Boolean,
    modulateAlpha: Boolean,
    backOwner: HouseBackDispatcherOwner,
    sidebarMorphing: () -> Boolean,
    content: @Composable () -> Unit
) {
    // 驱动底栏遮罩与页内页面同帧同步：必须共享同一个 animateFloatAsState 状态，
    // targetAlphaState 在组合期同步更新，使切换首帧（alphaState 尚未推进前）
    // transitioning 即刻为 true，避免旧页提前退出混合或新页提前跳色。
    val targetAlphaState = rememberUpdatedState(if (active) 1f else 0f)
    val houseTransitioning = remember(alphaState, targetAlphaState) {
        derivedStateOf { alphaState.value != targetAlphaState.value }
    }
    val houseScrimTransition = remember(alphaState, houseTransitioning) {
        PageScrimTransition(progress = alphaState, transitioning = houseTransitioning)
    }
    val activeState = rememberUpdatedState(active)
    val frozenConstraints = remember { arrayOfNulls<Constraints>(1) }
    val deferredHiddenMeasure = remember(alphaState, activeState, frozenConstraints) {
        Modifier.layout { measurable, constraints ->
            // 不可见房子（!active && alpha == 0f）始终复用冻结约束，不再于平板侧栏形变结束的同一帧
            // 把 隐藏房子与当前页同时唤醒重测重绘（消除 74ms 末帧尖峰）；
            // 一旦切到该房子或开始淡入，立刻以最新窗格约束一次性测量到位。
            val hidden = !activeState.value && alphaState.value == 0f
            val measureConstraints = if (hidden) {
                frozenConstraints[0] ?: constraints.also { frozenConstraints[0] = it }
            } else {
                frozenConstraints[0] = constraints
                constraints
            }
            val placeable = measurable.measure(measureConstraints)
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(0, 0)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(deferredHiddenMeasure)
            .zIndex(if (active) 1f else 0f)
            .graphicsLayer {
                this.alpha = alphaState.value
                // Auto 下“图层带 alpha”会走一次离屏合成（atrace 里的 alpha caused saveLayer）；
                // ModulateAlpha 把 alpha 乘进每条绘制指令，不再开离屏缓冲。
                if (modulateAlpha) compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            // Compose 不会因为图层全透就跳过子树绘制：alpha==0 的隐藏页仍然逐帧把整屏内容
            // 画一遍。只有当前 house 需要保持可见。
            //
            // **默认走 drawWithContent 拦截**（drawWhenHidden=false）：alpha==0 时一行
            // drawContent() 都不调用，子树完全不产出绘制指令。
            // 这条拦截是恒等变换——alpha 为 0 的图层本来就不贡献任何可见像素。
            // `alphaState.value` 在绘制期读取，淡入淡出过程只失效重绘而不触发重组，
            // 真正落定到 0 后便不再重绘。
            //
            // ★不要改成「按隐藏状态挂/卸 Modifier 节点」：那会改 Modifier 链结构，
            // 正是 perf-demand-gating-ablation-20261024 里 63fps→18fps 的死法。
            // 常量拦截器挂不挂由 `drawWhenHidden` 决定，运行期不变。
            .then(
                if (drawWhenHidden) Modifier
                else Modifier.drawWithContent {
                    if (alphaState.value > 0f) drawContent()
                }
            )
            .then(
                if (active) Modifier else Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            )
            .semantics { if (!active) invisibleToUser() }
    ) {
        // 子树内所有 BackHandler 的注册目标从 activity 级根 dispatcher 换成 house 私有
        // dispatcher。activity-compose 1.13 的 BackHandler 优先读
        // LocalNavigationEventDispatcherOwner（ViewTree 回退永远命中根，故必须 provide
        // 新 local 才能截住），旧 local 一并 provide 作兜底；LocalLifecycleOwner 不动，
        // 仍是 activity，NavHost/页面里依赖它的生命周期观察不受影响。
        val houseActiveState = rememberUpdatedState(active)
        CompositionLocalProvider(
            androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner provides backOwner,
            LocalOnBackPressedDispatcherOwner provides backOwner,
            LocalHouseScrimTransition provides houseScrimTransition,
            LocalHouseActive provides houseActiveState
        ) {
            content()
        }
    }
}
