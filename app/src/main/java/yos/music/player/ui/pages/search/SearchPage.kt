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
import yos.music.player.ui.widgets.mochi.LocalMochiMvLaunchState
import yos.music.player.ui.widgets.mochi.LocalMochiZoneLaunchState
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiMotions
import yos.music.player.ui.widgets.mochi.MochiZoneLaunchTarget
import yos.music.player.ui.widgets.mochi.mochiHorizontalOverscroll
import yos.music.player.ui.widgets.mochi.mochiMvSource
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import yos.music.player.ui.widgets.mochi.mochiZoneSource
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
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
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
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
import yos.music.player.ui.widgets.basic.DiscoveryMinImageSize
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.LocalOccludedByFullscreenPlayer
import yos.music.player.ui.widgets.basic.LocalTitlePageColor
import yos.music.player.ui.widgets.basic.SearchCancelButton
import yos.music.player.ui.widgets.basic.SearchFieldHeight
import yos.music.player.ui.widgets.basic.SearchFieldRow
import yos.music.player.ui.widgets.basic.SearchMorphSpec
import yos.music.player.ui.widgets.basic.SharedCoverStyle
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.SongAddToPlaylistButton
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.calculateAdaptiveImageLayout
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.basic.preloadRawCover
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomDp
import yos.music.player.ui.widgets.basic.rawStatusBarsTopDp
import yos.music.player.ui.widgets.basic.rawStatusBarsTopPx
import yos.music.player.ui.widgets.basic.rememberRawImeAnimatedBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetVisibleState
import yos.music.player.ui.widgets.basic.rememberTitleBackdrop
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
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope? = null,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
    visible: Boolean = true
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
    val navBarsBottomDp = rawNavigationBarsBottomDp()
    val fieldHeightPx = with(density) { SearchFieldHeight.toPx() }
    val resultsPinnedTopDp = statusBarsTopDp + 10.dp
    val resultsPinnedTopPx = statusBarsTopPx + with(density) { 10.dp.toPx() }
    val inputDockGapPx = with(density) { 10.dp.toPx() }
    val defaultBrowseTopPx = statusBarsTopPx + with(density) { (54.dp + 37.dp + 60.dp + 5.dp).toPx() }
    var containerHeightPx by remember("SearchPage_containerH") { mutableIntStateOf(0) }
    var rootCoords by remember("SearchPage_rootCoords") { mutableStateOf<LayoutCoordinates?>(null) }
    var browseFieldTopPx by remember("SearchPage_browseFieldTop") { mutableFloatStateOf(defaultBrowseTopPx) }
    var pinnedHeaderHeightPx by remember("SearchPage_pinnedHeaderH") {
        mutableIntStateOf((resultsPinnedTopPx + fieldHeightPx + with(density) { 54.dp.toPx() }).roundToInt())
    }

    fun computeInputDockY(containerH: Int, imePx: Int): Float {
        val fallbackH = if (containerH > 0) containerH else with(density) { 800.dp.roundToPx() }
        val storedIme = SearchObject.getLastKnownImeHeightPx(orientation)
        val effectiveIme = when {
            imePx > 0 -> imePx
            storedIme > 0 -> storedIme
            else -> with(density) { 300.dp.roundToPx() }
        }
        val maxY = (fallbackH - fieldHeightPx - inputDockGapPx).coerceAtLeast(resultsPinnedTopPx)
        return (fallbackH - effectiveIme - fieldHeightPx - inputDockGapPx).coerceIn(resultsPinnedTopPx, maxY)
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
    var imeSeenInInputSession by remember("SearchPage_imeSeen") { mutableStateOf(false) }
    var imeSessionArmed by remember("SearchPage_imeArmed") { mutableStateOf(false) }
    var imeHidePending by remember("SearchPage_imeHidePending") { mutableStateOf(false) }
    // 翻页重叠已按 hash 去重，但歌词匹配等结果仍可能重复，item key 按出现序号唯一化兜底。
    // items 与 keys 必须派生自同一次状态读取：LazyColumn 内容块有独立重组作用域且
    // key lambda 延迟到测量期才执行，若两处分别读 results.value，内容块可能拿到
    // 新列表而 keys 还是上一代空表（SearchPage.kt:463 OOB 崩溃根因）
    //
    // 歌曲 Tab 顶部有「最佳结果」大卡复用首曲，故列表展示时砍掉首条。keys 必须
    // 同步 drop：只砍 items 不砍 keys 会让每行拿到上一首的 key（身份错位），且卡片
    // 若用首曲 hash 做 key 会与移位后的行 key 撞车 → LazyColumn 抛 Key already used。
    // 注意 keys 要从全量算完再 drop（lazyItemKeys(all).drop(1)），不能对 drop 后的
    // 列表重算 —— 后者会重置重复计数，重复曲目重新拿到裸 hash 再次撞键。
    val songItemsAll = results.value
    val allSongKeys = remember(songItemsAll) { lazyItemKeys(songItemsAll) { it.hash } }
    val topSong = songItemsAll.firstOrNull()
    val songItems = if (topSong != null) songItemsAll.drop(1) else songItemsAll
    val resultKeys = if (topSong != null) allSongKeys.drop(1) else allSongKeys
    val lyricItems = SearchObject.lyricResults.value
    val lyricKeys = remember(lyricItems) { lazyItemKeys(lyricItems) { it.song.hash } }
    val artistItems = SearchObject.artistResults.value
    val artistKeys = remember(artistItems) { lazyItemKeys(artistItems) { it.singerId } }
    val mvItems = SearchObject.mvResults.value
    val mvKeys = remember(mvItems) { lazyItemKeys(mvItems) { it.mvHash } }
    val suggestionItems = SearchObject.suggestions.value
    val suggestionKeys = remember(suggestionItems) { lazyItemKeys(suggestionItems) { it } }
    val historyWords = SearchObject.history.value
    val historyKeys = remember(historyWords) { lazyItemKeys(historyWords) { it } }
    val zones = SearchObject.ipZones.value
    val zonesLoading = SearchObject.ipZonesLoading.value
    val zonesError = SearchObject.ipZonesError.value
    val zoneColumns = rememberZoneColumns()
    val zoneRows = remember(zones, zoneColumns) { zones.chunked(zoneColumns) }

    val scope = rememberCoroutineScope()
    val zoneLaunchState = LocalMochiZoneLaunchState.current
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
    val effectiveVisible = visible && !isScreenOccluded && !isMvCovering
    val mvPressDeformSuppressed = remember(mvLaunchState) {
        { mvLaunchState?.isTransitioning == true }
    }
    var searchFieldFocused by remember("SearchPage_searchFieldFocused") { mutableStateOf(false) }

    val context = LocalContext.current
    val hostWindow = remember(context) { context.findActivityWindow() }
    val shouldUseAdjustNothing = effectiveVisible && (displayMode == SearchDisplayMode.INPUT || imeHidePending)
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

    // 离开搜索页组合时若停在贴键盘输入态，安全回落，避免切回时出现悬空无键盘的输入态
    DisposableEffect(Unit) {
        onDispose {
            if (SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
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

    // 浏览态下实时记住滚动位置
    LaunchedEffect(browseListState) {
        snapshotFlow {
            browseListState.firstVisibleItemIndex to browseListState.firstVisibleItemScrollOffset
        }.collect { (idx, offset) ->
            if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
                SearchObject.browseScrollIndex = idx
                SearchObject.browseScrollOffset = offset
            }
        }
    }

    // 输入联想：仅在页面可见、输入态且关键词非空时防抖 250ms 拉取
    LaunchedEffect(searchText.value, displayMode, effectiveVisible) {
        val keyword = searchText.value.trim()
        if (!effectiveVisible || displayMode != SearchDisplayMode.INPUT || keyword.isEmpty()) {
            SearchObject.suggestions.value = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        KugouRepository.getSearchSuggest(keyword).onSuccess {
            if (searchText.value.trim() == keyword && SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                SearchObject.suggestions.value = it
            }
        }
    }

    val loadingText = stringResource(id = R.string.online_playlists_loading)
    val emptyText = stringResource(id = R.string.search_no_result)
    val requestFailedText = stringResource(id = R.string.search_request_failed)
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun enterInputMode() {
        imeSessionArmed = false
        imeSeenInInputSession = false
        val current = searchText.value
        searchFieldValue = TextFieldValue(current, TextRange(current.length))
        SearchObject.setDisplayMode(SearchDisplayMode.INPUT)
    }

    fun exitToBrowse() {
        activeTabJob?.cancel()
        loadMoreJob?.cancel()
        busy.value = false
        imeSessionArmed = false
        imeSeenInInputSession = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        SearchObject.setDisplayMode(SearchDisplayMode.BROWSE)
        keyboardController?.hide()
        focusManager.clearFocus()
        setSearchKeyword("")
        SearchObject.suggestions.value = emptyList()
    }

    // 切 Tab / 展开全屏播放页 / 打开二级页遮挡时，若停在 INPUT 态立即收敛，避免全局 IME 串页误触
    LaunchedEffect(effectiveVisible) {
        if (!effectiveVisible && SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
            imeSessionArmed = false
            imeSeenInInputSession = false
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
    }

    // 统一搜索流程：重置全部类型缓存 → 切到结果态吸顶 → 搜歌曲页 1 → 记录历史（随时可打断）
    fun doSearch(overrideKeyword: String? = null) {
        val keyword = (overrideKeyword ?: searchText.value).trim()
        if (keyword.isEmpty()) return
        setSearchKeyword(keyword)
        activeTabJob?.cancel()
        loadMoreJob?.cancel()
        val seq = ++tabRequestSeq
        imeSessionArmed = false
        imeSeenInInputSession = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        SearchObject.setDisplayMode(SearchDisplayMode.RESULTS)
        keyboardController?.hide()
        focusManager.clearFocus()
        busy.value = true
        status.value = "loading"
        SearchObject.resetForNewSearch()
        SearchObject.lastSearched.value = keyword
        scope.launch { resultsListState.scrollToItem(0) }
        activeTabJob = scope.launch {
            KugouRepository.searchSongs(keyword)
                .onSuccess { songs ->
                    if (tabRequestSeq != seq) return@onSuccess
                    results.value = songs
                    queue.value = songs.map { KugouRepository.toQueueMediaItem(it) }
                    status.value = if (songs.isEmpty()) "empty" else "ok"
                    if (songs.isEmpty()) songEndReached.value = true
                    SearchObject.recordHistory(keyword)
                }
                .onFailure { e ->
                    if (tabRequestSeq != seq) return@onFailure
                    results.value = emptyList()
                    queue.value = emptyList()
                    status.value = "error:${e.message}"
                }
            if (tabRequestSeq == seq) busy.value = false
        }
    }

    // 仅在输入法全高落定且可见时记录真实高度，防止收起/起跳中间帧污染预测高度（按屏幕方向隔离）
    LaunchedEffect(effectiveVisible, displayMode, orientation, containerHeightPx) {
        if (!effectiveVisible || displayMode != SearchDisplayMode.INPUT) return@LaunchedEffect
        snapshotFlow {
            Triple(imeBottomPxState.value, imeTargetBottomPxState.value, imeTargetVisibleState.value)
        }.distinctUntilChanged().collect { (animIme, targetIme, targetVisible) ->
            if (targetVisible && targetIme > 0 && animIme == targetIme) {
                val maxReasonable = if (containerHeightPx > 0) (containerHeightPx * 0.65f).roundToInt() else targetIme
                val minReasonable = with(density) { 100.dp.roundToPx() }
                if (targetIme in minReasonable..maxReasonable) {
                    SearchObject.updateLastKnownImeHeightPx(orientation, targetIme)
                }
            }
        }
    }

    // 三态切换主编排：收缩形变、三层透明度与非 INPUT 态的搜索框纵坐标（与 INPUT 态驱动彻底解耦）
    LaunchedEffect(displayMode) {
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
                    barY.animateTo(targetY, SearchMorphSpec)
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

    // 输入态唯一 barY 驱动器：入场直奔目标/预测键盘顶缘（不追起跳小高度下坠），落定后无缝跟手面板切换
    LaunchedEffect(displayMode, effectiveVisible, containerHeightPx, orientation) {
        if (displayMode != SearchDisplayMode.INPUT || !effectiveVisible || containerHeightPx <= 0) return@LaunchedEffect
        var settledOpen = imeTargetVisibleState.value &&
            imeBottomPxState.value > 0 &&
            imeBottomPxState.value == imeTargetBottomPxState.value &&
            abs(barY.value - computeInputDockY(containerHeightPx, imeBottomPxState.value)) <= 1.5f
        var morphTargetY = Float.NaN
        var morphJob: Job? = null

        snapshotFlow {
            Triple(imeBottomPxState.value, imeTargetBottomPxState.value, imeTargetVisibleState.value)
        }.distinctUntilChanged().collect { (animIme, targetIme, targetVisible) ->
            if (!settledOpen) {
                val aimIme = if (targetVisible && targetIme > 0) maxOf(animIme, targetIme) else 0
                val desiredY = computeInputDockY(containerHeightPx, aimIme)
                if (morphTargetY.isNaN() || abs(morphTargetY - desiredY) > 1f) {
                    morphTargetY = desiredY
                    morphJob?.cancel()
                    morphJob = launch {
                        barY.animateTo(desiredY, SearchMorphSpec)
                        if (
                            imeTargetVisibleState.value &&
                            imeBottomPxState.value > 0 &&
                            imeBottomPxState.value == imeTargetBottomPxState.value &&
                            abs(barY.value - desiredY) <= 1.5f
                        ) {
                            settledOpen = true
                        }
                    }
                } else if (
                    targetVisible &&
                    targetIme > 0 &&
                    animIme == targetIme &&
                    morphJob?.isCompleted == true &&
                    abs(barY.value - desiredY) <= 1.5f
                ) {
                    settledOpen = true
                }
            } else if (targetVisible && animIme > 0) {
                val desiredY = computeInputDockY(containerHeightPx, animIme)
                if (abs(barY.value - desiredY) > 0.5f) {
                    morphJob?.cancel()
                    barY.snapTo(desiredY)
                }
            }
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

    // 输入态焦点与软键盘联动：等待搜索栏真正迁入 Layer 3 且上一轮 hide 收束后再聚焦弹键盘
    LaunchedEffect(displayMode, effectiveVisible, fieldInlineInBrowse) {
        if (effectiveVisible && displayMode == SearchDisplayMode.INPUT && !fieldInlineInBrowse) {
            imeSessionArmed = false
            imeSeenInInputSession = false
            if (imeHidePending) {
                withTimeoutOrNull(450L) {
                    snapshotFlow { imeHidePending }.first { !it }
                }
                imeHidePending = false
            }
            withFrameNanos {}
            if (
                effectiveVisible &&
                SearchObject.displayMode.value == SearchDisplayMode.INPUT &&
                !fieldInlineInBrowse
            ) {
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
                imeSessionArmed = true
            }
        } else if (effectiveVisible && displayMode != SearchDisplayMode.INPUT) {
            imeSessionArmed = false
            imeSeenInInputSession = false
            if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
                imeHidePending = true
            }
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    // 输入态手动收起键盘 → 立即平滑退回浏览态（仅在本次会话真实弹出过键盘且目标可见性转假时触发）
    LaunchedEffect(displayMode, effectiveVisible) {
        if (!effectiveVisible || displayMode != SearchDisplayMode.INPUT) return@LaunchedEffect
        snapshotFlow {
            Triple(imeSessionArmed, imeBottomPxState.value, imeTargetVisibleState.value)
        }.distinctUntilChanged().collect { (armed, imePx, targetVisible) ->
            if (!armed) return@collect
            if (imePx > 0 && targetVisible) {
                imeSeenInInputSession = true
            } else if (imeSeenInInputSession && !targetVisible) {
                delay(50L)
                if (
                    imeSessionArmed &&
                    imeSeenInInputSession &&
                    !imeTargetVisibleState.value &&
                    SearchObject.displayMode.value == SearchDisplayMode.INPUT &&
                    effectiveVisible
                ) {
                    exitToBrowse()
                }
            }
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
                        if (tabRequestSeq == seq) {
                            results.value = songs
                            queue.value = songs.map { KugouRepository.toQueueMediaItem(it) }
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
                    if (tabRequestSeq != seq || SearchObject.lastSearched.value != keyword ||
                        SearchObject.currentType.value != SearchObject.TYPE_SONG
                    ) return@onSuccess
                    val existing = results.value.map { it.hash }.toHashSet()
                    val fresh = more.filter { it.hash !in existing }
                    if (fresh.isEmpty()) {
                        songEndReached.value = true
                    } else {
                        results.value = results.value + fresh
                        queue.value = queue.value + fresh.map {
                            KugouRepository.toQueueMediaItem(it)
                        }
                        songNextPage.intValue = page + 1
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
                MediaController.prepare(target, list)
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
                MediaController.prepare(target, list)
            }
        }
    }

    val pageGradient = LocalPageGradient.current
    val fallbackPageColor = LocalTitlePageColor.current ?: (Color.White withNight Color.Black)
    val currentEffectiveVisible by rememberUpdatedState(effectiveVisible)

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
                            searchFieldFocused = focused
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

    val keyword = searchText.value.trim()
    val showSuggest = displayMode == SearchDisplayMode.INPUT &&
        keyword.isNotEmpty() &&
        suggestionItems.isNotEmpty()
    val showInputLayer by remember {
        derivedStateOf {
            SearchObject.displayMode.value == SearchDisplayMode.INPUT || inputAlpha.value > 0.005f
        }
    }
    val showResultsLayer by remember {
        derivedStateOf {
            SearchObject.displayMode.value == SearchDisplayMode.RESULTS || resultsAlpha.value > 0.005f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootCoords = coords
                if (coords.size.height > 0 && coords.size.height != containerHeightPx) {
                    containerHeightPx = coords.size.height
                }
            }
    ) {
        // ---------- Layer 0: 浏览态（大标题 + 右上角设置 + 随列表滚的搜索框槽位 + 编辑精选专区） ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f)
                .graphicsLayer { alpha = browseAlpha.value }
                .drawWithContent {
                    if (browseAlpha.value > 0.005f) drawContent()
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (SearchObject.displayMode.value != SearchDisplayMode.BROWSE) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .semantics {
                    if (SearchObject.displayMode.value != SearchDisplayMode.BROWSE) {
                        hideFromAccessibility()
                    }
                }
        ) {
            Title(
                title = stringResource(id = R.string.page_search_title),
                topRightIcon = null,
                onTopRightIcon = null,
                rightBarIcon = {
                    TitleBarIcon(
                        icon = Icons.Filled.MoreVert,
                        onBack = {
                            if (SearchObject.displayMode.value == SearchDisplayMode.BROWSE) {
                                openSettings()
                            }
                        }
                    )
                },
                extraTopPadding = 37.dp,
                listState = browseListState,
                userScrollEnabled = displayMode == SearchDisplayMode.BROWSE && fieldInlineInBrowse
            ) {
                item("SearchField") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 5.dp)
                            .height(SearchFieldHeight)
                            .onGloballyPositioned { coords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && coords.isAttached) {
                                    val y = root.localPositionOf(coords, Offset.Zero).y
                                    if (y.isFinite() && y > -fieldHeightPx) {
                                        browseFieldTopPx = y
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
                                onOpen = { zone ->
                                    if (SearchObject.displayMode.value != SearchDisplayMode.BROWSE) return@IpZoneRow
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    if (zoneLaunchState != null) {
                                        zoneLaunchState.open(
                                            MochiZoneLaunchTarget(
                                                zoneId = zone.id,
                                                ipId = zone.ipId,
                                                name = zone.name,
                                                coverUrl = zone.iconUrl.orEmpty()
                                            )
                                        )
                                    } else {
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
                            IpZoneErrorState(
                                onRetry = { loadIpZones(force = true) }
                            )
                        }
                    }
                }
            }
        }

        // ---------- Layer 1: 输入态（最近搜索 + 热搜榜 / 输入联想，显示在贴键盘的搜索框上方） ----------
        if (showInputLayer) {
            val targetImeForClearance = if (imeTargetVisibleState.value && imeTargetBottomPxState.value > 0) {
                imeTargetBottomPxState.value
            } else {
                0
            }
            val targetInputDockY = computeInputDockY(containerHeightPx, targetImeForClearance)
            val inputBottomClearanceDp = if (containerHeightPx > 0) {
                with(density) { (containerHeightPx - targetInputDockY).coerceAtLeast(0f).toDp() + 18.dp }
            } else {
                360.dp
            }
            val inputSlideOffsetPx = with(density) { 18.dp.toPx() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (displayMode == SearchDisplayMode.INPUT) 2f else 1f)
                    .graphicsLayer {
                        alpha = inputAlpha.value
                        translationY = (1f - inputAlpha.value) * inputSlideOffsetPx
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .semantics {
                        if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) {
                            hideFromAccessibility()
                        }
                    }
            ) {
                // 背景触控吸收层：防止 Layer 1 空白区域点击穿透到 Layer 0（设置按钮 / 专区卡片）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                )

                LazyColumn(
                    state = inputListState,
                    userScrollEnabled = displayMode == SearchDisplayMode.INPUT,
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical(),
                    flingBehavior = rememberOverscrollFlingBehavior { inputListState },
                    contentPadding = PaddingValues(
                        top = statusBarsTopDp + 8.dp,
                        bottom = inputBottomClearanceDp
                    )
                ) {
                    if (showSuggest) {
                        itemsIndexed(
                            suggestionItems,
                            key = { index, _ -> "sg:${suggestionKeys.getOrElse(index) { "oob_$index" }}" },
                            contentType = { _, _ -> "search_suggest" }
                        ) { _, word ->
                            Text(
                                text = word,
                                fontSize = 16.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = displayMode == SearchDisplayMode.INPUT) {
                                        doSearch(word)
                                    }
                                    .padding(horizontal = 22.dp, vertical = 12.dp)
                            )
                            OnlineListItemDivider()
                        }
                    } else {
                        item("recent_header") {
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
                                                    enabled = displayMode == SearchDisplayMode.INPUT
                                                ) { SearchObject.clearHistory() }
                                                .padding(horizontal = 8.dp, vertical = 11.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                        if (historyWords.isEmpty()) {
                            item("recent_empty") {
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
                                RecentSearchRow(
                                    word = word,
                                    onWordClick = {
                                        if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) return@RecentSearchRow
                                        doSearch(word)
                                    },
                                    onDelete = {
                                        if (SearchObject.displayMode.value == SearchDisplayMode.INPUT) {
                                            SearchObject.removeHistory(index)
                                        }
                                    }
                                )
                                if (index < historyWords.size - 1) OnlineListItemDivider()
                            }
                        }
                        if (SearchObject.hotWords.value.isNotEmpty()) {
                            item("hot_header") {
                                SectionHeader(stringResource(id = R.string.search_hot))
                            }
                            item("hot_list") {
                                RankedWordList(
                                    words = SearchObject.hotWords.value.take(HOT_LIST_LIMIT),
                                    onWordClick = { word ->
                                        if (SearchObject.displayMode.value != SearchDisplayMode.INPUT) return@RankedWordList
                                        doSearch(word)
                                    }
                                )
                            }
                        }
                    }
                }

                // 顶部状态栏渐隐护栏：输入态滚动词条经过状态栏区域时柔和淡出
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarsTopDp + 16.dp)
                        .align(Alignment.TopStart)
                        .drawBehind {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0f to fallbackPageColor,
                                        0.65f to fallbackPageColor.copy(alpha = 0.85f),
                                        1f to fallbackPageColor.copy(alpha = 0f)
                                    )
                                )
                            )
                        }
                )

                // 贴键盘搜索栏后方的柔和渐隐衬底：使用 PageGradientRoot 同源 fallbackPageColor 避免色带断层
                val scrimFadePx = with(density) { 26.dp.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val topY = (barY.value - scrimFadePx).coerceAtLeast(0f)
                            val barTop = barY.value.coerceAtLeast(topY + 1f)
                            val h = (size.height - topY).coerceAtLeast(1f)
                            val fadeStop = ((barTop - topY) / h).coerceIn(0.01f, 0.99f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0f to fallbackPageColor.copy(alpha = 0f),
                                        fadeStop to fallbackPageColor.copy(alpha = 0.94f),
                                        1f to fallbackPageColor
                                    ),
                                    startY = topY,
                                    endY = size.height
                                ),
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, h)
                            )
                        }
                )
            }
        }

        // ---------- Layer 2: 结果态（搜索框 + 6 个分类胶囊固定吸顶，下方结果列表自由滚动） ----------
        if (showResultsLayer) {
            val resultsBackdrop = rememberTitleBackdrop(blit = true, gradient = pageGradient)
            val resultsScrolled by remember(resultsListState) {
                derivedStateOf {
                    resultsListState.firstVisibleItemIndex > 0 ||
                        resultsListState.firstVisibleItemScrollOffset > 0
                }
            }
            val resultsBackdropEnabled = remember(resultsListState) {
                {
                    resultsListState.firstVisibleItemIndex > 0 ||
                        resultsListState.firstVisibleItemScrollOffset > 0
                }
            }
            val resultsBackdropClipRect = remember {
                { scope: androidx.compose.ui.graphics.drawscope.DrawScope ->
                    Rect(
                        0f,
                        0f,
                        scope.size.width,
                        (pinnedHeaderHeightPx + with(density) { 48.dp.toPx() }).coerceAtMost(scope.size.height)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (displayMode == SearchDisplayMode.RESULTS) 2f else 1f)
                    .graphicsLayer { alpha = resultsAlpha.value }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .semantics {
                        if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) {
                            hideFromAccessibility()
                        }
                    }
            ) {
                // 背景触控吸收层：防止 Layer 2 空白区域及吸顶头留白穿透到 Layer 0
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                )

                LazyColumn(
                    state = resultsListState,
                    userScrollEnabled = displayMode == SearchDisplayMode.RESULTS,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(
                            resultsBackdrop,
                            enabled = resultsBackdropEnabled,
                            clipRect = { resultsBackdropClipRect(this) }
                        )
                        .overScrollVertical(),
                    flingBehavior = rememberOverscrollFlingBehavior { resultsListState },
                    contentPadding = PaddingValues(
                        top = with(density) { pinnedHeaderHeightPx.toDp() },
                        bottom = navBarsBottomDp + 134.dp
                    )
                ) {
                    item("Status") {
                        OnlineStatusItem(
                            status = status.value,
                            loadingText = loadingText,
                            emptyText = emptyText
                        )
                    }

                    when (SearchObject.currentType.value) {
                        SearchObject.TYPE_ARTIST -> itemsIndexed(
                            artistItems,
                            key = { index, _ -> "ar:${artistKeys.getOrElse(index) { "oob_$index" }}" },
                            contentType = { _, _ -> "search_artist" }
                        ) { index, artist ->
                            ArtistResultRow(
                                artist = artist,
                                topPadding = if (index == 0) SearchPillGap else 10.dp
                            ) {
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@ArtistResultRow
                                NavGuard.run {
                                    navController.navigate(UI.artistDetailRoute(artist.singerId, artist.name))
                                }
                            }
                            if (index < artistItems.size - 1) {
                                OnlineListItemDivider()
                            }
                        }

                        SearchObject.TYPE_ALBUM -> item("albums") {
                            AlbumGrid(
                                albums = SearchObject.albumResults.value,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            ) { album ->
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@AlbumGrid
                                NavGuard.run {
                                    OnlineAlbumObject.setSelected(album)
                                    navController.navigate(UI.onlineAlbumRoute(album.albumId))
                                }
                            }
                        }

                        SearchObject.TYPE_SPECIAL -> item("playlists") {
                            PlaylistGrid(
                                playlists = SearchObject.playlistResults.value,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            ) { playlist ->
                                if (SearchObject.displayMode.value != SearchDisplayMode.RESULTS) return@PlaylistGrid
                                val selection = PlaylistSelection(
                                    source = PlaylistSelection.Source.Recommend,
                                    id = playlist.globalCollectionId
                                        ?: playlist.specialId.toString(),
                                    sourceGid = playlist.globalCollectionId,
                                    name = playlist.name,
                                    cover = playlist.cover ?: "",
                                    songCount = playlist.songCount
                                )
                                navController.navigate(selection.toRoute())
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
                                playLyricSong(item)
                            }
                            if (index < lyricItems.size - 1) {
                                OnlineListItemDivider()
                            }
                        }

                        SearchObject.TYPE_MV -> {
                            if (mvItems.isNotEmpty()) {
                                item("mv_top_spacer") {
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
                                        if (searchFieldFocused) {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                        }
                                        if (mvLaunchState != null) {
                                            mvLaunchState.open(mv, mvItems)
                                        } else {
                                            MvPlayerState.open(mv, mvItems)
                                        }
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
                            if (topSong != null && status.value == "ok") {
                                item("top_result") {
                                    TopResultCard(topSong) {
                                        if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) {
                                            playSong(topSong)
                                        }
                                    }
                                }
                                if (songItems.isNotEmpty()) {
                                    item("songs_header") {
                                        SectionHeader(stringResource(id = R.string.search_type_song))
                                    }
                                }
                            } else if (songItems.isNotEmpty()) {
                                // MusicList 64dp 行高内 52dp 封面自带 6dp 上留白，补 2dp 与标签间隙对齐 8dp
                                item("songs_top_spacer") {
                                    Spacer(Modifier.height((SearchPillGap - 6.dp).coerceAtLeast(0.dp)))
                                }
                            }
                            itemsIndexed(
                                songItems,
                                key = { index, _ -> resultKeys.getOrElse(index) { "oob_$index" } },
                                contentType = { _, _ -> "search_song" }
                            ) { index, song ->
                                MusicList(KugouRepository.toDisplayMediaItem(song)) {
                                    if (SearchObject.displayMode.value == SearchDisplayMode.RESULTS) {
                                        playSong(song)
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
                    val paginatedListNotEmpty = when (SearchObject.currentType.value) {
                        SearchObject.TYPE_SONG -> songItems.isNotEmpty()
                        SearchObject.TYPE_ALBUM -> SearchObject.albumResults.value.isNotEmpty()
                        SearchObject.TYPE_SPECIAL -> SearchObject.playlistResults.value.isNotEmpty()
                        SearchObject.TYPE_LYRIC -> lyricItems.isNotEmpty()
                        SearchObject.TYPE_MV -> mvItems.isNotEmpty()
                        else -> false
                    }
                    if (busy.value && paginatedListNotEmpty) {
                        item("load_more_footer") {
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
                        .onSizeChanged { if (it.height > 0) pinnedHeaderHeightPx = it.height }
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
                            selectedType = SearchObject.currentType.value,
                            interactionEnabled = { SearchObject.displayMode.value == SearchDisplayMode.RESULTS },
                            onSelectType = { ensureTypeLoaded(it) }
                        )
                        Spacer(Modifier.height(6.dp))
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
                                    .alpha(0.12f)
                                    .height(1.dp)
                                    .background(Color.Black withNight Color.White)
                            )
                        }
                    }
                }
            }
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
                        tintColor = pageSurfaceColor
                    )
                } else {
                    Modifier.drawPlainBackdrop(
                        backdrop = resultsBackdrop,
                        shape = { RectangleShape },
                        effects = { blur(TitleBarFrostedBlurDp.toPx() * frostedBlurScale) },
                        onDrawSurface = { drawRect(pageSurfaceColor.copy(alpha = 0.7f)) }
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
internal val ZoneCardShape = ContinuousRoundedRectangle(ZoneCardCornerRadius)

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.00f to tintColor,
                        0.32f to tintColor,
                        0.48f to tintColor.copy(alpha = 0.82f),
                        0.66f to tintColor.copy(alpha = 0.34f),
                        0.84f to Color.Transparent,
                        1.00f to Color.Transparent
                    )
                )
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

    Box(
        modifier = modifier
            .aspectRatio(2.0f)
            .mochiZoneSource(
                zoneId = zone.id,
                cornerRadius = ZoneCardCornerRadius,
                color = tintColor
            )
            .mochiPressDeform()
            .clip(ZoneCardShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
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

/** 热搜榜：带序号的列表，1–3 名序号用主色。序号由列表顺序派生（接口无排名字段）。 */
@Composable
private fun RankedWordList(words: List<String>, onWordClick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 2.dp)) {
        words.forEachIndexed { index, word ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onWordClick(word) }
                    .padding(horizontal = 4.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${index + 1}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (index < 3) MaterialTheme.colorScheme.primary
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
            if (index < words.size - 1) {
                OnlineListItemDivider(startPadding = 30.dp)
            }
        }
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
private fun TopResultCard(song: KugouSearchSong, onClick: () -> Unit) {
    val display = KugouRepository.toDisplayMediaItem(song)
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
            // HIGH 解码 400px 与源图分辨率相当，且不额外占流量（URL 档位本来就是 400）。
            imageQuality = ImageQuality.HIGH,
            matchDisplaySize = true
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
            )
            Text(
                text = song.author,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        SongAddToPlaylistButton(music = display, onPlay = onClick)
    }
}

/**
 * 搜索结果封面网格的自适应容器（手机 2 列，平板/宽屏按 [DiscoveryMinImageSize] 自动扩展多列）。
 *
 * 外层左右留白 14dp + 单卡内边距 8dp = 封面外缘 22dp（与页头及 Tab 对齐）、卡间封面间距 16dp，
 * 因此以 `startPadding = 22.dp, endPadding = 22.dp, spacing = 16.dp` 计算列数。
 */
@Composable
internal fun <T> SearchAdaptiveGrid(
    items: List<T>,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = calculateAdaptiveImageLayout(
            containerWidth = maxWidth,
            startPadding = 22.dp,
            endPadding = 22.dp,
            minImageSize = DiscoveryMinImageSize,
            spacing = 16.dp
        ).itemCount.coerceAtLeast(2)
        val rows = remember(items, columns) { items.chunked(columns) }

        Column(Modifier.padding(horizontal = 14.dp)) {
            rows.forEach { rowItems ->
                Row(Modifier.fillMaxWidth()) {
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

/** 专辑/歌单自适应网格共用的正方形封面卡片。 */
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        // 圆角保持列表自身的 8dp；转场中的圆角渐变由详情端依据 SharedCoverStyle 完成
        val coverModifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(
                if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                    with(sharedTransitionScope) {
                        Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = sharedCoverKey),
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                } else Modifier
            )
        Box(coverModifier) {
            ShadowImageWithCache(
                dataLambda = { coverUrl },
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 8.dp,
                shadowAlpha = 0f,
                // 两列及多列网格的封面在手机/平板端实际像素约 400-550px。LOW 只解码 128px，
                // 等于把图硬放大 4 倍以上——这是"搜索里专辑/歌单封面特别糊"的根因。
                // HIGH 解码 400px 正好等于源图分辨率（URL 档位本就是 400），且不增加流量。
                imageQuality = ImageQuality.HIGH,
                matchDisplaySize = true
            )
        }
        Text(
            text = title,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.5f).color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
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
                SharedCoverStyle.lastSourceCorner = 8.dp
                // 记录来源 key：详情页据此与本卡封面配对
                OnlineAlbumObject.setSharedCoverKey(album.albumId, sharedKey)
                preloadScope.launch {
                    coroutineScope {
                        launch { preloadRawCover(context, album.coverUrl) }
                        launch { preloadAlbumBackdropColor(context, album.albumId, album.coverUrl) }
                    }
                    onAlbumClick(album)
                }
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
                SharedCoverStyle.lastSourceCorner = 8.dp
                preloadScope.launch {
                    coroutineScope {
                        launch { preloadRawCover(context, playlist.cover ?: "") }
                        launch {
                            preloadPlaylistBackdropColor(
                                context = context,
                                source = PlaylistSelection.Source.Recommend.name,
                                playlistId = playlistId,
                                coverUrl = playlist.cover
                            )
                        }
                    }
                    onPlaylistClick(playlist)
                }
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
    // 未开启时卡片为纯白/深灰，回退常规次级文字色。
    val subtitleColor = activeGradient?.cardSecondaryText
        ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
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
