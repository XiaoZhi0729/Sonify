package yos.music.player.ui.pages.discovery

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.ImageLoader
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import io.github.alexzhirkevich.cupertino.icons.CupertinoIcons
import io.github.alexzhirkevich.cupertino.icons.outlined.PersonCropCircle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.BottomBarLayoutLogic
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.HomeLayoutStore
import yos.music.player.data.libraries.HomeSectionId
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultAlbum
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.data.objects.DiscoveryObject
import yos.music.player.data.objects.KugouSyncCoordinator
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.objects.PersonalFmObject
import yos.music.player.data.objects.RankObject
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.KugouRank
import yos.music.player.data.repositories.KugouRecommendPlaylist
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.UI
import yos.music.player.ui.pages.RecommendCardItem
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineListItemDivider
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.navigation.cirro.LocalNavigationCallerLauncher
import yos.music.player.ui.navigation.cirro.navigationCaller
import yos.music.player.ui.navigation.cirro.rememberNavigationCaller
import yos.music.player.ui.navigation.preloadAlbumBackdropColor
import yos.music.player.ui.navigation.preloadPlaylistBackdropColor
import yos.music.player.ui.navigation.preloadRankBackdropColor
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.toUI
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.ShadowImage
import yos.music.player.ui.widgets.basic.SharedCoverStyle
import yos.music.player.ui.widgets.basic.SkeletonShimmer
import yos.music.player.ui.widgets.basic.LocalSonifyStablePaneWidthDp
import yos.music.player.ui.widgets.basic.bucketShadowImageDisplayPx
import yos.music.player.ui.widgets.basic.rememberSkeletonShimmer
import yos.music.player.ui.widgets.basic.AdaptiveWidthContainer
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.calculateAdaptiveImageLayout
import yos.music.player.ui.widgets.mochi.MochiSprings
import yos.music.player.ui.widgets.mochi.mochiHorizontalOverscroll
import yos.music.player.ui.widgets.mochi.rememberMochiPagerFlingBehavior

// Content rails retain the natural decay target; Pager still clamps it to the dataset bounds.
internal val DiscoveryRailSnapDistance = PagerSnapDistance.atMost(Int.MAX_VALUE)

/**
 * 主页（原 Discovery 升级）：单一内容首页，不再维护重复页面。
 *
 * 内容流节奏（从上到下）：
 *   最近播放    —— 单张全宽大卡（复用 RecommendCardItem 视觉语言），无数据则隐藏
 *   每日推荐    —— 横向分页多列歌曲（每列 4 首，复用 MusicList），无数据则隐藏
 *   精选歌单    —— 横向自适应歌单卡（最小 150dp）
 *   新歌精选    —— 横向分页多列歌曲（每列 4 首，复用 MusicList）
 *   本周新发行  —— 横向自适应专辑卡（最小 150dp）
 *   排行榜      —— 横向自适应榜单卡（最小 150dp）
 *
 * 各 Section 内部 UI / 卡片尺寸 / 横向滑动逻辑 / Header 箭头 / 间距均保持原 Discovery 不变。
 * 数据走现有 DiscoveryObject 状态，切 Tab 返回不重新请求。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Discovery(
    navController: NavController,
    onOpenSettings: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    onOpenOnlinePlaylist: ((PlaylistSelection) -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    // 所有轨道都和列表等宽。在手机上只做一次约束子组合，横排进入视口时直接使用同一宽度。
    // 平板仍由 AdaptiveWidthContainer 选取侧栏形变时的稳定窗格宽度。
    AdaptiveWidthContainer(Modifier.fillMaxSize()) { width ->
        CompositionLocalProvider(LocalSonifyStablePaneWidthDp provides width) {
            DiscoveryFeed(
                width, navController, onOpenSettings, onOpenSearch, onOpenOnlinePlaylist,
                sharedTransitionScope, animatedVisibilityScope
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
private fun DiscoveryFeed(
    width: Dp,
    navController: NavController,
    onOpenSettings: (() -> Unit)?,
    onOpenSearch: (() -> Unit)?,
    onOpenOnlinePlaylist: ((PlaylistSelection) -> Unit)?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?
) {
    val openSettings = onOpenSettings ?: { navController.toUI(UI.Settings.Main) }
    val openSearch = onOpenSearch ?: { NavGuard.run { navController.toUI(UI.Search) } }
    val openOnlinePlaylist = onOpenOnlinePlaylist ?: { selection: PlaylistSelection -> navController.navigate(selection.toRoute()) }
    val bottomBarTabs by BottomBarLayoutStore.tabs
    val showSearchShortcut = BottomBarLayoutLogic.shouldShowHomeSearchShortcut(bottomBarTabs)
    val rankList = DiscoveryObject.rankList
    val status = DiscoveryObject.status
    val newSongs = DiscoveryObject.newSongs
    val newAlbums = DiscoveryObject.newAlbums
    val newSongsStatus = DiscoveryObject.newSongsStatus
    val newAlbumsStatus = DiscoveryObject.newAlbumsStatus
    val recommendPlaylists = DiscoveryObject.recommendPlaylists
    val recommendPlaylistsStatus = DiscoveryObject.recommendPlaylistsStatus
    val everySongs = DiscoveryObject.everydayRecommendSongs
    val everyStatus = DiscoveryObject.everydayRecommendSongsStatus
    val vipSongs = DiscoveryObject.vipRecommendSongs
    val vipStatus = DiscoveryObject.vipRecommendSongsStatus
    val nicheSongs = DiscoveryObject.nicheTreasureSongs
    val nicheStatus = DiscoveryObject.nicheTreasureSongsStatus
    val scope = rememberCoroutineScope()

    // VIP 专属推荐点击：整列表进 Media3 队列，从被点击的 index 开始（URL 惰性解析）
    fun playVipRecommendAt(index: Int) {
        val songs = vipSongs.value
        if (index !in songs.indices) return
        val queue = songs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue)
        }
    }

    // 小众宝藏佳作点击：整列表进 Media3 队列，从被点击的 index 开始（URL 惰性解析）
    fun playNicheTreasureAt(index: Int) {
        val songs = nicheSongs.value
        if (index !in songs.indices) return
        val queue = songs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue)
        }
    }

    // 新歌点击：整列表进 Media3 队列，从被点击的 index 开始（URL 惰性解析）
    fun playNewSongsAt(index: Int) {
        val songs = newSongs.value
        if (index !in songs.indices) return
        val queue = songs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue)
        }
    }

    // 每日推荐点击：整列表进 Media3 队列，从被点击的 index 开始（URL 惰性解析）
    fun playEverydayRecommendAt(index: Int) {
        val songs = everySongs.value
        if (index !in songs.indices) return
        val queue = songs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue)
        }
    }

    // 数据加载全部交给 DiscoveryObject（进程级单飞 + 启动即预加载）：
    // 冷启动时 Application 已预加载各板块，页面仅在「已在主页根页再次点击主页 Tab」或「下拉」时执行全量刷新。
    val discoveryRevision = KugouSyncCoordinator.discoveryRevision.value
    val authVersion = KugouAccountState.authVersion
    val refreshing = remember("Discovery_refreshing") { mutableStateOf(false) }
    val lastRevision = remember("Discovery_lastRevision") { mutableStateOf(discoveryRevision) }

    fun refreshAll() = DiscoveryObject.refreshAll()

    LaunchedEffect(discoveryRevision, authVersion) {
        if (discoveryRevision == lastRevision.value) {
            // 首次组合或登录态变更：Application 可能还没发请求（或仅部分板块失败/鉴权已切换），
            // ensureFresh 按板块独立判断，已成功的板块不会重复打接口。
            DiscoveryObject.ensureFresh()
            // 私人电台的首拉也必须在这里触发。
            // 不能写在 PersonalFmHomeSection 里：那个 Composable 只在
            // hasData = songs.isNotEmpty() 时才被组合，空列表时永远不会执行，
            // 于是"没数据 → 不组合 → 永不拉取"形成死锁（真机实测停在 loading）。
            PersonalFmObject.ensureLoaded()
        } else {
            lastRevision.value = discoveryRevision
            refreshing.value = true
            refreshAll()
        }
    }

    // 仅在刷新期间观察完成信号，单个板块加载完成时不用重新组合整页。
    LaunchedEffect(refreshing.value) {
        if (refreshing.value) {
            snapshotFlow { DiscoveryObject.allSettled() }.first { it }
            refreshing.value = false
        }
    }

    val layout by HomeLayoutStore.sections
    val visibleSections = remember(layout) {
        layout.mapNotNull { if (it.visible) HomeSectionId.fromKey(it.id) else null }
    }
    // 提前准备约一个板块，并保留刚滚走的板块供回滑复用，避免常驻整页。
    val listStateBrowse = rememberLazyListState(
        cacheWindow = remember { LazyLayoutCacheWindow(ahead = 320.dp, behind = 320.dp) }
    )
    val fmVisible = remember(listStateBrowse) {
        derivedStateOf {
            val info = listStateBrowse.layoutInfo
            info.visibleItemsInfo.any { item ->
                item.key == "PersonalFmSection" && fmIntersectsViewport(
                    item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset
                )
            }
        }
    }
    val railLayout = remember(width) {
        calculateAdaptiveImageLayout(width, startPadding = 20.dp, endPadding = 20.dp)
    }
    val coverSizePx = with(LocalDensity.current) {
        bucketShadowImageDisplayPx(railLayout.itemSize.roundToPx())
    }
    DiscoveryCoverPreloads(visibleSections, railLayout.itemCount, coverSizePx)

    // 与各 slot 使用同一判据，只在可见板块的整体骨架开关变化时才通知页面。
    val anySectionPending by remember(visibleSections) {
        derivedStateOf {
            visibleSections.any { section ->
                when (section) {
                    HomeSectionId.VipRecommend -> sectionShowsSkeleton(vipSongs.value, vipStatus.value)
                    HomeSectionId.NicheTreasure -> sectionShowsSkeleton(nicheSongs.value, nicheStatus.value)
                    HomeSectionId.RecommendPlaylists -> sectionShowsSkeleton(recommendPlaylists.value, recommendPlaylistsStatus.value)
                    HomeSectionId.NewSongs -> sectionShowsSkeleton(newSongs.value, newSongsStatus.value)
                    HomeSectionId.NewAlbums -> sectionShowsSkeleton(newAlbums.value, newAlbumsStatus.value)
                    HomeSectionId.Rank -> sectionShowsSkeleton(rankList.value, status.value)
                    HomeSectionId.EverydayRecommend -> sectionShowsSkeleton(everySongs.value, everyStatus.value)
                    HomeSectionId.PersonalFm -> sectionShowsSkeleton(PersonalFmObject.songs.value, homeFmStatus())
                }
            }
        }
    }
    // 关闭要宽限一个完整退场时长：pending 变 false 时骨架还在跑 fadeOut
    // （80ms 延迟 + 280ms 淡出），动画若立刻销毁，退场途中扫光会突然定格。
    // 与之前删掉的「骨架延迟卸载」不同：这里只控制动画是否创建、不影响骨架显隐，
    // 因此不存在状态竞争（最坏情况只是动画多跑一会儿）。
    var shimmerEnabled by remember { mutableStateOf(anySectionPending) }
    LaunchedEffect(anySectionPending) {
        if (anySectionPending) {
            shimmerEnabled = true
        } else {
            kotlinx.coroutines.delay(400)
            shimmerEnabled = false
        }
    }
    val shimmer = rememberSkeletonShimmer(enabled = shimmerEnabled)

    val renderSections: LazyListScope.() -> Unit = {
                if (visibleSections.isEmpty()) {
                    item("HomeEmpty") {
                        HomeEmptyState(onEdit = openSettings)
                    }
                } else {
                    visibleSections.forEachIndexed { sectionIndex, cfg ->
                        // 启动浮现的第几块：0 是大标题，所以板块从 1 起。
                        val revealIndex = sectionIndex + 1
                        when (cfg) {
        // ① VIP 专属推荐横向大卡列表（取色模糊背景，无数据走骨架屏）
                            HomeSectionId.VipRecommend -> item("VipRecommendSection", contentType = "home_vip") {
            DiscoverySectionSlot(
                hasData = vipSongs.value.isNotEmpty(),
                status = vipStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                emptyText = stringResource(id = R.string.vip_recommend_empty),
                skeleton = { HomeSkeletonRecommendCardRail(shimmer) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.home_vip_recommend_title),
                        onClick = { navController.toUI(UI.VipRecommendDetail) }
                    )
                    VipRecommendRail(
                        songs = vipSongs.value,
                        onSongClick = { playVipRecommendAt(it) }
                    )
                }
            }
        }

        // ② 私人电台：无卡片边界的提取色板块（玻璃卡 + 圆形封面横排）
        //
        // 与其它板块不同的是它自己画标题行（DiscoverySectionHeader），因为色域必须
        // 从标题下方就开始，而统一的 discover 槽位会在内容和标题之间插 24dp 间距，
        // 那会让色域与标题之间出现一条明显的断层——正是这次要消除的"卡片感"。
                            HomeSectionId.PersonalFm -> item("PersonalFmSection", contentType = "home_fm") {
            DiscoverySectionSlot(
                hasData = PersonalFmObject.songs.value.isNotEmpty(),
                status = homeFmStatus(),
                shimmer = shimmer,
                revealIndex = revealIndex,
                // 未登录时给引导文案（抄 PersonalFmDetail 的同款分支）；
                // 真错误交给 slot 自己的 error 分支，这里返回 null 不重复画一行。
                emptyText = fmEmptyText(
                    loggedIn = KugouAccountState.isLoggedIn,
                    error = PersonalFmObject.loadError.value,
                    empty = stringResource(id = R.string.personal_fm_empty),
                    hint = stringResource(id = R.string.personal_fm_login_hint)
                ),
                skeleton = { HomeSkeletonPersonalFm(shimmer) }
            ) {
                PersonalFmHomeSection(
                    onOpenDetail = { navController.toUI(UI.PersonalFmDetail) },
                    isVisible = { fmVisible.value }
                )
            }
        }

        // ③ 每日推荐（样式与「新歌精选」一致：横向分页多列歌曲行；空态/报错不再静默消失）
                            HomeSectionId.EverydayRecommend -> item("EverydayRecommendSection", contentType = "home_songs") {
            DiscoverySectionSlot(
                hasData = everySongs.value.isNotEmpty(),
                status = everyStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                emptyText = stringResource(id = R.string.everyday_recommend_empty),
                onRetry = { DiscoveryObject.loadEverydayRecommendSongs() },
                skeleton = { HomeSkeletonSongColumn(shimmer) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.home_everyday_recommend_title),
                        onClick = { navController.toUI(UI.EverydayRecommendDetail) }
                    )
                    DiscoveryPagedSongColumns(everySongs.value) { playEverydayRecommendAt(it) }
                }
            }
        }

        // ④ 小众宝藏佳作（左侧竖向封面 + 右侧 Music Story 提取色排版）
                            HomeSectionId.NicheTreasure -> item("NicheTreasureSection", contentType = "home_story") {
            DiscoverySectionSlot(
                hasData = nicheSongs.value.isNotEmpty(),
                status = nicheStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                emptyText = stringResource(id = R.string.niche_treasure_empty),
                skeleton = { HomeSkeletonNicheTreasureRail(shimmer) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.home_niche_treasure_title),
                        onClick = { navController.toUI(UI.NicheTreasureDetail) }
                    )
                    NicheTreasureRail(
                        songs = nicheSongs.value,
                        onSongClick = { playNicheTreasureAt(it) }
                    )
                }
            }
        }

        // ③ 精选歌单
                            HomeSectionId.RecommendPlaylists -> item("RecommendPlaylistSection", contentType = "home_squares") {
            DiscoverySectionSlot(
                hasData = recommendPlaylists.value.isNotEmpty(),
                status = recommendPlaylistsStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                emptyText = stringResource(id = R.string.discovery_recommend_playlists_empty),
                skeleton = { HomeSkeletonCardRail(shimmer, AlbumCardCoverToTitleGap) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.discovery_recommend_playlists_title),
                        onClick = { navController.toUI(UI.RecommendPlaylistsDetail) }
                    )

                    Box(Modifier.fillMaxWidth()) {
                        val pagerState = rememberPagerState(pageCount = { recommendPlaylists.value.size })

                        HorizontalPager(
                            state = pagerState,
                            flingBehavior = rememberMochiPagerFlingBehavior(
                                state = pagerState,
                                pagerSnapDistance = DiscoveryRailSnapDistance
                            ),
                            pageSize = PageSize.Fixed(railLayout.pageSize),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
                            key = { recommendPlaylists.value[it].globalCollectionId },
                            beyondViewportPageCount = 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .mochiHorizontalOverscroll()
                        ) { page ->
                            val playlist = recommendPlaylists.value[page]
                            RecommendPlaylistCard(
                                playlist,
                                modifier = Modifier.width(railLayout.itemSize),
                                targetSizePx = coverSizePx,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            ) {
                                openOnlinePlaylist(
                                    PlaylistSelection(
                                        source = PlaylistSelection.Source.Recommend,
                                        id = playlist.globalCollectionId,
                                        sourceGid = playlist.globalCollectionId,
                                        name = playlist.name,
                                        cover = playlist.artworkUrl,
                                        songCount = DiscoveryObject.recommendPlaylistSongCounts[playlist.globalCollectionId]
                                            ?: playlist.songCount
                                            ?: 0,
                                        intro = playlist.intro
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

                            HomeSectionId.NewSongs -> item("NewSongsSection", contentType = "home_songs") {
            DiscoverySectionSlot(
                hasData = newSongs.value.isNotEmpty(),
                status = newSongsStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                skeleton = { HomeSkeletonSongColumn(shimmer) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    // Header 复用 DiscoverySectionHeader（20sp Bold + chevron「>」），
                    // 整行点击进入完整新歌列表页（不显示「查看全部」文字）。
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.discovery_new_songs_title),
                        onClick = { navController.toUI(UI.NewSongsDetail) }
                    )
                    DiscoveryPagedSongColumns(newSongs.value) { playNewSongsAt(it) }
                }
            }
        }

                            HomeSectionId.NewAlbums -> item("NewAlbumsSection", contentType = "home_squares") {
            DiscoverySectionSlot(
                hasData = newAlbums.value.isNotEmpty(),
                status = newAlbumsStatus.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                skeleton = { HomeSkeletonCardRail(shimmer, AlbumCardCoverToTitleGap) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.discovery_new_albums_title),
                        onClick = { navController.toUI(UI.NewAlbumsDetail) }
                    )

                    Box(Modifier.fillMaxWidth()) {
                        val pagerState = rememberPagerState(pageCount = { newAlbums.value.size })

                        HorizontalPager(
                            state = pagerState,
                            flingBehavior = rememberMochiPagerFlingBehavior(
                                state = pagerState,
                                pagerSnapDistance = DiscoveryRailSnapDistance
                            ),
                            pageSize = PageSize.Fixed(railLayout.pageSize),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
                            key = { newAlbums.value[it].albumId },
                            beyondViewportPageCount = 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .mochiHorizontalOverscroll()
                        ) { page ->
                            val album = newAlbums.value[page]
                            NewAlbumCard(
                                album,
                                modifier = Modifier.width(railLayout.itemSize),
                                targetSizePx = coverSizePx,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            ) {
                                NavGuard.run {
                                    OnlineAlbumObject.setSelected(album)
                                    navController.navigate(UI.onlineAlbumRoute(album.albumId))
                                }
                            }
                        }
                    }
                }
            }
        }

                            HomeSectionId.Rank -> item("RankSection", contentType = "home_squares") {
            DiscoverySectionSlot(
                hasData = rankList.value.isNotEmpty(),
                status = status.value,
                shimmer = shimmer,
                revealIndex = revealIndex,
                skeleton = { HomeSkeletonCardRail(shimmer) }
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                ) {
                    DiscoverySectionHeader(
                        title = stringResource(id = R.string.discovery_rank_title),
                        onClick = { navController.toUI(UI.RankListDetail) }
                    )

                    Box(Modifier.fillMaxWidth()) {
                        val pagerState = rememberPagerState(pageCount = { rankList.value.size })

                        HorizontalPager(
                            state = pagerState,
                            flingBehavior = rememberMochiPagerFlingBehavior(
                                state = pagerState,
                                pagerSnapDistance = DiscoveryRailSnapDistance
                            ),
                            pageSize = PageSize.Fixed(railLayout.pageSize),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
                            key = { rankList.value[it].rankId },
                            beyondViewportPageCount = 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .mochiHorizontalOverscroll()
                        ) { page ->
                            val rank = rankList.value[page]
                            RankCardItem(
                                rank,
                                modifier = Modifier.width(railLayout.itemSize),
                                targetSizePx = coverSizePx,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope
                            ) {
                                RankObject.setSelected(rank)
                                navController.toUI(UI.RankDetail)
                            }
                        }
                    }
                }
            }
        }
                        }
                    }
                }
    }

    Title(
        title = stringResource(id = R.string.page_home_title),
        // 启动浮现第 0 块：大标题最先上浮。
        revealIndex = 0,
        onBack = null,
        stableWidthDuringSidebarMorph = true,
        rightBarIcon = {
            AnimatedVisibility(
                visible = showSearchShortcut,
                enter = fadeIn(tween(180)) +
                    scaleIn(initialScale = 0.82f, animationSpec = MochiSprings.smooth(260)) +
                    expandHorizontally(
                        expandFrom = Alignment.End,
                        clip = false,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                exit = fadeOut(tween(140)) +
                    scaleOut(targetScale = 0.82f, animationSpec = tween(160)) +
                    shrinkHorizontally(
                        shrinkTowards = Alignment.End,
                        clip = false,
                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                    )
            ) {
                TitleBarIcon(
                    painter = painterResource(id = R.drawable.ic_uitabbar_search),
                    iconSize = 20.dp,
                    contentDescription = stringResource(id = R.string.page_search_title),
                    onBack = openSearch
                )
            }
            TitleBarIcon(
                icon = Icons.Filled.MoreVert,
                onBack = openSettings
            )
        },
        topRightIcon = null,
        onTopRightIcon = null,
        onRefresh = {
            refreshing.value = true
            refreshAll()
        },
        refreshing = refreshing.value,
        extraTopPadding = 37.dp,
        listState = listStateBrowse
    ) {
        item("TopDivider", contentType = "home_divider") {
            // 顶部标题栏下方细分割线（对齐 Apple Music 标题区与内容的细分隔）
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp)
                    .height(0.5.dp)
                    .background((Color.Black withNight Color.White).copy(alpha = 0.2f))
            )
        }

        renderSections()
    }
}

private fun homeFmStatus(): String = when {
    PersonalFmObject.loadError.value != null -> "error:" + PersonalFmObject.loadError.value
    PersonalFmObject.songs.value.isNotEmpty() -> "ok"
    PersonalFmObject.loading.value -> "loading"
    else -> "empty"
}

/**
 * 主页板块的统一外壳：**有数据 → 真实内容；无数据 → 骨架 / 空态 / 错误**。
 *
 * 数据到达时的完整动效是两段错峰：**内容渐入（220ms）→ 骨架延迟 80ms 后淡出（280ms）**。
 * 骨架退场时内容已接近全亮，避免"两者都半透明、页面底色透出一截发灰"。
 *
 * 四处刻意的取舍：
 *  1. 内容**立刻组合**（封面即刻开始解码），只是 alpha 从 0 渐入；灰块叠在上面同步退场，
 *     视觉上是"内容从灰块底下浮现"，没有硬切。
 *  2. 淡出结束后骨架**离开组合**，真实内容外面不留任何常驻容器——用 Crossfade 的话
 *     `AnimatedContent` 会永久包在内容外面，且 fadeIn/fadeOut 静止时仍带 alpha 图层
 *     （正是本项目反复处理的 `alpha caused saveLayer`）。
 *  3. 内容淡入用 `CompositingStrategy.ModulateAlpha`，不是默认 Auto：子树里的
 *     `ShadowImage` / `RecommendCardItem` 用 `BlendMode.Overlay` 画描边（它们的底在自己的
 *     Offscreen 层内，父级 alpha 不会破坏混合），但默认 Auto 会为父级建一个全屏离屏缓冲，
 *     就是 `AppTabsShell` 记过的 `alpha caused saveLayer` 开销。ModulateAlpha 把 alpha
 *     乘进每条绘制指令、不开层。
 *  4. 动画只在"正在淡入"期间挂 layer，结束后 Modifier 链与无动画时完全一致——
 *     多挂一个 DrawModifierNode 会改变图层合并与脏区传播的拓扑，静止态不该赌观感。
 *
 * error 且无旧数据 → 复用 [OnlineStatusItem] 的错误行。历史上这几个板块失败是彻底静默的
 * （整段消失，用户分不清"没内容"还是"断网"）。empty 只在调用方给了 [emptyText] 时提示，
 * 其余保持旧行为（静默隐藏）。
 */
@Composable
private fun DiscoverySectionSlot(
    hasData: Boolean,
    status: String,
    shimmer: SkeletonShimmer,
    skeleton: @Composable () -> Unit,
    emptyText: String? = null,
    // 启动浮现的第几块（null = 不参与，用于非主页调用点）
    revealIndex: Int? = null,
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val failed = status.startsWith("error:")
    val empty = status == "empty"
    // 这个板块此刻是否该显示骨架（与页面顶层的 anySectionPending 用同一个判据）
    val pending = sectionShowsSkeleton(hasData, status)

    // 内容淡入：首帧初值取当前 hasData。
    //
    // 固定写 0f 会让"从别的 Tab 切回主页"时内容凭空淡入一次（组合是新建的，
    // 但用户看到的是已有内容）。取初值即"已有数据就直接 1f"，回访不补跑动画。
    // 滚回已有数据的板块时，不创建永远停在 1f 的动画对象和协程。
    val contentAlpha = remember { if (hasData) null else Animatable(0f) }
    // 只在动画期间挂 alpha layer：true/false 各变一次（仅两次重组），
    // 静止态不保留任何额外的绘制节点。
    var contentAnimating by remember { mutableStateOf(false) }
    if (hasData && contentAlpha != null) {
        LaunchedEffect(contentAlpha) {
            if (contentAlpha.value < 1f) {
                contentAnimating = true
                try {
                    contentAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                } finally {
                    contentAnimating = false
                }
            }
        }
    }

    Box(Modifier.fillMaxWidth().then(
        if (revealIndex != null) yos.music.player.ui.launch.launchRevealModifier(revealIndex)
        else Modifier
    )) {
        val contentModifier = if (contentAnimating && contentAlpha != null) {
            Modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = contentAlpha.value
            }
        } else {
            Modifier
        }
        Box(contentModifier) {
            when {
                hasData -> content()
                failed -> OnlineStatusItem(
                    status = status,
                    loadingText = stringResource(id = R.string.online_playlists_loading),
                    emptyText = emptyText.orEmpty(),
                    modifier = if (onRetry != null) Modifier.clickable(onClick = onRetry) else Modifier
                )
                empty && emptyText != null -> OnlineStatusItem(
                    status = status,
                    loadingText = stringResource(id = R.string.online_playlists_loading),
                    emptyText = emptyText,
                    modifier = if (onRetry != null) Modifier.clickable(onClick = onRetry) else Modifier
                )
            }
        }
        // 无骨架时不构建整套 Transition。退场和中途反向仍由同一个动画状态处理。
        val skeletonState = remember { MutableTransitionState(pending) }
        skeletonState.targetState = pending
        if (pending || !skeletonState.isIdle) {
            AnimatedVisibility(
                visibleState = skeletonState,
                enter = fadeIn(tween(120)),
                // 延迟 80ms，内容先亮起来，骨架再退。
                exit = fadeOut(tween(280, delayMillis = 80, easing = FastOutSlowInEasing))
            ) {
                HomeSkeletonSection(shimmer = shimmer, content = skeleton)
            }
        }
    }
}

/**
 * 板块是否显示骨架：无数据、且不是因为「已报错」或「上游明确返回空」而空。
 *
 * 页面顶层用它决定扫光动画是否该存在，[DiscoverySectionSlot] 用它决定骨架是否该出现——
 * 两处必须是同一个函数，否则动画与骨架会脱节（数据全到位后动画还在空转）。
 */
internal fun sectionShowsSkeleton(hasData: Boolean, status: String): Boolean =
    !hasData && status != "empty" && !status.startsWith("error:")

internal fun sectionShowsSkeleton(items: List<*>, status: String): Boolean =
    sectionShowsSkeleton(items.isNotEmpty(), status)

internal data class DiscoverySongColumnsLayout(
    val columnsPerViewport: Int,
    val pageWidth: Dp,
    val columnEndGap: Dp
)

/**
 * 计算主页横向分页歌曲列（每日推荐 / 新歌精选）在给定容器宽度下的列数与每列宽度：
 * - 手机竖屏保持单列（pageWidth = containerWidth - 59dp），与原版完全一致；
 * - 平板 / 横屏等宽屏按至少 260dp/列自适应拆成 2~3 列，列间保留 14dp 间距；
 * - startInset(20) + columns * pageWidth + endInset(39) = containerWidth → 吸附等式成立。
 */
internal fun calculateDiscoverySongColumnsLayout(
    containerWidth: Dp,
    startInset: Dp = 20.dp,
    endInset: Dp = 39.dp,
    minColumnWidth: Dp = 260.dp,
    maxColumns: Int = 3,
    multiColumnGap: Dp = 14.dp
): DiscoverySongColumnsLayout {
    val availableWidth = (containerWidth - startInset - endInset).coerceAtLeast(100.dp)
    val columns = (availableWidth / minColumnWidth).toInt().coerceIn(1, maxColumns)
    val pageWidth = (availableWidth / columns).coerceAtLeast(100.dp)
    val columnEndGap = if (columns > 1) multiColumnGap else 0.dp
    return DiscoverySongColumnsLayout(
        columnsPerViewport = columns,
        pageWidth = pageWidth,
        columnEndGap = columnEndGap
    )
}

/**
 * 横向分页多列歌曲（新歌精选 / 每日推荐共用）：HorizontalPager 松手吸附，
 * 与排行榜/新专辑/精选歌单同款手感。
 *   每列固定 4 首，使用传入的完整 [songs]；
 *   MusicList horizontalPadding=0 → 封面左边缘 = startInset = 20dp = Header；
 *   手机单列时 pageWidth = maxWidth - 59（第二列在屏幕右侧露出 39dp）；
 *   平板 / 横屏时一屏显示 2~3 列（[calculateDiscoverySongColumnsLayout]），
 *   列间通过 columnEndGap 留出 14dp 呼吸感，同时保持 snap 吸附等式成立。
 *   verticalAlignment = Top：末列不足 4 首时贴左上，不垂直居中。
 */
@Composable
private fun DiscoveryPagedSongColumns(
    songs: List<KugouNewSong>,
    onSongClick: (Int) -> Unit
) {
    val songsPerColumn = 4
    val columnCount = (songs.size + songsPerColumn - 1) / songsPerColumn
    val pagerState = rememberPagerState(pageCount = { columnCount })

    val startInset = 20.dp
    val endInset = 39.dp

    AdaptiveWidthContainer(Modifier.fillMaxWidth()) { containerWidth ->
        val layout = calculateDiscoverySongColumnsLayout(
            containerWidth = containerWidth,
            startInset = startInset,
            endInset = endInset
        )

        HorizontalPager(
            state = pagerState,
            flingBehavior = rememberMochiPagerFlingBehavior(
                state = pagerState,
                pagerSnapDistance = DiscoveryRailSnapDistance
            ),
            pageSize = PageSize.Fixed(layout.pageWidth),
            // 将 20dp 左侧留白内移进每列 MusicList 的 startPadding（给收藏星标留槽，零裁切）：
            // 第 0 列封面仍稳稳落在 x=20dp，右侧下列封面露边仍为 (59-20)=39dp，吸附等式完全不变。
            contentPadding = PaddingValues(start = 0.dp, end = startInset + endInset),
            // foundation 1.7.0-beta07 默认 CenterVertically → 末页不足 4 首会垂直居中；
            // 显式 Top 使所有页面统一顶部对齐。
            verticalAlignment = Alignment.Top,
            key = { "${KugouRepository.onlineMediaId(songs[it * songsPerColumn].hash)}-$it" },
            beyondViewportPageCount = 0,
            modifier = Modifier
                .fillMaxWidth()
                .mochiHorizontalOverscroll()
        ) { page ->
            Column(
                Modifier.fillMaxWidth()
            ) {
                repeat(songsPerColumn) { row ->
                    val globalIndex = page * songsPerColumn + row
                    if (globalIndex >= songs.size) return@repeat
                    val song = songs[globalIndex]
                    val music = remember(song) { KugouRepository.toDisplayMediaItem(song) }
                    MusicList(
                        music,
                        startPadding = startInset,
                        endPadding = 0.dp,
                        enableSwipeRight = false
                    ) {
                        onSongClick(globalIndex)
                    }
                    if (row < songsPerColumn - 1 && globalIndex + 1 < songs.size) {
                        OnlineListItemDivider(startPadding = 88.dp, endPadding = 12.dp)
                    }
                }
            }
        }
    }
}

/**
 * 榜单方卡（LocalAlbums AlbumItems 同构）：150dp 宽方卡，
 * ShadowImage(7dp 圆角) + 14sp 榜名 + 13sp 曲目数副标题。
 * 「排行榜大全」Grid 页复用时传 [modifier] = fillMaxWidth（默认 150dp 横滑卡宽）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun RankCardItem(
    rank: KugouRank,
    modifier: Modifier = Modifier.width(150.dp),
    targetSizePx: Int = 0,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(rank.rankId, rank.coverUrl) {
        kotlinx.coroutines.delay(150)
        preloadRankBackdropColor(context, rank.rankId, rank.coverUrl)
    }
    val callerKey = "rank/${rank.rankId}"
    val caller = rememberNavigationCaller(
        cornerRadius = 7.dp,
        key = callerKey,
    )
    val callerLauncher = LocalNavigationCallerLauncher.current
    Column(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (callerLauncher != null) {
                    callerLauncher.openFromCaller(caller, callerKey) { onClick() }
                } else {
                    onClick()
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .navigationCaller(caller)
        ) {
            ShadowImage(
                dataLambda = { rank.coverUrl.takeIf { it.isNotEmpty() } },
                contentDescription = rank.name,
                modifier = Modifier.fillMaxSize(),
                shadowAlpha = 0f,
                cornerRadius = 7.dp,
                imageQuality = ImageQuality.HIGH,
                matchDisplaySize = true,
                targetSizePx = targetSizePx,
                clipCorners = false
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = rank.name,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.9f)
        )
        if (rank.songCount > 0) {
            Text(
                text = "${rank.songCount} " + stringResource(id = R.string.online_playlists_song_unit),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.6f).color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 统一 Section Header：20sp Bold 标题 + 右侧简洁 chevron「>」。
 * chevron 图标盒 24dp（圆头描边画法，转角/端头圆角，可见尺寸约 16dp，略小于 20sp 标题），
 * 距标题 4dp 空隙（图标内左侧另留约 1dp）。
 * 传入 [onClick] 时整行（标题 + 箭头）可点击，进入该栏目的「查看全部」页，
 * 与「最近播放」Header 的整行点击行为一致。
 */
@Composable
internal fun DiscoverySectionHeader(title: String, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 20.sp
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * 新专辑方卡（与 RankCardItem 同构）：150dp 宽方卡，
 * ShadowImage(7dp 圆角) + 14sp 专辑名 + 13sp 歌手副标题。
 * 「本周新发行大全」Grid 页复用时传 [modifier] = fillMaxWidth。
 */
@Composable
internal fun NewAlbumCard(
    album: KugouNewAlbum,
    modifier: Modifier = Modifier.width(150.dp),
    targetSizePx: Int = 0,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(album.albumId, album.coverUrl) {
        kotlinx.coroutines.delay(150)
        preloadAlbumBackdropColor(context, album.albumId, album.coverUrl)
    }
    val sharedKey = "album/online/${album.albumId}"
    val caller = rememberNavigationCaller(
        cornerRadius = 7.dp,
        key = sharedKey,
    )
    val callerLauncher = LocalNavigationCallerLauncher.current
    Column(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            SharedCoverStyle.lastSourceCorner = 7.dp
            OnlineAlbumObject.setSharedCoverKey(album.albumId, sharedKey)
            if (callerLauncher != null) {
                callerLauncher.openFromCaller(caller, sharedKey) { onClick() }
            } else {
                onClick()
            }
        }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .navigationCaller(caller)
        ) {
            ShadowImage(
                dataLambda = { album.coverUrl.takeIf { it.isNotEmpty() } },
                contentDescription = album.name,
                modifier = Modifier.fillMaxSize(),
                shadowAlpha = 0f,
                cornerRadius = 7.dp,
                imageQuality = ImageQuality.HIGH,
                matchDisplaySize = true,
                targetSizePx = targetSizePx,
                clipCorners = false
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = album.name,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.9f)
        )
        Text(
            text = album.singerName,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.6f).color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 精选歌单方卡（与 RankCardItem 同构）：150dp 宽方卡，
 * ShadowImage(7dp 圆角) + 14sp 歌单名 + 13sp 歌曲数副标题。
 * 「精选歌单大全」Grid 页复用时传 [modifier] = fillMaxWidth。
 */
@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun RecommendPlaylistCard(
    playlist: KugouRecommendPlaylist,
    modifier: Modifier = Modifier.width(150.dp),
    targetSizePx: Int = 0,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onClick: () -> Unit
) {
    val id = playlist.globalCollectionId
    val sourceCount = playlist.songCount
    val cachedCount by remember(id) {
        derivedStateOf { DiscoveryObject.recommendPlaylistSongCounts[id] }
    }
    val count = cachedCount ?: sourceCount

    LaunchedEffect(id, sourceCount) {
        if (sourceCount != null) {
            if (!DiscoveryObject.recommendPlaylistSongCounts.containsKey(id)) {
                DiscoveryObject.recommendPlaylistSongCounts[id] = sourceCount
            }
            return@LaunchedEffect
        }
        if (DiscoveryObject.recommendPlaylistSongCounts.containsKey(id) ||
            DiscoveryObject.recommendPlaylistSongCountRequests.containsKey(id)
        ) {
            return@LaunchedEffect
        }
        DiscoveryObject.recommendPlaylistSongCountRequests[id] = true
        try {
            KugouRepository.getRecommendPlaylistSongCount(id)
                .getOrNull()
                ?.let { resolved -> DiscoveryObject.recommendPlaylistSongCounts[id] = resolved }
        } finally {
            DiscoveryObject.recommendPlaylistSongCountRequests.remove(id)
        }
    }

    val context = LocalContext.current
    LaunchedEffect(id, playlist.artworkUrl) {
        kotlinx.coroutines.delay(150)
        preloadPlaylistBackdropColor(
            context = context,
            source = PlaylistSelection.Source.Recommend.name,
            playlistId = id,
            coverUrl = playlist.artworkUrl
        )
    }
    val callerKey = "playlist/${PlaylistSelection.Source.Recommend.name}/${playlist.globalCollectionId}"
    val caller = rememberNavigationCaller(
        cornerRadius = 7.dp,
        key = callerKey,
    )
    val callerLauncher = LocalNavigationCallerLauncher.current
    Column(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (callerLauncher != null) {
                    callerLauncher.openFromCaller(caller, callerKey) { onClick() }
                } else {
                    onClick()
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .navigationCaller(caller)
        ) {
            ShadowImage(
                dataLambda = { playlist.artworkUrl.takeIf { it.isNotEmpty() } },
                contentDescription = playlist.name,
                modifier = Modifier.fillMaxSize(),
                shadowAlpha = 0f,
                cornerRadius = 7.dp,
                imageQuality = ImageQuality.HIGH,
                matchDisplaySize = true,
                targetSizePx = targetSizePx,
                clipCorners = false
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = playlist.name,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.9f)
        )
        if (count != null) {
            Text(
                text = "$count " + stringResource(id = R.string.online_playlists_song_unit),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.6f).color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 主页全部板块被隐藏时的空状态：提示 + 直接进入编辑态。 */
@Composable
private fun HomeEmptyState(onEdit: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.home_empty_hint),
            fontSize = 15.sp,
            modifier = Modifier.alpha(0.5f)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(id = R.string.home_empty_action),
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(YosRoundedCornerShape(20.dp))
                .clickable(onClick = onEdit)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
    }
}
