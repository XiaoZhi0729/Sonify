package yos.music.player.ui.pages.discovery

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import yos.music.player.ui.widgets.dropdown.isDropdownDarkTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import yos.music.player.ui.pages.library.playlists.PlayActionRowMotion
import yos.music.player.ui.pages.library.playlists.PlaylistEmptyState
import yos.music.player.ui.pages.library.playlists.SearchFieldExpandedHeight
import yos.music.player.ui.pages.library.playlists.filterTracks
import yos.music.player.ui.pages.library.playlists.rememberPageSearch
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import yos.music.player.ui.widgets.basic.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.basic.AlbumTrackSkeleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.CollectedAlbumsObject
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.objects.OnlineAlbumCache
import yos.music.player.data.repositories.AlbumArtist
import yos.music.player.data.repositories.KugouAlbumDetail
import yos.music.player.ui.UI
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.navigation.ArtistArtworkColors
import yos.music.player.ui.navigation.ArtistPageAppearance
import yos.music.player.ui.navigation.LocalBackdropSecondaryText
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.artistSecondaryTextStyle
import yos.music.player.ui.navigation.artworkContentColor
import yos.music.player.ui.navigation.accentTintOf
import yos.music.player.ui.navigation.rememberAlbumBackdropColors
import yos.music.player.ui.navigation.rememberArtistBackdropColors
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextSource
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.pages.library.AlbumTrackRow
import yos.music.player.ui.pages.library.AlbumTrackRowWide
import yos.music.player.ui.pages.library.DetailIntro
import yos.music.player.ui.pages.library.DetailPageHeader
import yos.music.player.ui.pages.library.DetailSortMenuItems
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.pages.library.buildAlphabetIndexedItems
import yos.music.player.ui.pages.library.artists.ArtistCollectButton
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.coverScrollMotion
import yos.music.player.ui.widgets.basic.coverTitleFade
import yos.music.player.ui.widgets.basic.rememberCoverScrollMotion
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitleBarAccentTint
import yos.music.player.ui.widgets.basic.LocalTitlePageBackdrop
import yos.music.player.ui.widgets.basic.LocalTitlePageColor
import yos.music.player.ui.widgets.basic.enterCoverCorner
import yos.music.player.ui.widgets.basic.ShadowImage
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBar
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import yos.music.player.ui.widgets.basic.TitleOverlayHostSlot
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.basic.rememberAlpha
import yos.music.player.ui.widgets.basic.rememberBarBackgroundVisible
import yos.music.player.ui.widgets.basic.rememberContentFadeAlpha
import yos.music.player.ui.widgets.basic.rememberIndexScrollOffsetPx
import yos.music.player.ui.widgets.basic.rememberShowSmallTitle
import yos.music.player.ui.widgets.basic.rememberSkeletonShimmerForPage
import yos.music.player.ui.widgets.basic.rememberTitleBackdrop
import yos.music.player.ui.widgets.basic.scrollToIndexedItem
import com.kyant.backdrop.backdrops.layerBackdrop
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.dropdown.LiquidGlassDropdownMenuItem
import yos.music.player.ui.widgets.dropdown.TitleBarGlassMenu
import yos.music.player.ui.widgets.mochi.IndexedListResult
import yos.music.player.ui.widgets.mochi.MochiIndexBar
import yos.music.player.ui.navigation.popBackStackSafely

/**
 * 在线专辑详情页（结构对齐 AlbumInfo / RankDetail / OnlinePlaylistDetail 详情模板）。
 *
 * 数据链：KugouRepository.getAlbumDetail(albumId) → GET /album/detail（头部元数据）
 *         + KugouRepository.getAlbumSongs(albumId) → GET /album/songs 分页拉全量。
 * 播放链（整列表）：全部歌曲映射为队列用 YosMediaItem（uri 为占位符，真实 URL
 * 由播放器惰性解析）→ 现有 MediaController.prepare(clicked, 完整列表) → Media3 队列。
 *
 * 说明：本地 AlbumInfo 以「本地专辑名 → MusicLibrary.Album[albumName]」为数据源，
 * 无法直接承载「albumId → /album/songs」的在线专辑；故按 OnlinePlaylistDetail 同款
 * 既有模式新建本页，并完整复用 AlbumInfo 的视觉组件（ShadowImage/NormalButton/AlbumTrackRow/分割线）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun OnlineAlbumDetail(
    navController: NavController,
    albumId: String = "",
    sourceArtistId: String? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    // 本条目在返回栈里的 id：用于向 ArtistPageAppearance 注册底栏遮罩色
    // （与歌手页同机制，转场进度取本页自身进出场）。
    entryId: String = "",
    scrimTransition: PageScrimTransition? = null
) {
    // 按路由里的 albumId 取本页专辑：多层堆叠时各自解析自己的那一张，
    // 不再共用「最后选中」的全局槽（否则返回时全部变成最新那张）。
    val album = OnlineAlbumObject.album(albumId)

    if (album == null) {
        // 边界：无选中专辑（如进程重建后 holder 丢失）
        Title(
            title = stringResource(id = R.string.discovery_new_albums_title),
            onBack = { navController.popBackStackSafely() }
        ) {
            item("NoAlbum") {
                Text(
                    text = stringResource(id = R.string.online_album_detail_missing),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .alpha(0.6f)
                )
            }
        }
        return
    }

    val detail = remember("OnlineAlbumDetail_detail") {
        mutableStateOf<KugouAlbumDetail?>(null)
    }
    val tracks = remember("OnlineAlbumDetail_tracks") {
        mutableStateOf<List<KugouNewSong>>(emptyList())
    }
    // 酷狗接口可能返回重复 FileHash，item key 按出现序号唯一化。
    // items 与 keys 派生自同一次读取（约定见 LazyItemKeys.kt）
    val trackItems = tracks.value
    val songKeys = remember(trackItems) { lazyItemKeys(trackItems) { it.hash } }
    // 与 tracks 同步的队列映射（占位符 URI，入队零网络请求）
    val queue = remember("OnlineAlbumDetail_queue") {
        mutableStateOf<List<YosMediaItem>>(emptyList())
    }
    // "loading" | "ok" | "empty" | "error:<msg>"
    val status = remember("OnlineAlbumDetail_status") { mutableStateOf("loading") }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    // ---- 加入资料库（收藏专辑） ----
    // 收藏 = 酷狗账号下一条 source=2 的「专辑收藏」条目（/playlist/add type=1&source=2），
    // 属于账号云端数据（官方 App 同账号可见）。状态来自 CollectedAlbumsObject
    // （MMKV 快照 + /user/playlist），点击乐观翻转，失败回滚并提示。
    val account = KugouAccountState
    val collected = CollectedAlbumsObject.contains(album.albumId, album.name)
    var collectBusy by remember("OnlineAlbumDetail_collectBusy") { mutableStateOf(false) }
    // 列表还没加载完时按钮先禁用（半透明），避免「先 + 后 ✓」的闪变。
    // 未登录时保持可点：点它去登录页。
    val collectReady = !account.isLoggedIn || CollectedAlbumsObject.loaded.value

    fun toggleCollect() {
        if (collectBusy) return
        if (!account.isLoggedIn) {
            navController.navigate(UI.Settings.KugouLogin)
            return
        }
        // 收藏列表还没落地时直接忽略：此时 collected 是错的（恒 false），
        // 点下去会发出与真实状态相反的请求。
        // 注意**不要**把它做成菜单项的 enabled=false —— 菜单的按压高亮由面板手势层
        // 按 enabled 过滤（DropdownPanelDragSelect.hitTest 里 `it.enabled &&`），
        // 一旦禁用就连按下去的半透明遮罩都没有，读起来像「这个菜单项坏了」。
        if (!collectReady) return
        val target = album
        val wasCollected = collected
        // 收藏接口需要 artistId；详情接口没回来时传空（上游按 0 处理）
        val artistId = detail.value?.artistId.orEmpty()
        collectBusy = true
        scope.launch {
            try {
                CollectedAlbumsObject.toggle(target, artistId).onFailure { e ->
                    val messageRes = when {
                        e.message == "not_found" -> R.string.album_uncollect_not_found
                        wasCollected -> R.string.album_uncollect_failed
                        else -> R.string.album_collect_failed
                    }
                    Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
                }
            } finally {
                collectBusy = false
            }
        }
    }

    LaunchedEffect(album.albumId, account.isLoggedIn) {
        if (account.isLoggedIn) CollectedAlbumsObject.ensureLoaded()
    }

    fun load(silent: Boolean = false) {
        if (!silent) status.value = "loading"
        scope.launch {
            // 头部元数据失败不影响歌曲列表展示（封面/名称兜底用选中专辑字段）
            KugouRepository.getAlbumDetail(album.albumId)
                .onSuccess { detail.value = it }
                .onFailure { e ->
                    android.util.Log.d("OnlineAlbumDetail", "album detail failed: ${e.message}")
                }

            KugouRepository.getAlbumSongs(album.albumId)
                .onSuccess { list ->
                    tracks.value = list
                    queue.value = list.map { KugouRepository.toQueueMediaItem(it) }
                    status.value = if (list.isEmpty()) "empty" else "ok"
                    if (list.isNotEmpty()) OnlineAlbumCache.write(context, album.albumId, list)
                    android.util.Log.d(
                        "OnlineAlbumDetail",
                        "albumId=${album.albumId} albumName=${album.name} parsed=${list.size}"
                    )
                }
                .onFailure { e ->
                    // 静默 revalidate 失败时保留缓存首屏，不打成错误态
                    if (!silent) {
                        tracks.value = emptyList()
                        queue.value = emptyList()
                        status.value = "error:${e.message}"
                    }
                }
        }
    }

    // 整列表播放：全部歌曲进 Media3 队列，从 index 处开始；URL 由播放器惰性解析
    fun playAt(index: Int) {
        val list = queue.value
        if (index !in list.indices) return
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(list[index], list)
        }
    }

    LaunchedEffect(Unit) {
        // 首屏优先：TTL 内的磁盘缓存先渲染（零网络），随后静默 revalidate
        val cached = runCatching { OnlineAlbumCache.read(context, album.albumId) }.getOrNull()
        if (!cached.isNullOrEmpty()) {
            // 缓存对象是 Gson 产物，字段可能为空：映射失败就整份作废，
            // 绝不让异常穿过 LaunchedEffect（未捕获会直接杀进程）
            val cachedQueue = runCatching {
                cached.map { KugouRepository.toQueueMediaItem(it) }
            }.getOrNull()
            if (cachedQueue != null) {
                tracks.value = cached
                queue.value = cachedQueue
                status.value = "ok"
            } else {
                OnlineAlbumCache.delete(context, album.albumId)
            }
        }
        load(silent = tracks.value.isNotEmpty())
    }

    // 平板（≥600dp）启用 Apple Music 式头部与三列歌曲行；手机保持旧版布局
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    // ---------- 页内搜索与排序索引 ----------
    // 与在线歌单详情页共用同一套逻辑（PageSearchState / rememberPageSearch）。
    // 在线专辑是只读页面，所有专辑都能搜，不像歌单那样要编辑权限。
    val search = rememberPageSearch(resetKey = albumId)
    val sortOrdinal = SettingsLibrary.AlbumDetailSort
    val descending = SettingsLibrary.AlbumDetailDescending
    val indexedTrackEntries = remember(trackItems, songKeys) {
        trackItems.mapIndexed { idx, song ->
            Triple(idx, song, songKeys.getOrElse(idx) { "oob_$idx" })
        }
    }
    val sortedIndexedResult = remember(indexedTrackEntries, sortOrdinal, descending, search.filtering) {
        if (sortOrdinal == SettingsLibrary.AlbumDetailSortEnum.NAME.ordinal) {
            buildAlphabetIndexedItems(
                items = indexedTrackEntries,
                descending = descending,
                isSearching = search.filtering,
                keySelector = { it.second.name },
            )
        } else {
            val sorted = if (descending) indexedTrackEntries.asReversed() else indexedTrackEntries
            IndexedListResult(sorted, emptyList(), emptyList())
        }
    }
    val sortedEntries = sortedIndexedResult.sortedItems
    val sortedQueue = remember(sortedEntries) {
        sortedEntries.map { KugouRepository.toQueueMediaItem(it.second) }
    }
    fun playSortedAt(index: Int) {
        if (index !in sortedQueue.indices) return
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(sortedQueue[index], sortedQueue)
        }
    }
    // 搜索时渲染过滤结果，但每行带着在 sortedQueue 中的位置（按当前排序队列播放）与原始音轨号。
    val visibleTracks =
        remember(sortedEntries, search.keyword) {
            filterTracks(
                tracks = sortedEntries,
                query = search.keyword,
                name = { it.second.name },
                artist = { it.second.author }
            )
        }
    val visibleKeys = remember(visibleTracks) {
        visibleTracks.map { it.second.third }
    }
    val showIndexBar = sortedIndexedResult.labels.isNotEmpty()
    val searching = search.filtering
    // 返回键：先收起搜索，再次返回才退页
    BackHandler(enabled = search.expanded) { search.dismiss() }

    // ---------- 骨架与内容淡入 ----------
    // 骨架只在「没歌 + 仍在加载/未失败」时出现（与主页 sectionShowsSkeleton 同判据）。
    val showSkeleton = trackItems.isEmpty() &&
        status.value != "empty" &&
        !status.value.startsWith("error:")
    val shimmer = rememberSkeletonShimmerForPage(pending = showSkeleton)
    // 页面级共享 alpha：所有可见行同时渐入；动画结束后恒 1f，滚动补页的新行不会重新淡入。
    val contentAlpha = rememberContentFadeAlpha(hasData = trackItems.isNotEmpty())

    // 专辑作者名：窄屏行仅当某首歌的歌手与专辑作者不同时才显示该行歌手（与本地专辑一致）
    val albumArtistNames = remember(detail.value, album) {
        albumArtists(detail.value, album.singerName).map { it.name }
    }
    // 目标封面 key：跟随入口点击时按本专辑 id 记录的来源 key（多层堆叠时各自正确）；
    // 记录缺失或与本专辑不符时回退默认 key。
    val recordedCoverKey = OnlineAlbumObject.coverKeyFor(album.albumId)
        ?.takeIf { it.endsWith("/${album.albumId}") }
    val coverSharedElementKey = recordedCoverKey ?: "album/online/${album.albumId}"

    // ---- 封面色底（与歌手页共用同一条取色管线） ----
    // 详情接口的封面优先，未返回时用选中专辑的列表封面兜底；取色按 albumId 建键，
    // 两个地址是同一张图的不同尺寸，不会因 URL 变化重算。
    val paletteCoverUrl = detail.value?.coverUrl?.takeIf { it.isNotEmpty() } ?: album.coverUrl
    val albumColors = rememberAlbumBackdropColors(album.albumId, paletteCoverUrl)
    // 从歌手页进来时以歌手色为过渡起点：否则本页第一帧会先露出主题兜底色再渐变，
    // 在歌手色底上闪一下白/黑。
    val (artistAccent, artistContent) = rememberArtistBackdropColors(sourceArtistId)
    val isDark = isFlamingoInDarkMode()
    val themeAccent = remember(isDark) { ArtistArtworkColors.fromRgb(null, isDark).accent }
    val resolvedAccent = albumColors?.accent ?: artistAccent
    val backdropState = animateColorAsState(
        targetValue = resolvedAccent ?: themeAccent,
        animationSpec = if (resolvedAccent != null) tween(600) else tween(0),
        label = "onlineAlbumBackdrop"
    )
    val backdrop = backdropState.value
    // 文字色：专辑提取色 → 来源歌手色 → 主题默认（继承 LocalContentColor）
    val contentColor = albumColors?.let { artworkContentColor(it.accent) }
        ?: artistContent
        ?: LocalContentColor.current

    // 底栏遮罩 / NavHost 底衬：注册本条目当前底色，与页面铺底同源同帧
    if (entryId.isNotBlank() && scrimTransition != null) {
        DisposableEffect(entryId, scrimTransition) {
            val registration = ArtistPageAppearance.register(entryId, backdropState, scrimTransition)
            onDispose { ArtistPageAppearance.unregister(entryId, registration) }
        }
    }

    // 滚动状态 / 顶栏模糊采样源 / 页面级弹层宿主。
    // 弹层宿主与 Title 页同款：LiquidDropdown 注册进它就能**同窗口**渲染，
    // 跨窗口 Popup 采不到本页的 layerBackdrop，玻璃材质会退化成实色面板。
    val state = rememberLazyListState()
    val topBarHeightPx = rememberIndexScrollOffsetPx()
    // rememberTitleBackdrop 内部通过 State 在绘制期读取当前动画色，不会每帧重建 LayerBackdrop，
    // 从而让顶栏渐进模糊的采样底色与页面背景/底栏遮罩严格同帧同步。
    val titleBackdrop = rememberTitleBackdrop(backdrop)
    val showSmallTitle = rememberShowSmallTitle(rememberAlpha(state), state)
    val barBackgroundVisible = rememberBarBackgroundVisible(state)
    // 封面滚动动效（模糊 / 下沉 / 缩放 / 淡出）。进度由 state 的滚动量驱动，
    // 与顶栏折叠共用同一个 LazyListState，两者严格同帧。
    val coverMotion = rememberCoverScrollMotion(state)
    val overlayHost = remember { TitleOverlayHost() }
    // 右上角「更多」：占位菜单（分享按钮按要求不复刻）
    var menuOpen by remember { mutableStateOf(false) }

    val secondaryTextSource = rememberBackdropSecondaryTextSource(
        metaProvider = { artistSecondaryTextStyle(backdropState.value, maxChroma = 16.0, onCardSurface = false) },
        bodyProvider = { artistSecondaryTextStyle(backdropState.value, maxChroma = 12.0, onCardSurface = false) }
    )

    CompositionLocalProvider(
        LocalContentColor provides contentColor,
        LocalTitlePageColor provides backdrop,
        LocalTitlePageBackdrop provides titleBackdrop,
        // 顶栏玻璃圆钮的表面 tint：与底栏胶囊同一套（固定表面色 + 当前动画底色 tint），
        // 无提取色时为 null，钮回退到纯固定色。
        LocalTitleBarAccentTint provides if (resolvedAccent != null) accentTintOf(backdrop, isDark) else null,
        LocalTitleOverlayHost provides overlayHost,
        LocalBackdropSecondaryText provides secondaryTextSource
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(backdrop)
        ) {
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(titleBackdrop)
                .overScrollVertical(),
            flingBehavior = rememberOverscrollFlingBehavior { state },
            contentPadding = PaddingValues(
                bottom = 18.dp,
                top = 54.dp,
            )
        ) {
            item("AlbumHeader") {
                if (isWideScreen) {
                    // 平板（≥600dp）：Apple Music 式头部（含 歌手/发行日期/简介）
                    DetailPageHeader(
                        title = detail.value?.name?.takeIf { it.isNotEmpty() } ?: album.name,
                        coverData = {
                            (detail.value?.coverUrl?.takeIf { it.isNotEmpty() } ?: album.coverUrl)
                                .takeIf { it.isNotEmpty() }
                        },
                        tag = "ALBUM",
                        coverSharedElementKey = coverSharedElementKey,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        countText = "${if (tracks.value.isNotEmpty()) tracks.value.size else album.songCount} " +
                            stringResource(id = R.string.online_playlists_song_unit),
                        intro = detail.value?.intro,
                        extraLines = {
                            // 歌手名：逐个作者单独成链接（见手机头部同款说明）
                            val authors = albumArtists(detail.value, album.singerName)
                            if (authors.isNotEmpty()) {
                                AlbumArtistLinks(
                                    artists = authors,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.padding(top = 2.dp)
                                ) { artist ->
                                    navController.navigate(
                                        UI.artistDetailRoute(
                                            artistId = artist.id.takeIf { it.isNotEmpty() },
                                            artistName = artist.name
                                        )
                                    )
                                }
                            }

                            // 发行日期（在线专辑额外展示，本地 AlbumInfo 无此字段）
                            detail.value?.publishDate?.let { date ->
                                val dateColor = yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle(
                                    defaultColor = LocalContentColor.current.copy(alpha = 0.4f)
                                ).color
                                Text(
                                    text = date,
                                    fontSize = 12.sp,
                                    color = dateColor,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        },
                        onPlayAll = {
                            // 「播放」= 顺序播放：显式关闭随机（随机为进程级粘性，必须关）
                            MediaController.mediaControl?.shuffleModeEnabled = false
                            playSortedAt(0)
                        },
                        onShuffle = {
                            if (sortedQueue.isNotEmpty()) {
                                MediaController.mediaControl?.shuffleModeEnabled = true
                                playSortedAt(sortedQueue.indices.random())
                            }
                        },
                        // 平板头部同款收藏开关（播放右侧的 + / ✓）
                        collected = collected,
                        onToggleCollect = { toggleCollect() },
                        collectEnabled = !collectBusy && collectReady,
                        accentColor = contentColor
                    )
                } else {
                // 手机：保持旧版居中头部
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 9.5.dp)
                        .padding(horizontal = 18.dp)
                        .statusBarsPadding()
                        // 头部整体上抬 20dp。用 layout 而不是 offset：offset 只改绘制位置，
                        // 条目仍占原高度，下方歌曲列表不会跟着上移、会多出 20dp 空白。
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val shift = 20.dp.roundToPx()
                            layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) {
                                placeable.place(0, -shift)
                            }
                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 大封面：与 AlbumInfo/RankDetail 同款 ShadowImage 规范；
                    // 详情封面优先，失败/未加载时用选中专辑封面兜底。
                    // 注意：aspectRatio 必须由 ShadowImage 自己按**缩进后的宽度**算，
                    // 不能写在 padding 外面——否则 Box 按整行宽度算成正方形，里面真正的
                    // 封面比 Box 矮一截，下方会多出约 (2×50dp) 的空白把文字推远。
                    //
                    // 滚动动效挂在**封面这一层**（coverScrollMotion）：它只该动封面，
                    // 若挂到外层 Column 上，标题/按钮会一起被模糊。
                    val coverUrl = detail.value?.coverUrl?.takeIf { it.isNotEmpty() } ?: album.coverUrl
                    val coverModifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 50.dp)
                        .then(
                            if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                                with(sharedTransitionScope) {
                                    Modifier.sharedElement(
                                        sharedContentState = rememberSharedContentState(coverSharedElementKey),
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                }
                            } else Modifier
                        )
                        // 封面尺寸是进度的分母：必须在**加 padding 之前**量到的整行宽度？
                        // 否——量的是 sharedElement 之外的真实封面框，padding 已在其外，
                        // 所以这里量到的是封面自身的边长，正是「滚过自身高度」要的口径。
                        .coverScrollMotion(coverMotion)
                    Box(coverModifier) {
                        ShadowImage(
                            modifier = Modifier.fillMaxWidth(),
                            dataLambda = { coverUrl.takeIf { it.isNotEmpty() } },
                            contentDescription = null,
                            // 转场中圆角从来源封面值渐变到 7dp，静止恒为 7dp
                            cornerRadius = enterCoverCorner(animatedVisibilityScope, 7.dp),
                            imageQuality = ImageQuality.RAW,
                            // RAW 只是"按源图尺寸解码"，源图档位仍是 400；这张封面宽 1163
                            // 物理像素，不升高清档就是 2.9 倍放大。
                            hiresCover = true,
                            shadowType = ShadowType.Medium
                        )
                    }

                    // 只有「标题区」（标题 / 歌手 / meta）参与淡出。
                    // 播放控件与简介是常驻内容，不随封面退场——把它们也包进来会让人
                    // 以为页面在消失，而不是封面在让位。
                    // 封面必须排除在外：graphicsLayer 的 alpha 会乘到所有子孙上，
                    // 封面若在范围内就会吃到两次（自身一次 + 这里一次），比文字先消失。
                    // 居中必须显式写回：Column 默认 Start 对齐，漏掉会全部左对齐。
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .coverTitleFade(coverMotion),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    // 封面与文字间距 10dp
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = detail.value?.name?.takeIf { it.isNotEmpty() } ?: album.name,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // 歌手名：合辑/多歌手专辑逐个作者单独成链接（各自带自己的名字/id 进对应
                    // 艺人页）；不能把拼接整串当单歌手去搜索，否则解析失败。
                    val authors = albumArtists(detail.value, album.singerName)
                    if (authors.isNotEmpty()) {
                        AlbumArtistLinks(
                            artists = authors,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp)
                        ) { artist ->
                            navController.navigate(
                                UI.artistDetailRoute(
                                    artistId = artist.id.takeIf { it.isNotEmpty() },
                                    artistName = artist.name
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 数量 / 发行年份 / 类型合并成一行（对齐参考图的 meta 行）：
                    // 原先「N 首」单独一行 17.5sp 满不透明，视觉重量压过歌手名。
                    val songCountDisplay = if (tracks.value.isNotEmpty()) tracks.value.size else album.songCount
                    val songUnit = stringResource(id = R.string.online_playlists_song_unit)
                    val publishYear = detail.value?.publishDate
                        ?.take(4)
                        ?.takeIf { year -> year.any { it.isDigit() } }
                    val metaLine = buildList {
                        add("$songCountDisplay $songUnit")
                        publishYear?.let(::add)
                        add("ALBUM")
                    }.joinToString(" · ")
                    val metaColor = yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle(
                        defaultColor = LocalContentColor.current.copy(alpha = 0.6f)
                    ).color
                    Text(
                        text = metaLine,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        color = metaColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    } // 标题区淡出层结束：以下的操作行与简介常驻，不参与淡出

                    // 操作行：随机 · 播放胶囊 · 搜索（与歌单页同一套形变与挤压动画）。
                    // 三个控件由同一个形变进度驱动，播放胶囊取剩余空间的 2/3。
                    // 「加入资料库」已挪进右上「更多」菜单（搜索钮占用了原来那一格）。
                    // 三个按钮全部由页面文字色派生：浅色封面底上翻成深色，
                    // 深色封面底上保持白胶囊+白图标。
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .height(SearchFieldExpandedHeight + 14.dp + 10.dp)
                            .padding(top = 14.dp, bottom = 10.dp)
                    ) {
                        PlayActionRowMotion(
                            fraction = search.morph,
                            foregroundColor = contentColor,
                            playEnabled = sortedQueue.isNotEmpty(),
                            onShuffle = {
                                // 随机：全部歌曲进队列 + Media3 原生 shuffle，从随机位置开始
                                if (sortedQueue.isNotEmpty()) {
                                    MediaController.mediaControl?.shuffleModeEnabled = true
                                    playSortedAt(sortedQueue.indices.random())
                                }
                            },
                            onPlayAll = {
                                // 播放：全部歌曲进队列，从第一首开始（顺序播放：先关随机）
                                MediaController.mediaControl?.shuffleModeEnabled = false
                                playSortedAt(0)
                            },
                            searchQuery = search.query,
                            onSearchQueryChange = { search.query = it },
                            onSearchClear = {
                                search.clearQuery()
                                search.fieldFocus.requestFocus()
                            },
                            searchFocus = search.fieldFocus,
                            searchExpanded = search.expanded,
                            onOpenSearch = { search.open() }
                        )
                    }

                    // 简介：常驻在三个按钮下方；超过两行时行尾接「…更多」可点展开
                    detail.value?.intro?.takeIf { it.isNotBlank() }?.let { intro ->
                        DetailIntro(
                            text = intro,
                            lightBackdrop = backdrop.luminance() > 0.179f,
                            modifier = Modifier.padding(
                                start = 2.dp,
                                end = 2.dp,
                                top = 2.dp,
                                bottom = 12.dp
                            )
                        )
                    }
                }
                }
            }

            item("Status") {
                // error / empty 仍走状态行；loading 交给下面的骨架。
                // 搜索无结果：复用歌单页的空态组件（资料库同款图标 + 布局），只换文案。
                if (searching && visibleTracks.isEmpty() && trackItems.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillParentMaxWidth()
                            .fillParentMaxHeight(0.32f),
                        contentAlignment = Alignment.Center
                    ) {
                        PlaylistEmptyState(
                            text = stringResource(id = R.string.online_playlist_search_no_match)
                        )
                    }
                } else {
                    OnlineStatusItem(
                        status = status.value,
                        loadingText = stringResource(id = R.string.online_playlist_loading_songs),
                        emptyText = stringResource(id = R.string.online_album_songs_empty),
                        contentColor = contentColor
                    )
                }
            }

            // 骨架：专辑行没有封面、行首是 24dp 序号列，必须用 AlbumTrackSkeleton
            // 才对得上位置（DetailSongsSkeleton 是带封面的歌曲行）。
            // 行高与真实行严格对齐 → 移除瞬间内容补位、零跳动。
            if (showSkeleton) {
                item("Skeleton") {
                    AlbumTrackSkeleton(shimmer = shimmer, rows = 6, wide = isWideScreen)
                }
            }

            item {
                OnlineAlbumDivider()
            }

            itemsIndexed(
                visibleTracks,
                key = { index, _ -> visibleKeys.getOrElse(index) { "oob_$index" } },
                contentType = { _, _ -> "online_album_track" }
            ) { index, pair ->
                val sortedIndex = pair.first
                val originalIndex = pair.second.first
                val song = pair.second.second
                key(visibleKeys.getOrElse(index) { "oob_$index" }) {
                    // 专辑歌曲行（无封面）：行首显示专辑内序号；
                    // 点击 → 按当前排序队列播放。
                    Box(
                        Modifier
                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                alpha = contentAlpha()
                            }
                    ) {
                        if (isWideScreen) {
                            AlbumTrackRowWide(
                                music = KugouRepository.toDisplayMediaItem(song),
                                trackNumber = originalIndex + 1
                            ) { playSortedAt(sortedIndex) }
                        } else {
                            AlbumTrackRow(
                                music = KugouRepository.toDisplayMediaItem(song),
                                trackNumber = originalIndex + 1,
                                mainArtists = albumArtistNames
                            ) { playSortedAt(sortedIndex) }
                        }
                    }
                }

                key("divider_$index") {
                    if (index < visibleTracks.size - 1) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                // 缩进对齐行首序号列（宽屏标题起点 62dp / 窄屏 50dp，
                                // 与本地专辑页一致）；右侧留 18dp 不顶边
                                .padding(
                                    start = if (isWideScreen) 62.dp else 50.dp,
                                    end = 16.dp
                                )
                                .alpha(if (isWideScreen) 0.15f else 0.25f)
                                .height(0.5.dp)
                                .background(LocalContentColor.current)
                        )
                    }
                }
            }

            item {
                OnlineAlbumDivider()
            }

            // 末尾统计行（与本地专辑页 AlbumInfo 的「N 首歌曲, 约 M 分钟」一致）。
            // 搜索时统计命中的曲目，跟列表同步。
            if (visibleTracks.isNotEmpty()) {
                item("AlbumOthers") {
                    val footerColor = yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle(
                        defaultColor = LocalContentColor.current.copy(alpha = 0.4f)
                    ).color
                    Text(
                        text = stringResource(
                            id = R.string.page_library_album_info_others,
                            visibleTracks.size,
                            (visibleTracks.sumOf { it.second.second.durationMs } / 60000).toInt()
                        ),
                        fontSize = 15.sp,
                        color = footerColor,
                        modifier = Modifier
                            .padding(horizontal = 18.dp)
                            .padding(top = 18.dp)
                    )
                }
            }

            item("navbar") {
                Spacer(modifier = Modifier.navigationBarsHeight(134.dp))
            }
        }

            // 顶栏：滚动离屏浮现小标题 + 模糊，几何与参考页 TitleBar 一致。
            // 返回键 / 右上角图标着色跟随页面文字色：未开「工具栏液态玻璃」时
            // TitleBar 默认是主题红，在彩色底上会脏。
            TitleBar(
                title = detail.value?.name?.takeIf { it.isNotEmpty() } ?: album.name,
                // 搜索展开时，顶栏返回键与系统返回键同样只收起搜索，不退页
                onBack = {
                    if (search.expanded) search.dismiss() else navController.popBackStackSafely()
                },
                showSmallTitle = showSmallTitle,
                backdrop = titleBackdrop,
                barBackgroundVisible = barBackgroundVisible,
                backIconTint = contentColor,
                rightBarIcon = {
                    // 本体化玻璃菜单（NexioSchedule 1.6.5）：顶栏槽只放 42dp 占位，
                    // 收起态那颗钮与展开后的面板是同一个控件（容器变换）。
                    val menuArtists = albumArtists(detail.value, album.singerName)
                    TitleBarGlassMenu(
                        expanded = menuOpen,
                        onExpand = { menuOpen = true },
                        onDismiss = { menuOpen = false },
                        triggerIcon = Icons.Rounded.MoreHoriz,
                        modifier = Modifier.padding(end = 10.dp),
                        // 玻璃开启时材质与底栏胶囊同源（固定表面色 + 本页封面提取色 tint，
                        // 由 LocalTitleBarAccentTint 下发）；contentColor 只在关闭玻璃时生效。
                        contentColor = contentColor,
                        // 圆底未出现（未滚动）时图标压在封面底色上：用页面文字色自适应
                        idleIconTint = contentColor,
                    ) {
                        // 样式对齐歌曲行「三个点」菜单：每项都有行首图标，项与项之间插分割线。
                        menuArtists.firstOrNull()?.let { artist ->
                            LiquidGlassDropdownMenuItem(
                                text = stringResource(id = R.string.online_album_more_view_artist),
                                onClick = {
                                    // 先导航再关菜单：反过来会让面板先收起，
                                    // 遮挡住这一项的按压遮罩渲染
                                    navController.navigate(
                                        UI.artistDetailRoute(
                                            artistId = artist.id.takeIf { it.isNotEmpty() },
                                            artistName = artist.name
                                        )
                                    )
                                    menuOpen = false
                                },
                                icon = {
                                    Icon(
                                        // 与歌曲行「三个点」菜单的「前往艺人」用同一个图标，
                                        // 两处入口看起来才像同一套菜单
                                        painter = painterResource(R.drawable.ic_song_recognition),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = albumMenuTextColor()
                                    )
                                },
                            )
                            AlbumMenuItemDivider()
                        }
                        // 收藏整个专辑（原来操作行第三格那颗圆钮，那格让给了搜索钮）。
                        // 文案随收藏状态切换。
                        //
                        // 这里**不设 enabled=false**：菜单的按压高亮由面板手势层按
                        // enabled 过滤（DropdownPanelDragSelect.hitTest 里 `it.enabled &&`），
                        // 禁用状态下连按下去的半透明遮罩都不会出现，读起来像菜单项坏了。
                        // 忙碌/未就绪的拦截放在 toggleCollect() 内部。
                        LiquidGlassDropdownMenuItem(
                            text = stringResource(
                                id = if (collected) R.string.album_more_collected
                                else R.string.album_more_collect
                            ),
                            onClick = {
                                // 先出手再关菜单：忙碌/未就绪时 toggleCollect 是空操作，
                                // 但如果先关菜单，用户会看到「面板收起 + 什么都没发生」，
                                // 连按压遮罩都来不及渲染。
                                toggleCollect()
                                menuOpen = false
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        id = if (collected) R.drawable.ic_song_menu_star
                                        else R.drawable.ic_song_menu_star_outline
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = albumMenuTextColor()
                                )
                            },
                        )
                        AlbumMenuItemDivider()
                        DetailSortMenuItems(
                            sortOptions = listOf(
                                SettingsLibrary.AlbumDetailSortEnum.DEFAULT.ordinal to stringResource(id = R.string.list_sort_by_track_number),
                                SettingsLibrary.AlbumDetailSortEnum.NAME.ordinal to stringResource(id = R.string.normal_button_sort_by_name),
                            ),
                            selectedSort = SettingsLibrary.AlbumDetailSort,
                            onSelectSort = { SettingsLibrary.AlbumDetailSort = it },
                            descending = SettingsLibrary.AlbumDetailDescending,
                            onSelectDescending = { SettingsLibrary.AlbumDetailDescending = it },
                            divider = { AlbumMenuItemDivider() },
                        )
                    }
                }
            )

            if (showIndexBar) {
                val tracksStartIndex = 3 +
                    (if (isWideScreen && search.morph.value > 0.01f) 1 else 0) +
                    (if (showSkeleton) 1 else 0)
                MochiIndexBar(
                    labels = sortedIndexedResult.labels,
                    onSelect = { idx ->
                        val target = sortedIndexedResult.firstItemIndices.getOrNull(idx) ?: return@MochiIndexBar
                        scope.launch {
                            state.scrollToIndexedItem(tracksStartIndex + target, topBarHeightPx)
                        }
                    },
                    accentColor = contentColor,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 54.dp, bottom = 110.dp, end = 2.dp),
                )
            }

            // 页面级弹层宿主：弹层渲染在列表与顶栏之上（与 Title 页同位置）
            TitleOverlayHostSlot(overlayHost)
        }
    }
}

/**
 * 专辑作者列表：优先详情接口的逐项作者 [KugouAlbumDetail.artists]；
 * 缺失时把兜底歌手串按枚举分隔符拆开（合辑会拼成「A、B、C」整串）。
 */
private fun albumArtists(detail: KugouAlbumDetail?, fallbackSinger: String): List<AlbumArtist> {
    val fromDetail = detail?.artists.orEmpty().filter { it.name.isNotBlank() }
    if (fromDetail.isNotEmpty()) return fromDetail
    return fallbackSinger
        .split('、', '，', ',', '；', ';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .map { AlbumArtist("", it) }
}

/**
 * 逐作者可点链接：每个作者独立承载点击（各自名字/id 进对应艺人页），
 * 用 FlowRow 在宽度不足时自动换行；分隔符「·」不可点。整体 60% 透明度。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumArtistLinks(
    artists: List<AlbumArtist>,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    onClick: (AlbumArtist) -> Unit
) {
    val linkColor = yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle(
        defaultColor = LocalContentColor.current.copy(alpha = 0.6f)
    ).color
    CompositionLocalProvider(LocalContentColor provides linkColor) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = if (textAlign == TextAlign.Center) Arrangement.Center else Arrangement.Start
        ) {
            artists.forEachIndexed { index, artist ->
                if (index > 0) {
                    Text(" · ", fontSize = 14.sp, lineHeight = 20.sp)
                }
                Text(
                    text = artist.name,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = textAlign,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable {
                        NavGuard.run { onClick(artist) }
                    }
                )
            }
        }
    }
}

/**
 * 详情页横向分割线（对齐 AlbumInfo 的 AlbumDivider / RankDetail 的 RankDetailDivider 规范）。
 */
@Composable
private fun OnlineAlbumDivider(modifier: Modifier = Modifier) =
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 16.dp)
            .alpha(0.2f)
            .height(0.5.dp)
            .background(LocalContentColor.current)
    )

/**
 * 右上菜单里的项间分割线。
 *
 * 规格对齐歌曲行「三个点」菜单（AddToPlaylistMenu.MenuDivider：细线 + 左右缩进），
 * 但颜色跟随玻璃菜单自身的文字色而不是页面底色 —— 菜单是独立材质面，
 * 用页面内容色画会与菜单文字对不上。
 */
@Composable
private fun AlbumMenuItemDivider() {
    val contentColor = albumMenuTextColor()
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 5.dp)
            .height(0.5.dp)
            .background(contentColor.copy(alpha = 0.12f))
    )
}

/**
 * 玻璃菜单内的文字/图标色。
 *
 * 与 `LiquidGlassDropdownMenuItem` 内部用的是同一份推导（跟随 App 深浅主题，
 * 不跟随页面封面色底）：菜单是一块独立的玻璃面，图标若按页面 contentColor 着色
 * 会在彩色封面上与菜单文字脱节。
 */
@Composable
private fun albumMenuTextColor(): Color =
    if (isDropdownDarkTheme()) Color(0xFFE8E4DE) else Color(0xFF1A1A1A)
