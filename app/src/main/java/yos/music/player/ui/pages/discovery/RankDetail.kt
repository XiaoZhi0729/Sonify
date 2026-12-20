package yos.music.player.ui.pages.discovery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.RankObject
import yos.music.player.data.repositories.KugouRankSong
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.navigation.rankPaletteKey
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.navigation.rememberDetailCoverPalette
import yos.music.player.ui.pages.library.DetailHeroMetaLine
import yos.music.player.ui.pages.library.DetailHeroTitle
import yos.music.player.ui.pages.library.DetailSongRowWide
import yos.music.player.ui.pages.library.DetailTintedDivider
import yos.music.player.ui.pages.library.FullScreenDetailScaffold
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.pages.library.playlists.ActionRowBlurBleed
import yos.music.player.ui.pages.library.playlists.ActionRowBottomPadding
import yos.music.player.ui.pages.library.playlists.ActionRowTopPadding
import yos.music.player.ui.pages.library.playlists.PlayActionRowMotion
import yos.music.player.ui.pages.library.playlists.PlaylistEmptyState
import yos.music.player.ui.pages.library.playlists.SearchFieldExpandedHeight
import yos.music.player.ui.pages.library.playlists.filterTracks
import yos.music.player.ui.pages.library.playlists.rememberPageSearch
import yos.music.player.ui.widgets.basic.DetailSongsSkeleton
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.basic.rememberContentFadeAlpha
import yos.music.player.ui.widgets.basic.rememberSkeletonShimmerForPage

/**
 * 排行榜详情页（全屏沉浸式封面 + HCT 感知调色板 + 页内形变搜索）。
 *
 * 数据链：KugouRepository.getRankSongs(rankId) → GET /rank/audio 分页拉全量
 * 播放链（整列表）：全部歌曲映射为队列用 YosMediaItem → MediaController.prepare(clicked, 完整列表)。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RankDetail(
    navController: NavController,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    entryId: String = "",
    scrimTransition: PageScrimTransition? = null,
) {
    val rank = RankObject.getSelected()

    if (rank == null) {
        Title(
            title = stringResource(id = R.string.discovery_rank_title),
            onBack = { navController.popBackStackSafely() }
        ) {
            item("NoRank") {
                Text(
                    text = stringResource(id = R.string.rank_detail_missing),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .alpha(0.6f)
                )
            }
        }
        return
    }

    val tracks = remember("RankDetail_tracks_${rank.rankId}") {
        mutableStateOf<List<KugouRankSong>>(emptyList())
    }
    val trackItems = tracks.value
    val songKeys = remember(trackItems) { lazyItemKeys(trackItems) { it.hash } }
    val queue = remember("RankDetail_queue_${rank.rankId}") {
        mutableStateOf<List<YosMediaItem>>(emptyList())
    }
    val status = remember("RankDetail_status_${rank.rankId}") { mutableStateOf("loading") }
    val scope = rememberCoroutineScope()
    val pageTransition = LocalPageTransitionState.current

    fun loadSongs() {
        status.value = "loading"
        scope.launch {
            val result = KugouRepository.getRankSongs(rank.rankId)
            val mappedQueue = result.getOrNull()?.let { list ->
                withContext(Dispatchers.Default) {
                    list.map { KugouRepository.toQueueMediaItem(it) }
                }
            }
            // 等展开弹簧临近落定再提交大列表状态，避免 375ms 动画中途被列表测量抢帧
            pageTransition?.awaitNearlySettled()
            result
                .onSuccess { list ->
                    tracks.value = list
                    queue.value = mappedQueue.orEmpty()
                    status.value = if (list.isEmpty()) "empty" else "ok"
                    android.util.Log.d(
                        "RankDetail",
                        "rankId=${rank.rankId} rankName=${rank.name} rank.songCount=${rank.songCount} parsed=${list.size}"
                    )
                }
                .onFailure { e ->
                    tracks.value = emptyList()
                    queue.value = emptyList()
                    status.value = "error:${e.message}"
                }
        }
    }

    fun playAt(index: Int) {
        val list = queue.value
        if (index !in list.indices) return
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(list[index], list, queueTitle = rank.name)
        }
    }

    LaunchedEffect(rank.rankId) {
        loadSongs()
    }

    val search = rememberPageSearch(resetKey = rank.rankId)
    val searching = search.filtering
    val visibleTracks = remember(trackItems, search.keyword) {
        filterTracks(
            tracks = trackItems,
            query = search.keyword,
            name = { it.name },
            artist = { it.author },
        )
    }
    val visibleKeys = remember(visibleTracks, songKeys) {
        visibleTracks.map { pair -> songKeys.getOrElse(pair.first) { "oob_${pair.first}" } }
    }
    BackHandler(enabled = search.expanded) { search.dismiss() }

    val showSkeleton = trackItems.isEmpty() &&
        status.value != "empty" &&
        !status.value.startsWith("error:")
    val shimmer = rememberSkeletonShimmerForPage(pending = showSkeleton)
    val contentAlpha = rememberContentFadeAlpha(hasData = trackItems.isNotEmpty())
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    val rankPaletteCacheKey = remember(rank.rankId, rank.coverUrl) {
        if (rank.coverUrl.isNotEmpty()) rankPaletteKey(rank.rankId, rank.coverUrl) else ""
    }
    val (paletteSeed, detailColors) = rememberDetailCoverPalette(
        entityKey = "rank:${rank.rankId}",
        paletteKey = rankPaletteCacheKey,
        imageData = rank.coverUrl.takeIf { it.isNotEmpty() },
    )
    val state = rememberLazyListState()

    FullScreenDetailScaffold(
        title = rank.name,
        identityKey = "rank:${rank.rankId}",
        coverModel = rank.coverUrl.takeIf { it.isNotEmpty() },
        paletteSeed = paletteSeed,
        resolvedColors = detailColors,
        listState = state,
        entryId = entryId,
        scrimTransition = scrimTransition,
        onBack = {
            if (search.expanded) search.dismiss() else navController.popBackStackSafely()
        },
        fallbackIconRes = R.drawable.ic_library_link_icon_songs,
        heroOverlayContent = { colors, _, _ ->
            val contentColor = LocalContentColor.current
            DetailHeroTitle(title = rank.name)

            val songCountDisplay = if (tracks.value.isNotEmpty()) tracks.value.size else rank.songCount
            Spacer(Modifier.height(6.dp))
            DetailHeroMetaLine(
                text = "$songCountDisplay " +
                    stringResource(id = R.string.online_playlists_song_unit) +
                    " · RANK",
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
                    playEnabled = queue.value.isNotEmpty(),
                    onShuffle = {
                        val list = queue.value
                        if (list.isNotEmpty()) {
                            MediaController.mediaControl?.shuffleModeEnabled = true
                            playAt(list.indices.random())
                        }
                    },
                    onPlayAll = {
                        MediaController.mediaControl?.shuffleModeEnabled = false
                        playAt(0)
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
                        emptyText = stringResource(id = R.string.rank_songs_empty),
                        contentColor = LocalContentColor.current
                    )
                }
            }

            if (showSkeleton) {
                item("Skeleton") {
                    DetailSongsSkeleton(shimmer = shimmer, rows = 6)
                }
            }

            if (status.value != "empty" && !(searching && visibleTracks.isEmpty())) {
                item("TopDivider") {
                    DetailTintedDivider(colors = colors)
                }
            }

            itemsIndexed(
                visibleTracks,
                key = { index, _ -> visibleKeys.getOrElse(index) { "oob_$index" } },
                contentType = { _, _ -> "rank_song_item" }
            ) { index, pair ->
                val originalIndex = pair.first
                val song = pair.second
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
                            DetailSongRowWide(music = KugouRepository.toDisplayMediaItem(song)) {
                                playAt(originalIndex)
                            }
                        } else {
                            MusicList(KugouRepository.toDisplayMediaItem(song)) {
                                playAt(originalIndex)
                            }
                        }
                    }
                }

                key("divider_$index") {
                    if (index < visibleTracks.size - 1) {
                        DetailTintedDivider(
                            colors = colors,
                            startPadding = 88.dp,
                            endPadding = 16.dp,
                        )
                    }
                }
            }

            if (status.value != "empty" && !(searching && visibleTracks.isEmpty())) {
                item("BottomDivider") {
                    DetailTintedDivider(colors = colors)
                }
            }

            if (visibleTracks.isNotEmpty()) {
                item("RankOthers") {
                    val footerColor = rememberBackdropSecondaryTextStyle(
                        defaultColor = LocalContentColor.current.copy(alpha = 0.4f)
                    ).color
                    val totalMinutes = (visibleTracks.sumOf { it.second.durationSec } / 60L).toInt()
                    Text(
                        text = stringResource(
                            id = R.string.page_library_album_info_others,
                            visibleTracks.size,
                            totalMinutes,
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
