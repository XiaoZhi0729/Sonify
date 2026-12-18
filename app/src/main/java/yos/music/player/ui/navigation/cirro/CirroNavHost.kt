package yos.music.player.ui.navigation.cirro

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import yos.music.player.ui.widgets.basic.LocalSonifySidebarInsetPx
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.LocalOwnersProvider
import androidx.navigation.createGraph
import androidx.navigation.get
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.ui.navigation.ArtistPageAppearance
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.HouseBackDispatcherOwner
import yos.music.player.ui.navigation.resetBackPopThrottle
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderHost
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderOwner
import yos.music.player.ui.widgets.basic.SonifyHeaderFrame
import yos.music.player.ui.widgets.basic.SonifyHeaderOwner

private const val DefaultRevealProgress = 0.995f
internal const val CirroCallerUnderlayScale = 0.92f
internal const val CirroCallerFollowDistance = 0.25f
internal const val CirroScrimAlpha = 0.6f

/**
 * 轻量级全局计数器：指示是否有任意 [CirroNavHost] 正在执行卡片连续缩放转场。
 * 供 `MainActivity.NavPageVisual` 在绘制期冻结全屏 `navBackdrop` 录制与底栏玻璃重采样，
 * 消除 375ms 展开/缩回动画期间每帧额外的全屏离屏录制与 AGSL 折射负担（零重组）。
 */
object CirroTransitionTracker {
    private val activeCallerTransitionCount = mutableIntStateOf(0)
    private val activeAnyTransitionCount = mutableIntStateOf(0)

    val isCallerTransitioning: Boolean
        get() = activeCallerTransitionCount.intValue > 0

    val isAnyTransitioning: Boolean
        get() = activeAnyTransitionCount.intValue > 0

    internal fun acquire() {
        activeCallerTransitionCount.intValue++
    }

    internal fun release() {
        activeCallerTransitionCount.intValue = (activeCallerTransitionCount.intValue - 1).coerceAtLeast(0)
    }

    internal fun acquireAny() {
        activeAnyTransitionCount.intValue++
    }

    internal fun releaseAny() {
        activeAnyTransitionCount.intValue = (activeAnyTransitionCount.intValue - 1).coerceAtLeast(0)
    }
}

/**
 * 当前页面的进出场状态，通过 [LocalPageTransitionState] 下发给页面子树。
 *
 * 1:1 对齐 Cirro `PageTransitionState`：
 * - `awaitNearlySettled()` 跳过弹簧尾部剩余 0.5% 的微弱收尾位移，避免曲目列表或倒影烘焙
 *   在 375ms 展开动画中途落盘抢帧。
 * - 同时暴露 `underlayProgress`，供 `cirroScrimTransition()` 驱动底栏玻璃与渐变遮罩逐帧同步。
 */
@Stable
class PageTransitionState internal constructor(
    val progress: State<Float>,
    val underlayProgress: State<Float>,
    val isTransitioning: State<Boolean>,
    private val slideDistanceProvider: () -> Float,
    val isReopen: Boolean = false,
) {
    internal constructor(
        progress: State<Float>,
        underlayProgress: State<Float>,
        isTransitioning: State<Boolean>,
        slideDistancePx: Float,
        isReopen: Boolean = false,
    ) : this(progress, underlayProgress, isTransitioning, { slideDistancePx }, isReopen)

    val slideDistancePx: Float
        get() = slideDistanceProvider()

    suspend fun awaitSettled() {
        snapshotFlow { isTransitioning.value }.first { !it }
    }

    suspend fun awaitNearlySettled(
        remainingDistancePx: Float = (1f - DefaultRevealProgress) * slideDistancePx,
    ) {
        val threshold = remainingDistancePx.coerceAtLeast(0f)
        snapshotFlow {
            isTransitioning.value && (1f - progress.value) * slideDistancePx > threshold
        }.first { !it }
    }
}

val LocalPageTransitionState = staticCompositionLocalOf<PageTransitionState?> { null }

/**
 * 标记当前页面是否正处于静态缩退底页或关闭回卡片转场期：
 * 此时页面内容完全静止，子树的 `TitleBar` / `titleBackdrop` 无需因外层缩放重录离屏玻璃层。
 */
val LocalCirroPageFrozen = staticCompositionLocalOf<() -> Boolean> { { false } }

private val LocalPageBackground = staticCompositionLocalOf<MutableState<ColorProducer?>?> { null }

/**
 * 向外层 [CirroNavHost] 上报当前页面的背景色：
 * 当本页作为底页被缩放到 `0.92f` 时，宿主用该颜色衬底，消除四边漏黑/漏白缝。
 */
@Composable
fun ReportNavigationBackground(color: ColorProducer) {
    val background = LocalPageBackground.current
    val currentColor by rememberUpdatedState(color)
    DisposableEffect(background) {
        background?.value = ColorProducer { currentColor() }
        onDispose { background?.value = null }
    }
}

/**
 * 供卡片组件触发 Cirro 连续卡片缩放导航的发射器，经 [LocalNavigationCallerLauncher] 注入。
 */
@Stable
class NavigationCallerLauncher internal constructor(
    private val launchAction: (
        caller: NavigationCaller,
        destinationKey: Any,
        onNavigate: () -> Unit,
    ) -> Unit,
) {
    fun openFromCaller(
        caller: NavigationCaller,
        destinationKey: Any,
        onNavigate: () -> Unit,
    ) {
        launchAction(caller, destinationKey, onNavigate)
    }
}

val LocalNavigationCallerLauncher = staticCompositionLocalOf<NavigationCallerLauncher?> { null }

private class CallerSideExit(
    pageProgress: Float,
    scaleProgress: Float,
    clipProgress: Float,
) {
    val progress = Animatable(0f)
    val pageProgress: State<Float> = mutableStateOf(pageProgress)
    val scaleProgress: State<Float> = mutableStateOf(scaleProgress)
    val clipProgress: State<Float> = mutableStateOf(clipProgress)
}

private class PendingCallerLaunch(
    val snapshot: NavigationCallerSnapshot,
    val destinationKey: Any,
    val reopenAction: () -> Unit,
)

private class PendingLaunchHolder {
    var value: PendingCallerLaunch? = null
}

private class PageTransition(
    initialProgress: Float,
    initialScaleProgress: Float,
    initialClipProgress: Float,
    initialUnderlayProgress: Float,
    parentSlotId: String?,
    caller: NavigationCallerSnapshot? = null,
    val transitionStyle: CirroRouteTransitionStyle = CirroRouteTransitionStyle.PlainFade,
    val destinationKey: Any? = null,
    val reopenAction: (() -> Unit)? = null,
) {
    var caller by mutableStateOf(caller)
    val progress = Animatable(initialProgress)
    var callerScaleProgress = caller?.let { Animatable(initialScaleProgress) }
    var callerClipProgress = caller?.let { Animatable(initialClipProgress) }
    val underlayProgress = Animatable(initialUnderlayProgress)
    var parentSlotId by mutableStateOf(parentSlotId)
    var ready by mutableStateOf(false)
    var composed = false
    var targetProgress by mutableFloatStateOf(1f)
    var transitionEpoch by mutableIntStateOf(0)
    val isTransitioning = mutableStateOf(initialProgress != 1f)
    val background = mutableStateOf<ColorProducer?>(null)
    var callerGestureActive by mutableStateOf(false)
    var callerReturnStarted by mutableStateOf(false)
    var callerReturnTargetLost by mutableStateOf(false)
    var callerSideExit by mutableStateOf<CallerSideExit?>(null)
    var pendingUnderlayStart: Float? = null
    val callers = mutableMapOf<Any, NavigationCallerVisibility>()
}

/**
 * 稳定页面槽位：以首次入栈的 `slotId` 作为 Compose `key`，
 * 使返回途中重开同一卡片时直接把新入栈的 [NavBackStackEntry] 绑定到旧槽位，
 * 零冷重组、零 ViewModel 重建、零旧树销毁，与 Cirro `Navigator.reopen` 体验 1:1 对齐。
 */
private class PageSlot(
    val slotId: String,
    val hostEntry: NavBackStackEntry,
    activeEntry: NavBackStackEntry,
    val transition: PageTransition,
) {
    var activeEntry by mutableStateOf(activeEntry)
    val boundEntries = mutableListOf(hostEntry)
}

/**
 * 1:1 移植 Cirro 连续卡片缩放导航引擎的 Jetpack Navigation 宿主。
 *
 * - **卡片发起的跳转（[NavigationCaller]）**：完全复刻 Cirro `NavigationHost` 的三弹簧物理、
 *   顶左等比放大、G3 超椭圆圆角渐变（卡圆角 → 设备真实屏幕圆角）、底页 0.92x 景深缩放 + 0.6 黑幕、
 *   返回期共享手势实时追随卡片矩阵、半途轻点无缝反转重开、卡片滚出屏幕时平滑退场降级。
 * - **普通非卡片跳转**：保持 Sonify 原有 `fadeIn/fadeOut` 淡入淡出风格与曲线。
 */
@Composable
fun CirroNavHost(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
    callerUnderlayScale: Float = CirroCallerUnderlayScale,
    callerFollowDistance: Float = CirroCallerFollowDistance,
    scrimColor: Color = Color.Black,
    scrimAlpha: Float = CirroScrimAlpha,
    builder: NavGraphBuilder.() -> Unit,
) {
    require(callerUnderlayScale > 0f && callerUnderlayScale <= 1f)
    require(callerFollowDistance.isFinite() && callerFollowDistance >= 0f)

    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModelStoreOwner = LocalViewModelStoreOwner.current

    // 确保当前 NavHostController 已绑定 LifecycleOwner / ViewModelStore 并注册 CirroComposeNavigator
    val cirroNavigator = remember(navController) {
        runCatching {
            navController.navigatorProvider[CirroComposeNavigator::class]
        }.getOrElse {
            CirroComposeNavigator().also { navController.navigatorProvider.addNavigator(it) }
        }
    }

    remember(navController, lifecycleOwner, viewModelStoreOwner) {
        navController.setLifecycleOwner(lifecycleOwner)
        if (viewModelStoreOwner != null) {
            runCatching { navController.setViewModelStore(viewModelStoreOwner.viewModelStore) }
        }
        navController.enableOnBackPressed(false)
        true
    }

    val graph = remember(navController, startDestination) {
        navController.createGraph(startDestination = startDestination, builder = builder)
    }
    remember(navController, graph) {
        if (runCatching { navController.graph }.getOrNull() != graph) {
            navController.graph = graph
        }
        true
    }

    val collectedBackStack by cirroNavigator.backStack.collectAsState()
    // 订阅 StateFlow 变更驱动重组，调和始终读取实时 StateFlow.value：
    // 避免 triggerReopen() 同步 push 并修改 retainedSlots/targetProgress 后，在 collectAsState()
    // 协程派发前发生重组时读到旧栈，把刚重开的槽位误判为 poppedSlots 打回 targetProgress=0f 导致半途冻死。
    val backStack = cirroNavigator.backStack.value.also { collectedBackStack }
    val transitionsInProgress by cirroNavigator.transitionsInProgress.collectAsState()
    val continuousTransitionsEnabled by rememberUpdatedState(LocalContinuousTransitionsEnabled.current)
    val graphicsContext = LocalGraphicsContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val deviceCorners = rememberCirroDeviceCornerSpec()
    val sidebarInsetProvider = LocalSonifySidebarInsetPx.current
    val headerHost = LocalSonifyHeaderHost.current
    val hasStartSidebar by remember(sidebarInsetProvider) {
        derivedStateOf { sidebarInsetProvider() > 0 }
    }
    // 平板左侧栏展开时，右侧窗格贴近侧栏的起始边静止态为直角（0dp），仅靠屏幕外缘的一侧带物理屏幕圆角：
    // - 展开卡片终点（pageCorners）使用 start=0dp，确保落位及返程起手零圆角跳变；
    // - 底页后退缩至 0.92x 时使用 deviceCorners 在绘制期按进度平滑长出内侧圆角。
    val pageCorners = remember(deviceCorners, hasStartSidebar) {
        if (hasStartSidebar) deviceCorners.copy(topStart = 0.dp, bottomStart = 0.dp)
        else deviceCorners
    }
    val maxDeviceCornerPx = remember(deviceCorners, density) {
        with(density) {
            maxOf(
                deviceCorners.topStart,
                deviceCorners.topEnd,
                deviceCorners.bottomEnd,
                deviceCorners.bottomStart,
            ).toPx()
        }
    }
    val defaultPageBg = MaterialTheme.colorScheme.background

    val hostCoordinatesHolder = remember(navController) { arrayOfNulls<LayoutCoordinates>(1) }
    val hostSizeHolder = remember(navController) { IntArray(2) }
    val windowContainerSize = LocalWindowInfo.current.containerSize
    val pendingLaunchHolder = remember(navController) { PendingLaunchHolder() }
    var retainedSlots by remember(navController) { mutableStateOf<List<PageSlot>>(emptyList()) }
    val slotsById = remember(navController) { mutableMapOf<String, PageSlot>() }
    val entryToSlotId = remember(navController) { mutableMapOf<String, String>() }
    val composedSlotIds = remember(navController) { mutableSetOf<String>() }
    val saveableStateHolder = rememberSaveableStateHolder()

    fun releaseSlot(slot: PageSlot) {
        headerHost?.releaseSlot(navController, slot.slotId)
        retainedSlots = retainedSlots.filterNot { it.slotId == slot.slotId }
        slotsById.remove(slot.slotId)?.let { removed ->
            removed.boundEntries.forEach { bound ->
                if (entryToSlotId[bound.id] == removed.slotId) {
                    entryToSlotId.remove(bound.id)
                }
                ArtistPageAppearance.unbindEntryAlias(bound.id, removed.slotId)
            }
            removed.transition.caller?.dispose()
        }
    }

    fun finishReturnsTo(parentSlotId: String, visited: MutableSet<String> = mutableSetOf()) {
        if (!visited.add(parentSlotId)) return
        val returningSlots = retainedSlots.filter { slot ->
            slot.slotId != parentSlotId &&
                slot.transition.parentSlotId == parentSlotId &&
                slot.transition.targetProgress == 0f
        }
        returningSlots.forEach { slot ->
            finishReturnsTo(slot.slotId, visited)
            releaseSlot(slot)
        }
    }

    fun isSlotInLiveBackStack(slotId: String): Boolean =
        cirroNavigator.backStack.value.any { entry -> (entryToSlotId[entry.id] ?: entry.id) == slotId }

    fun triggerReopen(exitingSlot: PageSlot): Boolean {
        val t = exitingSlot.transition
        val snapshot = t.caller ?: return false
        val reopenAction = t.reopenAction ?: return false
        if (t.callerSideExit != null || t.callerReturnTargetLost) return false
        if (isSlotInLiveBackStack(exitingSlot.slotId)) return false
        if (exitingSlot.hostEntry.lifecycle.currentState == Lifecycle.State.DESTROYED) return false

        val originTopId = cirroNavigator.backStack.value.lastOrNull()?.id
        navController.resetBackPopThrottle()
        NavGuard.allowImmediate { reopenAction() }

        val liveStack = cirroNavigator.backStack.value
        val newTop = liveStack.lastOrNull()
        if (newTop == null || newTop.id == originTopId) return false

        val rawParentSlotId = liveStack.getOrNull(liveStack.lastIndex - 1)?.id?.let { entryToSlotId[it] ?: it }
        val parentSlotId = rawParentSlotId?.takeIf { it != exitingSlot.slotId } ?: t.parentSlotId
        val activeSibling = retainedSlots.asReversed().firstOrNull { candidate ->
            candidate.slotId != exitingSlot.slotId &&
                candidate.transition.parentSlotId == parentSlotId
        }
        val hostSize = hostCoordinatesHolder[0]?.takeIf { it.isAttached }?.size?.toSize() ?: Size.Zero
        snapshot.resumeOpen(
            progress = t.progress.value,
            scaleProgress = t.callerScaleProgress?.value ?: t.progress.value,
            clipProgress = t.callerClipProgress?.value ?: t.progress.value,
            pageSize = hostSize,
        )
        t.callerReturnStarted = false
        t.callerReturnTargetLost = false
        t.callerGestureActive = false
        t.parentSlotId = parentSlotId
        t.pendingUnderlayStart = activeSibling?.transition?.underlayProgress?.value
        t.targetProgress = 1f
        t.transitionEpoch++
        t.isTransitioning.value = true
        snapshot.takeOver()

        // 零冷重组槽位接管：将新入栈的壳条目直接绑定到原 PageSlot，保持 key(slotId)、
        // Compose 子树、ViewModel 与全部 Animatable 原地存活（与 Cirro Navigator.reopen 1:1 等价）。
        val prevActive = exitingSlot.activeEntry
        if (prevActive.id != exitingSlot.hostEntry.id && prevActive.id != newTop.id) {
            if (entryToSlotId[prevActive.id] == exitingSlot.slotId) {
                entryToSlotId.remove(prevActive.id)
            }
            ArtistPageAppearance.unbindEntryAlias(prevActive.id, exitingSlot.slotId)
            exitingSlot.boundEntries.removeAll { it.id == prevActive.id }
        }
        exitingSlot.activeEntry = newTop
        if (exitingSlot.boundEntries.none { it.id == newTop.id }) {
            exitingSlot.boundEntries += newTop
        }
        entryToSlotId[newTop.id] = exitingSlot.slotId
        ArtistPageAppearance.bindEntryAlias(newTop.id, exitingSlot.slotId)
        retainedSlots = retainedSlots.filterNot { it.slotId == exitingSlot.slotId } + exitingSlot
        return true
    }

    // ---------- 同步调和 NavBackStack → retainedSlots & PageTransition ----------
    val currentTop = backStack.lastOrNull()
    val currentTopSlotId = currentTop?.let { entryToSlotId[it.id] ?: it.id }

    if (backStack.isNotEmpty()) {
        // 1) 登记新增入栈的条目（已通过 triggerReopen 绑定到旧槽位的条目直接跳过，零新建）
        val wasEmpty = retainedSlots.isEmpty()
        var updatedRetained = retainedSlots
        backStack.forEachIndexed { idx, entry ->
            if (entry.id !in entryToSlotId) {
                val parentSlotId = backStack.getOrNull(idx - 1)?.id?.let { entryToSlotId[it] ?: it }
                val claimed = if (!wasEmpty && idx == backStack.lastIndex) {
                    pendingLaunchHolder.value?.also { pendingLaunchHolder.value = null }
                } else null

                val routeTransitionStyle =
                    (entry.destination as? CirroComposeNavigator.Destination)?.transitionStyle
                        ?: CirroRouteTransitionStyle.PlainFade
                val transition = if (wasEmpty) {
                    PageTransition(
                        initialProgress = 1f,
                        initialScaleProgress = 1f,
                        initialClipProgress = 1f,
                        initialUnderlayProgress = 1f,
                        parentSlotId = parentSlotId,
                        transitionStyle = routeTransitionStyle,
                    )
                } else if (claimed != null) {
                    val interruptedSibling = updatedRetained.asReversed().firstOrNull { candidate ->
                        candidate.transition.parentSlotId == parentSlotId
                    }
                    val initUnderlay = interruptedSibling?.transition?.underlayProgress?.value ?: 0f
                    claimed.snapshot.takeOver()
                    PageTransition(
                        initialProgress = 0f,
                        initialScaleProgress = 0f,
                        initialClipProgress = 0f,
                        initialUnderlayProgress = initUnderlay,
                        parentSlotId = parentSlotId,
                        caller = claimed.snapshot,
                        transitionStyle = routeTransitionStyle,
                        destinationKey = claimed.destinationKey,
                        reopenAction = claimed.reopenAction,
                    )
                } else {
                    PageTransition(
                        initialProgress = 0f,
                        initialScaleProgress = 0f,
                        initialClipProgress = 0f,
                        initialUnderlayProgress = 0f,
                        parentSlotId = parentSlotId,
                        transitionStyle = routeTransitionStyle,
                    )
                }
                val slot = PageSlot(
                    slotId = entry.id,
                    hostEntry = entry,
                    activeEntry = entry,
                    transition = transition,
                )
                slotsById[slot.slotId] = slot
                entryToSlotId[entry.id] = slot.slotId
                if (updatedRetained.none { it.slotId == slot.slotId }) {
                    updatedRetained = updatedRetained + slot
                }
            } else {
                val mappedSlotId = entryToSlotId.getValue(entry.id)
                slotsById[mappedSlotId]?.let { slot ->
                    if (slot.activeEntry.id != entry.id) {
                        slot.activeEntry = entry
                    }
                    val t = slot.transition
                    // 在栈条目绝不应处于退出态：若因极端时序被压回 targetProgress=0f，立刻原地恢复展开。
                    if (t.targetProgress != 1f) {
                        val hostSize = hostCoordinatesHolder[0]?.takeIf { it.isAttached }?.size?.toSize() ?: Size.Zero
                        t.caller?.resumeOpen(
                            progress = t.progress.value,
                            scaleProgress = t.callerScaleProgress?.value ?: t.progress.value,
                            clipProgress = t.callerClipProgress?.value ?: t.progress.value,
                            pageSize = hostSize,
                        )
                        t.callerSideExit = null
                        t.callerReturnStarted = false
                        t.callerReturnTargetLost = false
                        t.callerGestureActive = false
                        t.targetProgress = 1f
                        t.transitionEpoch++
                        t.isTransitioning.value = true
                        t.caller?.takeOver()
                    }
                }
            }
        }
        if (updatedRetained !== retainedSlots) {
            retainedSlots = updatedRetained
        }

        // 2) 检测刚刚被 pop 出栈的槽位
        val backStackSlotIds = backStack.mapTo(HashSet(backStack.size)) { entryToSlotId[it.id] ?: it.id }
        val poppedSlots = retainedSlots.filter { slot ->
            slot.slotId !in backStackSlotIds && slot.transition.targetProgress != 0f
        }
        if (poppedSlots.isNotEmpty()) {
            val resolvedTopSlotId = currentTop?.let { entryToSlotId[it.id] ?: it.id }
            // 倒序处理（栈顶先于中间页），使批量弹出跨过隐藏中间页时正确重挂 parentSlotId
            poppedSlots.asReversed().forEach { popped ->
                val t = popped.transition
                finishReturnsTo(popped.slotId)
                if (!t.composed || popped.hostEntry.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                    slotsById.values.forEach { candidate ->
                        if (candidate.transition.parentSlotId == popped.slotId) {
                            candidate.transition.parentSlotId = resolvedTopSlotId
                        }
                    }
                    releaseSlot(popped)
                } else {
                    t.targetProgress = 0f
                    t.transitionEpoch++
                    t.callerReturnStarted = false
                    t.callerReturnTargetLost = false
                    t.callerGestureActive = false
                    t.isTransitioning.value = true
                    t.caller?.takeOver()
                }
            }
        }
    }

    val destroyedSlots = retainedSlots.filter { slot ->
        slot.hostEntry.lifecycle.currentState == Lifecycle.State.DESTROYED
    }
    if (destroyedSlots.isNotEmpty()) {
        val resolvedTopSlotId = currentTop?.let { entryToSlotId[it.id] ?: it.id }
        destroyedSlots.forEach { dead ->
            slotsById.values.forEach { candidate ->
                if (candidate.transition.parentSlotId == dead.slotId) {
                    candidate.transition.parentSlotId = resolvedTopSlotId
                }
            }
            releaseSlot(dead)
        }
    }

    // Publish the retained presentation, rather than currentBackStackEntry alone: a popped
    // page is still on screen, and a reopened card binds a new entry to the same stable slot.
    // Only the small header subtree reads the progress State; page composition stays off
    // the animation clock.
    val headerSelection = selectCirroHeaderTransition(
        slots = retainedSlots.map { slot ->
            CirroHeaderSlot(
                slotId = slot.slotId,
                parentSlotId = slot.transition.parentSlotId,
                transitioning = slot.transition.isTransitioning.value,
                returning = slot.transition.targetProgress == 0f,
            )
        },
        currentTopSlotId = currentTopSlotId,
    )
    val headerTransition = headerSelection?.movingSlotId?.let { slotsById[it]?.transition }
    val headerProgress = remember(headerTransition, headerSelection?.returning) {
        derivedStateOf {
            cirroHeaderTransitionProgress(
                transitionProgress = headerTransition?.progress?.value ?: 1f,
                returning = headerSelection?.returning == true,
                callerSideExitProgress = headerTransition?.callerSideExit?.progress?.value,
            )
        }
    }
    val headerFrom = headerSelection?.fromSlotId?.let { id ->
        slotsById[id]?.let { SonifyHeaderOwner(navController, id, it.activeEntry.id) }
    }
    val headerTo = headerSelection?.toSlotId?.let { id ->
        slotsById[id]?.let { SonifyHeaderOwner(navController, id, it.activeEntry.id) }
    }
    val headerTracking: () -> Boolean = remember(headerTransition) {
        { headerTransition?.callerGestureActive == true }
    }
    val headerReturning = headerSelection?.returning == true
    val headerFrame = if (headerFrom != null && headerTo != null) {
        remember(headerFrom, headerTo, headerProgress, headerReturning, headerTracking) {
            SonifyHeaderFrame(
                from = headerFrom,
                to = headerTo,
                progress = headerProgress,
                returning = headerReturning,
                tracking = headerTracking,
            )
        }
    } else null
    SideEffect {
        headerHost?.retainSlots(navController, retainedSlots.mapTo(HashSet()) { it.slotId })
        if (headerFrame != null) headerHost?.publishFrame(navController, headerFrame)
        else headerHost?.removeFrame(navController)
    }
    DisposableEffect(headerHost, navController) {
        onDispose { headerHost?.removeFrame(navController) }
    }
    DisposableEffect(slotsById) {
        onDispose {
            pendingLaunchHolder.value?.snapshot?.dispose()
            pendingLaunchHolder.value = null
            slotsById.values.forEach { slot ->
                slot.transition.caller?.dispose()
            }
            entryToSlotId.forEach { (entryId, slotId) ->
                ArtistPageAppearance.unbindEntryAlias(entryId, slotId)
            }
            slotsById.clear()
            entryToSlotId.clear()
        }
    }

    val callerLauncher = remember(navController) {
        NavigationCallerLauncher { caller, destinationKey, onNavigate ->
            if (!continuousTransitionsEnabled) {
                onNavigate()
                return@NavigationCallerLauncher
            }
            // 若同卡片对应的退出页仍在返回途中（且确实已不在实时返回栈中），零冷重组原地反转重开
            val liveBackStackSlotIds = cirroNavigator.backStack.value.mapTo(HashSet()) {
                entryToSlotId[it.id] ?: it.id
            }
            val exitingMatch = retainedSlots.lastOrNull { slot ->
                val t = slot.transition
                slot.slotId !in liveBackStackSlotIds &&
                    t.destinationKey == destinationKey &&
                    t.callerSideExit == null &&
                    !t.callerReturnTargetLost
            }
            if (exitingMatch != null && triggerReopen(exitingMatch)) {
                return@NavigationCallerLauncher
            }

            val originId = cirroNavigator.backStack.value.lastOrNull()?.id
            val originSlotId = originId?.let { entryToSlotId[it] ?: it }
            if (originSlotId != null && slotsById[originSlotId]?.transition?.destinationKey == destinationKey) {
                return@NavigationCallerLauncher
            }

            // 0ms 瞬时同步抓拍：直接以显示列表起跑，不等待 GPU 回读，
            // 让「卡片 A 返回半途点击卡片 B」立刻进入 A 缩回 + B 展开的流畅并行动画。
            caller.isCapturing = true
            val snapshot = try {
                caller.captureImmediate(hostCoordinatesHolder[0], graphicsContext, density, direction)
            } finally {
                caller.isCapturing = false
            }
            if (snapshot == null) {
                navController.resetBackPopThrottle()
                NavGuard.allowImmediate { onNavigate() }
                return@NavigationCallerLauncher
            }

            pendingLaunchHolder.value?.snapshot?.dispose()
            pendingLaunchHolder.value = PendingCallerLaunch(
                snapshot = snapshot,
                destinationKey = destinationKey,
                reopenAction = onNavigate,
            )
            navController.resetBackPopThrottle()
            NavGuard.allowImmediate { onNavigate() }

            // 若 onNavigate 未产生新条目，避免遗留悬空 snapshot
            if (cirroNavigator.backStack.value.lastOrNull()?.id == originId &&
                pendingLaunchHolder.value?.snapshot === snapshot
            ) {
                pendingLaunchHolder.value = null
                snapshot.dispose()
            }
            // 静态位图固化延后至展开弹簧落定后执行（见槽位转场协程），避免点击首帧 GPU 回读抢帧。
        }
    }

    // Register before page content so page/menu back handlers keep their existing priority.
    // The house bridge only forwards progress when a consumer explicitly claims it.
    val houseBackOwner = LocalNavigationEventDispatcherOwner.current as? HouseBackDispatcherOwner
    val headerPredictiveEnabled = headerHost != null && backStack.size > 1
    DisposableEffect(houseBackOwner, headerPredictiveEnabled) {
        if (headerPredictiveEnabled && houseBackOwner != null) houseBackOwner.predictiveClaims++
        onDispose {
            if (headerPredictiveEnabled && houseBackOwner != null) {
                houseBackOwner.predictiveClaims = (houseBackOwner.predictiveClaims - 1).coerceAtLeast(0)
            }
        }
    }
    PredictiveBackHandler(enabled = backStack.size > 1) { events ->
        val liveStack = cirroNavigator.backStack.value
        val sourceId = liveStack.lastOrNull()?.id?.let { entryToSlotId[it] ?: it }
        events.collect { }
        val liveTop = cirroNavigator.backStack.value.lastOrNull()?.id?.let { entryToSlotId[it] ?: it }
        if (liveTop == sourceId && cirroNavigator.backStack.value.size > 1) {
            navController.popBackStack()
        }
    }

    // 使用普通 Box + 非状态尺寸/坐标持有者替代 BoxWithConstraints：
    // 平板侧栏形变期窗格宽度每帧变化（2800→1925）时彻底避免 CirroNavHost 逐帧子组合与
    // LocalPageTransitionState 重建导致的整页重组和全屏 418x418 封面重录风暴。
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                hostSizeHolder[0] = it.width
                hostSizeHolder[1] = it.height
            }
            .onGloballyPositioned { hostCoordinatesHolder[0] = it },
    ) {
        val thresholdWidthPx = windowContainerSize.width.coerceAtLeast(1080)
        val thresholdMaxDimPx = maxOf(windowContainerSize.width, windowContainerSize.height, 1080)

        // Cirro 精确三弹簧参数
        val resolvedAnimationSpec: AnimationSpec<Float> = remember(thresholdWidthPx) {
            CirroSprings.smooth(
                durationMillis = 350,
                extraBounce = 0.0,
                visibilityThreshold = 1f / thresholdWidthPx,
            )
        }
        val callerEnterTranslationSpec: AnimationSpec<Float> = remember(thresholdWidthPx) {
            CirroSprings.smooth(
                durationMillis = 375,
                extraBounce = 0.0,
                visibilityThreshold = 1f / thresholdWidthPx,
            )
        }
        val callerEnterScaleSpec: AnimationSpec<Float> = remember(thresholdWidthPx) {
            CirroSprings.smooth(
                durationMillis = 350,
                extraBounce = 0.0,
                visibilityThreshold = 1f / thresholdWidthPx,
            )
        }
        val callerReturnVisibilityThreshold = 0.05f / thresholdMaxDimPx
        val callerReturnTranslationSpec: AnimationSpec<Float> = remember(callerReturnVisibilityThreshold) {
            CirroSprings.smooth(
                durationMillis = 350,
                extraBounce = 0.1,
                visibilityThreshold = callerReturnVisibilityThreshold,
            )
        }
        val callerReturnScaleSpec: AnimationSpec<Float> = remember(callerReturnVisibilityThreshold) {
            CirroSprings.smooth(
                durationMillis = 350,
                extraBounce = 0.1,
                visibilityThreshold = callerReturnVisibilityThreshold,
            )
        }
        // 返回阶段底边裁剪与底页回弹使用同精度阈值，避免底边/圆角提前停住产生尾段跳变
        val callerReturnClipSpec: AnimationSpec<Float> = remember(callerReturnVisibilityThreshold) {
            CirroSprings.smooth(
                durationMillis = 350,
                extraBounce = 0.0,
                visibilityThreshold = callerReturnVisibilityThreshold,
            )
        }
        // 普通非卡片页保持 Sonify 原有淡入淡出曲线（与 Jetpack NavHost fadeIn/fadeOut 一致）
        val plainFadeSpec: AnimationSpec<Float> = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = 0.01f,
        )
        // 锚定入口方向的景深弹簧（主页顶栏搜索入口 → 搜索页等）：临界阻尼、连贯无过冲
        val originDepthSpec: AnimationSpec<Float> = CirroSprings.smooth(
            durationMillis = 360,
            extraBounce = 0.0,
            visibilityThreshold = 0.001f,
        )

        val rootSlotId = backStack.firstOrNull()?.let { entryToSlotId[it.id] ?: it.id }
        val activeSlotIds = buildSet {
            currentTopSlotId?.let { add(it) }
            slotsById.forEach { (id, slot) ->
                val t = slot.transition
                if (t.isTransitioning.value ||
                    (t.callerReturnTargetLost && t.callerGestureActive)
                ) {
                    add(id)
                    t.parentSlotId?.let { add(it) }
                }
            }
        }
        val visibleSlots = retainedSlots.filter { slot ->
            // 根页（发现/资料库/搜索/喜爱）始终保活在组合内，非当前活跃/转场参与页时跳过绘制（0 GPU 开销），
            // 既避免二级页继续跳转三级页时根页从缩放底页背后意外露底，又保证返回根页时 0ms 直接起跑弹簧。
            (slot.slotId in activeSlotIds || slot.slotId == rootSlotId) &&
                slot.slotId in slotsById &&
                slot.hostEntry.lifecycle.currentState != Lifecycle.State.DESTROYED
        }
        val anyTransitioning = slotsById.values.any { it.transition.isTransitioning.value }
        val anyCallerTransitioning = slotsById.values.any {
            it.transition.isTransitioning.value && it.transition.caller != null
        }
        val anyCallerScalingUnderlay = slotsById.values.any {
            val t = it.transition
            t.isTransitioning.value && t.caller != null && t.callerSideExit == null
        }
        DisposableEffect(anyCallerTransitioning) {
            if (anyCallerTransitioning) {
                CirroTransitionTracker.acquire()
                onDispose { CirroTransitionTracker.release() }
            } else {
                onDispose { }
            }
        }
        DisposableEffect(anyTransitioning) {
            if (anyTransitioning) {
                CirroTransitionTracker.acquireAny()
                onDispose { CirroTransitionTracker.releaseAny() }
            } else {
                onDispose { }
            }
        }

        // 仅在槽位完全移出组合（或中间已替代的壳条目不再被任何活跃槽位持有）后通知 NavController 结束转场，
        // 避免 hostEntry 在槽位存活期被提前 DESTROY 导致 LocalOwnersProvider 访问已销毁 ViewModelStore。
        val pinnedEntryIds = buildSet(retainedSlots.size * 2) {
            retainedSlots.forEach { slot ->
                add(slot.hostEntry.id)
                add(slot.activeEntry.id)
            }
            composedSlotIds.forEach { slotId ->
                slotsById[slotId]?.let { slot ->
                    add(slot.hostEntry.id)
                    add(slot.activeEntry.id)
                }
            }
        }
        val composedSnapshot = composedSlotIds.toSet()
        LaunchedEffect(
            cirroNavigator,
            transitionsInProgress,
            pinnedEntryIds,
            composedSnapshot,
            anyTransitioning,
        ) {
            val liveBackStackIds = cirroNavigator.backStack.value.mapTo(HashSet()) { it.id }
            transitionsInProgress.toList().forEach { entry ->
                if (entry.id !in liveBackStackIds) {
                    if (entry.id !in pinnedEntryIds) {
                        cirroNavigator.onTransitionComplete(entry)
                    }
                } else {
                    val mappedSlot = entryToSlotId[entry.id]?.let { slotsById[it] }
                    if (!anyTransitioning && mappedSlot?.transition?.isTransitioning?.value != true) {
                        cirroNavigator.onTransitionComplete(entry)
                    }
                }
            }
        }

        // 若关闭了连续转场，清理已静止页残留的 snapshot
        LaunchedEffect(continuousTransitionsEnabled, anyTransitioning) {
            if (!continuousTransitionsEnabled) {
                slotsById.values.forEach { slot ->
                    val t = slot.transition
                    if (!t.isTransitioning.value && t.caller != null) {
                        t.caller?.dispose()
                        t.caller = null
                        t.callerScaleProgress = null
                        t.callerClipProgress = null
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (anyCallerScalingUnderlay) {
                        // 卡片景深缩放转场期间，被压暗缩小的圆角底页背后固定铺纯黑（scrimColor）舞台，
                        // 衬出底页设备圆角与层次感，避免透出下层保活根页或底页同色边缝。
                        if (scrimColor.alpha > 0f) drawRect(scrimColor)
                    } else if (anyTransitioning) {
                        val underlayId = visibleSlots.lastOrNull()?.transition?.parentSlotId
                        val bg = slotsById[underlayId]?.transition?.background?.value?.invoke() ?: defaultPageBg
                        if (bg.alpha > 0f) drawRect(bg)
                    }
                },
        ) {
            val underlayDrivers = mutableMapOf<String, PageTransition>()
            visibleSlots.asReversed().forEach { candidate ->
                val candidateTransition = candidate.transition
                val parentId = candidateTransition.parentSlotId ?: return@forEach
                if (parentId !in underlayDrivers) {
                    underlayDrivers[parentId] = candidateTransition
                }
            }

            visibleSlots.forEachIndexed { index, slot ->
                key(slot.slotId) {
                    val isRoot = slot.slotId == rootSlotId
                    val transition = slot.transition
                    val underlayDriver = underlayDrivers[slot.slotId]
                    val parentUnderlayDriver = transition.parentSlotId?.let { underlayDrivers[it] }
                    val callerSideExit = transition.callerSideExit
                    val underlayReturnsToCaller =
                        underlayDriver?.caller != null && underlayDriver.callerSideExit == null

                    DisposableEffect(slot.slotId, transition) {
                        transition.composed = true
                        composedSlotIds += slot.slotId
                        onDispose {
                            transition.composed = false
                            transition.ready = false
                            composedSlotIds -= slot.slotId
                        }
                    }

                    val transitionEpoch = transition.transitionEpoch
                    LaunchedEffect(
                        transition,
                        transition.targetProgress,
                        transitionEpoch,
                        callerSideExit,
                        transition.callerReturnTargetLost,
                    ) {
                        snapshotFlow {
                            transition.ready &&
                                (slotsById[transition.parentSlotId]?.transition?.ready != false)
                        }.first { it }

                        val targetProgress = transition.targetProgress
                        if (transition.transitionEpoch != transitionEpoch ||
                            slotsById[slot.slotId]?.transition !== transition
                        ) {
                            return@LaunchedEffect
                        }
                        if (targetProgress == 0f && transition.callerReturnTargetLost) {
                            transition.progress.snapTo(0f)
                            transition.callerScaleProgress?.snapTo(0f)
                            transition.callerClipProgress?.snapTo(0f)
                            transition.underlayProgress.snapTo(0f)
                            transition.isTransitioning.value = false
                            transition.callerReturnStarted = false
                            transition.caller?.release()
                            snapshotFlow {
                                !transition.callerGestureActive ||
                                    transition.targetProgress != targetProgress ||
                                    transition.transitionEpoch != transitionEpoch
                            }.first { it }
                            if (transition.targetProgress == targetProgress &&
                                transition.transitionEpoch == transitionEpoch &&
                                !isSlotInLiveBackStack(slot.slotId) &&
                                slotsById[slot.slotId]?.transition === transition
                            ) {
                                releaseSlot(slot)
                            }
                            return@LaunchedEffect
                        }

                        if (targetProgress == 0f && callerSideExit == null) {
                            transition.caller?.let { caller ->
                                if (!caller.hasVisibleCaller()) {
                                    // Lazy 列表项坐标回调可能晚于 placement 一帧
                                    withFrameNanos { }
                                }
                                if (!caller.hasVisibleCaller()) {
                                    transition.callerSideExit = CallerSideExit(
                                        transition.progress.value,
                                        checkNotNull(transition.callerScaleProgress).value,
                                        checkNotNull(transition.callerClipProgress).value,
                                    )
                                    return@LaunchedEffect
                                }
                                caller.beginReturn(
                                    progress = transition.progress.value,
                                    scaleProgress = transition.callerScaleProgress?.value ?: transition.progress.value,
                                    clipProgress = transition.callerClipProgress?.value ?: transition.progress.value,
                                    pageSize = Size(hostSizeHolder[0].toFloat(), hostSizeHolder[1].toFloat()),
                                )
                                transition.callerReturnStarted = true
                            }
                        }

                        transition.pendingUnderlayStart?.let { startUnderlay ->
                            transition.pendingUnderlayStart = null
                            transition.underlayProgress.snapTo(startUnderlay)
                        }

                        val isCallerTransition = transition.caller != null
                        val useOriginDepthSpec = !isCallerTransition &&
                            transition.transitionStyle is CirroRouteTransitionStyle.OriginDepth &&
                            continuousTransitionsEnabled
                        if (
                            transition.progress.value != targetProgress ||
                            transition.callerScaleProgress?.let { it.value != targetProgress } == true ||
                            transition.callerClipProgress?.let { it.value != targetProgress } == true ||
                            callerSideExit?.progress?.value?.let { it != 1f } == true ||
                            transition.underlayProgress.value != targetProgress
                        ) {
                            coroutineScope {
                                launch {
                                    if (callerSideExit != null) {
                                        callerSideExit.progress.animateTo(1f, plainFadeSpec)
                                    } else {
                                        val startVel = dampOpposingVelocityNearBoundary(
                                            value = transition.progress.value,
                                            target = targetProgress,
                                            velocity = transition.progress.velocity,
                                        )
                                        transition.progress.animateTo(
                                            targetValue = targetProgress,
                                            animationSpec = when {
                                                isCallerTransition && targetProgress == 0f -> callerReturnTranslationSpec
                                                isCallerTransition -> callerEnterTranslationSpec
                                                useOriginDepthSpec -> originDepthSpec
                                                else -> plainFadeSpec
                                            },
                                            initialVelocity = startVel,
                                        )
                                    }
                                }
                                transition.callerScaleProgress?.let { scaleProgress ->
                                    if (callerSideExit == null) {
                                        launch {
                                            val startVel = dampOpposingVelocityNearBoundary(
                                                value = scaleProgress.value,
                                                target = targetProgress,
                                                velocity = scaleProgress.velocity,
                                            )
                                            scaleProgress.animateTo(
                                                targetValue = targetProgress,
                                                animationSpec = if (targetProgress == 0f) {
                                                    callerReturnScaleSpec
                                                } else {
                                                    callerEnterScaleSpec
                                                },
                                                initialVelocity = startVel,
                                            )
                                        }
                                    }
                                }
                                transition.callerClipProgress?.let { clipProgress ->
                                    if (callerSideExit == null) {
                                        launch {
                                            val startVel = dampOpposingVelocityNearBoundary(
                                                value = clipProgress.value,
                                                target = targetProgress,
                                                velocity = clipProgress.velocity,
                                            )
                                            clipProgress.animateTo(
                                                targetValue = targetProgress,
                                                animationSpec = if (targetProgress == 0f) {
                                                    callerReturnClipSpec
                                                } else {
                                                    resolvedAnimationSpec
                                                },
                                                initialVelocity = startVel,
                                            )
                                        }
                                    }
                                }
                                launch {
                                    val startVel = dampOpposingVelocityNearBoundary(
                                        value = transition.underlayProgress.value,
                                        target = targetProgress,
                                        velocity = transition.underlayProgress.velocity,
                                    )
                                    transition.underlayProgress.animateTo(
                                        targetValue = targetProgress,
                                        animationSpec = when {
                                            isCallerTransition && targetProgress == 0f -> callerReturnClipSpec
                                            isCallerTransition -> resolvedAnimationSpec
                                            useOriginDepthSpec -> originDepthSpec
                                            else -> plainFadeSpec
                                        },
                                        initialVelocity = startVel,
                                    )
                                }
                            }
                            if (transition.targetProgress != targetProgress ||
                                transition.transitionEpoch != transitionEpoch ||
                                slotsById[slot.slotId]?.transition !== transition
                            ) {
                                return@LaunchedEffect
                            }
                            if (callerSideExit == null) {
                                transition.progress.snapTo(targetProgress)
                                transition.callerScaleProgress?.snapTo(targetProgress)
                                transition.callerClipProgress?.snapTo(targetProgress)
                            }
                            transition.underlayProgress.snapTo(targetProgress)
                        }

                        if (targetProgress == 0f) {
                            snapshotFlow {
                                !transition.callerGestureActive ||
                                    transition.targetProgress != targetProgress ||
                                    transition.transitionEpoch != transitionEpoch
                            }.first { it }
                        }

                        if (transition.targetProgress != targetProgress ||
                            transition.transitionEpoch != transitionEpoch ||
                            slotsById[slot.slotId]?.transition !== transition
                        ) {
                            return@LaunchedEffect
                        }

                        // 展开动画完全落定后、释放父页离屏之前再固化静态位图：
                        // 既彻底避免 375ms 展开期间的 GPU 回读冲刷，又保证非根页（如收藏专辑页）
                        // 在移出 visibleSlots 前完成快照固化，抵御后续 Lazy 列表回收。
                        if (targetProgress == 1f) {
                            transition.caller?.bakeStaticBitmap(density, direction)
                            if (transition.targetProgress != targetProgress ||
                                transition.transitionEpoch != transitionEpoch ||
                                slotsById[slot.slotId]?.transition !== transition
                            ) {
                                return@LaunchedEffect
                            }
                        }

                        transition.isTransitioning.value = false
                        transition.caller?.release()
                        if (targetProgress == 0f &&
                            !isSlotInLiveBackStack(slot.slotId) &&
                            (callerSideExit != null || transition.progress.value == 0f)
                        ) {
                            releaseSlot(slot)
                        }
                    }

                    // 返回动画期间监测原卡片是否被用户滑出视口（含单帧防抖，杜绝瞬态布局重组误判截断返回）
                    LaunchedEffect(
                        transition,
                        transition.targetProgress,
                        transitionEpoch,
                        callerSideExit,
                        transition.callerReturnStarted,
                    ) {
                        if (transition.targetProgress != 0f ||
                            transition.transitionEpoch != transitionEpoch ||
                            callerSideExit != null ||
                            !transition.callerReturnStarted
                        ) {
                            return@LaunchedEffect
                        }
                        val caller = transition.caller ?: return@LaunchedEffect
                        while (true) {
                            snapshotFlow { caller.hasVisibleCaller() }.first { !it }
                            withFrameNanos { }
                            if (!caller.hasVisibleCaller()) break
                        }
                        if (transition.targetProgress == 0f &&
                            transition.transitionEpoch == transitionEpoch &&
                            slotsById[slot.slotId]?.transition === transition
                        ) {
                            transition.callerReturnTargetLost = true
                        }
                    }

                    val hasCaller = transition.caller != null
                    val isHiddenKeepAliveRoot = isHiddenKeepAliveRootSlot(
                        isRoot = isRoot,
                        slotId = slot.slotId,
                        activeSlotIds = activeSlotIds,
                    )
                    val originDepthStyle = transition.transitionStyle as? CirroRouteTransitionStyle.OriginDepth
                    val originDepthEnabled =
                        !isRoot && !hasCaller && originDepthStyle != null && continuousTransitionsEnabled
                    val underlayOriginDepthStyle = if (
                        !isHiddenKeepAliveRoot &&
                        underlayDriver?.caller == null &&
                        continuousTransitionsEnabled
                    ) {
                        underlayDriver?.transitionStyle as? CirroRouteTransitionStyle.OriginDepth
                    } else {
                        null
                    }
                    // 用 derivedStateOf 折叠连续动画 Float 为离散 Boolean，
                    // 避免底页 1280×2772 Offscreen 图层与 cirroCornerMaskClipInLayer
                    // 因每帧直读 underlayProgress.value 而整页失效重绘（连带重跑 522×190 渐进模糊与顶栏玻璃）。
                    val isSelfCallerAnimatingState = remember(hasCaller, transition) {
                        derivedStateOf {
                            hasCaller && (transition.isTransitioning.value || transition.progress.value < 1f)
                        }
                    }
                    val isOriginDepthAnimatingState = remember(originDepthEnabled, transition) {
                        derivedStateOf {
                            originDepthEnabled &&
                                (transition.isTransitioning.value || transition.progress.value < 0.999f)
                        }
                    }
                    val isUnderlayOriginDepthAnimatingState = remember(
                        isHiddenKeepAliveRoot,
                        underlayOriginDepthStyle,
                        underlayDriver,
                    ) {
                        derivedStateOf {
                            !isHiddenKeepAliveRoot &&
                                underlayOriginDepthStyle != null &&
                                (underlayDriver?.isTransitioning?.value == true ||
                                    (underlayDriver?.underlayProgress?.value ?: 0f) > 0f)
                        }
                    }
                    val shouldClipUnderlayCornersState = remember(
                        isHiddenKeepAliveRoot,
                        underlayReturnsToCaller,
                        isSelfCallerAnimatingState,
                        underlayDriver,
                    ) {
                        derivedStateOf {
                            shouldClipCallerUnderlayCorners(
                                isHiddenKeepAliveRoot = isHiddenKeepAliveRoot,
                                underlayReturnsToCaller = underlayReturnsToCaller,
                                isSelfCallerAnimating = isSelfCallerAnimatingState.value,
                                underlayDriverTransitioning = underlayDriver?.isTransitioning?.value == true,
                                underlayDriverProgress = underlayDriver?.underlayProgress?.value ?: 0f,
                            )
                        }
                    }
                    val shouldUseOffscreenLayerState = remember(
                        shouldClipUnderlayCornersState,
                        isOriginDepthAnimatingState,
                        isUnderlayOriginDepthAnimatingState,
                    ) {
                        derivedStateOf {
                            shouldClipUnderlayCornersState.value ||
                                isOriginDepthAnimatingState.value ||
                                isUnderlayOriginDepthAnimatingState.value
                        }
                    }
                    val shouldClipCornersState = remember(
                        shouldClipUnderlayCornersState,
                        isOriginDepthAnimatingState,
                    ) {
                        derivedStateOf {
                            shouldClipUnderlayCornersState.value || isOriginDepthAnimatingState.value
                        }
                    }
                    val shouldClipCorners: () -> Boolean = remember(shouldClipCornersState) {
                        { shouldClipCornersState.value }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationPageReady { transition.ready = true }
                            .graphicsLayer {
                                val p = transition.progress.value.coerceIn(0f, 1f)
                                val underlayP = underlayDriver?.underlayProgress?.value?.coerceIn(0f, 1f) ?: 0f
                                alpha = when {
                                    isHiddenKeepAliveRoot -> 0f
                                    transition.callerReturnTargetLost -> 0f
                                    callerSideExit != null -> (1f - callerSideExit.progress.value).coerceIn(0f, 1f)
                                    originDepthEnabled -> (p / 0.6f).coerceIn(0f, 1f)
                                    !isRoot && !hasCaller -> p
                                    underlayOriginDepthStyle != null -> lerp(1f, 0.92f, underlayP)
                                    else -> 1f
                                }
                                val scale = when {
                                    isHiddenKeepAliveRoot -> 1f
                                    callerSideExit != null -> {
                                        1f - 0.04f * callerSideExit.progress.value.coerceIn(0f, 1f)
                                    }
                                    underlayReturnsToCaller -> {
                                        1f - (1f - callerUnderlayScale) * underlayP
                                    }
                                    originDepthEnabled -> {
                                        lerp(originDepthStyle.enterInitialScale, 1f, p)
                                    }
                                    underlayOriginDepthStyle != null -> {
                                        lerp(1f, underlayOriginDepthStyle.underlayMinScale, underlayP)
                                    }
                                    else -> 1f
                                }
                                transformOrigin = if (
                                    originDepthEnabled &&
                                    (transition.isTransitioning.value || p < 0.999f)
                                ) {
                                    originDepthStyle.transformOrigin
                                } else {
                                    TransformOrigin.Center
                                }
                                translationY = if (originDepthEnabled) {
                                    (1f - p) * originDepthStyle.enterTranslationYDp.dp.toPx()
                                } else {
                                    0f
                                }
                                scaleX = scale
                                scaleY = scale
                                clip = false
                            }
                            .drawWithContent {
                                if (!isHiddenKeepAliveRoot) drawContent()
                            }
                            // 平板分栏侧栏展开时，把动态 G3 预烘焙 Alpha8 四角遮罩（SrcOver）挂在外层变换层上、
                            // 内层 1925×2000 静态 Offscreen 缓存之外：
                            // 1) 避免内层 Offscreen 纹理因读取 underlayProgress 每帧重光栅化；
                            // 2) 彻底避免非对称 RoundedCornerShape 在 rawP<0.35 退化为 RenderNode.setOutline(Path)
                            //    引发的每帧巨型 SW Path Mask 与返回半途停顿闪现！
                            .then(
                                if (hasStartSidebar) {
                                    val sidebarOverlayColor = if (shouldClipUnderlayCornersState.value) {
                                        scrimColor
                                    } else {
                                        defaultPageBg
                                    }
                                    Modifier.cirroCornerMaskClipInLayer(
                                        bounds = { Rect(Offset.Zero, it) },
                                        corners = { rectSize ->
                                            val full = deviceCorners.resolve(rectSize, direction, density)
                                            val rawP = when {
                                                shouldClipUnderlayCornersState.value ->
                                                    (underlayDriver?.underlayProgress?.value ?: 0f).coerceIn(0f, 1f)
                                                isOriginDepthAnimatingState.value ->
                                                    (1f - transition.progress.value).coerceIn(0f, 1f)
                                                else -> 0f
                                            }
                                            val t = (rawP / 0.35f).coerceIn(0f, 1f)
                                            val innerFraction = t * t * (3f - 2f * t)
                                            if (direction == LayoutDirection.Ltr) {
                                                CirroCornerRadii(
                                                    topLeft = full.topLeft * innerFraction,
                                                    topRight = full.topRight,
                                                    bottomRight = full.bottomRight,
                                                    bottomLeft = full.bottomLeft * innerFraction,
                                                )
                                            } else {
                                                CirroCornerRadii(
                                                    topLeft = full.topLeft,
                                                    topRight = full.topRight * innerFraction,
                                                    bottomRight = full.bottomRight * innerFraction,
                                                    bottomLeft = full.bottomLeft,
                                                )
                                            }
                                        },
                                        maximumRadiusPx = maxDeviceCornerPx,
                                        enabled = shouldClipCorners,
                                        overlayColor = sidebarOverlayColor,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            // 1) 底页（Discovery/Library/Search 等）：把 CompositingStrategy.Offscreen 放在外层 scaleX/Y 之下，
                            //    使底页在 1.0x 固定比例下一次性光栅化进硬件纹理，缩放 1.0→0.92 期间 GPU 仅贴单张纹理四边形
                            //    （彻底避免 0.99/0.98/…/0.92 逐帧分数缩放引发的字形图集与卡片路径重光栅化）；
                            // 2) 展开中的卡片详情页：外层保持 Auto，由 NavigationCaller 在 scaleX=sx 之下的内层内容图层做 1.0x 硬件缓存，
                            //    外层用硬件 Outline.Rounded 直接裁圆角，避免缩放期每帧重画 1280×2772 与字形/封面重复上传。
                            .graphicsLayer {
                                compositingStrategy = if (shouldUseOffscreenLayerState.value) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                            }
                            .then(
                                if (hasStartSidebar) {
                                    Modifier
                                } else {
                                    Modifier.cirroCornerMaskClipInLayer(
                                        corners = deviceCorners,
                                        enabled = shouldClipCorners,
                                    )
                                }
                            )
                            .then(
                                transition.caller?.let { snapshot ->
                                    rememberNavigationCallerTransition(
                                        source = snapshot,
                                        progress = callerSideExit?.pageProgress
                                            ?: transition.progress.asState(),
                                        scaleProgress = callerSideExit?.scaleProgress
                                            ?: checkNotNull(transition.callerScaleProgress).asState(),
                                        clipProgress = callerSideExit?.clipProgress
                                            ?: checkNotNull(transition.callerClipProgress).asState(),
                                        isTransitioning = transition.isTransitioning,
                                        pageCorners = pageCorners,
                                        returning = transition.targetProgress == 0f && callerSideExit == null,
                                        gestureActive = transition.callerGestureActive,
                                        followDistance = callerFollowDistance,
                                        initialPageSize = IntSize(hostSizeHolder[0], hostSizeHolder[1]),
                                        underlayDriverProgress = parentUnderlayDriver?.underlayProgress?.asState(),
                                    )
                                } ?: Modifier,
                            )
                            .then(
                                if (hasCaller && transition.targetProgress == 0f &&
                                    callerSideExit == null
                                ) {
                                    Modifier.navigationCallerReturnInput(
                                        onGestureActiveChanged = {
                                            transition.callerGestureActive = it
                                        },
                                    ) {
                                        if (transition.targetProgress == 0f) {
                                            triggerReopen(slot)
                                        }
                                    }
                                } else Modifier,
                            )
                            .zIndex(index.toFloat()),
                    ) {
                        // 仅普通非卡片页加默认底色衬底；卡片展开页自身拥有完整背景，避免 0..0.3 交叉淡入泛白/泛黑且省掉一层全屏过度绘制
                        if (!hasCaller) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(defaultPageBg),
                            )
                        }

                        if (!isRoot) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(slot.slotId) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent()
                                            }
                                        }
                                    },
                            )
                        }

                        if (slot.hostEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                            slot.hostEntry.LocalOwnersProvider(saveableStateHolder) {
                                val pageTransitionState = remember(transition, hostSizeHolder) {
                                    PageTransitionState(
                                        progress = transition.progress.asState(),
                                        underlayProgress = transition.underlayProgress.asState(),
                                        isTransitioning = transition.isTransitioning,
                                        slideDistanceProvider = { hostSizeHolder[0].toFloat() },
                                        isReopen = false,
                                    )
                                }
                                val pageFrozenProvider: () -> Boolean = remember(
                                    isHiddenKeepAliveRoot,
                                    underlayDriver,
                                    transition,
                                ) {
                                    {
                                        !isHiddenKeepAliveRoot && (
                                            (underlayDriver?.isTransitioning?.value == true ||
                                                (underlayDriver?.underlayProgress?.value ?: 0f) > 0.001f) ||
                                                (transition.targetProgress == 0f &&
                                                    (transition.isTransitioning.value || transition.progress.value < 0.999f))
                                            )
                                    }
                                }
                                CompositionLocalProvider(
                                    LocalLifecycleOwner provides slot.activeEntry,
                                    LocalSonifyHeaderOwner provides SonifyHeaderOwner(
                                        navController, slot.slotId, slot.activeEntry.id,
                                    ),
                                    LocalPageBackground provides transition.background,
                                    LocalNavigationCallers provides transition.callers,
                                    LocalPageTransitionState provides pageTransitionState,
                                    LocalCirroPageFrozen provides pageFrozenProvider,
                                    LocalNavigationCallerLauncher provides callerLauncher,
                                ) {
                                    val destination = slot.hostEntry.destination as? CirroComposeNavigator.Destination
                                    CirroDestinationContent(
                                        entry = slot.hostEntry,
                                        destination = destination,
                                    )
                                }
                            }
                        }

                        if (hasCaller && transition.targetProgress == 0f) {
                            // 退出中的页面拦截自身按钮点击，但不消耗共享给底层列表的滑动事件。
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .pointerInput(slot.slotId) {
                                        awaitPointerEventScope {
                                            while (true) awaitPointerEvent()
                                        }
                                    },
                            )
                        }
                    }

                    // 卡片展开时的底页暗幕（置于底页与旧退出兄弟之上、当前展开页之下；
                    // 直接在 drawBehind 乘 alpha 画纯色矩形，避免 graphicsLayer.alpha 触发每帧 3 次 1280×2772 saveLayer）
                    if (index > 0 && hasCaller && callerSideExit == null &&
                        transition.isTransitioning.value &&
                        scrimAlpha > 0f && underlayDrivers[transition.parentSlotId] === transition
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(index - 0.5f)
                                .drawBehind {
                                    val a = scrimAlpha * transition.underlayProgress.value.coerceIn(0f, 1f)
                                    if (a > 0.001f) {
                                        drawRect(scrimColor.copy(alpha = a))
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

/** Structural input only; never copy per-frame animation values into this selection. */
internal data class CirroHeaderSlot(
    val slotId: String,
    val parentSlotId: String?,
    val transitioning: Boolean,
    val returning: Boolean,
)

internal data class CirroHeaderSelection(
    val fromSlotId: String,
    val toSlotId: String,
    val movingSlotId: String?,
    val returning: Boolean,
)

internal fun cirroHeaderTransitionProgress(
    transitionProgress: Float,
    returning: Boolean,
    callerSideExitProgress: Float?,
): Float = (if (returning) callerSideExitProgress ?: (1f - transitionProgress) else transitionProgress)
    .coerceIn(0f, 1f)

internal fun selectCirroHeaderTransition(
    slots: List<CirroHeaderSlot>,
    currentTopSlotId: String?,
): CirroHeaderSelection? {
    val topIndex = slots.indexOfFirst { it.slotId == currentTopSlotId }
    if (topIndex < 0) return null
    val top = slots[topIndex]
    // A newer live push/reopen is appended after old exits and owns the header immediately.
    // During a pop (including popTo), the topmost retained exit remains after the live top.
    val exiting = slots.drop(topIndex + 1).lastOrNull { it.transitioning && it.returning }
    if (exiting != null) {
        return CirroHeaderSelection(exiting.slotId, top.slotId, exiting.slotId, returning = true)
    }
    val parent = top.parentSlotId?.takeIf { parent -> slots.any { it.slotId == parent } }
    return if (top.transitioning && !top.returning && parent != null) {
        CirroHeaderSelection(parent, top.slotId, top.slotId, returning = false)
    } else {
        CirroHeaderSelection(top.slotId, top.slotId, movingSlotId = null, returning = false)
    }
}

internal fun isHiddenKeepAliveRootSlot(
    isRoot: Boolean,
    slotId: String,
    activeSlotIds: Set<String>,
): Boolean = isRoot && slotId !in activeSlotIds

internal fun shouldClipCallerUnderlayCorners(
    isHiddenKeepAliveRoot: Boolean,
    underlayReturnsToCaller: Boolean,
    isSelfCallerAnimating: Boolean,
    underlayDriverTransitioning: Boolean,
    underlayDriverProgress: Float,
): Boolean = !isHiddenKeepAliveRoot &&
    underlayReturnsToCaller &&
    !isSelfCallerAnimating &&
    (underlayDriverTransitioning || underlayDriverProgress > 0f)

@Composable
private fun CirroDestinationContent(
    entry: NavBackStackEntry,
    destination: CirroComposeNavigator.Destination?,
) {
    destination?.content?.invoke(entry)
}

private fun Modifier.navigationPageReady(onReady: () -> Unit): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.place(0, 0)
            onReady()
        }
    }
