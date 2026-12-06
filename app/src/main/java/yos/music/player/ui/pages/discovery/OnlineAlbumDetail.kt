package yos.music.player.ui.pages.discovery

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import yos.music.player.ui.widgets.dropdown.isDropdownDarkTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.toArgb
import yos.music.player.ui.pages.library.playlists.ActionRowBlurBleed
import yos.music.player.ui.pages.library.playlists.ActionRowBottomPadding
import yos.music.player.ui.pages.library.playlists.ActionRowTopPadding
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
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.onlineAlbumHctKey
import yos.music.player.ui.navigation.rememberArtistBackdropColors
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.navigation.rememberDetailCoverPalette
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.pages.library.AlbumTrackRow
import yos.music.player.ui.pages.library.AlbumTrackRowWide
import yos.music.player.ui.pages.library.DetailHeroMetaLine
import yos.music.player.ui.pages.library.DetailHeroTitle
import yos.music.player.ui.pages.library.DetailIntro
import yos.music.player.ui.pages.library.DetailSortMenuItems
import yos.music.player.ui.pages.library.DetailTintedDivider
import yos.music.player.ui.pages.library.FullScreenDetailScaffold
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.pages.library.buildAlphabetIndexedItems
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
    // "loading" | "ok" | "empty" | "error:<msg>"
    val status = remember("OnlineAlbumDetail_status") { mutableStateOf("loading") }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val pageTransition = LocalPageTransitionState.current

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
            // 元数据与歌曲列表在后台并发拉取，不阻塞展开弹簧
            val detailDeferred = async { KugouRepository.getAlbumDetail(album.albumId) }
            val songsDeferred = async { KugouRepository.getAlbumSongs(album.albumId) }
            val detailResult = detailDeferred.await()
            val songsResult = songsDeferred.await()

            // 等展开弹簧临近落定再写入大列表状态，避免 375ms 动画中途被列表排序与重组抢帧
            pageTransition?.awaitNearlySettled()

            // 头部元数据失败不影响歌曲列表展示（封面/名称兜底用选中专辑字段）
            detailResult
                .onSuccess { detail.value = it }
                .onFailure { e ->
                    android.util.Log.d("OnlineAlbumDetail", "album detail failed: ${e.message}")
                }

            songsResult
                .onSuccess { list ->
                    tracks.value = list
                    status.value = if (list.isEmpty()) "empty" else "ok"
                    if (list.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            OnlineAlbumCache.write(context, album.albumId, list)
                        }
                    }
                    android.util.Log.d(
                        "OnlineAlbumDetail",
                        "albumId=${album.albumId} albumName=${album.name} parsed=${list.size}"
                    )
                }
                .onFailure { e ->
                    // 静默 revalidate 失败时保留缓存首屏，不打成错误态
                    if (!silent) {
                        tracks.value = emptyList()
                        status.value = "error:${e.message}"
                    }
                }
        }
    }

    LaunchedEffect(Unit) {
        // 首屏优先：磁盘读盘与 Gson 解析全部在 Dispatchers.IO 执行，避免主线程首帧卡顿；
        // 与网络请求并发起跑，待展开弹簧临近落定再写入 Compose 状态。
        val cached = withContext(Dispatchers.IO) {
            runCatching { OnlineAlbumCache.read(context, album.albumId) }.getOrNull()
        }
        val hasCached = !cached.isNullOrEmpty()
        // 网络 revalidate 立刻在后台并发起跑，不等待动画结束
        load(silent = hasCached)
        if (!cached.isNullOrEmpty()) {
            pageTransition?.awaitNearlySettled()
            if (tracks.value.isEmpty()) {
                tracks.value = cached
                status.value = "ok"
            }
        }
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

    // ---- 封面感知取色（HCT TonalPalette） ----
    // 详情接口的封面优先，未返回时用选中专辑的列表封面兜底；从歌手页进入时以歌手色作首帧过渡起点。
    val paletteCoverUrl = detail.value?.coverUrl?.takeIf { it.isNotEmpty() } ?: album.coverUrl
    val (artistAccent, _) = rememberArtistBackdropColors(sourceArtistId)
    val albumPaletteKey = remember(album.albumId) { onlineAlbumHctKey(album.albumId) }
    val (paletteSeed, detailColors) = rememberDetailCoverPalette(
        entityKey = "album:${album.albumId}",
        paletteKey = albumPaletteKey,
        imageData = paletteCoverUrl.takeIf { it.isNotEmpty() },
        fallbackRgb = artistAccent?.toArgb(),
    )

    val state = rememberLazyListState()
    val topBarHeightPx = rememberIndexScrollOffsetPx()
    var menuOpen by remember { mutableStateOf(false) }
    val displayTitle = detail.value?.name?.takeIf { it.isNotEmpty() } ?: album.name

    FullScreenDetailScaffold(
        title = displayTitle,
        identityKey = "album:${album.albumId}",
        coverModel = paletteCoverUrl.takeIf { it.isNotEmpty() },
        paletteSeed = paletteSeed,
        resolvedColors = detailColors,
        listState = state,
        entryId = entryId,
        scrimTransition = scrimTransition,
        onBack = {
            if (search.expanded) search.dismiss() else navController.popBackStackSafely()
        },
        fallbackIconRes = R.drawable.ic_library_link_icon_album,
        rightBarIcon = {
            val contentColor = LocalContentColor.current
            val menuArtists = albumArtists(detail.value, album.singerName)
            TitleBarGlassMenu(
                expanded = menuOpen,
                onExpand = { menuOpen = true },
                onDismiss = { menuOpen = false },
                triggerIcon = Icons.Rounded.MoreHoriz,
                modifier = Modifier.padding(end = 10.dp),
                contentColor = contentColor,
                idleIconTint = contentColor,
            ) {
                menuArtists.firstOrNull()?.let { artist ->
                    LiquidGlassDropdownMenuItem(
                        text = stringResource(id = R.string.online_album_more_view_artist),
                        onClick = {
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
                                painter = painterResource(R.drawable.ic_song_recognition),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = albumMenuTextColor()
                            )
                        },
                    )
                    AlbumMenuItemDivider()
                }
                LiquidGlassDropdownMenuItem(
                    text = stringResource(
                        id = if (collected) R.string.album_more_collected
                        else R.string.album_more_collect
                    ),
                    onClick = {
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
        },
        overlayContent = {
            if (showIndexBar) {
                val tracksStartIndex = 1 + // DetailHero
                    1 + // Status
                    (if (showSkeleton) 1 else 0) +
                    1 // TopDivider
                MochiIndexBar(
                    labels = sortedIndexedResult.labels,
                    onSelect = { idx ->
                        val target = sortedIndexedResult.firstItemIndices.getOrNull(idx) ?: return@MochiIndexBar
                        scope.launch {
                            state.scrollToIndexedItem(tracksStartIndex + target, topBarHeightPx)
                        }
                    },
                    accentColor = LocalContentColor.current,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 54.dp, bottom = 110.dp, end = 2.dp),
                )
            }
        },
        heroOverlayContent = { colors, _, _ ->
            val contentColor = LocalContentColor.current
            DetailHeroTitle(title = displayTitle)

            val authors = albumArtists(detail.value, album.singerName)
            if (authors.isNotEmpty()) {
                AlbumArtistLinks(
                    artists = authors,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                ) { artist ->
                    navController.navigate(
                        UI.artistDetailRoute(
                            artistId = artist.id.takeIf { it.isNotEmpty() },
                            artistName = artist.name
                        )
                    )
                }
            }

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
            Spacer(Modifier.height(5.dp))
            DetailHeroMetaLine(
                text = metaLine,
                colors = colors,
            )

            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(
                        SearchFieldExpandedHeight +
                            ActionRowTopPadding +
                            ActionRowBottomPadding +
                            ActionRowBlurBleed * 2
                    )
                    .padding(
                        top = ActionRowTopPadding + ActionRowBlurBleed,
                        bottom = ActionRowBottomPadding + ActionRowBlurBleed
                    )
            ) {
                PlayActionRowMotion(
                    fraction = search.morph,
                    foregroundColor = contentColor,
                    playEnabled = sortedQueue.isNotEmpty(),
                    onShuffle = {
                        if (sortedQueue.isNotEmpty()) {
                            MediaController.mediaControl?.shuffleModeEnabled = true
                            playSortedAt(sortedQueue.indices.random())
                        }
                    },
                    onPlayAll = {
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
                    onOpenSearch = { search.open() },
                    playPillContainerColor = colors.playPillBg,
                    playPillContentColor = colors.playPillFg,
                    roundContainerColor = colors.roundButtonBg,
                    roundIconTint = colors.roundButtonFg,
                    roundBorderColor = colors.roundButtonBorder,
                )
            }

            detail.value?.intro?.takeIf { it.isNotBlank() }?.let { intro ->
                DetailIntro(
                    text = intro,
                    lightBackdrop = !colors.isDarkPage,
                    modifier = Modifier.padding(
                        start = 2.dp,
                        end = 2.dp,
                        top = 2.dp,
                        bottom = 12.dp
                    )
                )
            }
        },
        listContent = { colors, _ ->
            item("Status") {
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
                        contentColor = LocalContentColor.current
                    )
                }
            }

            if (showSkeleton) {
                item("Skeleton") {
                    AlbumTrackSkeleton(shimmer = shimmer, rows = 6, wide = isWideScreen)
                }
            }

            item("TopDivider") {
                DetailTintedDivider(colors = colors)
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
                        DetailTintedDivider(
                            colors = colors,
                            startPadding = if (isWideScreen) 62.dp else 50.dp,
                            endPadding = 16.dp,
                        )
                    }
                }
            }

            item("BottomDivider") {
                DetailTintedDivider(colors = colors)
            }

            if (visibleTracks.isNotEmpty()) {
                item("AlbumOthers") {
                    val footerColor = rememberBackdropSecondaryTextStyle(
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
        },
    )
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
