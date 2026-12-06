package yos.music.player.ui.pages.search

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.repositories.KugouArtistBrief
import yos.music.player.data.repositories.KugouIpZoneHomeData
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouPlaylistBrief
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.KugouSearchSong
import yos.music.player.ui.UI
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.navigation.rememberPageData
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineListItemDivider
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator

internal enum class ZoneContentTab(val labelRes: Int) {
    Songs(R.string.search_type_song),
    Playlists(R.string.search_type_special),
    Albums(R.string.search_type_album),
    Artists(R.string.search_type_artist)
}

private const val IP_ZONE_PAGE_SIZE = 30

@Stable
internal class IpZoneDetailState(
    val zoneId: Long,
    val ipId: Long,
    initialTab: ZoneContentTab = ZoneContentTab.Songs,
    initialUserSelectedTab: Boolean = false
) {
    val selectedTab = mutableStateOf(initialTab)
    var userSelectedTab: Boolean = initialUserSelectedTab

    // 共享数据列表（ip 模式分页追加；zone/home 模式一次性聚合写入）
    val songs = mutableStateOf<List<KugouSearchSong>>(emptyList())
    val playlists = mutableStateOf<List<KugouPlaylistBrief>>(emptyList())
    val albums = mutableStateOf<List<KugouNewAlbum>>(emptyList())
    val artists = mutableStateOf<List<KugouArtistBrief>>(emptyList())

    // zone/home 专属元信息与状态
    val homeSummary = mutableStateOf("")
    val homeLoaded = mutableStateOf(false)
    val homeLoading = mutableStateOf(false)
    val homeError = mutableStateOf<String?>(null)

    // ip 模式各 Tab 的分页与独立加载/错误状态（切 Tab 不互相阻塞或串状态）
    val songNextPage = mutableStateOf(1)
    val songEndReached = mutableStateOf(false)
    val playlistNextPage = mutableStateOf(1)
    val playlistEndReached = mutableStateOf(false)
    val albumNextPage = mutableStateOf(1)
    val albumEndReached = mutableStateOf(false)
    val artistNextPage = mutableStateOf(1)
    val artistEndReached = mutableStateOf(false)

    val tabLoadingMap = mutableStateMapOf<ZoneContentTab, Boolean>()
    val tabErrorMap = mutableStateMapOf<ZoneContentTab, String?>()

    val scrollPositions = HashMap<ZoneContentTab, Pair<Int, Int>>()

    fun saveScrollPosition(tab: ZoneContentTab, index: Int, offset: Int) {
        scrollPositions[tab] = index to offset
    }

    fun scrollPositionFor(tab: ZoneContentTab): Pair<Int, Int> {
        return scrollPositions[tab] ?: (0 to 0)
    }

    fun selectTab(tab: ZoneContentTab, currentIndex: Int, currentOffset: Int) {
        saveScrollPosition(selectedTab.value, currentIndex, currentOffset)
        selectedTab.value = tab
        userSelectedTab = true
    }

    private fun hasItems(tab: ZoneContentTab, home: KugouIpZoneHomeData): Boolean = when (tab) {
        ZoneContentTab.Songs -> home.songs.isNotEmpty()
        ZoneContentTab.Playlists -> home.playlists.isNotEmpty()
        ZoneContentTab.Albums -> home.albums.isNotEmpty()
        ZoneContentTab.Artists -> home.artists.isNotEmpty()
    }

    fun resolveZoneHomeTab(home: KugouIpZoneHomeData): ZoneContentTab {
        val current = selectedTab.value
        if (userSelectedTab && hasItems(current, home)) {
            return current
        }
        return when {
            home.songs.isNotEmpty() -> ZoneContentTab.Songs
            home.playlists.isNotEmpty() -> ZoneContentTab.Playlists
            home.albums.isNotEmpty() -> ZoneContentTab.Albums
            home.artists.isNotEmpty() -> ZoneContentTab.Artists
            else -> ZoneContentTab.Songs
        }
    }
}

/**
 * 编辑精选专区详情页。
 *
 * 双模式数据源：
 * - `ipId > 0`：懒加载 + 滚动分页请求 `/ip`（歌曲/专辑/歌手）与 `/ip/playlist`（歌单）；
 * - `ipId <= 0`（如 Hi-Res专区 / 青春专区 / 音乐人专区 / 热门自制节目专区）：
 *   请求 `/ip/zone/home?id=<zoneId>`，按返回模块聚合出可用的歌曲/歌单/专辑/歌手 Tab。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun IpZoneDetailPage(
    navController: NavController,
    zoneId: Long,
    ipId: Long,
    zoneName: String,
    coverUrl: String = "",
    onBack: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val isZoneHomeMode = ipId <= 0L
    val fallbackSavedTabName = rememberSaveable(zoneId, ipId) {
        mutableStateOf(ZoneContentTab.Songs.name)
    }
    val stateHolder = rememberPageData("ipZoneDetail:$zoneId:$ipId") {
        val initialTab = ZoneContentTab.entries.firstOrNull { it.name == fallbackSavedTabName.value }
            ?: ZoneContentTab.Songs
        IpZoneDetailState(
            zoneId = zoneId,
            ipId = ipId,
            initialTab = initialTab,
            initialUserSelectedTab = initialTab != ZoneContentTab.Songs
        )
    }
    val state = stateHolder.value
    val initialScroll = remember(state) { state.scrollPositionFor(state.selectedTab.value) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScroll.first,
        initialFirstVisibleItemScrollOffset = initialScroll.second
    )
    val scope = rememberCoroutineScope()
    val pageTransition = LocalPageTransitionState.current
    val morphSettled = remember(zoneId, ipId) { CompletableDeferred<Unit>() }

    DisposableEffect(state, listState) {
        onDispose {
            state.saveScrollPosition(
                state.selectedTab.value,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
    }

    LaunchedEffect(zoneId, ipId, pageTransition) {
        pageTransition?.awaitNearlySettled()
        morphSettled.complete(Unit)
    }

    val loadingText = stringResource(id = R.string.online_playlists_loading)
    val emptyText = stringResource(id = R.string.search_zone_empty)
    val failedText = stringResource(id = R.string.search_request_failed)

    fun loadZoneHome() {
        if (state.homeLoading.value) return
        state.homeLoading.value = true
        state.homeError.value = null
        scope.launch {
            try {
                val result = KugouRepository.getIpZoneHome(zoneId)
                // 等展开弹簧落定再提交大批列表状态，避免 300ms 动画中途被列表测量卡顿
                morphSettled.await()
                result
                    .onSuccess { home ->
                        state.homeSummary.value = home.summary
                        state.songs.value = home.songs
                        state.playlists.value = home.playlists
                        state.albums.value = home.albums
                        state.artists.value = home.artists
                        val resolvedTab = state.resolveZoneHomeTab(home)
                        state.selectedTab.value = resolvedTab
                        fallbackSavedTabName.value = resolvedTab.name
                        state.homeLoaded.value = true
                    }
                    .onFailure { e ->
                        state.homeError.value = e.message?.takeIf { it.isNotBlank() } ?: failedText
                    }
            } finally {
                state.homeLoading.value = false
            }
        }
    }

    fun <T> loadNextIpPage(
        tab: ZoneContentTab,
        fetch: suspend (Int, Int) -> Result<List<T>>,
        target: MutableState<List<T>>,
        nextPage: MutableState<Int>,
        endReached: MutableState<Boolean>,
        keyOf: (T) -> String
    ) {
        if (state.tabLoadingMap[tab] == true || endReached.value) return
        state.tabLoadingMap[tab] = true
        state.tabErrorMap[tab] = null
        val page = nextPage.value
        scope.launch {
            try {
                val result = fetch(page, IP_ZONE_PAGE_SIZE)
                if (page == 1) {
                    morphSettled.await()
                }
                result
                    .onSuccess { more ->
                        val existing = target.value.mapTo(HashSet()) { keyOf(it) }
                        val fresh = more.filter { keyOf(it) !in existing }
                        if (fresh.isEmpty()) {
                            endReached.value = true
                        } else {
                            target.value = target.value + fresh
                            nextPage.value = page + 1
                        }
                    }
                    .onFailure { e ->
                        if (target.value.isEmpty()) {
                            state.tabErrorMap[tab] = e.message?.takeIf { it.isNotBlank() } ?: failedText
                        }
                    }
            } finally {
                state.tabLoadingMap[tab] = false
            }
        }
    }

    fun loadMoreCurrentIpTab() {
        if (isZoneHomeMode) return
        val tab = state.selectedTab.value
        when (tab) {
            ZoneContentTab.Songs -> loadNextIpPage(
                tab = tab,
                fetch = { page, size -> KugouRepository.getIpAudios(ipId, page, size) },
                target = state.songs,
                nextPage = state.songNextPage,
                endReached = state.songEndReached,
                keyOf = { it.hash }
            )

            ZoneContentTab.Playlists -> loadNextIpPage(
                tab = tab,
                fetch = { page, size -> KugouRepository.getIpPlaylists(ipId, page, size) },
                target = state.playlists,
                nextPage = state.playlistNextPage,
                endReached = state.playlistEndReached,
                keyOf = { it.globalCollectionId ?: it.specialId.toString() }
            )

            ZoneContentTab.Albums -> loadNextIpPage(
                tab = tab,
                fetch = { page, size -> KugouRepository.getIpAlbums(ipId, page, size) },
                target = state.albums,
                nextPage = state.albumNextPage,
                endReached = state.albumEndReached,
                keyOf = { it.albumId }
            )

            ZoneContentTab.Artists -> loadNextIpPage(
                tab = tab,
                fetch = { page, size -> KugouRepository.getIpArtists(ipId, page, size) },
                target = state.artists,
                nextPage = state.artistNextPage,
                endReached = state.artistEndReached,
                keyOf = { it.singerId }
            )
        }
    }

    fun ensureCurrentIpTabLoaded() {
        if (isZoneHomeMode) return
        val tab = state.selectedTab.value
        state.tabErrorMap[tab] = null
        val isEmpty = when (tab) {
            ZoneContentTab.Songs -> state.songs.value.isEmpty() && !state.songEndReached.value
            ZoneContentTab.Playlists -> state.playlists.value.isEmpty() && !state.playlistEndReached.value
            ZoneContentTab.Albums -> state.albums.value.isEmpty() && !state.albumEndReached.value
            ZoneContentTab.Artists -> state.artists.value.isEmpty() && !state.artistEndReached.value
        }
        if (isEmpty) loadMoreCurrentIpTab()
    }

    LaunchedEffect(zoneId, ipId) {
        if (isZoneHomeMode) {
            if (!state.homeLoaded.value) loadZoneHome()
        } else {
            ensureCurrentIpTabLoaded()
        }
    }

    LaunchedEffect(listState, isZoneHomeMode) {
        if (isZoneHomeMode) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
        }.distinctUntilChanged().collect { nearBottom ->
            if (nearBottom) loadMoreCurrentIpTab()
        }
    }

    fun playSong(song: KugouSearchSong) {
        val currentSongs = state.songs.value
        val index = currentSongs.indexOf(song)
        if (index !in currentSongs.indices) return
        val queue = currentSongs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue)
        }
    }

    val visibleTabs = if (isZoneHomeMode) {
        buildList {
            if (state.songs.value.isNotEmpty()) add(ZoneContentTab.Songs)
            if (state.playlists.value.isNotEmpty()) add(ZoneContentTab.Playlists)
            if (state.albums.value.isNotEmpty()) add(ZoneContentTab.Albums)
            if (state.artists.value.isNotEmpty()) add(ZoneContentTab.Artists)
        }
    } else {
        ZoneContentTab.entries
    }

    val activeTab = if (state.selectedTab.value in visibleTabs) {
        state.selectedTab.value
    } else {
        visibleTabs.firstOrNull() ?: ZoneContentTab.Songs
    }

    val currentListEmpty = when (activeTab) {
        ZoneContentTab.Songs -> state.songs.value.isEmpty()
        ZoneContentTab.Playlists -> state.playlists.value.isEmpty()
        ZoneContentTab.Albums -> state.albums.value.isEmpty()
        ZoneContentTab.Artists -> state.artists.value.isEmpty()
    }

    val activeTabLoading = state.tabLoadingMap[activeTab] == true
    val activeTabError = state.tabErrorMap[activeTab]

    val statusString = if (isZoneHomeMode) {
        when {
            state.homeLoading.value -> "loading"
            state.homeError.value != null -> "error:${state.homeError.value}"
            state.homeLoaded.value && visibleTabs.isEmpty() -> "empty"
            else -> "ok"
        }
    } else {
        when {
            activeTabLoading && currentListEmpty -> "loading"
            activeTabError != null && currentListEmpty -> "error:$activeTabError"
            !activeTabLoading && currentListEmpty -> "empty"
            else -> "ok"
        }
    }

    val songItems = state.songs.value
    val songKeys = remember(songItems) { lazyItemKeys(songItems) { it.hash } }
    val artistItems = state.artists.value
    val artistKeys = remember(artistItems) { lazyItemKeys(artistItems) { it.singerId } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val handleBack: () -> Unit = onBack ?: { navController.popBackStackSafely() }
        Title(
            title = zoneName.ifEmpty { stringResource(id = R.string.search_zone_detail_title) },
            onBack = handleBack,
            listState = listState
        ) {
        if (isZoneHomeMode && state.homeSummary.value.isNotBlank()) {
            item("zone_summary") {
                Text(
                    text = state.homeSummary.value,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                )
            }
        }

        if (visibleTabs.size > 1 || (!isZoneHomeMode && visibleTabs.isNotEmpty())) {
            item("zone_tabs") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    visibleTabs.forEach { tab ->
                        val selected = activeTab == tab
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (state.selectedTab.value != tab) {
                                        state.selectTab(
                                            tab = tab,
                                            currentIndex = listState.firstVisibleItemIndex,
                                            currentOffset = listState.firstVisibleItemScrollOffset
                                        )
                                        fallbackSavedTabName.value = tab.name
                                        val targetScroll = state.scrollPositionFor(tab)
                                        scope.launch {
                                            listState.scrollToItem(targetScroll.first, targetScroll.second)
                                        }
                                        if (!isZoneHomeMode) ensureCurrentIpTabLoaded()
                                    }
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(id = tab.labelRes),
                                fontSize = 15.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                Modifier
                                    .height(2.dp)
                                    .width(if (selected) 18.dp else 0.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(1.dp)
                                    )
                            )
                        }
                    }
                }
            }
        }

        item("zone_status") {
            OnlineStatusItem(
                status = statusString,
                loadingText = loadingText,
                emptyText = emptyText
            )
        }

        if (statusString.startsWith("error:")) {
            item("zone_retry") {
                Text(
                    text = stringResource(id = R.string.search_zone_retry),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (isZoneHomeMode) loadZoneHome() else ensureCurrentIpTabLoaded()
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        }

        when (activeTab) {
            ZoneContentTab.Songs -> {
                itemsIndexed(
                    songItems,
                    key = { index, _ -> "z_song:${songKeys.getOrElse(index) { "oob_$index" }}" },
                    contentType = { _, _ -> "zone_song" }
                ) { index, song ->
                    MusicList(KugouRepository.toDisplayMediaItem(song)) {
                        playSong(song)
                    }
                    if (index < songItems.size - 1) {
                        OnlineListItemDivider()
                    }
                }
            }

            ZoneContentTab.Playlists -> {
                val playlistItems = state.playlists.value
                if (playlistItems.isNotEmpty()) {
                    item("zone_playlists") {
                        PlaylistGrid(
                            playlists = playlistItems,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope
                        ) { playlist ->
                            val selection = PlaylistSelection(
                                source = PlaylistSelection.Source.Recommend,
                                id = playlist.globalCollectionId ?: playlist.specialId.toString(),
                                sourceGid = playlist.globalCollectionId,
                                name = playlist.name,
                                cover = playlist.cover ?: "",
                                songCount = playlist.songCount
                            )
                            NavGuard.run {
                                navController.navigate(selection.toRoute())
                            }
                        }
                    }
                }
            }

            ZoneContentTab.Albums -> {
                val albumItems = state.albums.value
                if (albumItems.isNotEmpty()) {
                    item("zone_albums") {
                        AlbumGrid(
                            albums = albumItems,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope
                        ) { album ->
                            NavGuard.run {
                                OnlineAlbumObject.setSelected(album)
                                navController.navigate(UI.onlineAlbumRoute(album.albumId))
                            }
                        }
                    }
                }
            }

            ZoneContentTab.Artists -> {
                itemsIndexed(
                    artistItems,
                    key = { index, _ -> "z_ar:${artistKeys.getOrElse(index) { "oob_$index" }}" },
                    contentType = { _, _ -> "zone_artist" }
                ) { index, artist ->
                    ArtistResultRow(artist) {
                        NavGuard.run {
                            navController.navigate(UI.artistDetailRoute(artist.singerId, artist.name))
                        }
                    }
                    if (index < artistItems.size - 1) {
                        OnlineListItemDivider()
                    }
                }
            }
        }

        if (!isZoneHomeMode && activeTabLoading && !currentListEmpty) {
            item("zone_load_more") {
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
    }
}
