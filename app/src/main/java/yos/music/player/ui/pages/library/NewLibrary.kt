package yos.music.player.ui.pages.library

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.player.FadeExo.fadePlay
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.FavPlayListLibrary
import yos.music.player.data.libraries.LibraryDisplayMode
import yos.music.player.data.libraries.LibraryLayoutStore
import yos.music.player.data.libraries.LibrarySectionId
import yos.music.player.data.libraries.LibrarySourceChoice
import yos.music.player.data.libraries.LocalLibraryLayoutStore
import yos.music.player.data.libraries.LocalLibrarySectionId
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.PlayList
import yos.music.player.data.libraries.PlayListLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.CollectedAlbumsObject
import yos.music.player.data.objects.CollectedPlaylistsObject
import yos.music.player.data.objects.DiscoveryObject
import yos.music.player.data.objects.FollowedArtistsObject
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.KugouCollectedAlbum
import yos.music.player.data.objects.KugouProfileState
import yos.music.player.data.objects.KugouSyncCoordinator
import yos.music.player.data.objects.KugouVipState
import yos.music.player.data.objects.LibraryObject
import yos.music.player.data.objects.LocalDailyRecommendObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.objects.PersonalFmObject
import yos.music.player.data.objects.UserPlaylistsObject
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouPlaylist
import yos.music.player.data.repositories.KugouProfileRepository
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.PendingPlaylistStore
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.navigation.cirro.LocalNavigationCallerLauncher
import yos.music.player.ui.navigation.cirro.NavigationCaller
import yos.music.player.ui.navigation.preloadAlbumBackdropColor
import yos.music.player.ui.navigation.preloadLocalAlbumBackdropColor
import yos.music.player.ui.navigation.preloadPlaylistBackdropColor
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.theme.placeholderPlaylistDefaultRes
import kotlin.random.Random
import yos.music.player.ui.navigation.rememberPageData
import yos.music.player.ui.pages.discovery.RecentListeningRail
import yos.music.player.ui.pages.library.playlists.sharedPlaylistCoverKey
import yos.music.player.ui.pages.library.playlists.validPlaylistCollectionGid
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.toUI
import yos.music.player.ui.widgets.basic.DiscoveryMinImageSize
import yos.music.player.ui.widgets.basic.LocalSonifyStablePaneWidthDp
import yos.music.player.ui.widgets.basic.SharedCoverStyle
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.calculateAdaptiveImageLayout
import yos.music.player.ui.widgets.basic.preloadRawCover
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.mochi.MochiSegmentedDefaults

private sealed interface CollectionEntry {
    val gridItem: LibraryGridItem

    data class OnlinePlaylistEntry(
        val playlist: KugouPlaylist,
        override val gridItem: LibraryGridItem,
    ) : CollectionEntry

    data class CollectedAlbumEntry(
        val album: KugouCollectedAlbum,
        override val gridItem: LibraryGridItem,
    ) : CollectionEntry

    data class LocalFavoritesEntry(
        val songs: List<YosMediaItem>,
        override val gridItem: LibraryGridItem,
    ) : CollectionEntry

    data class LocalPlaylistEntry(
        val playlist: PlayList,
        val resolvedSongs: List<YosMediaItem>,
        override val gridItem: LibraryGridItem,
    ) : CollectionEntry

    data class LocalAlbumEntry(
        val albumName: String,
        val songs: List<YosMediaItem>,
        override val gridItem: LibraryGridItem,
    ) : CollectionEntry
}

/**
 * 构建本地漫游扇形画廊队列：优先选取不同专辑且带封面的曲目，保证扇形叠放的 5 张封面各具色彩，
 * 随后补齐其余曲目；相同 seed 下确定性稳定，避免重组时扇形乱跳。
 */
private fun buildLocalRoamDeck(songs: List<YosMediaItem>, seed: Int, limit: Int = 30): List<YosMediaItem> {
    if (songs.isEmpty()) return emptyList()
    val shuffled = songs.shuffled(Random(seed))
    val result = ArrayList<YosMediaItem>(songs.size.coerceAtMost(limit))
    val seenAlbums = HashSet<String>()
    val leftovers = ArrayList<YosMediaItem>()
    for (song in shuffled) {
        val albKey = song.album?.takeIf { it.isNotBlank() } ?: song.thumb?.toString()
        if (song.thumb != null && albKey != null && seenAlbums.add(albKey)) {
            result.add(song)
            if (result.size >= limit) return result
        } else {
            leftovers.add(song)
        }
    }
    for (song in leftovers) {
        if (result.size >= limit) break
        result.add(song)
    }
    return result
}

private fun parsePinnedSet(raw: String): Set<String> =
    raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

private fun togglePinnedKey(key: String) {
    val current = parsePinnedSet(SettingsLibrary.LibraryPinnedIds).toMutableSet()
    if (!current.add(key)) current.remove(key)
    SettingsLibrary.LibraryPinnedIds = current.joinToString(",")
}

private fun onlinePlaylistKey(pl: KugouPlaylist): String =
    pl.listid.ifEmpty { pl.gid }.ifEmpty { pl.sourceGid }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NewLibrary(
    navController: NavController,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenOnlinePlaylist: (PlaylistSelection) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val fallbackScreenWidthDp = LocalConfiguration.current.screenWidthDp
    val stablePaneWidth = LocalSonifyStablePaneWidthDp.current
    val containerWidth = if (stablePaneWidth.isSpecified) {
        stablePaneWidth
    } else {
        with(density) {
            val px = windowInfo.containerSize.width
            if (px > 0) px.toDp() else fallbackScreenWidthDp.dp
        }
    }
    val gridLayout = remember(containerWidth) {
        calculateAdaptiveImageLayout(
            containerWidth = containerWidth,
            startPadding = 20.dp,
            endPadding = 20.dp,
            minImageSize = DiscoveryMinImageSize,
            spacing = 15.dp
        )
    }
    val gridColumns = gridLayout.itemCount.coerceAtLeast(2)
    val gridCoverSizePx = with(density) { gridLayout.itemSize.roundToPx() }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val recentListState = rememberLazyListState()
    val artistsListState = rememberLazyListState()
    val localPillsListState = rememberLazyListState()
    val localRecentListState = rememberLazyListState()
    val localArtistsListState = rememberLazyListState()
    var localRoamSeed by rememberPageData("NewLibrary_local_roam_seed") { 1 }
    var localRoamIndex by rememberPageData("NewLibrary_local_roam_index") { 0 }
    var localScanning by remember { mutableStateOf(false) }

    val displayMode = SettingsLibrary.libraryDisplayMode
    val showOnline = displayMode.showsOnline
    val initialTab = remember {
        when (
            BottomBarLayoutStore.resolveInitialLibrarySource(
                displayMode = displayMode,
                defaultSource = SettingsLibrary.defaultLibrarySource
            )
        ) {
            LibrarySourceChoice.LOCAL -> LibrarySourceTab.Local
            LibrarySourceChoice.ONLINE -> LibrarySourceTab.Online
        }
    }
    var selectedTab by rememberPageData("NewLibrary_selected_tab") { initialTab }
    val effectiveTab = when (displayMode) {
        LibraryDisplayMode.LOCAL_ONLY -> LibrarySourceTab.Local
        LibraryDisplayMode.ONLINE_ONLY -> LibrarySourceTab.Online
        LibraryDisplayMode.BOTH -> selectedTab
    }
    LaunchedEffect(displayMode) {
        if (effectiveTab != selectedTab) {
            selectedTab = effectiveTab
        }
    }

    // 顶层读取，规避 state-read-scope-trap
    val libraryLayout by LibraryLayoutStore.sections
    val visibleLibrarySections = remember(libraryLayout) { libraryLayout.filter { it.visible } }
    val onlineHeroCardOrder by LibraryLayoutStore.heroCards
    val onlineHeroRailLayout = remember(containerWidth, onlineHeroCardOrder.size) {
        resolveHeroRailLayout(containerWidth, onlineHeroCardOrder.size)
    }
    val heroPagerState = rememberPagerState(pageCount = { onlineHeroRailLayout.pageCount.coerceAtLeast(1) })

    val localLibraryLayout by LocalLibraryLayoutStore.sections
    val visibleLocalLibrarySections = remember(localLibraryLayout) {
        localLibraryLayout.filter { it.visible }
    }
    val localHeroCardOrder by LocalLibraryLayoutStore.heroCards
    val localHeroRailLayout = remember(containerWidth, localHeroCardOrder.size) {
        resolveHeroRailLayout(containerWidth, localHeroCardOrder.size)
    }
    val localHeroPagerState = rememberPagerState(pageCount = { localHeroRailLayout.pageCount.coerceAtLeast(1) })

    val accountUserid = KugouAccountState.userid
    val isLoggedIn = KugouAccountState.isLoggedIn
    val authVersion = KugouAccountState.authVersion
    val vipDetail = KugouVipState.vipDetail
    val isVip = KugouAccountState.hasVipToken || (vipDetail?.isVip == true)
    // 用户资料（头像/昵称）：来自 /user/detail，冷启动先读 MMKV 缓存（不闪字母）
    val profileAvatarUrl = KugouProfileState.avatarUrl
    val profileNickname = KugouProfileState.nickname

    val refreshing = remember { mutableStateOf(false) }
    val contextEntry = remember { mutableStateOf<CollectionEntry?>(null) }

    // 记录当前从本页触发播放的集合 key（配合全局 isPlaying 状态同步网格右下角的播放/暂停图标）
    var activeCollectionPlayKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showOnline, isLoggedIn, accountUserid, authVersion) {
        if (!showOnline) return@LaunchedEffect
        DiscoveryObject.ensureFresh()
        PersonalFmObject.ensureLoaded()
        if (isLoggedIn) {
            FollowedArtistsObject.ensureLoaded()
            CollectedAlbumsObject.ensureLoaded()
            CollectedPlaylistsObject.ensureLoaded()
            UserPlaylistsObject.ensureLoaded()
            KugouProfileRepository.ensureLoaded()
        } else {
            UserPlaylistsObject.reset()
        }
    }

    val playlistsRev = KugouSyncCoordinator.playlistsRevision.value
    LaunchedEffect(showOnline, playlistsRev) {
        if (showOnline && playlistsRev > 0 && isLoggedIn) {
            UserPlaylistsObject.ensureLoaded(force = true)
        }
    }
    val artistsRev = KugouSyncCoordinator.artistsRevision.value
    LaunchedEffect(showOnline, artistsRev) {
        if (showOnline && artistsRev > 0 && isLoggedIn) {
            FollowedArtistsObject.ensureLoaded(force = true)
        }
    }
    val albumsRev = KugouSyncCoordinator.albumsRevision.value
    LaunchedEffect(showOnline, albumsRev) {
        if (showOnline && albumsRev > 0 && isLoggedIn) {
            CollectedAlbumsObject.ensureLoaded(force = true)
        }
    }

    val dailySongs = DiscoveryObject.everydayRecommendSongs.value
    val dailyStatus = DiscoveryObject.everydayRecommendSongsStatus.value
    val fmSongs = PersonalFmObject.songs.value
    var fmFocusIndex by remember { mutableIntStateOf(PersonalFmObject.homeFocusIndex) }
    var pendingFmSwitchHash by remember { mutableStateOf<String?>(null) }
    var pendingFmSwitchDeadlineMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        snapshotFlow {
            val isFm = MediaController.isFmQueue.value
            val playingId = MediaController.musicPlaying.value?.mediaId
            val currentSongs = PersonalFmObject.songs.value
            val idx = if (isFm && !playingId.isNullOrBlank()) {
                currentSongs.indexOfFirst { song ->
                    playingId.equals(song.hash, ignoreCase = true) ||
                        playingId.endsWith(song.hash, ignoreCase = true)
                }
            } else -1
            Triple(isFm, playingId, idx)
        }
            .distinctUntilChanged()
            .collect { (isFm, playingId, idx) ->
                if (!isFm || playingId.isNullOrBlank()) {
                    pendingFmSwitchHash = null
                    return@collect
                }
                val pendingHash = pendingFmSwitchHash
                if (pendingHash != null) {
                    val matchesTarget = playingId.equals(pendingHash, ignoreCase = true) ||
                        playingId.endsWith(pendingHash, ignoreCase = true)
                    if (matchesTarget) {
                        pendingFmSwitchHash = null
                    } else if (SystemClock.uptimeMillis() < pendingFmSwitchDeadlineMs) {
                        // 本地刚发起切歌，播放器仍在异步切曲，忽略旧曲目的回声，防止拉回旧焦点
                        return@collect
                    } else {
                        pendingFmSwitchHash = null
                    }
                }
                if (idx >= 0 && idx != fmFocusIndex) {
                    fmFocusIndex = idx
                    PersonalFmObject.homeFocusIndex = idx
                }
            }
    }
    val recentSongsRaw = MusicLibrary.recentlyPlayed
    val recentSongs = remember(recentSongsRaw) { recentSongsRaw.take(10) }
    val onlineArtistsSort = SettingsLibrary.OnlineArtistsSort
    val onlineArtistsDescending = SettingsLibrary.OnlineArtistsDescending
    val rawFollowedArtists = if (isLoggedIn) FollowedArtistsObject.artists.value else emptyList()
    val followedArtists = remember(rawFollowedArtists, onlineArtistsSort, onlineArtistsDescending) {
        sortAndIndexLibraryItems(
            items = rawFollowedArtists,
            sortOrdinal = onlineArtistsSort,
            descending = onlineArtistsDescending,
            isSearching = false,
            nameSelector = { it.name },
        ).sortedItems
    }

    val collectedAlbumsSort = SettingsLibrary.CollectedAlbumsSort
    val collectedAlbumsDescending = SettingsLibrary.CollectedAlbumsDescending
    val rawCollectedAlbums = if (isLoggedIn) CollectedAlbumsObject.albums.value else emptyList()
    val collectedAlbums = remember(rawCollectedAlbums, collectedAlbumsSort, collectedAlbumsDescending) {
        sortAndIndexLibraryItems(
            items = rawCollectedAlbums,
            sortOrdinal = collectedAlbumsSort,
            descending = collectedAlbumsDescending,
            isSearching = false,
            nameSelector = { it.name },
            songCountSelector = { it.songCount },
        ).sortedItems
    }

    val onlinePlaylistsSort = SettingsLibrary.OnlinePlaylistsSort
    val onlinePlaylistsDescending = SettingsLibrary.OnlinePlaylistsDescending
    val collectedPlaylists = if (isLoggedIn) CollectedPlaylistsObject.entries.value else emptyList()
    val userPlaylists = if (isLoggedIn) UserPlaylistsObject.playlists.value else emptyList()
    val mergedOnlinePlaylists = remember(
        userPlaylists,
        collectedPlaylists,
        isLoggedIn,
        onlinePlaylistsSort,
        onlinePlaylistsDescending
    ) {
        if (!isLoggedIn) {
            emptyList()
        } else {
            val visible = CollectedPlaylistsObject.mergeEntries(userPlaylists)
                .filterNot { it.source == 2 || (it.isDef == 1 && it.songCount == 0) }
            val pinned = visible.filter { it.isDef != 0 }
            val sortable = visible.filter { it.isDef == 0 }
            val sorted = sortAndIndexLibraryItems(
                items = sortable,
                sortOrdinal = onlinePlaylistsSort,
                descending = onlinePlaylistsDescending,
                isSearching = false,
                nameSelector = { it.name },
                songCountSelector = { it.songCount },
            ).sortedItems
            pinned + sorted
        }
    }

    val pinnedRaw = SettingsLibrary.LibraryPinnedIds
    val pinnedSet = remember(pinnedRaw) { parsePinnedSet(pinnedRaw) }

    val onlineCollectionEntries = remember(mergedOnlinePlaylists, collectedAlbums, pinnedSet, context) {
        val plEntries = mergedOnlinePlaylists.map { pl ->
            val playlistId = onlinePlaylistKey(pl)
            val key = "pl:$playlistId"
            val sub = if (pl.songCount > 0) {
                "${pl.songCount} " + context.getString(R.string.online_playlists_song_unit)
            } else ""
            val canRemove = pl.isCollectedPlaylist || (pl.isDef == 0 && pl.canEditTracks)
            CollectionEntry.OnlinePlaylistEntry(
                playlist = pl,
                gridItem = LibraryGridItem(
                    pinKey = key,
                    title = pl.name,
                    subtitle = sub,
                    coverData = pl.coverUrl.takeIf { it.isNotBlank() },
                    isPinned = key in pinnedSet,
                    canRemove = canRemove,
                    sharedCoverKey = sharedPlaylistCoverKey(PlaylistSelection.Source.User, playlistId)
                )
            )
        }
        val albEntries = collectedAlbums.map { album ->
            val key = "alb:${album.albumId.ifBlank { album.name }}"
            CollectionEntry.CollectedAlbumEntry(
                album = album,
                gridItem = LibraryGridItem(
                    pinKey = key,
                    title = album.name,
                    subtitle = if (album.songCount > 0) {
                        context.getString(R.string.page_library_album_desc, album.songCount)
                    } else "",
                    coverData = album.coverUrl.takeIf { it.isNotBlank() },
                    isPinned = key in pinnedSet,
                    canRemove = true,
                    sharedCoverKey = album.albumId.takeIf { it.isNotBlank() }?.let { "album/collected/$it" }
                )
            )
        }
        (plEntries + albEntries).sortedByDescending { it.gridItem.isPinned }
    }
    val onlineGridItems = remember(onlineCollectionEntries) { onlineCollectionEntries.map { it.gridItem } }
    val onlineGridRows = remember(onlineGridItems, gridColumns) { onlineGridItems.chunked(gridColumns) }
    val onlineEntryByKey = remember(onlineCollectionEntries) { onlineCollectionEntries.associateBy { it.gridItem.pinKey } }

    val localSongs = MusicLibrary.songs
    val localAlbums = MusicLibrary.albums
    val localArtists = MusicLibrary.artists
    val localFavorites = FavPlayListLibrary.favPlayList
    val localFavoritesCount = localFavorites.size
    val localByUri = remember(localSongs) { localSongs.associateBy { it.uri } }

    LaunchedEffect(effectiveTab) {
        if (effectiveTab == LibrarySourceTab.Local) {
            LocalDailyRecommendObject.ensureToday()
        }
    }
    val localDailyDay = LocalDailyRecommendObject.dayStamp.intValue
    val localDailySalt = LocalDailyRecommendObject.refreshSalt.intValue
    val localDailyRev = LocalDailyRecommendObject.revision.value
    val localDailySongs = remember(localSongs, localFavorites, recentSongsRaw, localDailyDay, localDailySalt, localDailyRev) {
        LocalDailyRecommendObject.generate(
            allLocalSongs = localSongs,
            favorites = localFavorites,
            recentlyPlayed = recentSongsRaw,
            day = localDailyDay,
            salt = localDailySalt
        )
    }

    val localRoamSongs = remember(localSongs, localRoamSeed) {
        buildLocalRoamDeck(localSongs, seed = localRoamSeed)
    }
    LaunchedEffect(localRoamSongs.size) {
        if (localRoamSongs.isEmpty()) {
            localRoamIndex = 0
        } else if (localRoamIndex !in localRoamSongs.indices) {
            localRoamIndex = 0
        }
    }

    val localRecentAddedSongs = remember(localSongs) {
        localSongs
            .sortedByDescending { it.addDate ?: it.modifiedDate ?: 0L }
            .take(15)
    }

    val localRecentPlayedSongs = remember(recentSongsRaw, localByUri) {
        recentSongsRaw
            .asSequence()
            .filter { item ->
                item.mediaId?.startsWith("kugou-online-") != true &&
                    item.uri != null &&
                    item.uri in localByUri
            }
            .take(10)
            .toList()
    }

    val localArtistPreviews = remember(localArtists, localSongs) {
        localArtists
            .mapNotNull { artistName ->
                val songs = MusicLibrary.Artist[artistName]
                if (songs.isEmpty()) return@mapNotNull null
                LocalArtistPreview(
                    name = artistName,
                    coverThumb = songs.firstOrNull { it.thumb != null }?.thumb ?: songs.firstOrNull()?.thumb,
                    songCount = songs.size
                )
            }
            .sortedByDescending { it.songCount }
            .take(20)
    }

    val localPlaylistPlaceholderRes = placeholderPlaylistDefaultRes()
    val hasLocalSongs = localSongs.isNotEmpty()
    val localPlaylistsSort = SettingsLibrary.LocalPlaylistsSort
    val localPlaylistsDescending = SettingsLibrary.LocalPlaylistsDescending
    val localAlbumsSort = SettingsLibrary.LocalAlbumsSort
    val localAlbumsDescending = SettingsLibrary.LocalAlbumsDescending
    val localCollectionEntries = remember(
        PlayListLibrary.playList,
        localFavorites,
        hasLocalSongs,
        localAlbums,
        localByUri,
        pinnedSet,
        localPlaylistPlaceholderRes,
        localPlaylistsSort,
        localPlaylistsDescending,
        localAlbumsSort,
        localAlbumsDescending,
        context
    ) {
        val sortedLocalPlaylists = sortAndIndexLibraryItems(
            items = PlayListLibrary.playList,
            sortOrdinal = localPlaylistsSort,
            descending = localPlaylistsDescending,
            isSearching = false,
            nameSelector = { it.name },
            songCountSelector = { it.songDataList.size },
        ).sortedItems
        val sortedLocalAlbums = sortAndIndexLibraryItems(
            items = localAlbums,
            sortOrdinal = localAlbumsSort,
            descending = localAlbumsDescending,
            isSearching = false,
            nameSelector = { it },
            songCountSelector = { MusicLibrary.Album[it].size },
        ).sortedItems
        val favEntries = if (hasLocalSongs || localFavorites.isNotEmpty()) {
            val key = "lfav"
            listOf(
                CollectionEntry.LocalFavoritesEntry(
                    songs = localFavorites,
                    gridItem = LibraryGridItem(
                        pinKey = key,
                        title = context.getString(R.string.page_library_playlists_fav_title),
                        subtitle = context.getString(R.string.library_local_playlist_sub_fmt, localFavorites.size),
                        coverData = localFavorites.firstOrNull { it.thumb != null }?.thumb
                            ?: localFavorites.firstOrNull()?.thumb
                            ?: localPlaylistPlaceholderRes,
                        isPinned = key in pinnedSet,
                        canRemove = false
                    )
                )
            )
        } else {
            emptyList()
        }
        val plEntries = sortedLocalPlaylists.map { pl ->
            val resolved = pl.songDataList.mapNotNull { localByUri[it] }
            val key = "lpl:${pl.listID}"
            CollectionEntry.LocalPlaylistEntry(
                playlist = pl,
                resolvedSongs = resolved,
                gridItem = LibraryGridItem(
                    pinKey = key,
                    title = pl.name,
                    subtitle = context.getString(R.string.library_local_playlist_sub_fmt, resolved.size),
                    coverData = resolved.firstOrNull { it.thumb != null }?.thumb
                        ?: resolved.firstOrNull()?.thumb
                        ?: localPlaylistPlaceholderRes,
                    isPinned = key in pinnedSet,
                    canRemove = true
                )
            )
        }
        val albEntries = sortedLocalAlbums.mapNotNull { albumName ->
            val songs = MusicLibrary.Album[albumName]
            if (songs.isEmpty()) return@mapNotNull null
            val key = "lalb:$albumName"
            val artist = songs.firstOrNull()?.artists?.takeIf { it.isNotBlank() }
            val subtitle = if (artist != null) {
                "$artist · ${context.getString(R.string.page_library_album_desc, songs.size)}"
            } else {
                context.getString(R.string.page_library_album_desc, songs.size)
            }
            CollectionEntry.LocalAlbumEntry(
                albumName = albumName,
                songs = songs,
                gridItem = LibraryGridItem(
                    pinKey = key,
                    title = albumName,
                    subtitle = subtitle,
                    coverData = songs.firstOrNull { it.thumb != null }?.thumb ?: songs.firstOrNull()?.thumb,
                    isPinned = key in pinnedSet,
                    canRemove = false,
                    sharedCoverKey = "album/local/$albumName"
                )
            )
        }
        (favEntries + plEntries + albEntries).sortedByDescending { it.gridItem.isPinned }
    }
    val localGridItems = remember(localCollectionEntries) { localCollectionEntries.map { it.gridItem } }
    val localGridRows = remember(localGridItems, gridColumns) { localGridItems.chunked(gridColumns) }
    val localEntryByKey = remember(localCollectionEntries) { localCollectionEntries.associateBy { it.gridItem.pinKey } }

    fun triggerLocalRescan() {
        if (localScanning) return
        localScanning = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching { MusicLibrary.scanMedia(context) }
                }
                val size = MusicLibrary.songs.size
                val msg = if (size == 0) {
                    context.getString(R.string.tip_no_song)
                } else {
                    context.getString(R.string.tip_scan_finished, size)
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } finally {
                localScanning = false
            }
        }
    }

    suspend fun resolveTracks(entry: CollectionEntry): List<YosMediaItem> = when (entry) {
        is CollectionEntry.LocalFavoritesEntry -> entry.songs
        is CollectionEntry.LocalPlaylistEntry -> entry.resolvedSongs
        is CollectionEntry.LocalAlbumEntry -> entry.songs
        is CollectionEntry.CollectedAlbumEntry -> {
            val albumId = CollectedAlbumsObject.resolveAlbumId(entry.album)
            if (albumId.isNullOrBlank()) emptyList()
            else KugouRepository.getAlbumSongs(albumId).getOrDefault(emptyList())
                .map { KugouRepository.toQueueMediaItem(it) }
        }
        is CollectionEntry.OnlinePlaylistEntry -> {
            val pl = entry.playlist
            val id = onlinePlaylistKey(pl)
            val result = when {
                pl.listid.startsWith("local_") -> Result.success(emptyList())
                validPlaylistCollectionGid(id) != null -> KugouRepository.getPlaylistSongsByGcid(id)
                else -> {
                    val primary = KugouRepository.getPlaylistSongs(id)
                    val gcid = validPlaylistCollectionGid(pl.sourceGid)
                    if (pl.isCollectedPlaylist && gcid != null && primary.getOrNull().isNullOrEmpty()) {
                        KugouRepository.getPlaylistSongsByGcid(gcid)
                    } else primary
                }
            }
            result.getOrDefault(emptyList()).map { KugouRepository.toQueueMediaItem(it) }
        }
    }

    fun playEntryNow(entry: CollectionEntry) {
        val key = entry.gridItem.pinKey
        if (activeCollectionPlayKey == key && MediaController.playingMusicList.value?.isNotEmpty() == true) {
            if (MediaViewModelObject.isPlaying.value) {
                MediaController.mediaControl?.fadePause()
            } else {
                MediaController.mediaControl?.fadePlay()
            }
            return
        }
        scope.launch {
            val queue = resolveTracks(entry)
            if (queue.isEmpty()) {
                Toast.makeText(context, R.string.library_action_empty_tracks, Toast.LENGTH_SHORT).show()
                return@launch
            }
            activeCollectionPlayKey = key
            launch(Dispatchers.IO) {
                MediaController.prepare(queue.first(), queue)
            }
        }
    }

    fun playEntryNext(entry: CollectionEntry) {
        scope.launch {
            val queue = resolveTracks(entry)
            if (queue.isEmpty()) {
                Toast.makeText(context, R.string.library_action_empty_tracks, Toast.LENGTH_SHORT).show()
                return@launch
            }
            queue.asReversed().forEach { item ->
                MediaController.playNext(item)
            }
            Toast.makeText(context, R.string.library_action_added_next, Toast.LENGTH_SHORT).show()
        }
    }

    val callerLauncher = LocalNavigationCallerLauncher.current

    fun openEntry(entry: CollectionEntry, caller: NavigationCaller? = null) {
        when (entry) {
            is CollectionEntry.LocalFavoritesEntry -> {
                navController.toUI(UI.LocalFavorites)
            }
            is CollectionEntry.LocalPlaylistEntry -> {
                navController.navigate(UI.localPlaylistDetailRoute(entry.playlist.listID))
            }
            is CollectionEntry.LocalAlbumEntry -> {
                val albumName = entry.albumName
                val key = entry.gridItem.sharedCoverKey ?: "album/local/$albumName"
                val navigateAction = {
                    SharedCoverStyle.lastSourceCorner = 7.dp
                    LibraryObject.setTargetAlbumName(albumName)
                    NavGuard.run {
                        navController.toUI(UI.AlbumInfo)
                    }
                }
                if (caller != null && callerLauncher != null) {
                    callerLauncher.openFromCaller(caller, key, navigateAction)
                } else {
                    navigateAction()
                }
            }
            is CollectionEntry.CollectedAlbumEntry -> {
                val album = entry.album
                fun launchAlbum(albumId: String) {
                    val key = "album/collected/$albumId"
                    val navigateAction = {
                        SharedCoverStyle.lastSourceCorner = 7.dp
                        OnlineAlbumObject.setSharedCoverKey(albumId, key)
                        OnlineAlbumObject.setSelected(
                            KugouNewAlbum(
                                albumId = albumId,
                                name = album.name,
                                singerName = "",
                                coverUrl = album.coverUrl,
                                songCount = album.songCount,
                                publishTime = null
                            )
                        )
                        NavGuard.run {
                            navController.navigate(UI.onlineAlbumRoute(albumId))
                        }
                    }
                    if (caller != null && callerLauncher != null) {
                        callerLauncher.openFromCaller(caller, key, navigateAction)
                    } else {
                        navigateAction()
                    }
                }
                if (album.albumId.isNotBlank()) {
                    launchAlbum(album.albumId)
                } else {
                    scope.launch {
                        val resolved = CollectedAlbumsObject.resolveAlbumId(album)
                        if (resolved.isNullOrBlank()) {
                            Toast.makeText(context, R.string.album_open_failed, Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        launchAlbum(resolved)
                    }
                }
            }
            is CollectionEntry.OnlinePlaylistEntry -> {
                val pl = entry.playlist
                val playlistId = onlinePlaylistKey(pl)
                val isLocalPending = pl.listid.startsWith("local_")
                val key = entry.gridItem.sharedCoverKey ?: "playlist/${PlaylistSelection.Source.User.name}/$playlistId"
                val navigateAction = {
                    SharedCoverStyle.lastSourceCorner = 7.dp
                    onOpenOnlinePlaylist(
                        PlaylistSelection(
                            source = PlaylistSelection.Source.User,
                            id = playlistId,
                            name = pl.name,
                            cover = pl.coverUrl,
                            songCount = pl.songCount,
                            sourceGid = pl.sourceGid.takeIf { it.isNotBlank() },
                            canEditTracks = pl.canEditTracks || isLocalPending,
                            ownerUserid = if (pl.isCollectedPlaylist) pl.listCreateUserid else accountUserid
                        )
                    )
                }
                if (caller != null && callerLauncher != null) {
                    callerLauncher.openFromCaller(caller, key, navigateAction)
                } else {
                    navigateAction()
                }
            }
        }
    }

    fun removeEntry(entry: CollectionEntry) {
        when (entry) {
            is CollectionEntry.LocalFavoritesEntry -> Unit
            is CollectionEntry.LocalPlaylistEntry -> PlayListLibrary.remove(entry.playlist)
            is CollectionEntry.LocalAlbumEntry -> Unit
            is CollectionEntry.CollectedAlbumEntry -> {
                scope.launch {
                    val album = entry.album
                    CollectedAlbumsObject.toggle(
                        album = KugouNewAlbum(
                            albumId = album.albumId,
                            name = album.name,
                            singerName = "",
                            coverUrl = album.coverUrl,
                            songCount = album.songCount,
                            publishTime = null
                        ),
                        artistId = album.artistId
                    ).onFailure {
                        Toast.makeText(context, it.message ?: context.getString(R.string.album_open_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is CollectionEntry.OnlinePlaylistEntry -> {
                val pl = entry.playlist
                scope.launch {
                    when {
                        pl.isCollectedPlaylist -> {
                            CollectedPlaylistsObject.uncollect(pl)
                                .onSuccess {
                                    UserPlaylistsObject.removeLocal {
                                        it.isCollectedPlaylist && it.sourceGid == pl.sourceGid
                                    }
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: context.getString(R.string.playlist_collect_failed), Toast.LENGTH_SHORT).show()
                                }
                        }
                        pl.listid.startsWith("local_") -> {
                            PendingPlaylistStore.delete(pl.listid)
                            UserPlaylistsObject.removeLocal { it === pl }
                        }
                        else -> {
                            KugouRepository.deleteMyPlaylist(pl)
                                .onSuccess {
                                    UserPlaylistsObject.removeLocal { it === pl }
                                    KugouSyncCoordinator.notifyPlaylistsChanged()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: context.getString(R.string.playlist_collect_failed), Toast.LENGTH_SHORT).show()
                                }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Title(
            title = stringResource(id = R.string.page_library_title),
            listState = listState,
            extraTopPadding = 37.dp,
            refreshing = refreshing.value,
            onRefresh = {
                refreshing.value = true
                scope.launch {
                    if (effectiveTab == LibrarySourceTab.Local) {
                        withContext(Dispatchers.IO) {
                            runCatching { MusicLibrary.scanMedia(context) }
                        }
                        val size = MusicLibrary.songs.size
                        val msg = if (size == 0) {
                            context.getString(R.string.tip_no_song)
                        } else {
                            context.getString(R.string.tip_scan_finished, size)
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } else {
                        DiscoveryObject.refreshAll()
                        if (isLoggedIn) {
                            KugouSyncCoordinator.refreshAllAsync()
                        }
                        delay(450)
                    }
                    refreshing.value = false
                }
            },
            leftBarIcon = {
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "profile",
                    visualKey = listOf(profileAvatarUrl, accountUserid, isLoggedIn, isVip),
                    groupKey = "profile",
                    glassHosted = false,
                ) {
                KugouProfileAvatarButton(
                    isLoggedIn = isLoggedIn,
                    nickname = profileNickname ?: vipDetail?.nickname,
                    userid = accountUserid,
                    isVip = isVip,
                    onClick = { navController.toUI(UI.Settings.KugouLogin) },
                    avatarUrl = profileAvatarUrl
                )
                }
            },
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Filled.MoreVert,
                    onBack = onOpenSettings,
                    actionKey = "more",
                    visualKey = Icons.Filled.MoreVert.name,
                )
            }
        ) {
            if (displayMode.showsSwitcher) {
                item("segmented_control", contentType = "segmented_control") {
                    val pageGradient = LocalPageGradient.current
                    val isDark = isFlamingoInDarkMode()
                    val defaultThumb = if (isDark) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }
                    val thumbColor = pageGradient?.averageColor(defaultThumb) ?: defaultThumb
                    MochiSegmentedControl(
                        selectedIndex = if (effectiveTab == LibrarySourceTab.Online) 0 else 1,
                        onSelect = { idx ->
                            selectedTab = if (idx == 0) LibrarySourceTab.Online else LibrarySourceTab.Local
                        },
                        items = listOf(
                            stringResource(id = R.string.library_tab_online),
                            stringResource(id = R.string.library_tab_local)
                        ),
                        colors = MochiSegmentedDefaults.colors(
                            thumb = thumbColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 18.dp)
                    )
                }
            }

            if (effectiveTab == LibrarySourceTab.Local) {
                if (localSongs.isEmpty() && localCollectionEntries.isEmpty()) {
                    item("local_empty_card", contentType = "local_empty_card") {
                        LocalLibraryEmptyCard(
                            scanning = localScanning,
                            onScanNow = ::triggerLocalRescan,
                            onOpenSettings = { navController.toUI(UI.Settings.LibraryOverview) }
                        )
                    }
                } else if (visibleLocalLibrarySections.isEmpty()) {
                    item("local_library_hidden_empty", contentType = "empty_text") {
                        LibraryEmptyState(
                            onEdit = {
                                navController.toUI(
                                    UI.Settings.layoutCustomizationRoute(
                                        tab = yos.music.player.ui.pages.settings.performance.userinterface.LayoutCustomTab.LIBRARY.key,
                                        source = yos.music.player.ui.pages.settings.performance.userinterface.LibraryCustomSource.LOCAL.key
                                    )
                                )
                            }
                        )
                    }
                } else {
                    var renderedAnyLocalSection = false
                    var lastRenderedLocalSection: LocalLibrarySectionId? = null
                    visibleLocalLibrarySections.forEach { cfg ->
                        when (LocalLibrarySectionId.fromKey(cfg.id)) {
                            LocalLibrarySectionId.HeroWidgets -> {
                                val addTopSpacer = renderedAnyLocalSection
                                renderedAnyLocalSection = true
                                lastRenderedLocalSection = LocalLibrarySectionId.HeroWidgets
                                // 顶部氛围三卡片：本地每日推荐 + 本地漫游扇形画廊 + 最近添加杂志卡（支持自定义卡片顺序）
                                item("local_hero_widget_rail", contentType = "local_hero_widget_rail") {
                                    if (addTopSpacer) {
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    LocalLibraryHeroWidgetRail(
                                        containerWidth = containerWidth,
                                        pagerState = localHeroPagerState,
                                        cardOrder = localHeroCardOrder,
                                        dailySongs = localDailySongs,
                                        roamSongs = localRoamSongs,
                                        roamIndex = localRoamIndex,
                                        recentAddedSongs = localRecentAddedSongs,
                                        totalSongCount = localSongs.size,
                                        totalAlbumCount = localAlbums.size,
                                        nowPlayingProvider = { MediaController.musicPlaying.value },
                                        isGlobalPlayingProvider = { MediaViewModelObject.isPlaying.value },
                                        onPlayDailyToggle = {
                                            if (localDailySongs.isNotEmpty()) {
                                                val playing = MediaController.musicPlaying.value
                                                val isActive = playing != null && localDailySongs.any { isSameLocalSong(it, playing) }
                                                if (isActive) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    activeCollectionPlayKey = null
                                                    val queue = localDailySongs
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue.first(), queue)
                                                    }
                                                }
                                            }
                                        },
                                        onPlayDailySongAt = { index ->
                                            if (index in localDailySongs.indices) {
                                                activeCollectionPlayKey = null
                                                val song = localDailySongs[index]
                                                if (isSameLocalSong(song, MediaController.musicPlaying.value)) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    val queue = localDailySongs
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue[index], queue)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenDailyDetail = { navController.toUI(UI.LocalEverydayRecommendDetail) },
                                        onSwitchRoam = { nextIdx ->
                                            if (nextIdx in localRoamSongs.indices) {
                                                activeCollectionPlayKey = null
                                                localRoamIndex = nextIdx
                                                val queue = localRoamSongs
                                                scope.launch(Dispatchers.IO) {
                                                    MediaController.prepare(queue[nextIdx], queue)
                                                }
                                            }
                                        },
                                        onPlayCurrentRoamToggle = {
                                            if (localRoamSongs.isEmpty()) {
                                                navController.toUI(UI.NormalMusic)
                                            } else {
                                                activeCollectionPlayKey = null
                                                val idx = localRoamIndex.coerceIn(0, localRoamSongs.lastIndex)
                                                val song = localRoamSongs[idx]
                                                val isSame = isSameLocalSong(song, MediaController.musicPlaying.value)
                                                if (isSame) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    val queue = localRoamSongs
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue[idx], queue)
                                                    }
                                                }
                                            }
                                        },
                                        onShuffleRoam = {
                                            if (localSongs.isNotEmpty()) {
                                                activeCollectionPlayKey = null
                                                val nextSeed = localRoamSeed + 1
                                                localRoamSeed = nextSeed
                                                localRoamIndex = 0
                                                val nextDeck = buildLocalRoamDeck(localSongs, seed = nextSeed)
                                                if (nextDeck.isNotEmpty()) {
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(nextDeck.first(), nextDeck)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenAllSongs = { navController.toUI(UI.NormalMusic) },
                                        onPlayRecentAddedToggle = {
                                            if (localRecentAddedSongs.isNotEmpty()) {
                                                val playing = MediaController.musicPlaying.value
                                                val isActive = playing != null && localRecentAddedSongs.any { isSameLocalSong(it, playing) }
                                                if (isActive) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    activeCollectionPlayKey = null
                                                    val queue = localRecentAddedSongs
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue.first(), queue)
                                                    }
                                                }
                                            }
                                        },
                                        onPlayRecentAddedAt = { index ->
                                            if (index in localRecentAddedSongs.indices) {
                                                activeCollectionPlayKey = null
                                                val song = localRecentAddedSongs[index]
                                                if (isSameLocalSong(song, MediaController.musicPlaying.value)) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    val queue = localRecentAddedSongs
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue[index], queue)
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            LocalLibrarySectionId.QuickNavPills -> {
                                val addTopSpacer = renderedAnyLocalSection
                                renderedAnyLocalSection = true
                                lastRenderedLocalSection = LocalLibrarySectionId.QuickNavPills
                                // 轻量横向快捷胶囊入口栏（呼吸感高，不抢顶部大卡片视觉主角）
                                item("local_quick_nav_pills", contentType = "local_quick_nav_pills") {
                                    if (addTopSpacer) {
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    LocalQuickNavPillsRow(
                                        songCount = localSongs.size,
                                        favoriteCount = localFavoritesCount,
                                        albumCount = localAlbums.size,
                                        artistCount = localArtists.size,
                                        playlistCount = PlayListLibrary.playList.size,
                                        onSongsClick = { navController.toUI(UI.NormalMusic) },
                                        onFavoritesClick = { navController.toUI(UI.LocalFavorites) },
                                        onAlbumsClick = { navController.toUI(UI.LocalAlbums) },
                                        onArtistsClick = { navController.toUI(UI.LocalArtists) },
                                        onPlaylistsClick = { navController.toUI(UI.PlayLists) },
                                        listState = localPillsListState
                                    )
                                }
                            }

                            LocalLibrarySectionId.RecentPlayed -> {
                                // 最近播放（仅筛选本地有效曲目，复用在线同款横向吸附封面栏）
                                if (localRecentPlayedSongs.isNotEmpty()) {
                                    val addTopSpacer = renderedAnyLocalSection
                                    renderedAnyLocalSection = true
                                    lastRenderedLocalSection = LocalLibrarySectionId.RecentPlayed
                                    item("local_recent_songs_section", contentType = "recent_songs_section") {
                                        if (addTopSpacer) {
                                            Spacer(Modifier.height(22.dp))
                                        }
                                        LibrarySectionHeader(
                                            title = stringResource(id = R.string.library_recent_played),
                                            showChevron = true,
                                            onTitleClick = { navController.toUI(UI.RecentPlayedDetail) }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        RecentListeningRail(
                                            songs = localRecentPlayedSongs,
                                            listState = localRecentListState,
                                            onSongClick = { music, queue ->
                                                activeCollectionPlayKey = null
                                                scope.launch(Dispatchers.IO) {
                                                    MediaController.prepare(music, queue)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            LocalLibrarySectionId.LocalArtists -> {
                                // 本地艺人横向圆形头像墙（按本地曲目数排序，与在线关注艺人同款手感）
                                if (localArtistPreviews.isNotEmpty()) {
                                    val addTopSpacer = renderedAnyLocalSection
                                    renderedAnyLocalSection = true
                                    lastRenderedLocalSection = LocalLibrarySectionId.LocalArtists
                                    item("local_artists_section", contentType = "local_artists_section") {
                                        if (addTopSpacer) {
                                            Spacer(Modifier.height(22.dp))
                                        }
                                        LibrarySectionHeader(
                                            title = stringResource(id = R.string.library_local_artists_title),
                                            showChevron = true,
                                            onTitleClick = { navController.toUI(UI.LocalArtists) }
                                        )
                                        Spacer(Modifier.height(11.dp))
                                        LibraryLocalArtistsRail(
                                            artists = localArtistPreviews,
                                            containerWidth = containerWidth,
                                            listState = localArtistsListState,
                                            onArtistClick = { artist ->
                                                navController.navigate(UI.localArtistSongsRoute(artist.name))
                                            }
                                        )
                                    }
                                }
                            }

                            LocalLibrarySectionId.Collections -> {
                                val addTopSpacer = renderedAnyLocalSection
                                renderedAnyLocalSection = true
                                lastRenderedLocalSection = LocalLibrarySectionId.Collections
                                // 本地歌单与专辑合并大封面网格（与在线「歌单与收藏专辑」100% 对称）
                                item("local_collection_header", contentType = "section_header") {
                                    if (addTopSpacer) {
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    LibrarySectionHeader(
                                        title = stringResource(id = R.string.library_local_collection_title),
                                        showChevron = true,
                                        onTitleClick = { navController.toUI(UI.PlayLists) }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                }

                                if (localCollectionEntries.isEmpty()) {
                                    item("local_playlists_empty", contentType = "empty_text") {
                                        Text(
                                            text = stringResource(id = R.string.library_local_playlists_empty),
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                                        )
                                    }
                                } else {
                                    itemsIndexed(
                                        items = localGridRows,
                                        key = { _, row -> "local_row_${row.first().pinKey}" },
                                        contentType = { _, _ -> "library_collection_row" }
                                    ) { rowIndex, rowItems ->
                                        LaunchedEffect(rowItems) {
                                            kotlinx.coroutines.delay(150)
                                            rowItems.forEach { grid ->
                                                val e = localEntryByKey[grid.pinKey]
                                                if (e is CollectionEntry.LocalAlbumEntry) {
                                                    val coverThumb = e.songs.firstOrNull { it.thumb != null }?.thumb
                                                        ?: e.songs.firstOrNull()?.thumb
                                                    launch { preloadLocalAlbumBackdropColor(context, e.albumName, coverThumb) }
                                                }
                                            }
                                        }
                                        LibraryCollectionGridRow(
                                            items = rowItems,
                                            columns = gridColumns,
                                            coverSizePx = gridCoverSizePx,
                                            isLastRow = rowIndex == localGridRows.lastIndex,
                                            isItemPlaying = { pinKey ->
                                                MediaViewModelObject.isPlaying.value && activeCollectionPlayKey == pinKey
                                            },
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            placeholderRes = placeholderMusicArtworkRes(),
                                            onItemClick = { grid -> localEntryByKey[grid.pinKey]?.let { openEntry(it) } },
                                            onItemClickFromCaller = { grid, caller ->
                                                localEntryByKey[grid.pinKey]?.let { openEntry(it, caller) }
                                            },
                                            onItemPlayClick = { grid -> localEntryByKey[grid.pinKey]?.let(::playEntryNow) },
                                            onItemLongClick = { grid -> contextEntry.value = localEntryByKey[grid.pinKey] }
                                        )
                                    }
                                }
                            }

                            null -> Unit
                        }
                    }
                    if (lastRenderedLocalSection == LocalLibrarySectionId.HeroWidgets && localHeroRailLayout.usesPager) {
                        item("local_hero_widget_tail_spacer", contentType = "spacer") {
                            Spacer(Modifier.height(22.dp))
                        }
                    }
                }
            } else {
                // 在线音乐页：按自定义布局顺序渲染可见板块
                if (visibleLibrarySections.isEmpty()) {
                    item("library_empty", contentType = "empty_text") {
                        LibraryEmptyState(
                            onEdit = {
                                navController.toUI(
                                    UI.Settings.layoutCustomizationRoute(
                                        yos.music.player.ui.pages.settings.performance.userinterface.LayoutCustomTab.LIBRARY.key
                                    )
                                )
                            }
                        )
                    }
                } else {
                    var renderedAnySection = false
                    var lastRenderedSection: LibrarySectionId? = null
                    visibleLibrarySections.forEach { cfg ->
                        when (LibrarySectionId.fromKey(cfg.id)) {
                            LibrarySectionId.HeroWidgets -> {
                                val addTopSpacer = renderedAnySection
                                renderedAnySection = true
                                lastRenderedSection = LibrarySectionId.HeroWidgets
                                // 顶部双功能小组件自适应区
                                item("hero_widget_rail", contentType = "hero_widget_rail") {
                                    if (addTopSpacer) {
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    LibraryHeroWidgetRail(
                                        containerWidth = containerWidth,
                                        pagerState = heroPagerState,
                                        cardOrder = onlineHeroCardOrder,
                                        dailySongs = dailySongs,
                                        dailyStatus = dailyStatus,
                                        fmSongs = fmSongs,
                                        fmIndex = fmFocusIndex,
                                        nowPlayingMediaIdProvider = { MediaController.musicPlaying.value?.mediaId },
                                        isGlobalPlayingProvider = { MediaViewModelObject.isPlaying.value },
                                        onRetryDaily = { DiscoveryObject.loadEverydayRecommendSongs() },
                                        onPlayDailyToggle = {
                                            if (dailySongs.isNotEmpty()) {
                                                val currentMediaId = MediaController.musicPlaying.value?.mediaId
                                                val isDailyActive = !currentMediaId.isNullOrBlank() && dailySongs.any { song ->
                                                    currentMediaId.equals(song.hash, ignoreCase = true) ||
                                                        currentMediaId.endsWith(song.hash, ignoreCase = true)
                                                }
                                                if (isDailyActive) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    activeCollectionPlayKey = null
                                                    val queue = dailySongs.map { KugouRepository.toQueueMediaItem(it) }
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue.first(), queue)
                                                    }
                                                }
                                            }
                                        },
                                        onPlayDailySongAt = { index ->
                                            if (index in dailySongs.indices) {
                                                activeCollectionPlayKey = null
                                                val song = dailySongs[index]
                                                val currentMediaId = MediaController.musicPlaying.value?.mediaId
                                                val isSame = !currentMediaId.isNullOrBlank() &&
                                                    (currentMediaId.equals(song.hash, ignoreCase = true) ||
                                                        currentMediaId.endsWith(song.hash, ignoreCase = true))
                                                if (isSame) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    val queue = dailySongs.map { KugouRepository.toQueueMediaItem(it) }
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue[index], queue)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenDailyDetail = { navController.toUI(UI.EverydayRecommendDetail) },
                                        onSwitchFm = { nextIdx ->
                                            activeCollectionPlayKey = null
                                            val latestSongs = PersonalFmObject.songs.value
                                            if (nextIdx in latestSongs.indices) {
                                                val targetSong = latestSongs[nextIdx]
                                                fmFocusIndex = nextIdx
                                                PersonalFmObject.homeFocusIndex = nextIdx
                                                pendingFmSwitchHash = targetSong.hash
                                                pendingFmSwitchDeadlineMs = SystemClock.uptimeMillis() + 2500L
                                                PersonalFmObject.ensureAhead(nextIdx)
                                                val queue = latestSongs.map { KugouRepository.toQueueMediaItem(it) }
                                                scope.launch(Dispatchers.IO) {
                                                    MediaController.prepare(queue[nextIdx], queue, fmQueue = true)
                                                }
                                            }
                                        },
                                        onPlayCurrentFmToggle = {
                                            val latestSongs = PersonalFmObject.songs.value
                                            if (latestSongs.isEmpty()) {
                                                onOpenGallery()
                                            } else {
                                                activeCollectionPlayKey = null
                                                val idx = fmFocusIndex.coerceIn(0, latestSongs.lastIndex)
                                                val song = latestSongs[idx]
                                                val currentMediaId = MediaController.musicPlaying.value?.mediaId
                                                val isSame = !currentMediaId.isNullOrBlank() &&
                                                    (currentMediaId.equals(song.hash, ignoreCase = true) ||
                                                        currentMediaId.endsWith(song.hash, ignoreCase = true))
                                                if (isSame) {
                                                    if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
                                                    else MediaController.mediaControl?.fadePlay()
                                                } else {
                                                    pendingFmSwitchHash = song.hash
                                                    pendingFmSwitchDeadlineMs = SystemClock.uptimeMillis() + 2500L
                                                    val queue = latestSongs.map { KugouRepository.toQueueMediaItem(it) }
                                                    scope.launch(Dispatchers.IO) {
                                                        MediaController.prepare(queue[idx], queue, fmQueue = true)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenGallery = onOpenGallery,
                                        onOpenFmList = { navController.toUI(UI.PersonalFmDetail) },
                                        onOpenListenTogether = { navController.toUI(UI.listenTogetherRoute()) },
                                        onQuickCreateRoom = {
                                            yos.music.player.data.listentogether.ListenTogetherObject.openCreateRoomSheet()
                                        },
                                        onQuickJoinRoom = {
                                            yos.music.player.data.listentogether.ListenTogetherObject.openJoinRoomSheet()
                                        },
                                    )
                                }
                            }

                            LibrarySectionId.RecentPlayed -> {
                                // 最近播放（与主页「继续收听」一致的样式）
                                if (recentSongs.isNotEmpty()) {
                                    val addTopSpacer = renderedAnySection
                                    renderedAnySection = true
                                    lastRenderedSection = LibrarySectionId.RecentPlayed
                                    item("recent_songs_section", contentType = "recent_songs_section") {
                                        if (addTopSpacer) {
                                            Spacer(Modifier.height(22.dp))
                                        }
                                        LibrarySectionHeader(
                                            title = stringResource(id = R.string.library_recent_played),
                                            showChevron = true,
                                            onTitleClick = { navController.toUI(UI.RecentPlayedDetail) }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        RecentListeningRail(
                                            songs = recentSongs,
                                            listState = recentListState,
                                            onSongClick = { music, queue ->
                                                activeCollectionPlayKey = null
                                                scope.launch(Dispatchers.IO) {
                                                    MediaController.prepare(music, queue)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            LibrarySectionId.FollowedArtists -> {
                                // 关注的艺人
                                if (followedArtists.isNotEmpty()) {
                                    val addTopSpacer = renderedAnySection
                                    renderedAnySection = true
                                    lastRenderedSection = LibrarySectionId.FollowedArtists
                                    item("followed_artists_section", contentType = "followed_artists_section") {
                                        if (addTopSpacer) {
                                            Spacer(Modifier.height(22.dp))
                                        }
                                        LibrarySectionHeader(
                                            title = stringResource(id = R.string.library_followed_artists),
                                            showChevron = true,
                                            onTitleClick = { navController.toUI(UI.OnlineArtists) }
                                        )
                                        Spacer(Modifier.height(11.dp))
                                        LibraryFollowedArtistsRail(
                                            artists = followedArtists,
                                            containerWidth = containerWidth,
                                            listState = artistsListState,
                                            onArtistClick = { artist ->
                                                navController.navigate(
                                                    UI.artistDetailRoute(
                                                        artistId = artist.artistId,
                                                        artistName = artist.name
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            LibrarySectionId.Collections -> {
                                val addTopSpacer = renderedAnySection
                                renderedAnySection = true
                                lastRenderedSection = LibrarySectionId.Collections
                                // 歌单与收藏专辑（与最近播放、关注的艺人同款右箭头交互）
                                item("collection_header", contentType = "section_header") {
                                    if (addTopSpacer) {
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    LibrarySectionHeader(
                                        title = stringResource(id = R.string.library_collection_title),
                                        showChevron = true,
                                        onTitleClick = { navController.toUI(UI.OnlinePlaylists) }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                }

                                if (!isLoggedIn) {
                                    item("collection_login_tip", contentType = "login_tip") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(id = R.string.library_collection_login_hint),
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            Button(onClick = { navController.navigate(UI.Settings.KugouLogin) }) {
                                                Text(text = stringResource(id = R.string.library_profile_login))
                                            }
                                        }
                                    }
                                } else if (onlineCollectionEntries.isEmpty()) {
                                    item("collection_empty", contentType = "empty_text") {
                                        Text(
                                            text = stringResource(id = R.string.library_collection_empty),
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                        )
                                    }
                                } else {
                                    itemsIndexed(
                                        items = onlineGridRows,
                                        key = { _, row -> "online_row_${row.first().pinKey}" },
                                        contentType = { _, _ -> "library_collection_row" }
                                    ) { rowIndex, rowItems ->
                                        // 卡片进入视口并停留 150ms 后再预热封面 HCT 色板，快速惯性滑动划过的行自动取消，
                                        // 避免滚动期间集中解码与取色抢占帧预算；静止可见行仍零延迟命中主题色。
                                        LaunchedEffect(rowItems) {
                                            kotlinx.coroutines.delay(150)
                                            rowItems.forEach { grid ->
                                                when (val e = onlineEntryByKey[grid.pinKey]) {
                                                    is CollectionEntry.CollectedAlbumEntry -> {
                                                        if (e.album.albumId.isNotBlank()) {
                                                            launch { preloadAlbumBackdropColor(context, e.album.albumId, e.album.coverUrl) }
                                                        }
                                                    }
                                                    is CollectionEntry.OnlinePlaylistEntry -> {
                                                        val pid = onlinePlaylistKey(e.playlist)
                                                        launch {
                                                            preloadPlaylistBackdropColor(
                                                                context = context,
                                                                source = PlaylistSelection.Source.User.name,
                                                                playlistId = pid,
                                                                coverUrl = e.playlist.coverUrl
                                                            )
                                                        }
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        }
                                        LibraryCollectionGridRow(
                                            items = rowItems,
                                            columns = gridColumns,
                                            coverSizePx = gridCoverSizePx,
                                            isLastRow = rowIndex == onlineGridRows.lastIndex,
                                            isItemPlaying = { pinKey ->
                                                MediaViewModelObject.isPlaying.value && activeCollectionPlayKey == pinKey
                                            },
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            onItemClick = { grid -> onlineEntryByKey[grid.pinKey]?.let { openEntry(it) } },
                                            onItemClickFromCaller = { grid, caller ->
                                                onlineEntryByKey[grid.pinKey]?.let { openEntry(it, caller) }
                                            },
                                            onItemPlayClick = { grid -> onlineEntryByKey[grid.pinKey]?.let(::playEntryNow) },
                                            onItemLongClick = { grid -> contextEntry.value = onlineEntryByKey[grid.pinKey] }
                                        )
                                    }
                                }
                            }

                            null -> Unit
                        }
                    }
                    if (lastRenderedSection == LibrarySectionId.HeroWidgets && onlineHeroRailLayout.usesPager) {
                        item("hero_widget_tail_spacer", contentType = "spacer") {
                            Spacer(Modifier.height(22.dp))
                        }
                    }
                }
            }
        }
    }

    contextEntry.value?.let { entry ->
        LibraryCollectionContextDialog(
            item = entry.gridItem,
            onPlayNow = { playEntryNow(entry) },
            onTogglePin = { togglePinnedKey(entry.gridItem.pinKey) },
            onPlayNext = { playEntryNext(entry) },
            onRemove = { removeEntry(entry) },
            onDismiss = { contextEntry.value = null }
        )
    }
}

/** 资料库在线音乐页全部板块被隐藏时的空状态：提示 + 直接进入自定义编辑页。 */
@Composable
private fun LibraryEmptyState(onEdit: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.library_empty_hint),
            fontSize = 15.sp,
            modifier = Modifier.alpha(0.5f)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(id = R.string.library_empty_action),
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(YosRoundedCornerShape(20.dp))
                .clickable(onClick = onEdit)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
    }
}
