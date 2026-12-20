package yos.music.player.ui.pages.search

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import yos.music.player.ui.navigation.cirro.LocalNavigationCallerLauncher
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.cirro.navigationCaller
import yos.music.player.ui.navigation.cirro.rememberNavigationCaller
import yos.music.player.ui.widgets.mochi.LocalMochiMvLaunchState
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiMotions
import yos.music.player.ui.widgets.mochi.mochiHorizontalOverscroll
import yos.music.player.ui.widgets.mochi.mochiMvSource
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.cormor.overscroll.core.overScrollVertical
import yos.music.player.observeBottomChromePageScroll
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.objects.ArtistPresentationCache
import yos.music.player.data.objects.SearchDisplayMode
import yos.music.player.data.objects.SearchObject
import yos.music.player.data.repositories.KugouArtistBrief
import yos.music.player.data.repositories.KugouIpZone
import yos.music.player.data.repositories.KugouLyricSearchResult
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.KugouMvRepository
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouPlaylistBrief
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.KugouSearchSong
import yos.music.player.data.repositories.formatMvDuration
import yos.music.player.ui.UI
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PageGradient
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.navigation.preloadAlbumBackdropColor
import yos.music.player.ui.navigation.preloadPlaylistBackdropColor
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.navigation.rememberZoneCardTintColor
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineListItemDivider
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.toUI
import yos.music.player.ui.widgets.basic.AcquireWindowSoftInputAdjustNothing
import yos.music.player.ui.widgets.basic.AppleSearchField
import yos.music.player.ui.widgets.basic.AppleSearchFieldIconButton
import yos.music.player.ui.widgets.basic.DiscoveryMinImageSize
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.LocalOccludedByFullscreenPlayer
import yos.music.player.ui.widgets.basic.LocalSonifyActiveContentBackdropVisibility
import yos.music.player.ui.widgets.basic.LocalSonifyTopTabBarActive
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageColor
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.SearchCancelButton
import yos.music.player.ui.widgets.basic.SearchFieldHeight
import yos.music.player.ui.widgets.basic.SearchFieldRow
import yos.music.player.ui.widgets.basic.SearchMorphSpec
import yos.music.player.ui.widgets.basic.SharedCoverStyle
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.SongAddToPlaylistButton
import yos.music.player.ui.widgets.basic.SongNameField
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import yos.music.player.ui.widgets.basic.TitleOverlayHostSlot
import yos.music.player.ui.widgets.basic.calculateAdaptiveImageLayout
import yos.music.player.ui.widgets.basic.copySongName
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.basic.preloadRawCover
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomDp
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomPx
import yos.music.player.ui.widgets.basic.rawStatusBarsTopDp
import yos.music.player.ui.widgets.basic.rawStatusBarsTopPx
import yos.music.player.ui.widgets.basic.rememberRawImeAnimatedBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetVisibleState
import yos.music.player.ui.widgets.basic.rememberRegisteredActiveContentBackdrop
import yos.music.player.ui.widgets.basic.titleBarProgressiveBlur
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 搜索一级 Tab 页。
 *
 * 业务链：搜索 → [KugouRepository.searchSongs]；点击歌曲结果 → 全部结果映射为队列
 * （uri 为占位符，真实 URL 由播放器惰性解析）→ MediaController.prepare 整列表队列。
 *
 * 本页能力（对照上游 md3Music search_page.dart）：
 * - 空态区：搜索历史（MMKV 持久化，去重头插上限 10，可一键清空）+ 热搜榜 Top15
 * - 输入联想：onValueChange 250ms 防抖拉 /search/suggest，点击词条即搜
 * - 多类型结果 Tab：歌曲 / 歌手 / 专辑 / 歌单 / 歌词，按类型缓存（切 Tab 不重搜）
 *   - 歌手 → ArtistDetail（带 singerId 直进，免按名解析）；专辑 → OnlineAlbumObject + OnlineAlbumDetail；歌单 → PlaylistSelection(gcid) → OnlinePlaylistDetail
 *   - 歌词结果副标题展示命中片段，点击同歌曲整列表播放
 * - 歌曲/专辑/歌单/歌词 Tab 滚动分页（每页 20，滚动到底前自动加载，空页/去重后无新增即到底；
 *   /search/artist 上游无分页参数，歌手 Tab 一次性全量展示）
 * 状态保持：全部关键状态存 [SearchObject]（进程级 holder），切 Tab 原样恢复不重搜。
 */
/**
 * 搜索输入会话内部标志位（不触发 Compose 重组的纯引用容器）。
 * 避免点击搜索框与键盘弹起期间，非 UI 渲染标志的连续翻转引发整个 SearchPage 反复重组。
 */
private class SearchInputSessionRefs {
    var pendingBrowseStartSnap: Boolean = false
    var imeSeenInInputSession: Boolean = false
    var imeFullyOpenedInSession: Boolean = false
    var searchFieldFocused: Boolean = false
    var rootCoords: LayoutCoordinates? = null
}

private class SearchInputClearanceRefs {
    var lastDockY: Float = Float.NaN
    var pendingDeltaPx: Float = 0f
}

/** 输入态空态（最近搜索 / 排行 / 热搜榜）严格仅在关键词为空时展示，避免搜索关联拉取前或淡出期闪现空态。 */
internal fun shouldShowSearchEmptyState(keyword: String): Boolean = keyword.trim().isEmpty()

/**
 * 悬浮搜索栏纵坐标专用弹簧：与 [SearchMorphSpec] 物理曲线完全一致（dampingRatio=1.2 / stiffness=800），
 * 仅将像素空间的停止阈值由 0.001f 提升到亚像素级 0.5f，消除视觉早已停稳后长达 ~450ms 的 120Hz 空转长尾。
 */
private val SearchBarYSpec = spring<Float>(
    dampingRatio = 1.2f,
    stiffness = 800f,
    visibilityThreshold = 0.5f
)

private class PreparedSongPage(
    val songs: List<KugouSearchSong>,
    val displayItems: List<YosMediaItem>,
    val queueItems: List<YosMediaItem>,
    val keys: List<String>
)

private suspend fun prepareSongPage(songs: List<KugouSearchSong>): PreparedSongPage =
    withContext(Dispatchers.Default) {
        PreparedSongPage(
            songs = songs,
            displayItems = songs.map { KugouRepository.toDisplayMediaItem(it) },
            queueItems = songs.map { KugouRepository.toQueueMediaItem(it) },
            keys = lazyItemKeys(songs) { it.hash }
        )
    }

private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun SearchPage(
    navController: NavController,
    onOpenSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope? = null,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
    visible: Boolean = true,
    visibleState: State<Boolean>? = null
) {
    val openSettings = onOpenSettings ?: { navController.toUI(UI.Settings.Main) }
    val searchText = SearchObject.searchText
    var searchFieldValue by remember("SearchPage_fieldValue") {
        mutableStateOf(TextFieldValue(searchText.value, TextRange(searchText.value.length)))
    }
    val results = SearchObject.results
    val queue = SearchObject.queue
    val status = SearchObject.status
    val busy = remember("SearchPage_busy") { mutableStateOf(false) }
    var activeTabJob by remember("SearchPage_activeTabJob") { mutableStateOf<Job?>(null) }
    var loadMoreJob by remember("SearchPage_loadMoreJob") { mutableStateOf<Job?>(null) }
    var tabRequestSeq by remember("SearchPage_tabRequestSeq") { mutableStateOf(0) }
    // 歌曲 Tab 滚动分页：服务端翻页边界有重叠(实测 p1∩p2 有重复)，按 hash 去重后
    // 全部重复/空页才算到底；页码独立计数，不能用 size/PAGE_SIZE 推算
    val songEndReached = SearchObject.songEndReached
    val songNextPage = SearchObject.songNextPage
    // 非歌曲分页 Tab 的滚动分页状态（同歌曲 Tab：页码独立计数 + 去重判定到底）
    val albumNextPage = SearchObject.albumNextPage
    val albumEndReached = SearchObject.albumEndReached
    val playlistNextPage = SearchObject.playlistNextPage
    val playlistEndReached = SearchObject.playlistEndReached
    val lyricNextPage = SearchObject.lyricNextPage
    val lyricEndReached = SearchObject.lyricEndReached
    val mvNextPage = SearchObject.mvNextPage
    val mvEndReached = SearchObject.mvEndReached
    val browseListState = rememberLazyListState(
        initialFirstVisibleItemIndex = SearchObject.browseScrollIndex,
        initialFirstVisibleItemScrollOffset = SearchObject.browseScrollOffset
    )
    val inputListState = rememberLazyListState()
    val resultsListState = rememberLazyListState()
    val displayMode = SearchObject.displayMode.value
    val focusRequester = remember("SearchPage_focusRequester") { FocusRequester() }
    val imeBottomPxState = rememberRawImeAnimatedBottomPxState()
    val imeTargetVisibleState = rememberRawImeTargetVisibleState()
    val imeTargetBottomPxState = rememberRawImeTargetBottomPxState()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val orientation = configuration.orientation
    val statusBarsTopPx = rawStatusBarsTopPx()
    val statusBarsTopDp = rawStatusBarsTopDp()
    val navBarsBottomPx = rawNavigationBarsBottomPx()
    val navBarsBottomDp = rawNavigationBarsBottomDp()
    val topTabBarActive = LocalSonifyTopTabBarActive.current
    val resultsPinnedOffsetDp = if (topTabBarActive) 65.dp else 10.dp
    val fieldHeightPx = with(density) { SearchFieldHeight.toPx() }
    val resultsPinnedTopDp = statusBarsTopDp + resultsPinnedOffsetDp
    val resultsPinnedTopPx = statusBarsTopPx + with(density) { resultsPinnedOffsetDp.toPx() }
    val inputDockGapPx = with(density) { 10.dp.toPx() }
    val defaultBrowseTopPx = statusBarsTopPx + with(density) { (54.dp + 37.dp + 60.dp + 5.dp).toPx() }
    var containerHeightPx by remember("SearchPage_containerH") { mutableIntStateOf(0) }
    var browseFieldTopPx by remember("SearchPage_browseFieldTop") { mutableFloatStateOf(defaultBrowseTopPx) }

    fun computeInputBottomRestY(containerH: Int): Float {
        val fallbackH = if (containerH > 0) containerH else with(density) { 800.dp.roundToPx() }
        return (fallbackH - navBarsBottomPx - fieldHeightPx - inputDockGapPx)
            .coerceAtLeast(resultsPinnedTopPx)
    }

    fun computeInputDockY(
        containerH: Int,
        imePx: Int,
        usePredictedImeFallback: Boolean = false
    ): Float {
        val fallbackH = if (containerH > 0) containerH else with(density) { 800.dp.roundToPx() }
        val bottomRestY = computeInputBottomRestY(fallbackH)
        val effectiveBottomPx = when {
            imePx > 0 -> maxOf(imePx, navBarsBottomPx)
            usePredictedImeFallback -> {
                val storedIme = SearchObject.getLastKnownImeHeightPx(orientation)
                val predicted = if (storedIme > 0) storedIme else with(density) { 300.dp.roundToPx() }
                maxOf(predicted, navBarsBottomPx)
            }
            else -> navBarsBottomPx
        }
        return (fallbackH - effectiveBottomPx - fieldHeightPx - inputDockGapPx)
            .coerceIn(resultsPinnedTopPx, bottomRestY)
    }

    val initialBarY = remember {
        when (SearchObject.displayMode.value) {
            SearchDisplayMode.BROWSE -> defaultBrowseTopPx
            SearchDisplayMode.RESULTS -> resultsPinnedTopPx
            SearchDisplayMode.INPUT -> resultsPinnedTopPx
        }
    }
    val barY = remember("SearchPage_barY") { Animatable(initialBarY) }
    val morph = remember("SearchPage_morph") {
        Animatable(if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) 0f else 1f)
    }
    val browseAlpha = remember("SearchPage_browseAlpha") {
        Animatable(if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) 1f else 0f)
    }
    val inputAlpha = remember("SearchPage_inputAlpha") {
        Animatable(if (SearchObject.displayMode.value == SearchDisplayMode.INPUT) 1f else 0f)
    }
    val resultsAlpha = remember("SearchPage_resultsAlpha") {
        Animatable(if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) 1f else 0f)
    }
    var fieldInlineInBrowse by remember("SearchPage_fieldInline") {
        mutableStateOf(SearchObject.displayMode.value == SearchDisplayMode.BROWSE)
    }
    var resultsBarSettled by remember("SearchPage_resultsBarSettled") {
        mutableStateOf(SearchObject.displayMode.value == SearchDisplayMode.RESULTS)
    }
    val sessionRefs = remember("SearchPage_sessionRefs") { SearchInputSessionRefs() }
    // 仅由合并后的 IME snapshotFlow 消费，不在组合体直接读取，避免触发整页重组。
    val imeSessionArmedState = remember("SearchPage_imeArmed") { mutableStateOf(false) }
    // 仅在隔离的 SearchInputLayer 内部读取，隔离键盘落定标志对浏览/结果层的重组影响。
    val liveImeClearanceState = remember("SearchPage_liveImeClearance") { mutableStateOf(false) }
    var imeHidePending by remember("SearchPage_imeHidePending") { mutableStateOf(false) }
    var inputLayerPrewarmed by remember("SearchPage_inputPrewarmed") { mutableStateOf(false) }
    var resultsLayerPrewarmed by remember("SearchPage_resultsPrewarmed") { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val mvLaunchState = LocalMochiMvLaunchState.current
    val occludedByFullscreen = LocalOccludedByFullscreenPlayer.current
    var isScreenOccluded by remember("SearchPage_occluded") { mutableStateOf(occludedByFullscreen()) }
    LaunchedEffect(occludedByFullscreen) {
        snapshotFlow { occludedByFullscreen() }
            .distinctUntilChanged()
            .collect { isScreenOccluded = it }
    }
    var isMvCovering by remember("SearchPage_mvCovering") { mutableStateOf(false) }
    LaunchedEffect(mvLaunchState) {
        if (mvLaunchState == null) {
            isMvCovering = false
            return@LaunchedEffect
        }
        snapshotFlow { mvLaunchState.isTransitioning || mvLaunchState.isFullyCovered }
            .distinctUntilChanged()
            .collect { isMvCovering = it }
    }
    val resolvedVisible = visibleState?.value ?: visible
    val effectiveVisible = resolvedVisible && !isScreenOccluded && !isMvCovering
    val currentEffectiveVisible by rememberUpdatedState(effectiveVisible)
    val pageTransitionState = LocalPageTransitionState.current
    val mvPressDeformSuppressed = remember(mvLaunchState) {
        { mvLaunchState?.isTransitioning == true }
    }

    val context = LocalContext.current
    val hostWindow = remember(context) { context.findActivityWindow() }
    // 搜索页可见期间提前持有 ADJUST_NOTHING 租约，避免点击搜索框切 INPUT 的同一帧才临时
    // 变更 WindowManager softInputMode 导致系统输入法延迟弹出；离开搜索页自动释放还原。
    val shouldUseAdjustNothing = effectiveVisible || imeHidePending
    AcquireWindowSoftInputAdjustNothing(hostWindow, enabled = shouldUseAdjustNothing)

    fun setSearchKeyword(word: String) {
        searchText.value = word
        searchFieldValue = TextFieldValue(word, TextRange(word.length))
    }

    LaunchedEffect(searchText.value) {
        if (searchFieldValue.text != searchText.value) {
            val t = searchText.value
            searchFieldValue = TextFieldValue(t, TextRange(t.length))
        }
    }

    fun loadIpZones(force: Boolean = false) {
        if (SearchObject.ipZonesLoading.value) return
        if (!force && SearchObject.ipZones.value.isNotEmpty()) return
        SearchObject.ipZonesLoading.value = true
        SearchObject.ipZonesError.value = null
        scope.launch {
            KugouRepository.getIpZones()
                .onSuccess { zones ->
                    SearchObject.ipZones.value = zones
                    SearchObject.ipZonesError.value = null
                }
                .onFailure { e ->
                    SearchObject.ipZonesError.value = e.message ?: e.javaClass.simpleName
                }
            SearchObject.ipZonesLoading.value = false
        }
    }

    // 上次会话残留的 loading 态自愈 + 编辑精选专区 & 热搜榜预取（空态区展示，进程内缓存）
    LaunchedEffect(Unit) {
        if (status.value == "loading" && !busy.value) {
            status.value = if (results.value.isEmpty()) "idle" else "ok"
        }
        loadIpZones()
        if (SearchObject.hotWords.value.isEmpty()) {
            // /search/hot 返回的是榜单分类词（热搜榜/飙升榜/DJ榜…），不是歌曲热词；
            // 接口无排名字段，序号由列表顺序派生，不做假数据
            KugouRepository.getHotSearch().onSuccess {
                SearchObject.hotWords.value = it.take(HOT_LIST_LIMIT)
            }
        }
        // 仅在首次无滚动记录时置顶；从专区详情返回时保留原有滚动位置，使 Mochi 缩回落点对齐
        if (searchText.value.isEmpty() && SearchObject.displayMode.value == SearchDisplayMode.BROWSE &&
            SearchObject.browseScrollIndex == 0 && SearchObject.browseScrollOffset == 0
        ) {
            browseListState.scrollToItem(0)
        }
    }

    // 离开搜索页组合时若停在贴键盘输入态，安全回落，避免切回时出现悬空无键盘的输入态；
    // 仅当前实例处于活跃可见状态时回落，防止隐藏 house 的非活跃实例销毁误伤主页推入的搜索页。
    DisposableEffect(Unit) {
        onDispose {
            if (currentEffectiveVisible && SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                val fallback = if (SearchObject.lastSearched.value != null && SearchObject.hasCachedResultsForFallback()) {
                    SearchDisplayMode.RESULTS
                } else {
                    SearchDisplayMode.BROWSE
                }
                if (fallback == SearchDisplayMode.RESULTS && SearchObject.searchText.value.isBlank()) {
                    SearchObject.searchText.value = SearchObject.lastSearched.value.orEmpty()
                }
                SearchObject.setDisplayMode(fallback)
            }
        }
    }

    // 浏览态下实时记住滚动位置（仅活跃实例写入，避免隐藏实例覆盖）
    LaunchedEffect(browseListState) {
        snapshotFlow {
            browseListState.firstVisibleItemIndex to browseListState.firstVisibleItemScrollOffset
        }.collect { (idx, offset) ->
            if (currentEffectiveVisible && SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
                SearchObject.browseScrollIndex = idx
                SearchObject.browseScrollOffset = offset
            }
        }
    }

    // 输入联想：仅在页面可见、输入态且关键词非空时拉取；
    // 从非输入态切入（如结果页再次点搜索框）跳过 250ms 打字防抖立即拉取，输入态内打字保持 250ms 防抖。
    // 双实例保护：已处于隐藏态的实例监听到全局 searchText 变更时绝不清空活跃实例的 suggestions。
    var lastSuggestMode by remember("SearchPage_lastSuggestMode") { mutableStateOf(displayMode) }
    var lastSuggestVisible by remember("SearchPage_lastSuggestVisible") { mutableStateOf(effectiveVisible) }
    LaunchedEffect(searchText.value, displayMode, effectiveVisible) {
        val enteredInputWithKeyword = lastSuggestMode != SearchDisplayMode.INPUT &&
            displayMode == SearchDisplayMode.INPUT
        lastSuggestMode = displayMode
        if (!effectiveVisible) {
            if (lastSuggestVisible) {
                lastSuggestVisible = false
                SearchObject.suggestions.value = emptyList()
            }
            return@LaunchedEffect
        }
        lastSuggestVisible = true
        val keyword = searchText.value.trim()
        if (displayMode != SearchDisplayMode.INPUT || keyword.isEmpty()) {
            SearchObject.suggestions.value = emptyList()
            return@LaunchedEffect
        }
        if (!enteredInputWithKeyword) {
            delay(250)
        }
        KugouRepository.getSearchSuggest(keyword).onSuccess {
            if (currentEffectiveVisible &&
                searchText.value.trim() == keyword &&
                SearchObject.displayMode.value == SearchDisplayMode.INPUT
            ) {
                SearchObject.suggestions.value = it
            }
        }
    }

    val requestFailedText = stringResource(id = R.string.search_request_failed)
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun enterInputMode() {
        imeSessionArmedState.value = false
        sessionRefs.imeSeenInInputSession = false
        sessionRefs.imeFullyOpenedInSession = false
        liveImeClearanceState.value = false
        val current = searchText.value
        searchFieldValue = TextFieldValue(current, TextRange(current.length))
        // 在同一次状态提交中将搜索栏从浏览列表迁入 Layer 3，省去一帧额外重组，让软键盘第一时间弹出
        if (fieldInlineInBrowse) {
            sessionRefs.pendingBrowseStartSnap = true
            fieldInlineInBrowse = false
        }
        scope.launch { inputListState.scrollToItem(0) }
        SearchObject.setDisplayMode(SearchDisplayMode.INPUT)
    }

    fun exitToBrowse() {
        activeTabJob?.cancel()
        loadMoreJob?.cancel()
        busy.value = false
        imeSessionArmedState.value = false
        sessionRefs.imeSeenInInputSession = false
        sessionRefs.imeFullyOpenedInSession = false
        liveImeClearanceState.value = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        SearchObject.setDisplayMode(SearchDisplayMode.BROWSE)
        keyboardController?.hide()
        focusManager.clearFocus()
        setSearchKeyword("")
        SearchObject.suggestions.value = emptyList()
    }

    // 切 Tab / 展开全屏播放页 / 打开二级页遮挡时，若停在 INPUT 态立即收敛，避免全局 IME 串页误触；
    // 留在搜索页且空闲片刻后错峰静默预热输入层与结果层（停绘、不拦触控），消除点击搜索框与提交搜索首帧的冷构建毛刺；
    // 离开时延后释放，避免卡片 350ms 展开/打断/并行切换首帧同步拆卸预热层抢帧。
    var wasEffectiveVisible by remember("SearchPage_wasEffectiveVisible") { mutableStateOf(effectiveVisible) }
    LaunchedEffect(effectiveVisible) {
        if (!effectiveVisible) {
            if (wasEffectiveVisible && SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                imeSessionArmedState.value = false
                sessionRefs.imeSeenInInputSession = false
                sessionRefs.imeFullyOpenedInSession = false
                liveImeClearanceState.value = false
                imeHidePending = false
                focusManager.clearFocus()
                keyboardController?.hide()
                val fallback = if (SearchObject.lastSearched.value != null && SearchObject.hasCachedResultsForFallback()) {
                    SearchDisplayMode.RESULTS
                } else {
                    SearchDisplayMode.BROWSE
                }
                if (fallback == SearchDisplayMode.RESULTS && searchText.value.isBlank()) {
                    setSearchKeyword(SearchObject.lastSearched.value.orEmpty())
                }
                SearchObject.setDisplayMode(fallback)
            }
            wasEffectiveVisible = false
            // 等转场完全落定且稳定离开后再释放预热层，杜绝卡片动画第 0 帧拆卸/高频打断反复重建
            snapshotFlow { !yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning }
                .first { it }
            delay(600L)
            inputLayerPrewarmed = false
            resultsLayerPrewarmed = false
        } else {
            wasEffectiveVisible = true
            pageTransitionState?.awaitNearlySettled()
            snapshotFlow { !yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning }
                .first { it }
            delay(350L)
            inputLayerPrewarmed = true
            delay(180L)
            resultsLayerPrewarmed = true
        }
    }

    /**
     * 若此时正处于切入 RESULTS 态的高速过渡动画（搜索栏飞升、输入层淡出、结果层淡入），
     * 等过渡视觉落定后再提交大批量结果列表，避免结果首帧组装与 120Hz 转场动画抢占主线程造成掉帧；
     * 若动画早已结束（或网络耗时已超过转场时长），零等待立即返回。
     */
    suspend fun awaitResultsTransitionSettled() {
        val settleThresholdPx = with(density) { 4.dp.toPx() }
        fun isSettled(): Boolean =
            inputAlpha.value <= 0.01f &&
                browseAlpha.value <= 0.01f &&
                resultsAlpha.value >= 0.99f &&
                abs(barY.value - resultsPinnedTopPx) <= settleThresholdPx

        if (isSettled()) return
        withTimeoutOrNull(360L) {
            snapshotFlow { isSettled() }.first { it }
        }
        // 让出到下一 vsync 边界，确保最后一帧转场已提交给 RenderThread
        withFrameNanos {}
    }

    // 统一搜索流程：重置全部类型缓存 → 切到结果态吸顶 → 搜歌曲页 1 → 后台预处理 → 过渡落定原子提交 → 延迟记录历史
    fun doSearch(overrideKeyword: String? = null) {
        val keyword = (overrideKeyword ?: searchText.value).trim()
        if (keyword.isEmpty()) return
        setSearchKeyword(keyword)
        activeTabJob?.cancel()
        loadMoreJob?.cancel()
        val seq = ++tabRequestSeq
        imeSessionArmedState.value = false
        sessionRefs.imeSeenInInputSession = false
        sessionRefs.imeFullyOpenedInSession = false
        liveImeClearanceState.value = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        Snapshot.withMutableSnapshot {
            SearchObject.setDisplayMode(SearchDisplayMode.RESULTS)
            busy.value = true
            status.value = "loading"
            SearchObject.resetForNewSearch()
            SearchObject.lastSearched.value = keyword
        }
        keyboardController?.hide()
        focusManager.clearFocus()
        scope.launch { resultsListState.scrollToItem(0) }
        activeTabJob = scope.launch {
            KugouRepository.searchSongs(keyword)
                .onSuccess { songs ->
                    val prepared = prepareSongPage(songs)
                    if (tabRequestSeq != seq) return@onSuccess
                    awaitResultsTransitionSettled()
                    if (tabRequestSeq != seq) return@onSuccess
                    Snapshot.withMutableSnapshot {
                        results.value = prepared.songs
                        SearchObject.displayResults.value = prepared.displayItems
                        SearchObject.songKeys.value = prepared.keys
                        queue.value = prepared.queueItems
                        status.value = if (prepared.songs.isEmpty()) "empty" else "ok"
                        if (prepared.songs.isEmpty()) songEndReached.value = true
                        busy.value = false
                    }
                    // 错开 1 帧再写入历史状态，避免预热态输入层与结果首帧在同一帧竞争重组
                    withFrameNanos {}
                    if (tabRequestSeq == seq) {
                        SearchObject.recordHistory(keyword)
                    }
                }
                .onFailure { e ->
                    if (tabRequestSeq != seq) return@onFailure
                    awaitResultsTransitionSettled()
                    if (tabRequestSeq != seq) return@onFailure
                    Snapshot.withMutableSnapshot {
                        results.value = emptyList()
                        SearchObject.displayResults.value = emptyList()
                        SearchObject.songKeys.value = emptyList()
                        queue.value = emptyList()
                        status.value = "error:${e.message}"
                        busy.value = false
                    }
                }
        }
    }

    // 三态切换主编排：收缩形变、三层透明度与非 INPUT 态的搜索框纵坐标（与 INPUT 态驱动彻底解耦）
    LaunchedEffect(displayMode) {
        if (!currentEffectiveVisible) {
            morph.snapTo(if (displayMode == SearchDisplayMode.BROWSE) 0f else 1f)
            browseAlpha.snapTo(if (displayMode == SearchDisplayMode.BROWSE) 1f else 0f)
            inputAlpha.snapTo(if (displayMode == SearchDisplayMode.INPUT) 1f else 0f)
            resultsAlpha.snapTo(if (displayMode == SearchDisplayMode.RESULTS) 1f else 0f)
            barY.snapTo(if (displayMode == SearchDisplayMode.BROWSE) browseFieldTopPx else resultsPinnedTopPx)
            fieldInlineInBrowse = displayMode == SearchDisplayMode.BROWSE
            resultsBarSettled = displayMode == SearchDisplayMode.RESULTS
            return@LaunchedEffect
        }
        if (displayMode != SearchDisplayMode.RESULTS) {
            resultsBarSettled = false
        }
        if (displayMode != SearchDisplayMode.BROWSE && fieldInlineInBrowse) {
            barY.snapTo(browseFieldTopPx)
            fieldInlineInBrowse = false
        }
        coroutineScope {
            launch {
                morph.animateTo(
                    if (displayMode == SearchDisplayMode.BROWSE) 0f else 1f,
                    SearchMorphSpec
                )
            }
            launch {
                browseAlpha.animateTo(
                    if (displayMode == SearchDisplayMode.BROWSE) 1f else 0f,
                    tween(if (displayMode == SearchDisplayMode.BROWSE) 220 else 170)
                )
            }
            launch {
                inputAlpha.animateTo(
                    if (displayMode == SearchDisplayMode.INPUT) 1f else 0f,
                    tween(if (displayMode == SearchDisplayMode.INPUT) 210 else 160)
                )
            }
            launch {
                resultsAlpha.animateTo(
                    if (displayMode == SearchDisplayMode.RESULTS) 1f else 0f,
                    tween(if (displayMode == SearchDisplayMode.RESULTS) 220 else 160)
                )
            }
            if (displayMode != SearchDisplayMode.INPUT) {
                val targetY = if (displayMode == SearchDisplayMode.BROWSE) browseFieldTopPx else resultsPinnedTopPx
                launch {
                    barY.animateTo(targetY, SearchBarYSpec)
                }
            }
        }
        if (displayMode == SearchDisplayMode.BROWSE) {
            fieldInlineInBrowse = true
        } else if (displayMode == SearchDisplayMode.RESULTS) {
            resultsBarSettled = true
        }
    }

    // 落定态 inset 变化校正（例如状态栏高度首帧补齐或浏览列表初始位校准）
    LaunchedEffect(resultsPinnedTopPx, displayMode, resultsBarSettled) {
        if (displayMode == SearchDisplayMode.RESULTS && resultsBarSettled && !barY.isRunning && abs(barY.value - resultsPinnedTopPx) > 0.5f) {
            barY.snapTo(resultsPinnedTopPx)
        }
    }
    LaunchedEffect(browseFieldTopPx, displayMode, fieldInlineInBrowse) {
        if (displayMode == SearchDisplayMode.BROWSE && fieldInlineInBrowse && !barY.isRunning && abs(barY.value - browseFieldTopPx) > 0.5f) {
            barY.snapTo(browseFieldTopPx)
        }
    }

    // 输入态 IME 统一驱动器（合并原 3 处重复 snapshotFlow 监听，Long 位打包避免 120Hz Triple 装箱）：
    // 1. 全高落定时记录真实 IME 高度，供下次秒速预判；
    // 2. 追踪会话显隐并在手动收起键盘时清除输入框焦点；
    // 3. 驱动悬浮搜索栏 barY（初入直奔目标/预测键盘顶缘，落定后无缝交棒给实时跟手）。
    LaunchedEffect(displayMode, effectiveVisible, containerHeightPx, orientation, navBarsBottomPx) {
        if (displayMode != SearchDisplayMode.INPUT || !effectiveVisible || containerHeightPx <= 0) return@LaunchedEffect
        if (sessionRefs.pendingBrowseStartSnap) {
            barY.snapTo(browseFieldTopPx)
            sessionRefs.pendingBrowseStartSnap = false
        }
        val minReasonableIme = with(density) { 100.dp.roundToPx() }
        val maxReasonableIme = (containerHeightPx * 0.65f).roundToInt()
        val liveJumpAnimateThresholdPx = with(density) { 48.dp.toPx() }
        var settledToLiveIme = sessionRefs.imeFullyOpenedInSession || (
            imeTargetVisibleState.value &&
                imeBottomPxState.value > 0 &&
                imeBottomPxState.value == imeTargetBottomPxState.value &&
                abs(
                    barY.value - computeInputDockY(
                        containerHeightPx,
                        imeBottomPxState.value,
                        usePredictedImeFallback = false
                    )
                ) <= 1.5f
            )
        var morphTargetY = Float.NaN
        var morphJob: Job? = null

        // 外接物理键盘或系统未弹出软键盘时的兜底：等待足够窗口后若仍无 IME，再平缓落至屏幕最底部
        val noImeFallbackJob = launch {
            delay(850L)
            if (!settledToLiveIme && !sessionRefs.imeSeenInInputSession && !imeTargetVisibleState.value && imeBottomPxState.value == 0) {
                settledToLiveIme = true
                liveImeClearanceState.value = true
                val restY = computeInputBottomRestY(containerHeightPx)
                morphJob?.cancel()
                morphJob = launch {
                    barY.animateTo(restY, SearchBarYSpec)
                }
            }
        }

        try {
            snapshotFlow {
                val anim = imeBottomPxState.value.coerceIn(0, 0xFFFFFF).toLong()
                val target = imeTargetBottomPxState.value.coerceIn(0, 0xFFFFFF).toLong()
                val armedBit = if (imeSessionArmedState.value) 2L else 0L
                val visibleBit = if (imeTargetVisibleState.value) 1L else 0L
                (anim shl 26) or (target shl 2) or armedBit or visibleBit
            }.distinctUntilChanged().collect { packed ->
                val animIme = ((packed ushr 26) and 0xFFFFFFL).toInt()
                val targetIme = ((packed ushr 2) and 0xFFFFFFL).toInt()
                val armed = (packed and 2L) != 0L
                val targetVisible = (packed and 1L) != 0L

                if (targetVisible && targetIme > 0 && animIme == targetIme) {
                    if (targetIme in minReasonableIme..maxReasonableIme) {
                        SearchObject.updateLastKnownImeHeightPx(orientation, targetIme)
                    }
                }

                if (armed) {
                    if (animIme > 0 && targetVisible) {
                        sessionRefs.imeSeenInInputSession = true
                    } else if (sessionRefs.imeSeenInInputSession && !targetVisible) {
                        focusManager.clearFocus()
                    }
                }

                if (!settledToLiveIme && sessionRefs.imeSeenInInputSession && !targetVisible) {
                    // 用户在键盘尚未完全落定前就主动收起了键盘：立即切换至跟手落底模式
                    settledToLiveIme = true
                    liveImeClearanceState.value = true
                }
                if (!settledToLiveIme) {
                    val aimIme = if (targetVisible && targetIme > 0) maxOf(animIme, targetIme) else 0
                    val desiredY = computeInputDockY(
                        containerH = containerHeightPx,
                        imePx = aimIme,
                        usePredictedImeFallback = true
                    )
                    if (morphTargetY.isNaN() || abs(morphTargetY - desiredY) > 1f) {
                        morphTargetY = desiredY
                        morphJob?.cancel()
                        morphJob = launch {
                            barY.animateTo(desiredY, SearchBarYSpec)
                            if (
                                imeTargetVisibleState.value &&
                                imeTargetBottomPxState.value > 0 &&
                                imeBottomPxState.value == imeTargetBottomPxState.value &&
                                abs(barY.value - desiredY) <= 1.5f
                            ) {
                                sessionRefs.imeFullyOpenedInSession = true
                                liveImeClearanceState.value = true
                                settledToLiveIme = true
                            }
                        }
                    } else if (
                        targetVisible &&
                        targetIme > 0 &&
                        animIme == targetIme &&
                        morphJob?.isCompleted == true &&
                        abs(barY.value - desiredY) <= 1.5f
                    ) {
                        sessionRefs.imeFullyOpenedInSession = true
                        liveImeClearanceState.value = true
                        settledToLiveIme = true
                    }
                } else {
                    noImeFallbackJob.cancel()
                    val desiredY = computeInputDockY(
                        containerH = containerHeightPx,
                        imePx = animIme,
                        usePredictedImeFallback = false
                    )
                    val delta = abs(barY.value - desiredY)
                    if (delta > 0.5f) {
                        val isInstantTargetJump = (targetVisible && animIme == targetIme) ||
                            (!targetVisible && animIme == 0)
                        if (isInstantTargetJump && delta > liveJumpAnimateThresholdPx) {
                            morphJob?.cancel()
                            morphJob = launch {
                                barY.animateTo(desiredY, SearchBarYSpec)
                            }
                        } else {
                            morphJob?.cancel()
                            barY.snapTo(desiredY)
                        }
                    }
                }
            }
        } finally {
            noImeFallbackJob.cancel()
        }
    }

    // 追踪键盘收起完成，避免快速重入 INPUT 时被上一轮 hide() 动画误判退出
    LaunchedEffect(imeHidePending) {
        if (!imeHidePending) return@LaunchedEffect
        withTimeoutOrNull(450L) {
            snapshotFlow { imeBottomPxState.value == 0 && !imeTargetVisibleState.value }
                .first { it }
        }
        imeHidePending = false
    }

    // 输入态焦点与软键盘联动：Layer 3 搜索栏就位后第一时间请求焦点并弹起键盘
    LaunchedEffect(displayMode, effectiveVisible, fieldInlineInBrowse) {
        if (effectiveVisible && displayMode == SearchDisplayMode.INPUT && !fieldInlineInBrowse) {
            imeSessionArmedState.value = false
            sessionRefs.imeSeenInInputSession = false
            sessionRefs.imeFullyOpenedInSession = false
            liveImeClearanceState.value = false
            if (imeHidePending) {
                withTimeoutOrNull(450L) {
                    snapshotFlow { imeHidePending }.first { !it }
                }
                imeHidePending = false
                withFrameNanos {}
            }
            if (
                effectiveVisible &&
                SearchObject.displayMode.value == SearchDisplayMode.INPUT &&
                !fieldInlineInBrowse
            ) {
                val focused = runCatching { focusRequester.requestFocus() }.isSuccess
                if (!focused) {
                    withFrameNanos {}
                    if (
                        effectiveVisible &&
                        SearchObject.displayMode.value == SearchDisplayMode.INPUT &&
                        !fieldInlineInBrowse
                    ) {
                        runCatching { focusRequester.requestFocus() }
                    }
                }
                keyboardController?.show()
                imeSessionArmedState.value = true
            }
        } else if (effectiveVisible && displayMode != SearchDisplayMode.INPUT) {
            imeSessionArmedState.value = false
            sessionRefs.imeSeenInInputSession = false
            sessionRefs.imeFullyOpenedInSession = false
            liveImeClearanceState.value = false
            if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
                imeHidePending = true
            }
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    BackHandler(enabled = effectiveVisible && displayMode != SearchDisplayMode.BROWSE) {
        exitToBrowse()
    }

    /** 切换结果 Tab：随时可打断当前请求，有缓存秒切展示，无缓存立即补拉第一页。 */
    fun ensureTypeLoaded(type: String) {
        val typeChanged = SearchObject.currentType.value != type
        if (!typeChanged && status.value != "error:$requestFailedText") return
        activeTabJob?.cancel()
        loadMoreJob?.cancel()
        val seq = ++tabRequestSeq
        SearchObject.switchType(type)
        if (typeChanged) {
            scope.launch { resultsListState.scrollToItem(0) }
        }
        val keyword = SearchObject.lastSearched.value ?: return
        val hasCache = when (type) {
            SearchObject.TYPE_SONG -> results.value.isNotEmpty()
            SearchObject.TYPE_ARTIST -> SearchObject.artistResults.value.isNotEmpty()
            SearchObject.TYPE_ALBUM -> SearchObject.albumResults.value.isNotEmpty()
            SearchObject.TYPE_SPECIAL -> SearchObject.playlistResults.value.isNotEmpty()
            SearchObject.TYPE_LYRIC -> SearchObject.lyricResults.value.isNotEmpty()
            SearchObject.TYPE_MV -> SearchObject.mvResults.value.isNotEmpty()
            else -> false
        }
        if (hasCache) {
            busy.value = false
            status.value = "ok"
            return
        }
        busy.value = true
        status.value = "loading"
        activeTabJob = scope.launch {
            val count = when (type) {
                SearchObject.TYPE_SONG -> KugouRepository.searchSongs(keyword)
                    .onSuccess { songs ->
                        val prepared = prepareSongPage(songs)
                        if (tabRequestSeq == seq) {
                            Snapshot.withMutableSnapshot {
                                results.value = prepared.songs
                                SearchObject.displayResults.value = prepared.displayItems
                                SearchObject.songKeys.value = prepared.keys
                                queue.value = prepared.queueItems
                            }
                        }
                    }
                    .map { it.size }
                    .getOrElse { -1 }

                SearchObject.TYPE_ARTIST -> KugouRepository.searchArtists(keyword)
                    .onSuccess { if (tabRequestSeq == seq) SearchObject.artistResults.value = it }
                    .map { it.size }
                    .getOrElse { -1 }

                SearchObject.TYPE_ALBUM -> KugouRepository.searchAlbums(keyword)
                    .onSuccess { if (tabRequestSeq == seq) SearchObject.albumResults.value = it }
                    .map { it.size }
                    .getOrElse { -1 }

                SearchObject.TYPE_SPECIAL -> KugouRepository.searchSpecials(keyword)
                    .onSuccess { if (tabRequestSeq == seq) SearchObject.playlistResults.value = it }
                    .map { it.size }
                    .getOrElse { -1 }

                SearchObject.TYPE_LYRIC -> KugouRepository.searchLyricSongs(keyword)
                    .onSuccess { if (tabRequestSeq == seq) SearchObject.lyricResults.value = it }
                    .map { it.size }
                    .getOrElse { -1 }

                SearchObject.TYPE_MV -> KugouMvRepository.searchMvs(keyword, page = 1, pageSize = PAGE_SIZE)
                    .onSuccess { if (tabRequestSeq == seq) SearchObject.mvResults.value = it }
                    .map { it.size }
                    .getOrElse { -1 }

                else -> results.value.size
            }
            if (tabRequestSeq != seq) return@launch
            status.value = when {
                count < 0 -> "error:$requestFailedText"
                count == 0 -> "empty"
                else -> "ok"
            }
            // 首页即空：该类型没有更多，防滚动分页空转
            if (count == 0) when (type) {
                SearchObject.TYPE_SONG -> songEndReached.value = true
                SearchObject.TYPE_ALBUM -> albumEndReached.value = true
                SearchObject.TYPE_SPECIAL -> playlistEndReached.value = true
                SearchObject.TYPE_LYRIC -> lyricEndReached.value = true
                SearchObject.TYPE_MV -> mvEndReached.value = true
            }
            busy.value = false
        }
    }

    /**
     * 歌曲 Tab 滚动分页：拉取 [songNextPage] 页并按 hash 去重追加。
     * 去重后无新增（空页或与服务端翻页重叠全弹）置 [songEndReached]，之后不再请求；
     * 请求失败保持页码不变，下次滚动触发重试。
     */
    fun loadMoreSongs() {
        if (busy.value || songEndReached.value) return
        if (SearchObject.currentType.value != SearchObject.TYPE_SONG) return
        if (results.value.isEmpty()) return
        val keyword = SearchObject.lastSearched.value ?: return
        busy.value = true
        val seq = tabRequestSeq
        val page = songNextPage.intValue
        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            KugouRepository.searchSongs(keyword, page, PAGE_SIZE)
                .onSuccess { more ->
                    val currentSongs = results.value
                    val currentDisplay = SearchObject.displayResults.value
                    val currentQueue = queue.value
                    val merged = withContext(Dispatchers.Default) {
                        val existing = currentSongs.mapTo(HashSet(currentSongs.size)) { it.hash }
                        val fresh = more.filter { it.hash !in existing }
                        if (fresh.isEmpty()) {
                            null
                        } else {
                            val allSongs = currentSongs + fresh
                            val allDisplay = if (currentDisplay.size == currentSongs.size) {
                                currentDisplay + fresh.map { KugouRepository.toDisplayMediaItem(it) }
                            } else {
                                allSongs.map { KugouRepository.toDisplayMediaItem(it) }
                            }
                            val allQueue = currentQueue + fresh.map { KugouRepository.toQueueMediaItem(it) }
                            val allKeys = lazyItemKeys(allSongs) { it.hash }
                            PreparedSongPage(allSongs, allDisplay, allQueue, allKeys)
                        }
                    }
                    if (tabRequestSeq != seq || SearchObject.lastSearched.value != keyword ||
                        SearchObject.currentType.value != SearchObject.TYPE_SONG
                    ) return@onSuccess
                    if (merged == null) {
                        songEndReached.value = true
                    } else {
                        Snapshot.withMutableSnapshot {
                            results.value = merged.songs
                            SearchObject.displayResults.value = merged.displayItems
                            SearchObject.songKeys.value = merged.keys
                            queue.value = merged.queueItems
                            songNextPage.intValue = page + 1
                        }
                    }
                }
            if (tabRequestSeq == seq) busy.value = false
        }
    }

    /**
     * 非歌曲分页 Tab（专辑/歌单/歌词）的通用滚动分页：拉取 [nextPage] 页并按
     * [keyOf] 去重追加，去重后无新增置 [endReached]；失败保持页码待下次滚动重试。
     */
    fun <T> loadMorePage(
        keyword: String,
        expectedType: String,
        fetch: suspend (Int, Int) -> Result<List<T>>,
        listState: MutableState<List<T>>,
        nextPage: MutableState<Int>,
        endReached: MutableState<Boolean>,
        keyOf: (T) -> String
    ) {
        if (busy.value || endReached.value || listState.value.isEmpty()) return
        busy.value = true
        val seq = tabRequestSeq
        val page = nextPage.value
        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            fetch(page, PAGE_SIZE)
                .onSuccess { more ->
                    if (tabRequestSeq != seq || SearchObject.lastSearched.value != keyword ||
                        SearchObject.currentType.value != expectedType
                    ) return@onSuccess
                    val existing = listState.value.mapTo(HashSet()) { keyOf(it) }
                    val fresh = more.filter { keyOf(it) !in existing }
                    if (fresh.isEmpty()) {
                        endReached.value = true
                    } else {
                        listState.value = listState.value + fresh
                        nextPage.value = page + 1
                    }
                }
            if (tabRequestSeq == seq) busy.value = false
        }
    }

    /** 按当前结果 Tab 分发的滚动加载入口（滚动到底自动触发）。 */
    fun loadMore() {
        val keyword = SearchObject.lastSearched.value ?: return
        when (SearchObject.currentType.value) {
            SearchObject.TYPE_SONG -> loadMoreSongs()
            SearchObject.TYPE_ALBUM -> loadMorePage(
                keyword,
                SearchObject.TYPE_ALBUM,
                { page, size -> KugouRepository.searchAlbums(keyword, page, size) },
                SearchObject.albumResults, albumNextPage, albumEndReached
            ) { it.albumId }

            SearchObject.TYPE_SPECIAL -> loadMorePage(
                keyword,
                SearchObject.TYPE_SPECIAL,
                { page, size -> KugouRepository.searchSpecials(keyword, page, size) },
                SearchObject.playlistResults, playlistNextPage, playlistEndReached
            ) { it.globalCollectionId ?: it.specialId.toString() }

            SearchObject.TYPE_LYRIC -> loadMorePage(
                keyword,
                SearchObject.TYPE_LYRIC,
                { page, size -> KugouRepository.searchLyricSongs(keyword, page, size) },
                SearchObject.lyricResults, lyricNextPage, lyricEndReached
            ) { it.song.hash }

            SearchObject.TYPE_MV -> loadMorePage(
                keyword,
                SearchObject.TYPE_MV,
                { page, size -> KugouMvRepository.searchMvs(keyword, page, size) },
                SearchObject.mvResults, mvNextPage, mvEndReached
            ) { it.mvHash }
        }
    }

    // 滚动到底自动加载（距底部 ≤6 项触发），同 NewAlbumsDetail/RecommendPlaylistsDetail 模式
    LaunchedEffect(resultsListState, displayMode, effectiveVisible) {
        if (!effectiveVisible || displayMode != SearchDisplayMode.RESULTS) return@LaunchedEffect
        snapshotFlow {
            val info = resultsListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
        }.distinctUntilChanged().collect { nearBottom ->
            if (nearBottom) loadMore()
        }
    }

    /** 歌词结果点击：按设置决定仅将点击单曲加入当前列表播放，或以歌词结果整列表替换队列。 */
    fun playLyricSong(item: KugouLyricSearchResult) {
        val list = SearchObject.lyricResults.value.map { KugouRepository.toQueueMediaItem(it.song) }
        val index = SearchObject.lyricResults.value.indexOf(item)
        if (index !in list.indices) return
        val target = list[index]
        scope.launch(Dispatchers.IO) {
            if (SettingsLibrary.isSearchClickPlaySingle()) {
                MediaController.playSingleInQueue(target)
            } else {
                MediaController.prepare(target, list, queueTitle = "搜索结果")
            }
        }
    }

    /** 歌曲结果点击：按设置决定仅将点击单曲加入当前列表播放，或以搜索结果整列表替换队列。 */
    fun playSong(song: KugouSearchSong) {
        val index = results.value.indexOf(song)
        val list = queue.value
        if (index !in list.indices) return
        val target = list[index]
        scope.launch(Dispatchers.IO) {
            if (SettingsLibrary.isSearchClickPlaySingle()) {
                MediaController.playSingleInQueue(target)
            } else {
                MediaController.prepare(target, list, queueTitle = "搜索结果")
            }
        }
    }

    val pageGradient = LocalPageGradient.current
    val fallbackPageColor = LocalTitlePageColor.current ?: MaterialTheme.colorScheme.background
    // 默认 DefaultOnDraw + reuseContent = true：结果列表单遍录制直绘上屏，省掉滚动双遍绘制。
    val resultsBackdrop = rememberLayerBackdrop()
    val resultsOverlayHost = remember { TitleOverlayHost() }

    // 单一可迁移搜索栏：在浏览列表内与浮层定位（贴键盘 / 吸顶）之间迁移时保持同一组合节点，
    // 确保焦点、光标与输入法会话零中断、零闪烁。
    val searchFieldSlot = remember {
        movableContentOf {
            val morphFractionProvider = remember { { morph.value } }
            SearchFieldRow(
                fraction = morphFractionProvider,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                field = {
                    AppleSearchField(
                        value = searchFieldValue,
                        placeholder = stringResource(id = R.string.page_search_title),
                        onValueChange = { next ->
                            searchFieldValue = next
                            if (searchText.value != next.text) {
                                searchText.value = next.text
                            }
                        },
                        onSearch = {
                            if (searchText.value.trim().isNotEmpty()) {
                                doSearch()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        fraction = morphFractionProvider,
                        focusRequester = focusRequester,
                        inputEnabled = currentEffectiveVisible &&
                            SearchObject.displayMode.value == SearchDisplayMode.INPUT,
                        onContainerClick = {
                            if (!currentEffectiveVisible) return@AppleSearchField
                            if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) {
                                enterInputMode()
                            } else {
                                runCatching { focusRequester.requestFocus() }
                                keyboardController?.show()
                            }
                        },
                        onFocusChanged = { focused ->
                            sessionRefs.searchFieldFocused = focused
                        },
                        trailingActionVisible = searchText.value.isEmpty(),
                        trailingAction = {
                            AppleSearchFieldIconButton(
                                painter = painterResource(id = R.drawable.ic_song_recognition_mic),
                                contentDescription = stringResource(id = R.string.song_recognition_title),
                                fraction = morphFractionProvider,
                                enabled = currentEffectiveVisible && searchText.value.isEmpty(),
                                onClick = {
                                    if (!currentEffectiveVisible) return@AppleSearchFieldIconButton
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    NavGuard.run {
                                        navController.toUI(UI.SongRecognition)
                                    }
                                }
                            )
                        }
                    )
                },
                cancel = {
                    SearchCancelButton(
                        fraction = morphFractionProvider,
                        hasText = searchText.value.isNotEmpty(),
                        onClick = {
                            if (!currentEffectiveVisible) return@SearchCancelButton
                            when (SearchObject.displayMode.value) {
                                SearchDisplayMode.INPUT -> {
                                    if (searchText.value.isNotEmpty()) {
                                        setSearchKeyword("")
                                        SearchObject.suggestions.value = emptyList()
                                    } else {
                                        exitToBrowse()
                                    }
                                }
                                SearchDisplayMode.RESULTS -> {
                                    if (searchText.value.isNotEmpty()) {
                                        setSearchKeyword("")
                                        SearchObject.suggestions.value = emptyList()
                                        enterInputMode()
                                    } else {
                                        exitToBrowse()
                                    }
                                }
                                SearchDisplayMode.BROWSE -> exitToBrowse()
                            }
                        }
                    )
                }
            )
        }
    }

    val showInputLayer by remember {
        derivedStateOf {
            SearchObject.displayMode.value == SearchDisplayMode.INPUT ||
                inputAlpha.value > 0.005f ||
                inputLayerPrewarmed
        }
    }
    val showResultsLayer by remember {
        derivedStateOf {
            SearchObject.displayMode.value == SearchDisplayMode.RESULTS ||
                resultsAlpha.value > 0.005f ||
                resultsLayerPrewarmed
        }
    }
    val browseAlphaProvider = remember { { browseAlpha.value } }
    val inputAlphaProvider = remember { { inputAlpha.value } }
    val resultsAlphaProvider = remember { { resultsAlpha.value } }
    // 三态共用同一个导航条目。淡入淡出时由外层 navBackdrop 采样实际合成画面。
    val browseBackdropVisible = remember {
        {
            SearchObject.displayMode.value == SearchDisplayMode.BROWSE &&
                browseAlpha.value == 1f && inputAlpha.value <= 0.005f && resultsAlpha.value <= 0.005f
        }
    }
    val barYProvider = remember { { barY.value } }
    val openZoneHandler: (KugouIpZone) -> Unit = { zone ->
        if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
            keyboardController?.hide()
            focusManager.clearFocus()
            NavGuard.run {
                navController.navigate(
                    UI.ipZoneDetailRoute(
                        zoneId = zone.id,
                        ipId = zone.ipId,
                        name = zone.name,
                        cover = zone.iconUrl.orEmpty()
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                sessionRefs.rootCoords = coords
                if (coords.size.height > 0 && coords.size.height != containerHeightPx) {
                    containerHeightPx = coords.size.height
                }
            }
    ) {
        // ---------- Layer 0: 浏览态（独立重组作用域，隔离输入态/键盘状态变化对专区列表的波及） ----------
        CompositionLocalProvider(LocalSonifyActiveContentBackdropVisibility provides browseBackdropVisible) {
            SearchBrowseLayer(
                isBrowseActive = displayMode == SearchDisplayMode.BROWSE,
                fieldInlineInBrowse = fieldInlineInBrowse,
                browseAlphaProvider = browseAlphaProvider,
                browseListState = browseListState,
                fieldHeightPx = fieldHeightPx,
                rootCoordsProvider = { sessionRefs.rootCoords },
                onBrowseFieldTopChanged = { browseFieldTopPx = it },
                onBack = onBack,
                onOpenSettings = openSettings,
                onOpenZone = openZoneHandler,
                onRetryZones = { loadIpZones(force = true) },
                searchFieldSlot = searchFieldSlot
            )
        }

        // ---------- Layer 1: 输入态（独立重组作用域 + 空闲预热常驻停绘 + 热搜虚拟化 + 渐变缓存） ----------
        if (showInputLayer) {
            SearchInputLayer(
                isInputActive = displayMode == SearchDisplayMode.INPUT,
                inputAlphaProvider = inputAlphaProvider,
                barYProvider = barYProvider,
                inputListState = inputListState,
                containerHeightPx = containerHeightPx,
                statusBarsTopDp = statusBarsTopDp,
                navBarsBottomDp = navBarsBottomDp,
                fallbackPageColor = fallbackPageColor,
                imeTargetBottomPxState = imeTargetBottomPxState,
                imeTargetVisibleState = imeTargetVisibleState,
                liveImeClearanceState = liveImeClearanceState,
                computeInputDockY = { containerH, imePx, usePredictedFallback ->
                    computeInputDockY(containerH, imePx, usePredictedFallback)
                },
                computeInputBottomRestY = { containerH ->
                    computeInputBottomRestY(containerH)
                },
                onSubmitKeyword = { word -> doSearch(word) }
            )
        }

        // ---------- Layer 2: 结果态（独立重组作用域 + 空闲预热停绘 + 行级网格虚拟化） ----------
        if (showResultsLayer) {
            SearchResultsLayer(
                isResultsActive = displayMode == SearchDisplayMode.RESULTS,
                resultsAlphaProvider = resultsAlphaProvider,
                resultsListState = resultsListState,
                resultsPinnedTopDp = resultsPinnedTopDp,
                resultsPinnedTopPx = resultsPinnedTopPx,
                fieldHeightPx = fieldHeightPx,
                navBarsBottomDp = navBarsBottomDp,
                pageGradient = pageGradient,
                fallbackPageColor = fallbackPageColor,
                resultsBackdrop = resultsBackdrop,
                resultsOverlayHost = resultsOverlayHost,
                busyState = busy,
                mvPressDeformSuppressed = mvPressDeformSuppressed,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onSelectType = { ensureTypeLoaded(it) },
                onPlaySong = { playSong(it) },
                onPlayLyricSong = { playLyricSong(it) },
                onOpenArtist = { artist ->
                    NavGuard.run {
                        navController.navigate(UI.artistDetailRoute(artist.singerId, artist.name))
                    }
                },
                onOpenAlbum = { album ->
                    NavGuard.run {
                        OnlineAlbumObject.setSelected(album)
                        navController.navigate(UI.onlineAlbumRoute(album.albumId))
                    }
                },
                onOpenPlaylist = { playlist ->
                    val selection = PlaylistSelection(
                        source = PlaylistSelection.Source.Recommend,
                        id = playlist.globalCollectionId ?: playlist.specialId.toString(),
                        sourceGid = playlist.globalCollectionId,
                        name = playlist.name,
                        cover = playlist.cover ?: "",
                        songCount = playlist.songCount
                    )
                    navController.navigate(selection.toRoute())
                },
                onOpenMv = { mv, mvList ->
                    if (sessionRefs.searchFieldFocused) {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                    if (mvLaunchState != null) {
                        mvLaunchState.open(mv, mvList)
                    } else {
                        MvPlayerState.open(mv, mvList)
                    }
                }
            )
        }

        // ---------- Layer 3: 悬浮迁移搜索栏（激活态 / 过渡期脱离列表独立运动） ----------
        if (!fieldInlineInBrowse) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(3f)
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        translationY = barY.value
                    }
            ) {
                searchFieldSlot()
            }
        }

        // ---------- Layer 4: 结果页弹层宿主（位于录制源 LazyColumn 外、悬浮搜索栏上，防自引用并保证玻璃实时采样） ----------
        if (showResultsLayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(4f)
            ) {
                GlasmioBackdropProvider(resultsBackdrop) {
                    TitleOverlayHostSlot(resultsOverlayHost)
                }
            }
        }
    }
}

@Composable
private fun SearchBrowseLayer(
    isBrowseActive: Boolean,
    fieldInlineInBrowse: Boolean,
    browseAlphaProvider: () -> Float,
    browseListState: LazyListState,
    fieldHeightPx: Float,
    rootCoordsProvider: () -> LayoutCoordinates?,
    onBrowseFieldTopChanged: (Float) -> Unit,
    onBack: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    onOpenZone: (KugouIpZone) -> Unit,
    onRetryZones: () -> Unit,
    searchFieldSlot: @Composable () -> Unit
) {
    val zones = SearchObject.ipZones.value
    val zonesLoading = SearchObject.ipZonesLoading.value
    val zonesError = SearchObject.ipZonesError.value
    val zoneColumns = rememberZoneColumns()
    val zoneRows = remember(zones, zoneColumns) { zones.chunked(zoneColumns) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(0f)
            .graphicsLayer {
                alpha = browseAlphaProvider()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithContent {
                if (browseAlphaProvider() > 0.005f) drawContent()
            }
            .then(
                if (!isBrowseActive) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .semantics {
                if (!isBrowseActive) {
                    hideFromAccessibility()
                }
            }
    ) {
        Title(
            title = stringResource(id = R.string.page_search_title),
            onBack = onBack?.takeIf { isBrowseActive }?.let { backAction ->
                {
                    if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
                        backAction()
                    }
                }
            },
            topRightIcon = null,
            onTopRightIcon = null,
            rightBarIcon = {
                if (isBrowseActive) {
                TitleBarIcon(
                    icon = Icons.Filled.MoreVert,
                    onBack = {
                        if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
                            onOpenSettings()
                        }
                    },
                    actionKey = "more",
                    visualKey = Icons.Filled.MoreVert.name,
                )
                }
            },
            extraTopPadding = 37.dp,
            listState = browseListState,
            userScrollEnabled = isBrowseActive && fieldInlineInBrowse
        ) {
            item("SearchField") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp)
                        .height(SearchFieldHeight)
                        .onGloballyPositioned { coords ->
                            val root = rootCoordsProvider()
                            if (root != null && root.isAttached && coords.isAttached) {
                                val y = root.localPositionOf(coords, Offset.Zero).y
                                if (y.isFinite() && y > -fieldHeightPx) {
                                    onBrowseFieldTopChanged(y)
                                }
                            }
                        }
                ) {
                    if (fieldInlineInBrowse) {
                        searchFieldSlot()
                    }
                }
            }

            item("browse_top_spacer") {
                Spacer(Modifier.height(12.dp))
            }
            when {
                zoneRows.isNotEmpty() -> {
                    itemsIndexed(
                        items = zoneRows,
                        key = { _, row -> "zone_row:${row.first().id}" },
                        contentType = { _, _ -> "zone_row" }
                    ) { rowIndex, rowZones ->
                        IpZoneRow(
                            rowZones = rowZones,
                            columns = zoneColumns,
                            bottomSpacing = if (rowIndex < zoneRows.lastIndex) 12.dp else 0.dp,
                            onOpen = onOpenZone
                        )
                    }
                }

                zonesLoading -> {
                    item("browse_zones_loading") {
                        IpZoneLoadingGrid()
                    }
                }

                zonesError != null -> {
                    item("browse_zones_error") {
                        IpZoneErrorState(onRetry = onRetryZones)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInputLayer(
    isInputActive: Boolean,
    inputAlphaProvider: () -> Float,
    barYProvider: () -> Float,
    inputListState: LazyListState,
    containerHeightPx: Int,
    statusBarsTopDp: Dp,
    navBarsBottomDp: Dp,
    fallbackPageColor: Color,
    imeTargetBottomPxState: State<Int>,
    imeTargetVisibleState: State<Boolean>,
    liveImeClearanceState: State<Boolean>,
    computeInputDockY: (containerH: Int, imePx: Int, usePredictedImeFallback: Boolean) -> Float,
    computeInputBottomRestY: (containerH: Int) -> Float,
    onSubmitKeyword: (String) -> Unit
) {
    val density = LocalDensity.current
    val isInputFading by remember(inputAlphaProvider) {
        derivedStateOf { inputAlphaProvider() > 0.005f }
    }
    val keyword = SearchObject.searchText.value.trim()
    val suggestionItems = SearchObject.suggestions.value
    val suggestionKeys = remember(suggestionItems) { lazyItemKeys(suggestionItems) { it } }
    val historyWords = SearchObject.history.value
    val historyKeys = remember(historyWords) { lazyItemKeys(historyWords) { it } }
    val hotWordsAll = SearchObject.hotWords.value
    val hotWords = remember(hotWordsAll) { hotWordsAll.take(HOT_LIST_LIMIT) }
    val hotWordKeys = remember(hotWords) { lazyItemKeys(hotWords) { it } }
    val showEmptyState = shouldShowSearchEmptyState(keyword)

    // 仅读取非 120Hz 的稳定目标态计算静态底部留白（键盘开始弹/收只变 1 次，0 逐帧重组与重测）；
    // 键盘收起/重弹过程中的 120Hz 跟手位移交给下方 LazyColumn 的 graphicsLayer 在 GPU 绘制期完成。
    val targetImePx = imeTargetBottomPxState.value
    val targetImeVisible = imeTargetVisibleState.value
    val useLiveImeForClearance = liveImeClearanceState.value
    val settledClearanceDockY = when {
        !useLiveImeForClearance ->
            computeInputDockY(
                containerHeightPx,
                if (targetImeVisible) targetImePx else 0,
                true
            )
        targetImeVisible ->
            computeInputDockY(containerHeightPx, targetImePx, true)
        else ->
            computeInputBottomRestY(containerHeightPx)
    }
    // 首次安装或切换输入法工具栏导致键盘高度在进场中途变更时，用同步 GPU 补偿偏移吸收 contentPadding.bottom 跳变，
    // 杜绝 reverseLayout 列表向上抽动与首帧闪烁，同时保持 0 额外重测。
    val clearanceRefs = remember("SearchInputLayer_clearanceRefs") { SearchInputClearanceRefs() }
    val clearanceCorrectionY = remember("SearchInputLayer_clearanceCorrY") { Animatable(0f) }
    if (!isInputActive || containerHeightPx <= 0) {
        clearanceRefs.lastDockY = Float.NaN
        clearanceRefs.pendingDeltaPx = 0f
    } else if (useLiveImeForClearance) {
        clearanceRefs.lastDockY = settledClearanceDockY
        clearanceRefs.pendingDeltaPx = 0f
    } else {
        val prevDockY = clearanceRefs.lastDockY
        if (!prevDockY.isNaN() && abs(prevDockY - settledClearanceDockY) > 1f) {
            clearanceRefs.pendingDeltaPx += (prevDockY - settledClearanceDockY)
        }
        clearanceRefs.lastDockY = settledClearanceDockY
    }
    LaunchedEffect(settledClearanceDockY, isInputActive, useLiveImeForClearance) {
        if (!isInputActive || useLiveImeForClearance || containerHeightPx <= 0) {
            clearanceRefs.pendingDeltaPx = 0f
            if (clearanceCorrectionY.value != 0f) {
                clearanceCorrectionY.snapTo(0f)
            }
            return@LaunchedEffect
        }
        val pending = clearanceRefs.pendingDeltaPx
        if (abs(pending) > 0.5f) {
            val startOffset = clearanceCorrectionY.value + pending
            clearanceRefs.pendingDeltaPx = 0f
            clearanceCorrectionY.snapTo(startOffset)
            clearanceCorrectionY.animateTo(0f, SearchBarYSpec)
        }
    }
    val inputBottomClearanceDp = if (containerHeightPx > 0) {
        with(density) { (containerHeightPx - settledClearanceDockY).coerceAtLeast(0f).toDp() + 18.dp }
    } else {
        navBarsBottomDp + SearchFieldHeight + 28.dp
    }
    val inputSlideOffsetPx = with(density) { 18.dp.toPx() }
    val scrimFadePx = with(density) { 26.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 预热休眠态（非输入且 alpha≈0）沉在浏览层下方（-1f）且不挂 pointerInput，零绘制、零拦截。
            .zIndex(if (isInputActive) 2f else if (isInputFading) 1f else -1f)
            .graphicsLayer {
                val a = inputAlphaProvider()
                alpha = a
                // 从上到下落入：进场 0→1 时由 -18dp 向下落至 0
                translationY = -(1f - a) * inputSlideOffsetPx
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithContent {
                if (inputAlphaProvider() > 0.005f) drawContent()
            }
            .then(
                if (!isInputActive && isInputFading) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .semantics {
                if (!isInputActive) {
                    hideFromAccessibility()
                }
            }
    ) {
        // 背景触控吸收层：仅在输入激活态挂载，防止空白区域点击穿透到 Layer 0（设置按钮 / 专区卡片）
        if (isInputActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }

        LazyColumn(
            state = inputListState,
            reverseLayout = true,
            userScrollEnabled = isInputActive,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 仅在 INPUT 态且键盘已落定后收起/重弹期间，用纯 GPU 绘制期位移实时紧贴 barY，0 重组 / 0 重测；
                    // 进场中途若真实键盘高度与预测值不同，用 clearanceCorrectionY 平滑吸收，杜绝向上抽动。
                    translationY = if (
                        SearchObject.displayMode.value == SearchDisplayMode.INPUT &&
                        useLiveImeForClearance &&
                        containerHeightPx > 0
                    ) {
                        barYProvider() - settledClearanceDockY
                    } else if (isInputActive && containerHeightPx > 0) {
                        clearanceCorrectionY.value + clearanceRefs.pendingDeltaPx
                    } else {
                        0f
                    }
                }
                .overScrollVertical(),
            flingBehavior = rememberOverscrollFlingBehavior { inputListState },
            contentPadding = PaddingValues(
                top = statusBarsTopDp + if (LocalSonifyTopTabBarActive.current) 65.dp else 8.dp,
                bottom = inputBottomClearanceDp
            )
        ) {
            if (!showEmptyState) {
                itemsIndexed(
                    suggestionItems,
                    key = { index, _ -> "sg:${suggestionKeys.getOrElse(index) { "oob_$index" }}" },
                    contentType = { _, _ -> "search_suggest" }
                ) { index, word ->
                    if (index < suggestionItems.lastIndex) OnlineListItemDivider()
                    Text(
                        text = word,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isInputActive) {
                                onSubmitKeyword(word)
                            }
                            .padding(horizontal = 22.dp, vertical = 12.dp)
                    )
                }
            } else {
                // reverseLayout = true：声明顺序为「最贴近底部搜索框 → 最靠近屏幕顶部」
                // 视觉从上到下：热搜榜标题 → 热搜榜(10..1) → 最近搜索标题 → 最近搜索(旧..新) → 底部搜索框
                if (historyWords.isEmpty()) {
                    item("recent_empty", contentType = "search_recent_empty") {
                        Text(
                            text = stringResource(id = R.string.search_recent_empty),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 28.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        historyWords,
                        key = { index, _ -> "recent:${historyKeys.getOrElse(index) { "oob_$index" }}" },
                        contentType = { _, _ -> "search_history" }
                    ) { index, word ->
                        if (index < historyWords.lastIndex) OnlineListItemDivider()
                        RecentSearchRow(
                            word = word,
                            onWordClick = {
                                if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) return@RecentSearchRow
                                onSubmitKeyword(word)
                            },
                            onDelete = {
                                if (SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                                    SearchObject.removeHistory(index)
                                }
                            }
                        )
                    }
                }
                item("recent_header", contentType = "search_section_header") {
                    SectionHeaderRow(
                        title = stringResource(id = R.string.search_recent),
                        action = if (historyWords.isNotEmpty()) {
                            {
                                Text(
                                    text = stringResource(id = R.string.search_clear_history),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            enabled = isInputActive
                                        ) { SearchObject.clearHistory() }
                                        .padding(horizontal = 8.dp, vertical = 11.dp)
                                )
                            }
                        } else null
                    )
                }
                if (hotWords.isNotEmpty()) {
                    // 拆散为独立 itemsIndexed：LazyColumn 仅在首帧组合可见行，消除原单 item 一次性构建 10 行的卡顿
                    itemsIndexed(
                        hotWords,
                        key = { index, _ -> "hot:${hotWordKeys.getOrElse(index) { "oob_$index" }}" },
                        contentType = { _, _ -> "search_hot_word" }
                    ) { rankIndex, word ->
                        HotWordRow(
                            rankIndex = rankIndex,
                            word = word,
                            showTopDivider = rankIndex < hotWords.lastIndex,
                            isFirstVisually = rankIndex == hotWords.lastIndex,
                            isLastVisually = rankIndex == 0,
                            enabled = isInputActive,
                            onClick = {
                                if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) return@HotWordRow
                                onSubmitKeyword(word)
                            }
                        )
                    }
                    item("hot_header", contentType = "search_section_header") {
                        SectionHeader(stringResource(id = R.string.search_hot))
                    }
                }
            }
        }

        // 顶部状态栏渐隐护栏：drawWithCache 缓存画刷，避免每帧分配
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBarsTopDp + 16.dp)
                .align(Alignment.TopStart)
                .drawWithCache {
                    val topFadeBrush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to fallbackPageColor,
                            0.65f to fallbackPageColor.copy(alpha = 0.85f),
                            1f to fallbackPageColor.copy(alpha = 0f)
                        )
                    )
                    onDrawBehind {
                        drawRect(brush = topFadeBrush)
                    }
                }
        )

        // 贴键盘搜索栏后方的柔和渐隐衬底：drawWithCache 缓存 26dp 渐隐刷 + 纯色主体，120Hz 位移 0 堆分配
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val bottomFadeBrush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to fallbackPageColor.copy(alpha = 0f),
                            1f to fallbackPageColor.copy(alpha = 0.96f)
                        ),
                        startY = 0f,
                        endY = scrimFadePx
                    )
                    onDrawBehind {
                        val barTop = barYProvider().coerceAtLeast(0f)
                        val topY = (barTop - scrimFadePx).coerceAtLeast(0f)
                        val fadeH = (barTop - topY).coerceAtLeast(0f)
                        if (fadeH > 0f) {
                            translate(top = topY) {
                                drawRect(
                                    brush = bottomFadeBrush,
                                    size = Size(size.width, fadeH)
                                )
                            }
                        }
                        val bodyH = (size.height - barTop).coerceAtLeast(0f)
                        if (bodyH > 0f) {
                            drawRect(
                                color = fallbackPageColor,
                                topLeft = Offset(0f, barTop),
                                size = Size(size.width, bodyH)
                            )
                        }
                    }
                }
        )
    }
}

/**
 * Layer 2: 结果态独立重组作用域（与浏览/输入层彻底隔离）：
 * - 空闲态预热挂载于底槽（zIndex=-1、停绘、不挂 pointerInput），点击搜索首帧零冷构建、零顶栏高度二次回写；
 * - 所有搜索结果/分页/加载态/Tab 切换状态收敛在本作用域内，结果到达时绝不触发 SearchPage 整页及浏览/输入层重组；
 * - 歌曲列表消费后台预构建的 displayResults/songKeys，专辑/歌单按行虚拟化并直传封面 targetSizePx。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun SearchResultsLayer(
    isResultsActive: Boolean,
    resultsAlphaProvider: () -> Float,
    resultsListState: LazyListState,
    resultsPinnedTopDp: Dp,
    resultsPinnedTopPx: Float,
    fieldHeightPx: Float,
    navBarsBottomDp: Dp,
    pageGradient: PageGradient?,
    fallbackPageColor: Color,
    resultsBackdrop: LayerBackdrop,
    resultsOverlayHost: TitleOverlayHost,
    busyState: State<Boolean>,
    mvPressDeformSuppressed: () -> Boolean,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope?,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope?,
    onSelectType: (String) -> Unit,
    onPlaySong: (KugouSearchSong) -> Unit,
    onPlayLyricSong: (KugouLyricSearchResult) -> Unit,
    onOpenArtist: (KugouArtistBrief) -> Unit,
    onOpenAlbum: (KugouNewAlbum) -> Unit,
    onOpenPlaylist: (KugouPlaylistBrief) -> Unit,
    onOpenMv: (KugouMvItem, List<KugouMvItem>) -> Unit
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val isResultsFading by remember(resultsAlphaProvider) {
        derivedStateOf { resultsAlphaProvider() > 0.005f }
    }
    var pinnedHeaderHeightPx by remember("SearchResultsLayer_pinnedHeaderH") {
        mutableIntStateOf((resultsPinnedTopPx + fieldHeightPx + with(density) { 54.dp.toPx() }).roundToInt())
    }
    val resultsScrolled by remember(resultsListState) {
        derivedStateOf {
            resultsListState.firstVisibleItemIndex > 0 ||
                resultsListState.firstVisibleItemScrollOffset > 0
        }
    }
    val hasRecordedBackdrop = remember(resultsBackdrop) { mutableStateOf(false) }
    // 结果列表首帧录制完成且完全显示后，再接管底部玻璃的采样。
    val registeredCleanBackdrop = rememberRegisteredActiveContentBackdrop(resultsBackdrop) {
        SearchObject.displayMode.value == SearchDisplayMode.RESULTS &&
            resultsAlphaProvider() == 1f && hasRecordedBackdrop.value
    }
    val resultsBackdropCaptureEnabled by remember(
        resultsListState,
        resultsAlphaProvider,
        hasRecordedBackdrop,
        resultsOverlayHost,
        registeredCleanBackdrop,
    ) {
        derivedStateOf {
            val hasOverlay = resultsOverlayHost.slots.isNotEmpty()
            val frozenForCallerTransition =
                !hasOverlay &&
                    yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning &&
                    hasRecordedBackdrop.value &&
                    !resultsListState.isScrollInProgress
            !frozenForCallerTransition &&
                resultsAlphaProvider() > 0.005f && (
                    registeredCleanBackdrop || hasOverlay ||
                        resultsListState.firstVisibleItemIndex > 0 ||
                        resultsListState.firstVisibleItemScrollOffset > 0
                    )
        }
    }
    val resultsBackdropMaxCaptureHeight by remember(
        resultsOverlayHost, pinnedHeaderHeightPx, density, registeredCleanBackdrop
    ) {
        derivedStateOf {
            if (registeredCleanBackdrop || resultsOverlayHost.needsFullBackdrop) Dp.Unspecified
            else with(density) { pinnedHeaderHeightPx.toDp() + 48.dp }
        }
    }

    val loadingText = stringResource(id = R.string.online_playlists_loading)
    val emptyText = stringResource(id = R.string.search_no_result)
    val currentStatus = SearchObject.status.value
    val currentType = SearchObject.currentType.value
    val isBusy = busyState.value

    val songItemsAll = SearchObject.results.value
    val cachedDisplayItems = SearchObject.displayResults.value
    val cachedSongKeys = SearchObject.songKeys.value
    val allSongKeys = remember(songItemsAll, cachedSongKeys) {
        if (cachedSongKeys.size == songItemsAll.size) cachedSongKeys
        else lazyItemKeys(songItemsAll) { it.hash }
    }
    val topSong = songItemsAll.firstOrNull()
    val topDisplay = if (topSong != null) {
        cachedDisplayItems.firstOrNull() ?: remember(topSong) { KugouRepository.toDisplayMediaItem(topSong) }
    } else null
    val songItems = remember(songItemsAll) {
        if (songItemsAll.isNotEmpty()) songItemsAll.drop(1) else songItemsAll
    }
    val songDisplayItems = remember(cachedDisplayItems, songItemsAll) {
        if (cachedDisplayItems.size == songItemsAll.size && cachedDisplayItems.isNotEmpty()) {
            cachedDisplayItems.drop(1)
        } else {
            emptyList()
        }
    }
    val resultKeys = remember(allSongKeys, topSong) {
        if (topSong != null) allSongKeys.drop(1) else allSongKeys
    }

    val lyricItems = SearchObject.lyricResults.value
    val lyricKeys = remember(lyricItems) { lazyItemKeys(lyricItems) { it.song.hash } }
    val artistItems = SearchObject.artistResults.value
    val artistKeys = remember(artistItems) { lazyItemKeys(artistItems) { it.singerId } }
    val mvItems = SearchObject.mvResults.value
    val mvKeys = remember(mvItems) { lazyItemKeys(mvItems) { it.mvHash } }
    val albumItems = SearchObject.albumResults.value
    val playlistItems = SearchObject.playlistResults.value

    val gridLayout = remember(screenWidthDp) {
        calculateAdaptiveImageLayout(
            containerWidth = screenWidthDp,
            startPadding = 20.dp,
            endPadding = 20.dp,
            minImageSize = DiscoveryMinImageSize,
            spacing = 15.dp
        )
    }
    val gridColumns = gridLayout.itemCount.coerceAtLeast(2)
    val gridCoverSizePx = with(density) { gridLayout.itemSize.roundToPx() }
    val albumRows = remember(albumItems, gridColumns) { albumItems.chunked(gridColumns) }
    val playlistRows = remember(playlistItems, gridColumns) { playlistItems.chunked(gridColumns) }

    CompositionLocalProvider(
        LocalTitlePageGlasmioBackdrop provides resultsBackdrop,
        LocalTitleOverlayHost provides resultsOverlayHost,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 预热休眠态（非结果且 alpha≈0）沉在浏览层下方（-1f）且不挂 pointerInput，零绘制、零拦截。
            .zIndex(if (isResultsActive) 2f else if (isResultsFading) 1f else -1f)
            .graphicsLayer { alpha = resultsAlphaProvider() }
            .drawWithContent {
                if (resultsAlphaProvider() > 0.005f) drawContent()
            }
            .then(
                if (!isResultsActive && isResultsFading) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .semantics {
                if (!isResultsActive) {
                    hideFromAccessibility()
                }
            }
    ) {
        // 背景触控吸收层：仅在结果激活态挂载，防止空白区域及吸顶头留白穿透到 Layer 0
        if (isResultsActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }

        LazyColumn(
            state = resultsListState,
            userScrollEnabled = isResultsActive,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    if (resultsBackdropCaptureEnabled) {
                        hasRecordedBackdrop.value = true
                    }
                }
                .conditionalLayerBackdrop(
                    backdrop = resultsBackdrop,
                    captureEnabled = resultsBackdropCaptureEnabled,
                    maxCaptureHeight = resultsBackdropMaxCaptureHeight,
                    reuseContent = true,
                )
                .trackBackdropPosition(resultsBackdrop)
                .drawBehind {
                    val active = pageGradient?.current()
                    if (active != null) {
                        drawRect(brush = active.brush)
                    } else {
                        drawRect(color = fallbackPageColor)
                    }
                }
                .overScrollVertical()
                .observeBottomChromePageScroll(resultsListState),
            flingBehavior = rememberOverscrollFlingBehavior { resultsListState },
            contentPadding = PaddingValues(
                // pinnedHeader 尾部包含 SearchPillGap 用于滚动磨砂顶栏底边留白；
                // 列表顶部起点扣回该 SearchPillGap 对齐筛选胶囊底边，再由各结果 Tab 首项统一提供 SearchPillGap，
                // 使「搜索框→筛选标签」与「筛选标签→搜索结果」间距严格一致（均为 SearchPillGap）。
                top = (with(density) { pinnedHeaderHeightPx.toDp() } - SearchPillGap).coerceAtLeast(0.dp),
                bottom = navBarsBottomDp + 134.dp
            )
        ) {
            item("Status", contentType = "search_status") {
                OnlineStatusItem(
                    status = currentStatus,
                    loadingText = loadingText,
                    emptyText = emptyText
                )
            }

            when (currentType) {
                SearchObject.TYPE_ARTIST -> {
                    if (artistItems.isNotEmpty()) {
                        item("artist_top_spacer", contentType = "search_spacer") {
                            Spacer(Modifier.height(SearchPillGap))
                        }
                    }
                    itemsIndexed(
                        artistItems,
                        key = { index, _ -> "ar:${artistKeys.getOrElse(index) { "oob_$index" }}" },
                        contentType = { _, _ -> "search_artist" }
                    ) { index, artist ->
                        ArtistResultCard(
                            artist = artist,
                            isFirst = index == 0,
                            isLast = index == artistItems.lastIndex,
                            suppressPressDeform = mvPressDeformSuppressed,
                            onClick = {
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) {
                                    return@ArtistResultCard
                                }
                                onOpenArtist(artist)
                            }
                        )
                        if (index < artistItems.lastIndex) {
                            Spacer(Modifier.height(3.5.dp))
                        }
                    }
                }

                SearchObject.TYPE_ALBUM -> {
                    if (albumRows.isNotEmpty()) {
                        item("album_top_spacer", contentType = "search_spacer") {
                            Spacer(Modifier.height(SearchPillGap))
                        }
                    }
                    itemsIndexed(
                        albumRows,
                        key = { rowIndex, row -> "al_row:${row.first().albumId}_$rowIndex" },
                        contentType = { _, _ -> "search_album_row" }
                    ) { rowIndex, rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = if (rowIndex == albumRows.lastIndex) 0.dp else 20.dp
                                ),
                            horizontalArrangement = Arrangement.spacedBy(15.dp)
                        ) {
                            rowItems.forEach { album ->
                                LaunchedEffect(album.albumId, album.coverUrl) {
                                    preloadAlbumBackdropColor(context, album.albumId, album.coverUrl)
                                }
                                val sharedKey = "album/online/${album.albumId}"
                                SearchMediaGridCard(
                                    coverUrl = album.coverUrl,
                                    title = album.name,
                                    subtitle = album.singerName,
                                    sharedCoverKey = sharedKey,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    targetSizePx = gridCoverSizePx,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@SearchMediaGridCard
                                        SharedCoverStyle.lastSourceCorner = 7.dp
                                        OnlineAlbumObject.setSharedCoverKey(album.albumId, sharedKey)
                                        onOpenAlbum(album)
                                    }
                                )
                            }
                            repeat(gridColumns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                SearchObject.TYPE_SPECIAL -> {
                    if (playlistRows.isNotEmpty()) {
                        item("playlist_top_spacer", contentType = "search_spacer") {
                            Spacer(Modifier.height(SearchPillGap))
                        }
                    }
                    itemsIndexed(
                        playlistRows,
                        key = { rowIndex, row ->
                            val first = row.first()
                            "pl_row:${first.globalCollectionId ?: first.specialId}_$rowIndex"
                        },
                        contentType = { _, _ -> "search_playlist_row" }
                    ) { rowIndex, rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = if (rowIndex == playlistRows.lastIndex) 0.dp else 20.dp
                                ),
                            horizontalArrangement = Arrangement.spacedBy(15.dp)
                        ) {
                            rowItems.forEach { playlist ->
                                val playlistId = playlist.globalCollectionId ?: playlist.specialId.toString()
                                LaunchedEffect(playlistId, playlist.cover) {
                                    preloadPlaylistBackdropColor(
                                        context = context,
                                        source = PlaylistSelection.Source.Recommend.name,
                                        playlistId = playlistId,
                                        coverUrl = playlist.cover
                                    )
                                }
                                SearchMediaGridCard(
                                    coverUrl = playlist.cover,
                                    title = playlist.name,
                                    subtitle = if (playlist.songCount > 0) "${playlist.songCount} 首" else "",
                                    sharedCoverKey = "playlist/Recommend/$playlistId",
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    targetSizePx = gridCoverSizePx,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@SearchMediaGridCard
                                        SharedCoverStyle.lastSourceCorner = 7.dp
                                        onOpenPlaylist(playlist)
                                    }
                                )
                            }
                            repeat(gridColumns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                SearchObject.TYPE_LYRIC -> itemsIndexed(
                    lyricItems,
                    key = { index, _ -> "ly:${lyricKeys.getOrElse(index) { "oob_$index" }}" },
                    contentType = { _, _ -> "search_lyric" }
                ) { index, item ->
                    LyricResultRow(
                        item = item,
                        topPadding = if (index == 0) SearchPillGap else 10.dp
                    ) {
                        if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@LyricResultRow
                        onPlayLyricSong(item)
                    }
                    if (index < lyricItems.size - 1) {
                        OnlineListItemDivider()
                    }
                }

                SearchObject.TYPE_MV -> {
                    if (mvItems.isNotEmpty()) {
                        item("mv_top_spacer", contentType = "search_spacer") {
                            Spacer(Modifier.height(SearchPillGap))
                        }
                    }
                    itemsIndexed(
                        mvItems,
                        key = { index, _ -> "mv:${mvKeys.getOrElse(index) { "oob_$index" }}" },
                        contentType = { _, _ -> "search_mv" }
                    ) { index, mv ->
                        MvResultCard(
                            item = mv,
                            isFirst = index == 0,
                            isLast = index == mvItems.lastIndex,
                            suppressPressDeform = mvPressDeformSuppressed,
                            onClick = {
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@MvResultCard
                                onOpenMv(mv, mvItems)
                            }
                        )
                        if (index < mvItems.lastIndex) {
                            Spacer(Modifier.height(3.5.dp))
                        }
                    }
                }

                // 显式写 TYPE_SONG 而不是靠 else 兜底：否则将来新增结果类型会
                // 静默继承「最佳结果」卡与歌曲列表
                SearchObject.TYPE_SONG -> {
                    if (topSong != null && topDisplay != null && currentStatus == "ok") {
                        item("top_result", contentType = "search_top_result") {
                            TopResultCard(song = topSong, displayItem = topDisplay) {
                                if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) {
                                    onPlaySong(topSong)
                                }
                            }
                        }
                    } else if (songItems.isNotEmpty()) {
                        // MusicList 64dp 行高内 52dp 封面自带 6dp 上留白，补 2dp 与标签间隙对齐 8dp
                        item("songs_top_spacer", contentType = "search_spacer") {
                            Spacer(Modifier.height((SearchPillGap - 6.dp).coerceAtLeast(0.dp)))
                        }
                    }
                    itemsIndexed(
                        songItems,
                        key = { index, _ -> resultKeys.getOrElse(index) { "oob_$index" } },
                        contentType = { _, _ -> "search_song" }
                    ) { index, song ->
                        val display = songDisplayItems.getOrElse(index) {
                            remember(song) { KugouRepository.toDisplayMediaItem(song) }
                        }
                        MusicList(display) {
                            if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) {
                                onPlaySong(song)
                            }
                        }
                        if (index < songItems.size - 1) {
                            OnlineListItemDivider()
                        }
                    }
                }

                else -> {}
            }

            // 滚动分页：距底自动加载，加载中在尾部显示小指示器（歌手 Tab 无分页不显示）
            val paginatedListNotEmpty = when (currentType) {
                SearchObject.TYPE_SONG -> songItems.isNotEmpty()
                SearchObject.TYPE_ALBUM -> albumItems.isNotEmpty()
                SearchObject.TYPE_SPECIAL -> playlistItems.isNotEmpty()
                SearchObject.TYPE_LYRIC -> lyricItems.isNotEmpty()
                SearchObject.TYPE_MV -> mvItems.isNotEmpty()
                else -> false
            }
            if (isBusy && paginatedListNotEmpty) {
                item("load_more_footer", contentType = "search_load_more") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MochiActivityIndicator(size = 20.dp)
                    }
                }
            }
        }

        // 顶部吸顶头：为悬浮搜索框留出精确槽位，下方紧接 6 个分类胶囊并跟随 Sonify 顶栏模糊材质
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .onSizeChanged { if (it.height > 0 && it.height != pinnedHeaderHeightPx) pinnedHeaderHeightPx = it.height }
        ) {
            AnimatedVisibility(
                visible = resultsScrolled,
                modifier = Modifier.matchParentSize(),
                enter = fadeIn(animationSpec = tween(120)),
                exit = fadeOut(animationSpec = tween(120))
            ) {
                ResultsHeaderBackdrop(
                    resultsBackdrop = resultsBackdrop,
                    pageGradient = pageGradient,
                    fallbackPageColor = fallbackPageColor
                )
            }

            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(resultsPinnedTopDp + SearchFieldHeight))
                SearchTypePillBar(
                    selectedType = currentType,
                    interactionEnabled = { SearchObject.displayMode.value == SearchDisplayMode.RESULTS },
                    onSelectType = onSelectType
                )
                Spacer(Modifier.height(SearchPillGap))
            }

            if (!SettingsLibrary.BarBlurEffect) {
                AnimatedVisibility(
                    visible = resultsScrolled,
                    modifier = Modifier.align(Alignment.BottomStart),
                    enter = fadeIn(animationSpec = tween(120)),
                    exit = fadeOut(animationSpec = tween(120))
                ) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background((Color.Black withNight Color.White).copy(alpha = 0.12f))
                    )
                }
            }
        }
    }
    }
}

/** 热搜榜单行：1–3 名序号用主题色，直接作为 LazyColumn 独立项以支持可视区虚拟化。 */
@Composable
private fun HotWordRow(
    rankIndex: Int,
    word: String,
    showTopDivider: Boolean,
    isFirstVisually: Boolean,
    isLastVisually: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = if (isFirstVisually) 2.dp else 0.dp,
                bottom = if (isLastVisually) 2.dp else 0.dp
            )
    ) {
        if (showTopDivider) {
            OnlineListItemDivider(startPadding = 30.dp)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${rankIndex + 1}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (rankIndex < 3) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.width(26.dp)
            )
            Text(
                text = word,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ResultsHeaderBackdrop(
    resultsBackdrop: LayerBackdrop,
    pageGradient: PageGradient?,
    fallbackPageColor: Color
) {
    val pageSurfaceColor = pageGradient?.averageColor(fallbackPageColor) ?: fallbackPageColor
    Spacer(
        modifier = Modifier
            .then(
                if (SettingsLibrary.BarBlurEffect) {
                    titleBarProgressiveBlur(
                        backdrop = resultsBackdrop,
                        tintColor = pageSurfaceColor,
                        tintMaxAlpha = 0.92f,
                        tintFadeStartFraction = 0.35f,
                        tintCurveExponent = 1.15f,
                    )
                } else {
                    val rectShape = remember { { RectangleShape } }
                    val frostedScale = frostedBlurScale
                    val frostedEffects: BackdropEffectScope.() -> Unit = remember(frostedScale) {
                        {
                            val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale
                            if (radiusPx > 0.01f) blur(radiusPx)
                        }
                    }
                    val frostedSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
                        remember(pageSurfaceColor) {
                            { drawRect(pageSurfaceColor.copy(alpha = 0.82f)) }
                        }
                    Modifier.drawPlainBackdrop(
                        backdrop = resultsBackdrop,
                        shape = rectShape,
                        effects = frostedEffects,
                        onDrawSurface = frostedSurface,
                    )
                }
            )
            .fillMaxSize()
    )
}

private const val PAGE_SIZE = 20

/** 热搜榜展示条数。接口无分页参数，重请求返回同一批，故不做「换一批」。 */
private const val HOT_LIST_LIMIT = 10

/**
 * 分区标题行（浏览分类 / 热搜榜 / 最近搜索 / 歌曲）。
 *
 * 固定 44dp 行高、标题垂直居中：浏览态与最近搜索态共用同一行高，标题基线才不会
 * 因为右侧有没有动作按钮而上下漂移（此前最近搜索带「清除」按钮，整行被撑高，
 * 导致「浏览分类」看起来比「最近搜索」偏上）。
 *
 * [action] 为右侧动作按钮（如「清除」），热区自身撑满 44dp，不会因行高收敛而变小。
 */
@Composable
private fun SectionHeaderRow(title: String, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(start = 22.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
    }
}

/** 无动作按钮的分区标题（热搜榜 / 歌曲）。 */
@Composable
internal fun SectionHeader(title: String) = SectionHeaderRow(title)

private val ZONE_FALLBACK_PALETTES = listOf(
    Color(0xFF607876),
    Color(0xFFAE6825),
    Color(0xFF9E5BA7),
    Color(0xFF667387),
    Color(0xFFCC1A10),
    Color(0xFF1D800E),
    Color(0xFF7B73A4),
    Color(0xFF9C6949)
)

internal val ZoneCardCornerRadius = 18.dp
private object ZoneCardShapes {
    val shape: androidx.compose.ui.graphics.Shape by lazy(LazyThreadSafetyMode.NONE) {
        ContinuousRoundedRectangle(ZoneCardCornerRadius)
    }
}
internal val ZoneCardShape: androidx.compose.ui.graphics.Shape
    get() = ZoneCardShapes.shape

private fun zoneFallbackColor(zoneId: Long): Color {
    val index = ((zoneId % ZONE_FALLBACK_PALETTES.size) + ZONE_FALLBACK_PALETTES.size) % ZONE_FALLBACK_PALETTES.size
    return ZONE_FALLBACK_PALETTES[index.toInt()]
}

@Composable
private fun rememberZoneColumns(): Int {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp >= 840 -> 4
        widthDp >= 600 -> 3
        else -> 2
    }
}

/**
 * 浏览态编辑精选专区单行（供 `LazyColumn` 虚拟化按行复用，避免一次组合全部 48 张卡片）：
 * 左右 18.dp 边距与顶部搜索框对齐，采用 G2 平滑圆角、左色渐变与左下角小字标题。
 */
@Composable
private fun IpZoneRow(
    rowZones: List<KugouIpZone>,
    columns: Int,
    bottomSpacing: androidx.compose.ui.unit.Dp,
    onOpen: (KugouIpZone) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, bottom = bottomSpacing),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rowZones.forEach { zone ->
            IpZoneCard(
                zone = zone,
                modifier = Modifier.weight(1f),
                onClick = { onOpen(zone) }
            )
        }
        repeat(columns - rowZones.size) {
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * 专区卡片共享画面组件：左色渐变 + 右侧裁掉原图底部白字水印的配图 + 左下角小字标题。
 * 搜索页网格与 Mochi 容器变形转场预览层共用同一套绘制。
 */
@Composable
internal fun IpZoneCardArtwork(
    name: String,
    iconUrl: String?,
    tintColor: Color,
    modifier: Modifier = Modifier,
    enableCrossfade: Boolean = true
) {
    val context = LocalContext.current
    val displayName = remember(name) {
        name.replace("专区", "").trim().ifEmpty { name }
    }
    Box(
        modifier = modifier.background(tintColor)
    ) {
        if (!iconUrl.isNullOrBlank()) {
            // 右置 84% 宽 + 顶部对齐裁切（1.68f 比例，只露原图顶部 190px < 203px），
            // 彻底裁掉酷狗原图底部白字，同时让主体自然落在右侧，与左侧纯色渐变融合
            AsyncImage(
                model = remember(iconUrl, enableCrossfade) {
                    ImageRequest.Builder(context)
                        .data(iconUrl)
                        .memoryCacheKey("ip-zone-icon:$iconUrl")
                        .placeholderMemoryCacheKey("ip-zone-icon:$iconUrl")
                        .crossfade(enableCrossfade)
                        .allowHardware(true)
                        .precision(Precision.INEXACT)
                        .size(360, 220)
                        .build()
                },
                contentDescription = name,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
            )
        }
        val leftGradient = remember(tintColor) {
            Brush.horizontalGradient(
                0.00f to tintColor,
                0.32f to tintColor,
                0.48f to tintColor.copy(alpha = 0.82f),
                0.66f to tintColor.copy(alpha = 0.34f),
                0.84f to Color.Transparent,
                1.00f to Color.Transparent
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(leftGradient)
        )
        Text(
            text = displayName,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 13.dp, bottom = 10.dp, end = 12.dp)
        )
    }
}

@Composable
private fun IpZoneCard(
    zone: KugouIpZone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fallback = remember(zone.id) { zoneFallbackColor(zone.id) }
    val tintColor = rememberZoneCardTintColor(
        zoneId = zone.id,
        iconUrl = zone.iconUrl,
        fallback = fallback
    )
    val callerKey = "zone/${zone.id}"
    val caller = rememberNavigationCaller(
        cornerRadius = ZoneCardCornerRadius,
        backgroundColor = tintColor,
        key = callerKey,
    )
    val callerLauncher = LocalNavigationCallerLauncher.current

    Box(
        modifier = modifier
            .aspectRatio(2.0f)
            .mochiPressDeform(suppress = { caller.isBusy })
            .navigationCaller(caller)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (callerLauncher != null) {
                        callerLauncher.openFromCaller(caller, callerKey) { onClick() }
                    } else {
                        onClick()
                    }
                }
            )
    ) {
        IpZoneCardArtwork(
            name = zone.name,
            iconUrl = zone.iconUrl,
            tintColor = tintColor,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun IpZoneLoadingGrid() {
    val columns = rememberZoneColumns()
    val placeholderColor = (Color.LightGray withNight Color.DarkGray).copy(alpha = 0.22f)
    val rowCount = 4
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(rowCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(columns) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(2.0f)
                            .clip(ZoneCardShape)
                            .background(placeholderColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun IpZoneErrorState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.search_zone_load_failed),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(id = R.string.search_zone_retry),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/** 最近搜索的一行：时钟图标 + 词条 + 单条删除。 */
@Composable
private fun RecentSearchRow(
    word: String,
    onWordClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            modifier = Modifier.size(16.dp).alpha(0.45f)
        )
        Text(
            text = word,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onWordClick() }
                .padding(start = 12.dp, top = 14.dp, bottom = 14.dp)
        )
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDelete() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_search_clear),
                contentDescription = stringResource(id = R.string.search_clear_history),
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            )
        }
    }
}

/**
 * 结果页「最佳结果」大卡。列表里已 drop 掉首曲，故卡片不会与列表重复。
 */
@Composable
private fun TopResultCard(
    song: KugouSearchSong,
    displayItem: YosMediaItem? = null,
    onClick: () -> Unit
) {
    val display = displayItem ?: remember(song) { KugouRepository.toDisplayMediaItem(song) }
    val density = LocalDensity.current
    val coverSizePx = remember(density) { with(density) { 72.dp.roundToPx() } }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = SearchPillGap, bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShadowImageWithCache(
            dataLambda = { display.thumb },
            contentDescription = song.name,
            modifier = Modifier.size(72.dp),
            cornerRadius = 8.dp,
            shadowAlpha = 0f,
            // 72dp = 234 物理像素。LOW 只解码 128px（≈1.8× 放大，边界可见发虚），
            // HIGH + targetSizePx 首帧即按 72dp 实测像素请求，跳过 onSizeChanged 二次重请求。
            imageQuality = ImageQuality.HIGH,
            matchDisplaySize = true,
            targetSizePx = coverSizePx
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            val secondaryColor = rememberBackdropSecondaryTextStyle(
                defaultColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            ).color
            Text(
                text = stringResource(id = R.string.search_top_result),
                fontSize = 11.5.sp,
                // 标签降一档：让下方 18sp Bold 的歌名成为唯一视觉重心
                fontWeight = FontWeight.Medium,
                color = secondaryColor
            )
            Text(
                text = song.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp)
                    .copySongName(song.name, SongNameField.Title, onClick, sourceKey = display.mediaId),
            )
            Text(
                text = song.author,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp)
                    .copySongName(song.author, SongNameField.Artist, onClick, sourceKey = display.mediaId),
            )
        }
        SongAddToPlaylistButton(music = display, onPlay = onClick)
    }
}

/**
 * 搜索结果封面网格的自适应容器（手机 2 列，平板/宽屏按 [DiscoveryMinImageSize] 自动扩展多列）。
 *
 * 与主页资料库 [LibraryCollectionGridRow] 严格对齐：`startPadding = 20.dp, endPadding = 20.dp,
 * spacing = 15.dp`，行间底部间距 `20.dp`。
 */
@Composable
internal fun <T> SearchAdaptiveGrid(
    items: List<T>,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = calculateAdaptiveImageLayout(
            containerWidth = maxWidth,
            startPadding = 20.dp,
            endPadding = 20.dp,
            minImageSize = DiscoveryMinImageSize,
            spacing = 15.dp
        ).itemCount.coerceAtLeast(2)
        val rows = remember(items, columns) { items.chunked(columns) }

        Column(Modifier.padding(horizontal = 20.dp)) {
            rows.forEachIndexed { rowIndex, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (rowIndex == rows.lastIndex) 0.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    rowItems.forEach { item ->
                        itemContent(item, Modifier.weight(1f))
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** 专辑/歌单自适应网格共用的正方形封面卡片（文字字号、行高与间距对齐主页资料库 LibraryGridCard）。 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun SearchMediaGridCard(
    coverUrl: String?,
    title: String,
    subtitle: String,
    sharedCoverKey: String,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope?,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    targetSizePx: Int = 0
) {
    val caller = rememberNavigationCaller(
        cornerRadius = 7.dp,
        key = sharedCoverKey,
    )
    val callerLauncher = LocalNavigationCallerLauncher.current
    Column(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (callerLauncher != null) {
                        callerLauncher.openFromCaller(caller, sharedCoverKey) { onClick() }
                    } else {
                        onClick()
                    }
                }
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .navigationCaller(caller)
        ) {
            ShadowImageWithCache(
                dataLambda = { coverUrl },
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 7.dp,
                shadowAlpha = 0f,
                // 两列及多列网格的封面在手机/平板端实际像素约 400-550px。LOW 只解码 128px，
                // 等于把图硬放大 4 倍以上——这是"搜索里专辑/歌单封面特别糊"的根因。
                // HIGH 解码 400px 正好等于源图分辨率（URL 档位本就是 400），且不增加流量。
                imageQuality = ImageQuality.HIGH,
                matchDisplaySize = true,
                targetSizePx = targetSizePx
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = title,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alpha(0.9f)
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.6f).color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 专辑结果自适应网格（手机 2 列，平板/宽屏自动多列）。 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun AlbumGrid(
    albums: List<KugouNewAlbum>,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope?,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope?,
    onAlbumClick: (KugouNewAlbum) -> Unit
) {
    val context = LocalContext.current
    val preloadScope = rememberCoroutineScope()
    SearchAdaptiveGrid(albums) { album, itemModifier ->
        LaunchedEffect(album.albumId, album.coverUrl) {
            preloadAlbumBackdropColor(context, album.albumId, album.coverUrl)
        }
        val sharedKey = "album/online/${album.albumId}"
        SearchMediaGridCard(
            coverUrl = album.coverUrl,
            title = album.name,
            subtitle = album.singerName,
            sharedCoverKey = sharedKey,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            modifier = itemModifier,
            onClick = {
                SharedCoverStyle.lastSourceCorner = 7.dp
                OnlineAlbumObject.setSharedCoverKey(album.albumId, sharedKey)
                onAlbumClick(album)
            }
        )
    }
}

/** 歌单结果自适应网格（手机 2 列，平板/宽屏自动多列）。 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun PlaylistGrid(
    playlists: List<KugouPlaylistBrief>,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope?,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope?,
    onPlaylistClick: (KugouPlaylistBrief) -> Unit
) {
    val context = LocalContext.current
    val preloadScope = rememberCoroutineScope()
    SearchAdaptiveGrid(playlists) { playlist, itemModifier ->
        val playlistId = playlist.globalCollectionId
            ?: playlist.specialId.toString()
        LaunchedEffect(playlistId, playlist.cover) {
            preloadPlaylistBackdropColor(
                context = context,
                source = PlaylistSelection.Source.Recommend.name,
                playlistId = playlistId,
                coverUrl = playlist.cover
            )
        }
        SearchMediaGridCard(
            coverUrl = playlist.cover,
            title = playlist.name,
            subtitle = if (playlist.songCount > 0) "${playlist.songCount} 首" else "",
            sharedCoverKey = "playlist/Recommend/$playlistId",
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            modifier = itemModifier,
            onClick = {
                SharedCoverStyle.lastSourceCorner = 7.dp
                onPlaylistClick(playlist)
            }
        )
    }
}

/** 歌词结果行：副标题展示命中片段。 */
@Composable
private fun LyricResultRow(
    item: KugouLyricSearchResult,
    topPadding: Dp = 10.dp,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShadowImageWithCache(
            dataLambda = { item.song.artworkUrl },
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            cornerRadius = 4.dp,
            shadowAlpha = 0f,
            // 48dp = 156 物理像素，LOW 的 128px 只放 1.22 倍，肉眼无差别；
            // 这里刻意保持 LOW（列表行数量多，提到 400px 只是白占内存）。
            // 网格卡片那种 4 倍放大才必须改。
            imageQuality = ImageQuality.LOW
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = item.song.name,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    item.song.author,
                    item.lyricFragment?.take(30)
                ).joinToString(" · "),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.5f).color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}

/** 歌手结果行：48dp 圆形头像 + 歌手名（头像缺失走人形占位图）。
 * 圆形裁切照抄 OnlineArtists.OnlineArtistItem 的已验证画法——勿用 ShadowImageWithCache
 * 加 cornerRadius=半边长 凑圆：YosRoundedCornerShape 满圆角几何退化（同 31/62 胶囊坑），
 * 且其内置 12px 灰描边在小圆上比例过大。
 * 头像兜底：内置 Rust /search/artist 实测只回 singerid/singername 无头像字段，
 * 行内经 [ArtistPresentationCache.loadDetail]（空 accountId，不污染真实账号关注态）
 * 补拉 /artist/detail 头像，顺带预热详情页缓存。 */
@Composable
internal fun ArtistResultRow(
    artist: KugouArtistBrief,
    topPadding: Dp = 10.dp,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val avatarUrl = remember(artist.singerId) { mutableStateOf(artist.avatarUrl) }
    LaunchedEffect(artist.singerId) {
        if (avatarUrl.value.isNullOrBlank()) {
            runCatching {
                ArtistPresentationCache.loadDetail(artist.singerId, artist.name, "")
            }.onSuccess { detail ->
                if (avatarUrl.value.isNullOrBlank() && !detail.avatarUrl.isNullOrBlank()) {
                    avatarUrl.value = detail.avatarUrl
                }
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = 22.dp, end = 22.dp, top = topPadding, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
            val imgContext = LocalContext.current
        AsyncImage(
            model = remember(avatarUrl.value) {
        ImageRequest.Builder(imgContext)
                        .data(avatarUrl.value)
                        .crossfade(true)
                        .error(R.drawable.songcredits_monogram_person)
                        .placeholder(R.drawable.songcredits_monogram_person)
                        .fallback(R.drawable.songcredits_monogram_person)
                        .allowHardware(true)
                        .precision(Precision.INEXACT)
                        .size(128)
                        .build()
        },
            contentDescription = artist.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    clip = true
                    shape = CircleShape
                }
                .drawWithCache {
                                        val outline = CircleShape.createOutline(
                        Size(size.width, size.height),
                        LayoutDirection.Ltr,
                        density
                    )
                    onDrawWithContent {
                        drawContent()
                        drawOutline(
                            outline = outline,
                            color = Color.DarkGray.copy(alpha = 0.08f),
                            style = Stroke(width = 6f)
                        )
                        drawOutline(
                            outline = outline,
                            color = Color.DarkGray.copy(alpha = 0.4f),
                            style = Stroke(width = 6f),
                            blendMode = BlendMode.Overlay
                        )
                    }
                }
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = artist.name,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 搜索框与筛选胶囊之间、以及筛选胶囊与下方搜索结果之间的统一垂直间隙。 */
private val SearchPillGap = 8.dp

/**
 * Apple Music 风格横向滚动分类条：
 * - 单颗 G2 连续圆角矩形指示器在标签间平滑平移并同步跟随目标标签宽度形变，全程 120Hz 随时可打断转向；
 * - 双层文字 + 沿胶囊实时路径裁剪（`clipPath`）：被胶囊覆盖到的笔画实时显现反色，未覆盖部分保持原色；
 * - 切 Tab 时自动居中滚动入视口，两端带 MOCHI iOS 越界弹性回弹。
 */
@Composable
private fun SearchTypePillBar(
    selectedType: String,
    interactionEnabled: () -> Boolean = { true },
    onSelectType: (String) -> Unit
) {
    val tabs = remember {
        listOf(
            SearchObject.TYPE_SONG to R.string.search_type_song,
            SearchObject.TYPE_ARTIST to R.string.search_type_artist,
            SearchObject.TYPE_ALBUM to R.string.search_type_album,
            SearchObject.TYPE_SPECIAL to R.string.search_type_special,
            SearchObject.TYPE_LYRIC to R.string.search_type_lyric,
            SearchObject.TYPE_MV to R.string.search_type_mv
        )
    }
    val selectedIndex = remember(selectedType) {
        tabs.indexOfFirst { it.first == selectedType }.coerceAtLeast(0)
    }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val sidePaddingPx = with(density) { 18.dp.toPx() }
    val pillColor = MaterialTheme.colorScheme.primary
    val coveredTextColor = MaterialTheme.colorScheme.onPrimary
    val uncoveredTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    // 与上方 AppleSearchField 完全一致的 G2 平滑连续胶囊（ContinuousCapsule）
    val indicatorShape = remember { ContinuousCapsule() }
    val clipPath = remember { Path() }

    // 记录每个标签在 Row 内的精确 (leftPx, widthPx)；标签统一使用 Medium 字重避免切换时宽度抖动
    val tabBounds = remember { arrayOfNulls<Pair<Float, Float>>(tabs.size) }
    var firstBoundsReady by remember { mutableStateOf(false) }
    var viewportWidthPx by remember { mutableStateOf(0) }

    val indicatorLeft = remember { Animatable(0f) }
    val indicatorWidth = remember { Animatable(0f) }
    var hasInitializedIndicator by remember { mutableStateOf(false) }
    val latestOnSelect by rememberUpdatedState(onSelectType)
    val latestInteractionEnabled by rememberUpdatedState(interactionEnabled)

    LaunchedEffect(selectedIndex, firstBoundsReady) {
        val target = tabBounds.getOrNull(selectedIndex) ?: return@LaunchedEffect
        val (targetLeft, targetWidth) = target
        if (targetWidth <= 0f) return@LaunchedEffect

        if (!hasInitializedIndicator) {
            indicatorLeft.snapTo(targetLeft)
            indicatorWidth.snapTo(targetWidth)
            hasInitializedIndicator = true
        } else {
            // 像素级 visibilityThreshold=0.5f：避免 0..1 阈值在像素空间留下 1~2 秒亚像素长尾
            val glideSpec = spring(
                dampingRatio = 0.88f,
                stiffness = MochiMotions.stiffnessFor(0.34f),
                visibilityThreshold = 0.5f
            )
            coroutineScope {
                launch { indicatorLeft.animateTo(targetLeft, glideSpec) }
                launch { indicatorWidth.animateTo(targetWidth, glideSpec) }
                if (viewportWidthPx > 0 && scrollState.maxValue > 0) {
                    val itemStart = sidePaddingPx + targetLeft
                    val itemEnd = itemStart + targetWidth
                    val visibleStart = scrollState.value + sidePaddingPx
                    val visibleEnd = scrollState.value + viewportWidthPx - sidePaddingPx
                    // 仅当目标标签靠近/超出可视区边缘时才自动居中滚屏，避免多余触发 scrollInProgress
                    val needsScroll = itemStart < visibleStart || itemEnd > visibleEnd
                    if (needsScroll) {
                        val centerInScroll = itemStart + targetWidth * 0.5f
                        val desiredScroll = (centerInScroll - viewportWidthPx * 0.5f)
                            .toInt()
                            .coerceIn(0, scrollState.maxValue)
                        if (kotlin.math.abs(desiredScroll - scrollState.value) > 2) {
                            launch {
                                scrollState.animateScrollTo(
                                    value = desiredScroll,
                                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { viewportWidthPx = it.width }
            .mochiHorizontalOverscroll()
            .horizontalScroll(state = scrollState, overscrollEffect = null)
            .padding(start = 18.dp, end = 18.dp, top = SearchPillGap, bottom = 0.dp)
    ) {
        Box(
            // 独立轻点命中检测（PointerEventPass.Initial + touchSlop 判据）：
            // 即使 horizontalScroll 正在跑滚屏动画，点按其它标签也不会被 ScrollableNode 吞成"刹停滚动"，
            // 抬手瞬间即刻命中并打断转向；若位移超过 touchSlop 则无缝交由横滑与越界回弹处理。
            modifier = Modifier.pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val startPos = down.position
                    var movedTooFar = false
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - startPos).getDistance() > slop) {
                            movedTooFar = true
                        }
                        if (!change.pressed) {
                            if (!movedTooFar && latestInteractionEnabled()) {
                                val tapX = change.position.x
                                val hitIdx = tabBounds.indexOfFirst { b ->
                                    b != null && tapX >= b.first && tapX <= b.first + b.second
                                }
                                if (hitIdx in tabs.indices) {
                                    latestOnSelect(tabs[hitIdx].first)
                                }
                            }
                            break
                        }
                    }
                }
            }
        ) {
            // 第一层：常规原色标签（负责测量各标签精确位置与按压微形变）
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, (_, labelRes) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .onPlaced { coords ->
                                val left = coords.positionInParent().x
                                val width = coords.size.width.toFloat()
                                val prev = tabBounds[index]
                                if (prev == null || prev.first != left || prev.second != width) {
                                    tabBounds[index] = left to width
                                    if (!firstBoundsReady && index == selectedIndex && width > 0f) {
                                        firstBoundsReady = true
                                    }
                                }
                            }
                            .mochiPressDeform(scale = 0.96f, follow = 1.5.dp)
                            .clip(indicatorShape)
                            .padding(horizontal = 16.dp, vertical = 8.5.dp)
                    ) {
                        Text(
                            text = stringResource(id = labelRes),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = uncoveredTextColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // 第二层（纯绘制、不拦截触摸）：先在胶囊范围内画实体 G2 胶囊盖住底层深字，
            // 再沿同一胶囊路径 clipPath 绘制反色文字 → 被胶囊扫过的每一像素精准变色、零边缘杂色
            Row(
                modifier = Modifier.drawWithContent {
                    val w = indicatorWidth.value
                    val h = size.height
                    if (w > 0.5f && h > 0.5f) {
                        val offsetX = indicatorLeft.value
                        val outline = indicatorShape.createOutline(
                            size = Size(w, h),
                            layoutDirection = layoutDirection,
                            density = this
                        )
                        translate(left = offsetX, top = 0f) {
                            drawOutline(outline = outline, color = pillColor)
                        }
                        clipPath.rewind()
                        when (outline) {
                            is Outline.Generic -> clipPath.addPath(outline.path, Offset(offsetX, 0f))
                            is Outline.Rounded -> clipPath.addRoundRect(
                                outline.roundRect.translate(Offset(offsetX, 0f))
                            )
                            is Outline.Rectangle -> clipPath.addRect(
                                outline.rect.translate(Offset(offsetX, 0f))
                            )
                        }
                        clipPath(clipPath) {
                            this@drawWithContent.drawContent()
                        }
                    }
                },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { (_, labelRes) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.5.dp)
                    ) {
                        Text(
                            text = stringResource(id = labelRes),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = coveredTextColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * MD3 分组圆角风格音乐视频卡片：
 * - 列表首项上大圆角（20dp）/下小圆角（5dp），中间项四角小圆角（5dp），末项上小圆角（5dp）/下大圆角（20dp）；
 * - 卡片间 3.5dp 清晰分隔缝，纯净色调分层无阴影糊缝；
 * - 左侧 16:9 G2 平滑圆角封面 + 右侧常规字重标题与 `歌手 · 时长`。
 */
@Composable
private fun MvResultCard(
    item: KugouMvItem,
    isFirst: Boolean,
    isLast: Boolean,
    suppressPressDeform: () -> Boolean,
    onClick: () -> Unit
) {
    val topRadius = if (isFirst) 20.dp else 5.dp
    val bottomRadius = if (isLast) 20.dp else 5.dp
    val cardShape = remember(topRadius, bottomRadius) {
        ContinuousRoundedRectangle(
            topStart = CornerSize(topRadius),
            topEnd = CornerSize(topRadius),
            bottomEnd = CornerSize(bottomRadius),
            bottomStart = CornerSize(bottomRadius)
        )
    }
    val thumbShape = remember { ContinuousRoundedRectangle(11.dp) }
    val isDark = yos.music.player.ui.theme.isFlamingoInDarkMode()
    // 页面底色默认采用分组灰（#F2F1F6 / #000002），卡片用 onSecondary（纯白 / #1C1C1E）；
    // 当开启「封面取色背景」且封面渐变激活时，自动改用 MD3 同色系柔和容器色（cardSurface）以融入背景。
    val pageGradient = LocalPageGradient.current
    val activeGradient = pageGradient?.current()
    val defaultCardBg = MaterialTheme.colorScheme.onSecondary
    val cardBg = activeGradient?.cardSurface ?: defaultCardBg
    // 开启封面取色背景时使用同色相 HCT 派生的次级文字色（呈柔和染色质感，而非中性灰）；
    // 未开启封面取色时走 onSurfaceVariant（开启界面莫奈染色时同样呈现同色相 MD3 次级文字）。
    val subtitleColor = activeGradient?.cardSecondaryText
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val thumbPlaceholder = if (isDark) Color(0xFF262629) else Color(0xFF1C1C1E)
    val interactionSource = remember { MutableInteractionSource() }

    val durationText = remember(item.durationSec) { formatMvDuration(item.durationSec) }
    val subtitle = remember(item.artist, durationText) {
        listOf(item.artist, durationText)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    val imgContext = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .mochiMvSource(
                mvHash = item.mvHash,
                topCornerRadius = topRadius,
                bottomCornerRadius = bottomRadius,
                color = cardBg
            )
            .mochiPressDeform(scale = 0.985f, follow = 1.5.dp, suppress = suppressPressDeform)
            .clip(cardShape)
            .background(cardBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(54.dp)
                .graphicsLayer {
                    clip = true
                    shape = thumbShape
                }
                .background(thumbPlaceholder)
        ) {
            AsyncImage(
                model = remember(item.coverUrl) {
                    ImageRequest.Builder(imgContext)
                        .data(item.coverUrl)
                        .crossfade(true)
                        .allowHardware(true)
                        .precision(Precision.INEXACT)
                        .size(320, 180)
                        .build()
                },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = thumbShape
                    )
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = item.title,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * MD3 分组圆角风格歌手卡片，展示样式对齐 [MvResultCard]：
 * - 列表首项上大圆角（20dp）/下小圆角（5dp），中间项四角小圆角（5dp），末项上小圆角（5dp）/下大圆角（20dp）；
 * - 卡片间 3.5dp 清晰分隔缝，纯净色调分层无阴影糊缝；
 * - 左侧圆形头像 + 右侧常规字重歌手名。
 */
@Composable
private fun ArtistResultCard(
    artist: KugouArtistBrief,
    isFirst: Boolean,
    isLast: Boolean,
    suppressPressDeform: () -> Boolean,
    onClick: () -> Unit
) {
    val topRadius = if (isFirst) 20.dp else 5.dp
    val bottomRadius = if (isLast) 20.dp else 5.dp
    val cardShape = remember(topRadius, bottomRadius) {
        ContinuousRoundedRectangle(
            topStart = CornerSize(topRadius),
            topEnd = CornerSize(topRadius),
            bottomEnd = CornerSize(bottomRadius),
            bottomStart = CornerSize(bottomRadius)
        )
    }
    // 页面底色默认采用分组灰（#F2F1F6 / #000002），卡片用 onSecondary（纯白 / #1C1C1E）；
    // 当开启「封面取色背景」且封面渐变激活时，自动改用 MD3 同色系柔和容器色（cardSurface）以融入背景。
    val pageGradient = LocalPageGradient.current
    val activeGradient = pageGradient?.current()
    val cardBg = activeGradient?.cardSurface ?: MaterialTheme.colorScheme.onSecondary
    val interactionSource = remember { MutableInteractionSource() }

    // 头像兜底：内置 Rust /search/artist 实测只回 singerid/singername 无头像字段，
    // 行内经 ArtistPresentationCache.loadDetail（空 accountId，不污染真实账号关注态）
    // 补拉 /artist/detail 头像，顺带预热详情页缓存。
    val density = LocalDensity.current
    val imgContext = LocalContext.current
    val avatarUrl = remember(artist.singerId) { mutableStateOf(artist.avatarUrl) }
    LaunchedEffect(artist.singerId) {
        if (avatarUrl.value.isNullOrBlank()) {
            runCatching {
                ArtistPresentationCache.loadDetail(artist.singerId, artist.name, "")
            }.onSuccess { detail ->
                if (avatarUrl.value.isNullOrBlank() && !detail.avatarUrl.isNullOrBlank()) {
                    avatarUrl.value = detail.avatarUrl
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .mochiPressDeform(scale = 0.985f, follow = 1.5.dp, suppress = suppressPressDeform)
            .clip(cardShape)
            .background(cardBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = remember(avatarUrl.value) {
                ImageRequest.Builder(imgContext)
                    .data(avatarUrl.value)
                    .crossfade(true)
                    .error(R.drawable.songcredits_monogram_person)
                    .placeholder(R.drawable.songcredits_monogram_person)
                    .fallback(R.drawable.songcredits_monogram_person)
                    .allowHardware(true)
                    .precision(Precision.INEXACT)
                    .size(128)
                    .build()
            },
            contentDescription = artist.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    clip = true
                    shape = CircleShape
                }
                .drawWithCache {
                    val outline = CircleShape.createOutline(
                        Size(size.width, size.height),
                        LayoutDirection.Ltr,
                        density
                    )
                    onDrawWithContent {
                        drawContent()
                        drawOutline(
                            outline = outline,
                            color = Color.DarkGray.copy(alpha = 0.08f),
                            style = Stroke(width = 6f)
                        )
                        drawOutline(
                            outline = outline,
                            color = Color.DarkGray.copy(alpha = 0.4f),
                            style = Stroke(width = 6f),
                            blendMode = BlendMode.Overlay
                        )
                    }
                }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = artist.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
