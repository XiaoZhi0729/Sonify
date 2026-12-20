package yos.music.player.ui.pages.library.playlists

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.lazyItemKeys
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.mochi.LocalMochiToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import yos.music.player.R
import io.github.neoruaa.glasmio.core.LocalGlassColors
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.KugouSyncCoordinator
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.CollectedPlaylistsObject
import yos.music.player.data.objects.MyPlaylistsCache
import yos.music.player.data.objects.PlaylistCoverCache
import yos.music.player.data.repositories.KugouPlaylist
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.PlaylistTrackOrder
import yos.music.player.data.repositories.playlistSourceIdentity
import yos.music.player.ui.UI
import yos.music.player.native.KugouApiService
import android.widget.Toast
import yos.music.player.data.objects.OnlinePlaylistCache
import yos.music.player.data.repositories.KugouPlaylistTrack
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.KugouSearchSong
import yos.music.player.data.repositories.PendingPlaylistStore
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.onlinePlaylistHctKey
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.navigation.rememberDetailCoverPalette
import yos.music.player.ui.pages.library.DetailHeroMetaLine
import yos.music.player.ui.pages.library.DetailHeroTitle
import yos.music.player.ui.pages.library.DetailIntro
import yos.music.player.ui.pages.library.DetailSongRowWide
import yos.music.player.ui.pages.library.detailSortMenuItems
import yos.music.player.ui.pages.library.DetailTintedDivider
import yos.music.player.ui.pages.library.FullScreenDetailScaffold
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineStatusItem
import yos.music.player.ui.pages.library.buildAlphabetIndexedItems
import yos.music.player.ui.pages.library.artists.CompactPlayActionRow
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.CoverScrollMotionState
import yos.music.player.ui.widgets.basic.coverScrollMotion
import yos.music.player.ui.widgets.basic.coverTitleFade
import yos.music.player.ui.widgets.basic.rememberCoverScrollMotion
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageColor
import yos.music.player.ui.widgets.basic.enterCoverCorner
import yos.music.player.ui.widgets.basic.DetailSongsSkeleton
import yos.music.player.ui.widgets.basic.ShadowImage
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.SonifyDialogTextField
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
import yos.music.player.ui.widgets.basic.scrollToIndexedItem
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.dropdown.GlassSelectionMenuItem
import yos.music.player.ui.widgets.dropdown.GlassSelectionMenuButton
import yos.music.player.ui.widgets.mochi.IndexedListResult
import yos.music.player.ui.widgets.mochi.MochiIndexBar
import yos.music.player.ui.widgets.mochi.MochiRefreshIndicator
import yos.music.player.ui.widgets.mochi.mochiRefreshHold
import yos.music.player.ui.widgets.mochi.rememberMochiRefreshState
import yos.music.player.ui.navigation.popBackStackSafely

/**
 * 在线歌单详情页（视觉与在线专辑详情页同款）。
 *
 * 数据链：KugouRepository.getPlaylistSongs(listid) → /playlist/track/all/new（Rust 现有路由）。
 * 播放链（整列表）：全部歌曲映射为队列用 YosMediaItem（uri 为占位符，真实 URL 由播放器
 *        惰性解析）→ 现有 MediaController.prepare(clicked, 完整列表) → Media3 整列表队列。
 *
 * 页面结构（对齐 OnlineAlbumDetail）：封面提取色铺满全屏 → 居中大封面 + 歌单名 +
 * 「N 首 · PLAYLIST」meta 行 + 随机/播放/添加歌曲圆钮 + 可展开简介 → 序号式歌曲行
 * （无封面小图）→ 末尾「N 首歌曲, 约 M 分钟」统计行；顶栏随底色着色、底栏遮罩同色。
 */
@OptIn(
    ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
)
@Composable
fun OnlinePlaylistDetail(
    navController: NavController,
    selection: PlaylistSelection? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    // 作为 Tab 根页（喜爱）时隐藏返回键；默认显示，保持既有调用点行为不变
    showBackButton: Boolean = true,
    // 「我喜欢」页内全是已收藏歌曲，隐藏行首星标避免视觉噪音并省去每行订阅
    showFavoriteStar: Boolean = true,
    // 本条目在返回栈里的 id：用于向 ArtistPageAppearance 注册底栏遮罩色
    // （与专辑页/歌手页同机制，转场进度取本页自身进出场）。
    entryId: String = "",
    scrimTransition: PageScrimTransition? = null
) {
    val routeSelection = selection
    val source = routeSelection?.source
    val playlistId = routeSelection?.id
    val playlistName = routeSelection?.name.orEmpty()
    // 封面是可变的：进页带的是列表页给的图，拿到歌单内全量曲目后按「最新添加歌曲的封面」
    // 校正（用户自定义过封面时不校正）。见下方 loadTracks 成功分支。
    val routeCover = routeSelection?.cover.orEmpty()
    val coverState = remember(playlistId, KugouAccountState.userid) {
        mutableStateOf(routeCover)
    }
    val coverUrl = coverState.value
    val songCount = routeSelection?.songCount
    val playlistIntro = routeSelection?.intro
    val hasSelection = routeSelection != null

    if (!hasSelection) {
        // 边界：无选中歌单（如进程重建后 holder 丢失）
        Title(
            title = stringResource(id = R.string.page_online_playlists_title),
            onBack = if (showBackButton) ({ navController.popBackStackSafely() }) else null
        ) {
            item("NoPlaylist") {
                // 对齐原版列表空态规范（NormalMusic/LocalAlbums：18sp / α0.6）
                Text(
                    text = stringResource(id = R.string.online_playlist_detail_missing),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .alpha(0.6f)
                )
            }
        }
        return
    }

    val selected = requireNotNull(routeSelection)
    val tracks = remember(playlistId, KugouAccountState.userid) {
        mutableStateOf<List<KugouPlaylistTrack>>(emptyList())
    }
    // "loading" | "ok" | "empty" | "error:<msg>"
    val status = remember("OnlinePlaylistDetail_status") { mutableStateOf("loading") }
    // 分页加载进度文案（大歌单按页拉取时显示 已加载 X / Y）
    val loadProgress = remember("OnlinePlaylistDetail_loadProgress") { mutableStateOf("") }
    // 下拉刷新指示器状态（独立于 status，避免刷新时全屏 loading 闪烁）
    val refreshing = remember("OnlinePlaylistDetail_refreshing") { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = isFlamingoInDarkMode()
    val pageTransition = LocalPageTransitionState.current
    val accountUserid = KugouAccountState.userid
    val selectionAccount = remember(playlistId) { accountUserid }
    val userEntry = remember(playlistId, accountUserid) { mutableStateOf<KugouPlaylist?>(null) }
    val editAllowed = source == PlaylistSelection.Source.User && accountUserid != null &&
        accountUserid == selectionAccount &&
        (selected.ownerUserid.isNullOrBlank() || selected.ownerUserid == accountUserid) &&
        (userEntry.value?.canEditTracks ?: (selected.canEditTracks == true || playlistId.orEmpty().startsWith("local_")))
    val sourceGid = validPlaylistCollectionGid(
        userEntry.value?.sourceGid?.takeIf { it.isNotBlank() }
            ?: selected.sourceGid
            ?: playlistId.takeIf { source == PlaylistSelection.Source.Recommend }
    )
    val sourceOwner = sourceGid?.let { playlistSourceIdentity(it)?.userid }
        ?: selected.ownerUserid?.takeIf { it.isNotBlank() }
    val isOwnPublicPlaylist = sourceOwner != null && sourceOwner == accountUserid
    val collected = sourceGid?.let(CollectedPlaylistsObject::contains) == true ||
        (userEntry.value?.isCollectedPlaylist == true &&
            (!CollectedPlaylistsObject.loaded.value || sourceGid == null))
    // 「我喜欢」：收藏集合类歌单，歌曲的移除语义 = 取消喜爱。只按 is_def==2 / 已缓存的系统喜爱 id 判定，
    // 不按名字匹配，避免同名歌单误判。
    val isFavoritePlaylist = source == PlaylistSelection.Source.User && (
        KugouRepository.isMyFavoritePlaylistId(playlistId) ||
            userEntry.value?.isDef == 2
    )
    // 右上「更多」里的收藏项只对真正可收藏的歌单显示：推荐/精选（非自己的）与已收藏的他人歌单。
    // 「我喜欢」与自己建的所有歌单收藏了也没反应，属于死项，直接隐藏。
    val showCollectItem = !isOwnPublicPlaylist && !isFavoritePlaylist && (
        source == PlaylistSelection.Source.Recommend ||
            userEntry.value?.isCollectedPlaylist == true
    )
    val collectBusy = remember(playlistId, accountUserid) { mutableStateOf(false) }
    val collectionBusy = collectBusy.value ||
        (sourceGid != null && sourceGid in CollectedPlaylistsObject.busy.value)
    val collectEnabled = !collectionBusy && !CollectedPlaylistsObject.loading.value && !isOwnPublicPlaylist
    val collectDescription = stringResource(
        if (isOwnPublicPlaylist) R.string.playlist_collect_own
        else if (collected) R.string.playlist_collect_remove else R.string.playlist_collect_add
    )

    fun toggleCollect() {
        if (collectionBusy) return
        if (!KugouAccountState.isLoggedIn) {
            navController.navigate(UI.Settings.KugouLogin)
            return
        }
        if (isOwnPublicPlaylist) return
        if (sourceGid == null) {
            Toast.makeText(context, R.string.playlist_collect_missing_gid, Toast.LENGTH_SHORT).show()
            return
        }
        collectBusy.value = true
        scope.launch {
            try {
                if (accountUserid != KugouAccountState.userid) return@launch
                CollectedPlaylistsObject.toggle(sourceGid, playlistName, coverUrl, songCount ?: 0)
                    .onFailure {
                        Toast.makeText(context, it.message ?: context.getString(R.string.playlist_collect_failed), Toast.LENGTH_SHORT).show()
                    }
            } finally {
                collectBusy.value = false
            }
        }
    }

    LaunchedEffect(playlistId, accountUserid) {
        if (accountUserid == null) return@LaunchedEffect
        if (source == PlaylistSelection.Source.User) {
            MyPlaylistsCache.get().onSuccess { list ->
                if (accountUserid == KugouAccountState.userid) {
                    val entry = list.firstOrNull { it.listid == playlistId || it.gid == playlistId }
                    userEntry.value = entry
                    // 首帧封面校正：路由带来的可能是列表页「尾部页推测」的结果或过期值，
                    // 命中按版本校验的缓存就用它；随后全量曲目加载完成会再精确校正一次。
                    entry?.let { PlaylistCoverCache.read(it) }?.let { cached ->
                        if (cached != coverState.value) coverState.value = cached
                    }
                }
            }
        }
        CollectedPlaylistsObject.ensureLoaded()
    }
    // 首屏缓存键：来源 + 歌单 id（自有/推荐/挂起 id 命名空间不同）
    val pageCacheKey = if (source == PlaylistSelection.Source.User) {
        "${accountUserid.orEmpty()}:${source.name}:${playlistId.orEmpty()}"
    } else "${source?.name.orEmpty()}:${playlistId.orEmpty()}"

    // ---- 挂起歌单（创建中/创建失败）：selection.id 是 PendingPlaylistStore 的 localId ----
    val pendingEntry = remember(playlistId, accountUserid) {
        mutableStateOf(PendingPlaylistStore.get(playlistId.orEmpty())?.takeIf { it.userid == accountUserid })
    }
    val isPendingPlaylist = source == PlaylistSelection.Source.User && pendingEntry.value != null
    val hiddenSwipeHashes = remember(playlistId, accountUserid) { mutableStateListOf<String>() }
    val hiddenHashSet = hiddenSwipeHashes.toSet()
    // 展示列表 = 服务端歌曲 + 挂起条目未补发的待加歌（过滤掉滑动待提交撤销窗口里的歌曲）
    val displayTracks: List<KugouPlaylistTrack> = (if (isPendingPlaylist) {
        val queued = pendingEntry.value?.ops?.mapNotNull { op ->
            if (!op.startsWith("A|")) return@mapNotNull null
            val p = op.split('|')
            if (p.size < 3) return@mapNotNull null
            KugouPlaylistTrack(
                hash = p[2], name = p[1],
                artist = p.getOrNull(5).orEmpty(),
                album = null, durationMs = 0,
                coverUrl = p.getOrNull(6)?.takeIf { it.isNotBlank() }
            )
        }?.filter { q -> tracks.value.none { it.hash == q.hash } } ?: emptyList()
        tracks.value + queued
    } else {
        tracks.value
    }).let { list ->
        if (hiddenHashSet.isEmpty()) list else list.filter { it.hash !in hiddenHashSet }
    }

    // 服务端+挂起条目拼出的列表可能出现重复 FileHash，item key 按出现序号唯一化
    val trackKeys = remember(displayTracks) { lazyItemKeys(displayTracks) { it.hash } }
    val indexedTrackEntries = remember(displayTracks, trackKeys) {
        displayTracks.mapIndexed { idx, track ->
            Triple(idx, track, trackKeys.getOrElse(idx) { "oob_$idx" })
        }
    }

    // 添加歌曲弹层 / 待删除歌曲（长按行触发，仅自有歌单）
    val showAddDialog = remember("OnlinePlaylistDetail_add") { mutableStateOf(false) }
    val removeTarget = remember("OnlinePlaylistDetail_remove") { mutableStateOf<KugouPlaylistTrack?>(null) }
    val removeBusy = remember(playlistId, accountUserid) { mutableStateOf(false) }
    // 「我喜欢」页长按确认：取消喜爱（语义与「从歌单移除」不同，独立状态）
    val unfavoriteTarget = remember("OnlinePlaylistDetail_unfavorite") { mutableStateOf<KugouPlaylistTrack?>(null) }
    val unfavoriteBusy = remember(playlistId, accountUserid) { mutableStateOf(false) }
    LaunchedEffect(accountUserid, editAllowed) {
        showAddDialog.value = false
        removeTarget.value = null
    }
    LaunchedEffect(accountUserid, isFavoritePlaylist) {
        unfavoriteTarget.value = null
    }
    // 编辑权限对确认弹层与写操作共同生效。
    val removeAt: ((Int) -> Unit)? = if (editAllowed && !removeBusy.value) {
        { index -> removeTarget.value = displayTracks.getOrNull(index) }
    } else null
    // 长按行：普通歌单弹「从歌单移除」确认，「我喜欢」弹「取消喜爱」确认
    val longPressAt: ((Int) -> Unit)? = if (isFavoritePlaylist) {
        { index ->
            if (!unfavoriteBusy.value) unfavoriteTarget.value = displayTracks.getOrNull(index)
        }
    } else removeAt
    // 行尾三竖点菜单里的「从歌单移除」：「我喜欢」页只保留顶排「喜爱 / 取消喜爱」，这一行隐藏
    val menuDeleteAt: ((Int) -> Unit)? = if (isFavoritePlaylist) null else removeAt
    val mochiToast = LocalMochiToast.current
    val pendingRemovals = remember(playlistId, accountUserid) {
        mutableMapOf<String, Pair<Job, suspend () -> Unit>>()
    }
    DisposableEffect(playlistId, accountUserid) {
        onDispose {
            if (pendingRemovals.isNotEmpty()) {
                val leftover = pendingRemovals.values.toList()
                pendingRemovals.clear()
                val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                leftover.forEach { (job, commit) ->
                    job.cancel()
                    flushScope.launch { commit() }
                }
            }
        }
    }

    // 曲目已从歌单/喜爱列表移除后的本地收尾：列表、空态、缓存与封面一并更新
    fun applyTrackRemovedLocally(target: KugouPlaylistTrack) {
        tracks.value = tracks.value.filter { it.hash != target.hash }
        status.value = if (tracks.value.isEmpty()) "empty" else "ok"
        if (tracks.value.isNotEmpty()) {
            val snapshotTracks = tracks.value
            scope.launch(Dispatchers.IO) {
                OnlinePlaylistCache.write(context, pageCacheKey, snapshotTracks)
            }
        }
        PlaylistCoverCache.invalidate(playlistId.orEmpty())
        val currentEntry = userEntry.value
        if (currentEntry == null || (currentEntry.usesTrackCover && !currentEntry.isCustomPic)) {
            coverState.value = PlaylistTrackOrder.newestCover(tracks.value).orEmpty()
        }
    }

    fun performSwipeRemove(target: KugouPlaylistTrack) {
        if (!editAllowed || removeBusy.value || accountUserid != KugouAccountState.userid) return
        if (target.hash !in hiddenSwipeHashes) {
            hiddenSwipeHashes.add(target.hash)
        }
        val commitLambda: suspend () -> Unit = {
            val entry = pendingEntry.value
            val result = if (entry != null) {
                PendingPlaylistStore.removeSong(entry.localId, target.hash, target.fileId)
            } else {
                KugouRepository.removeTrackFromPlaylist(playlistId.orEmpty(), target.fileId, target.hash)
            }
            if (accountUserid == KugouAccountState.userid) {
                result
                    .onSuccess {
                        if (entry != null) {
                            pendingEntry.value = PendingPlaylistStore.get(entry.localId)
                        } else {
                            applyTrackRemovedLocally(target)
                        }
                        hiddenSwipeHashes.remove(target.hash)
                        KugouSyncCoordinator.notifyPlaylistsChanged()
                    }
                    .onFailure { e ->
                        hiddenSwipeHashes.remove(target.hash)
                        mochiToast?.show(
                            title = context.getString(R.string.swipe_toast_remove_failed),
                            subtitle = e.message,
                        )
                    }
            }
        }
        pendingRemovals.remove(target.hash)?.first?.cancel()
        val delayJob = scope.launch {
            delay(3800L)
            pendingRemovals.remove(target.hash)
            commitLambda()
        }
        pendingRemovals[target.hash] = delayJob to commitLambda

        mochiToast?.show(
            title = context.getString(R.string.swipe_toast_removed_playlist),
            subtitle = target.name,
            icon = { _ ->
                Icon(
                    painter = painterResource(R.drawable.ic_song_menu_trash),
                    contentDescription = null,
                    tint = Color(0xFFFF453A),
                    modifier = Modifier.size(19.dp),
                )
            },
            durationMillis = 3600L,
            actionLabel = context.getString(R.string.swipe_action_undo),
            onAction = {
                pendingRemovals.remove(target.hash)?.first?.cancel()
                hiddenSwipeHashes.remove(target.hash)
                mochiToast.show(
                    title = context.getString(R.string.swipe_toast_restored),
                    subtitle = target.name,
                )
            },
        )
    }

    // 「我喜欢」页左滑：取消喜爱。沿用移除的「行先收起 + 3.8s 延迟提交 + 撤销原位恢复」节奏，
    // 提交时调 FavoriteRepository.removeFavorite（成功会发出喜爱变更信号，其它页面同步刷新）。
    fun performSwipeUnfavorite(target: KugouPlaylistTrack) {
        if (!isFavoritePlaylist || accountUserid != KugouAccountState.userid) return
        if (target.hash !in hiddenSwipeHashes) {
            hiddenSwipeHashes.add(target.hash)
        }
        val song = KugouRepository.toDisplayMediaItem(target)
        val commitLambda: suspend () -> Unit = {
            val result = FavoriteRepository.removeFavorite(song)
            if (accountUserid == KugouAccountState.userid) {
                result
                    .onSuccess {
                        applyTrackRemovedLocally(target)
                        hiddenSwipeHashes.remove(target.hash)
                    }
                    .onFailure { e ->
                        hiddenSwipeHashes.remove(target.hash)
                        mochiToast?.show(
                            title = e.message ?: context.getString(R.string.song_menu_favorite_failed),
                            subtitle = target.name,
                        )
                    }
            }
        }
        pendingRemovals.remove(target.hash)?.first?.cancel()
        val delayJob = scope.launch {
            delay(3800L)
            pendingRemovals.remove(target.hash)
            commitLambda()
        }
        pendingRemovals[target.hash] = delayJob to commitLambda

        mochiToast?.show(
            title = context.getString(R.string.swipe_toast_unfavorited),
            subtitle = target.name,
            icon = { _ ->
                Icon(
                    painter = painterResource(R.drawable.ic_song_menu_star_outline),
                    contentDescription = null,
                    tint = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30),
                    modifier = Modifier.size(19.dp),
                )
            },
            durationMillis = 3600L,
            actionLabel = context.getString(R.string.swipe_action_undo),
            onAction = {
                pendingRemovals.remove(target.hash)?.first?.cancel()
                hiddenSwipeHashes.remove(target.hash)
                mochiToast?.show(
                    title = context.getString(R.string.swipe_toast_undone),
                    subtitle = target.name,
                )
            },
        )
    }
    val swipeRemoveTrack: ((KugouPlaylistTrack) -> Unit)? = if (editAllowed && !removeBusy.value) {
        { target -> performSwipeRemove(target) }
    } else null
    val swipeUnfavoriteTrack: ((KugouPlaylistTrack) -> Unit)? =
        if (isFavoritePlaylist && !unfavoriteBusy.value) {
            { target -> performSwipeUnfavorite(target) }
        } else null

    // ---------- 页内搜索（所有在线歌单） ----------
    // 只是把操作行右侧那颗圆钮形变成输入框，输入内容**直接过滤列表本身**：
    // 不加遮罩、不锁滚动、不换骨架，列表始终按原来的方式滚动与点击。
    //
    // 与 editAllowed 解耦：搜索是只读操作，精选/推荐/他人的歌单同样需要。
    // 于是操作行第三格在所有歌单上都是搜索钮，「收藏」圆钮挪进了右上「更多」菜单
    // （与专辑页同一套做法）。
    val searchEnabled = true
    val searchExpanded = remember("OnlinePlaylistDetail_searchExpanded") { mutableStateOf(false) }
    val searchQuery = remember("OnlinePlaylistDetail_searchQuery") {
        mutableStateOf(TextFieldValue(""))
    }
    // 防抖后的关键词：拼音组合输入（未上屏）期间不更新，上屏后再计时。
    val searchKeyword = remember("OnlinePlaylistDetail_searchKeyword") { mutableStateOf("") }
    val searchFieldFocus = remember { FocusRequester() }
    val searchButtonFocus = remember { FocusRequester() }
    // 展开动画：0 = 圆钮，1 = 满宽输入框
    val searchMorph = animateFloatAsState(
        targetValue = if (searchExpanded.value) 1f else 0f,
        animationSpec = SearchMorphSpec,
        label = "playlistSearchMorph"
    )
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // 动画值到端点后再做焦点/键盘动作：展开完成才聚焦，收起完成才把焦点还给按钮。
    //
    // 用 snapshotFlow + drop(1) 而不是 LaunchedEffect(searchExpanded.value)：后者在首次组合
    // （searchExpanded 初始就是 false）时也会跑一遍「收起」分支，把刚进页面的焦点抢到搜索钮上、
    // 顺带调一次 hide()。
    LaunchedEffect(Unit) {
        snapshotFlow { searchExpanded.value }.drop(1).collect { expanded ->
            if (expanded) {
                // 键盘要**立刻**弹，不等形变收敛（之前等 f≥0.995，用户点完要干等
                // 300~400ms 才见到键盘）。
                //
                // 但「立刻」不等于「同一协程帧」：这一刻展开层还没组合、
                // BasicTextField 节点也不在窗口里，requestFocus 会静默失败
                // （又被 runCatching 吞掉，表现为「点了没反应，得再手动点一下」）。
                // 必须等到那一帧真正跑完组合 + 布局 + 绘制，节点 attach 之后才行 ——
                // 用 withFrameNanos 等一个真实的绘制帧，而不是 yield()。
                //
                // 这样键盘仍然远早于动画结束出现：形变是 300ms 级的，而这里只等 1~2 帧。
                //
                // 再加一层重试兜底：设备忙/首帧较慢时单帧可能还没 attach。
                // FocusRequester 在目标节点尚未 attach 时会抛 IllegalStateException，
                // 隔一帧重试即可；最多三次（总计不到 50ms，感知仍是「立即」）。
                //
                // 不探测「是否真的拿到了焦点」：FocusRequester 没有这个 API，
                // 而这里只要保证键盘被请求过 —— 输入框一旦 attach 就会自动成为焦点。
                for (attempt in 0 until 3) {
                    withFrameNanos { }
                    if (runCatching { searchFieldFocus.requestFocus() }.isSuccess) break
                }
                // 即使三次都被拒（极端：节点始终未 attach），也把键盘请求发出去：
                // 用户至少能看到键盘，焦点会在节点 attach 后自动落上 ——
                // 这比「点了什么都不发生」是更好的降级。
                keyboardController?.show()
            } else {
                snapshotFlow { searchMorph.value }.first { it <= 0.005f }
                // 收起：清空输入、退出聚焦、收键盘、焦点回按钮
                searchQuery.value = TextFieldValue("")
                searchKeyword.value = ""
                runCatching { focusManager.clearFocus(force = true) }
                keyboardController?.hide()
                runCatching { searchButtonFocus.requestFocus() }
            }
        }
    }
    // 防抖 250ms（与搜索页同一节奏）；拼音组合中（composition 未提交）不检索。
    //
    // 判据用 composition == null || composition.collapsed 而不是 composition != null：
    // 英文输入法会把正在输入的整个单词标成 composing 区间（长单词持续期间一直非 null），
    // 部分国产输入法提交候选后也不清区间，只用 != null 会让这些情况下搜索结果一直不更新。
    // 长度为 0 的非 null 区间（"空组合区"）同样应视为已上屏。
    LaunchedEffect(searchQuery.value.text, searchQuery.value.composition) {
        val composing = searchQuery.value.composition?.let { !it.collapsed } == true
        if (composing) return@LaunchedEffect
        val keyword = searchQuery.value.text.trim()
        if (keyword == searchKeyword.value) return@LaunchedEffect
        if (keyword.isEmpty()) {
            searchKeyword.value = ""
            return@LaunchedEffect
        }
        delay(250)
        searchKeyword.value = keyword
    }
    val searching = searchKeyword.value.isNotEmpty()
    val sortOrdinal = SettingsLibrary.OnlinePlaylistDetailSort
    val descending = SettingsLibrary.OnlinePlaylistDetailDescending
    val sortedIndexedResult = remember(indexedTrackEntries, sortOrdinal, descending, searching) {
        when (sortOrdinal) {
            SettingsLibrary.PlaylistDetailSortEnum.NAME.ordinal -> buildAlphabetIndexedItems(
                items = indexedTrackEntries,
                descending = descending,
                isSearching = searching,
                keySelector = { it.second.name },
            )

            SettingsLibrary.PlaylistDetailSortEnum.ARTIST.ordinal -> buildAlphabetIndexedItems(
                items = indexedTrackEntries,
                descending = descending,
                isSearching = searching,
                keySelector = { it.second.artist },
            )

            else -> {
                val sorted = if (descending) indexedTrackEntries.asReversed() else indexedTrackEntries
                IndexedListResult(sorted, emptyList(), emptyList())
            }
        }
    }
    val sortedEntries = sortedIndexedResult.sortedItems
    fun currentQueue(): List<YosMediaItem> = sortedEntries.map { KugouRepository.toQueueMediaItem(it.second) }
    val showIndexBar = sortedIndexedResult.labels.isNotEmpty()

    // 列表实际渲染的数据：关键词为空时就是排序后歌单，否则是过滤结果。
    // pair.first = sortedEntries 下标（用于按当前队列播放）；pair.second.first = displayTracks 原下标（用于删歌）。
    val visibleTracks =
        remember(sortedEntries, searchKeyword.value) {
            filterTracks(
                tracks = sortedEntries,
                query = searchKeyword.value,
                name = { it.second.name },
                artist = { it.second.artist },
            )
        }
    val visibleKeys = remember(visibleTracks) {
        visibleTracks.map { it.second.third }
    }
    // 换歌单时收起搜索，避免状态残留到下一个歌单
    LaunchedEffect(playlistId, accountUserid) {
        searchExpanded.value = false
        searchQuery.value = TextFieldValue("")
        searchKeyword.value = ""
    }
    // 搜索入口随 editAllowed 一起消失（如换账号后失去编辑权限）：立刻收起，不留一个
    // 打不开的搜索框
    LaunchedEffect(searchEnabled) {
        if (!searchEnabled) {
            searchExpanded.value = false
            searchQuery.value = TextFieldValue("")
            searchKeyword.value = ""
        }
    }
    // 返回键：先收起搜索，再次返回才退出页面
    BackHandler(enabled = searchExpanded.value) {
        searchExpanded.value = false
    }
    fun openSearch() {
        if (!searchEnabled) return
        // 防重复触发：动画未收敛时忽略
        if (searchMorph.value > 0.02f && searchMorph.value < SearchMorphSettled) return
        searchExpanded.value = true
    }
    fun dismissSearch() {
        if (!searchExpanded.value) return
        searchExpanded.value = false
    }

    val loadingBaseText = stringResource(id = R.string.online_playlist_loading_songs)
    val progressFormat = stringResource(id = R.string.online_playlist_loaded_progress)
    // 串行化：loadTracks 有 5 个触发入口（首进/静默revalidate/下拉刷新/重试/挂起歌单补拉），
    // 无门控时会并发两套"逐页串行"的完整歌单拉取。全部 withLock 排队：既杜绝并发重复拉取，
    // 又保证加歌等变更触发的重拉不被丢弃（首版 tryLock 丢弃语义曾致新歌不显示）。
    val loadMutex = remember { Mutex() }

    fun loadTracks(pullRefresh: Boolean = false, silent: Boolean = false) {
        val requestAuthVersion = KugouApiService.authVersion()
        fun requestActive() = requestAuthVersion == KugouApiService.authVersion() &&
            accountUserid == KugouAccountState.userid
        if (pullRefresh) {
            refreshing.value = true
        } else if (!silent) {
            status.value = "loading"
            loadProgress.value = ""
        }
        scope.launch {
            // 串行而非丢弃：加歌后的重拉必须真跑一次（在跑的那次带回的是加歌前的旧列表，
            // 丢弃并入 = 新歌永远不出现）。withLock 排队等待，同一时刻只有一套逐页拉取。
            loadMutex.withLock {
            val onProgress: (Int, Int) -> Unit = { loaded, total ->
                // 回调在 IO 线程，切回主线程更新状态；展开动画期间跳过进度文案写入避免中途重组
                scope.launch {
                    if (!requestActive()) return@launch
                    if (!pullRefresh && pageTransition?.isTransitioning?.value == true) return@launch
                    loadProgress.value = if (total > 0 && loaded < total) {
                        progressFormat.format(loaded, total)
                    } else {
                        ""
                    }
                }
            }
            val entry = pendingEntry.value
            val result: Result<List<KugouPlaylistTrack>> = when {
                // 挂起歌单未绑定真实 listid：先展示空列表（待加歌来自 ops 队列）
                isPendingPlaylist && entry?.isBound != true -> Result.success(emptyList())
                isPendingPlaylist && entry != null -> KugouRepository.getPlaylistSongs(entry.realListid, onProgress)
                source == PlaylistSelection.Source.User && validPlaylistCollectionGid(playlistId) != null ->
                    KugouRepository.getPlaylistSongsByGcid(playlistId.orEmpty(), onProgress)
                source == PlaylistSelection.Source.User -> {
                    val accountTracks = KugouRepository.getPlaylistSongs(playlistId.orEmpty(), onProgress)
                    val originalGid = validPlaylistCollectionGid(
                        userEntry.value?.sourceGid?.takeIf { it.isNotBlank() } ?: selected.sourceGid
                    )
                    val isReadOnlyCollection = userEntry.value?.isCollectedPlaylist == true ||
                        selected.canEditTracks == false
                    if (isReadOnlyCollection && originalGid != null && accountTracks.getOrNull().isNullOrEmpty()) {
                        // A cloud collection row can precede its account-side track mirror.
                        KugouRepository.getPlaylistSongsByGcid(originalGid, onProgress)
                    } else accountTracks
                }
                source == PlaylistSelection.Source.Recommend ->
                    KugouRepository.getPlaylistSongsByGcid(playlistId.orEmpty(), onProgress)
                else -> Result.failure(IllegalStateException("Missing playlist selection"))
            }
            if (!requestActive()) return@launch
            if (!pullRefresh) {
                // 等展开弹簧临近落定再写入大列表状态，避免 375ms 动画中途被曲目排序与重组抢帧
                pageTransition?.awaitNearlySettled()
                if (!requestActive()) return@launch
            }
            result
                .onSuccess { list ->
                    tracks.value = list
                    // 封面校正：这里的曲目已按服务端 sort 升序排好，第一首就是「最新添加」
                    // 的那首（列表第一行），比列表页的尾部页猜测更精确且零网络。
                    // 仅在确定歌单属于本账号且没自定义过封面时覆盖；userEntry 尚未读到
                    // （null）时不动，避免自定义封面先被顶掉再翻回来。
                    if (source == PlaylistSelection.Source.User) {
                        val entry = userEntry.value
                        val entryId = entry?.listid?.ifEmpty { entry.gid }
                        val applicable = entry != null && entry.usesTrackCover && !entry.isCustomPic
                        if (applicable) {
                            val newest = PlaylistTrackOrder.newestCover(list).orEmpty()
                            if (coverState.value != newest) coverState.value = newest
                            if (newest.isNotEmpty()) {
                                entryId?.takeIf { it.isNotEmpty() }?.let {
                                    PlaylistCoverCache.write(it, PlaylistCoverCache.version(entry), newest)
                                }
                            } else {
                                entryId?.takeIf { it.isNotEmpty() }?.let {
                                    PlaylistCoverCache.invalidate(it)
                                }
                            }
                        }
                    }
                    // 挂起歌单的待加歌在 ops 队列里（服务端列表为空是常态），不能误报空态
                    val hasQueuedAdds = pendingEntry.value?.ops?.any { it.startsWith("A|") } == true
                    status.value = if (list.isEmpty() && !hasQueuedAdds) "empty" else "ok"
                    // 服务器曲目列表异步落盘（挂起歌单不缓存），避免主线程 Gson 序列化与文件写卡顿
                    if (list.isNotEmpty() && !isPendingPlaylist) {
                        launch(Dispatchers.IO) {
                            OnlinePlaylistCache.write(context, pageCacheKey, list)
                        }
                    }
                }
                .onFailure { e ->
                    // 下拉刷新/静默失败：保留现有（含缓存）列表，只收起指示器，不打成错误态
                    if (!pullRefresh && !silent) {
                        tracks.value = emptyList()
                        status.value = "error:${e.message}"
                    }
                }
                refreshing.value = false
            }
        }
    }

    /** 手动刷新：既重拉当前列表，也通知其它页面（歌单列表/喜爱）同步。 */
    fun refreshFromPull() {
        loadTracks(pullRefresh = true)
        KugouSyncCoordinator.notifyPlaylistsChanged()
    }

    // 整列表播放：全部歌曲进 Media3 队列，从 index 处开始；URL 由播放器惰性解析
    fun playAt(index: Int) {
        val list = currentQueue()
        if (index !in list.indices) return
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(
                list[index],
                list,
                queueTitle = userEntry.value?.name?.takeIf { it.isNotBlank() } ?: selected.name,
            )
        }
    }

    LaunchedEffect(source, playlistId, accountUserid, KugouSyncCoordinator.playlistsRevision.value) {
        // 首屏优先：磁盘读盘与 Gson 解析全部在 Dispatchers.IO 执行，避免主线程首帧卡顿；
        // 与网络 revalidate 并发起跑，待展开弹簧临近落定再写入 Compose 状态。
        val cached = if (tracks.value.isEmpty() && !isPendingPlaylist) {
            withContext(Dispatchers.IO) {
                runCatching { OnlinePlaylistCache.read(context, pageCacheKey) }.getOrNull()
            }
        } else null
        val hasCached = !cached.isNullOrEmpty()
        loadTracks(silent = tracks.value.isNotEmpty() || hasCached)
        if (!cached.isNullOrEmpty()) {
            pageTransition?.awaitNearlySettled()
            if (tracks.value.isEmpty()) {
                tracks.value = cached
                status.value = "ok"
            }
        }
    }

    // 挂起歌单对账跟踪（事件驱动，替代 4s 轮询）：store 的 update()/delete() 覆盖全部
    // 变更路径并发出 Change 事件。绑定 → 等 ops 补发完（本地读，沿用原节奏）→ 拉真实歌曲。
    LaunchedEffect(playlistId, accountUserid) {
        val localId = playlistId.orEmpty()
        val initial = PendingPlaylistStore.get(localId) ?: return@LaunchedEffect
        if (initial.userid != accountUserid || accountUserid == null) return@LaunchedEffect
        pendingEntry.value = initial
        var wasUnbound = !initial.isBound
        PendingPlaylistStore.changesFor(localId).first { change ->
            // 条目被删除：终止跟踪（原轮询 break 语义）
            var fresh = change.entry ?: return@first true
            pendingEntry.value = fresh
            if (fresh.isBound) {
                // 等挂起的加删歌补发完再拉真实列表，避免竞态（补发中拉取会缺最后几首）
                var waited = 0
                while (fresh.ops.isNotEmpty() && waited < 30_000) {
                    delay(2_000L)
                    waited += 2_000
                    fresh = PendingPlaylistStore.get(localId) ?: return@first true
                    pendingEntry.value = fresh
                }
                if (wasUnbound) loadTracks()
                return@first true
            }
            wasUnbound = true
            return@first false
        }
    }

    // 宽屏（≥600dp）启用 Apple Music 式头部与三列歌曲行；手机保持居中头部
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600
    // 头部/尾部统一曲目数：已加载优先，未加载用路由 songCount 兜底
    val displayCount = if (displayTracks.isNotEmpty()) displayTracks.size else (songCount ?: 0)

    // ---------- 骨架与内容淡入 ----------
    // 骨架只在「没歌 + 仍在加载/未失败」时出现（与主页 sectionShowsSkeleton 同判据）。
    // 注意用 displayTracks 而不是 tracks：挂起歌单的待加歌也算内容。
    val showSkeleton = displayTracks.isEmpty() &&
        status.value != "empty" &&
        !status.value.startsWith("error:")
    val shimmer = rememberSkeletonShimmerForPage(pending = showSkeleton)
    // 页面级共享 alpha：所有可见行同时渐入；结束后恒 1f，补页新行不会重新淡入。
    val contentAlpha = rememberContentFadeAlpha(hasData = displayTracks.isNotEmpty())


    // ---- 封面感知取色（HCT TonalPalette） ----
    // 键按「来源 + 歌单 id + 封面 URL」建：歌单增删曲目会改变封面 URL，自动平滑过渡至新调色板。
    val playlistPaletteKey = remember(source, playlistId, coverUrl) {
        if (coverUrl.isNotEmpty() && !playlistId.isNullOrBlank()) {
            onlinePlaylistHctKey(source?.name.orEmpty(), playlistId, coverUrl)
        } else ""
    }
    val (paletteSeed, detailColors) = rememberDetailCoverPalette(
        entityKey = "playlist:${source?.name.orEmpty()}:${playlistId.orEmpty()}",
        paletteKey = playlistPaletteKey,
        imageData = coverUrl.takeIf { it.isNotEmpty() },
    )
    val pageGradient = LocalPageGradient.current
    val useTrackGradient = pageGradient != null && SettingsLibrary.TrackBackdropGradient

    // Keep a small set of rows composed just outside the viewport. Detail rows contain
    // a swipe gesture layer and a cached cover request; composing them during a fast fling
    // makes the first frame at the edge compete with scrolling. The cache is bounded so
    // long playlists do not turn into a fully composed column.
    val state = rememberLazyListState(
        cacheWindow = remember { LazyLayoutCacheWindow(ahead = 320.dp, behind = 320.dp) }
    )
    val topBarHeightPx = rememberIndexScrollOffsetPx()
    val refresh = rememberMochiRefreshState(refreshing.value) { refreshFromPull() }
    val menuOpen = remember("OnlinePlaylistDetail_menu") { mutableStateOf(false) }
    LaunchedEffect(accountUserid) { menuOpen.value = false }

    // 点搜索框以外的空白处收起搜索（只观察、不消费，列表滚动与点击不受影响）
    val dismissSearchTapModifier = if (searchExpanded.value) {
        Modifier.pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent(PointerEventPass.Final)
                    if (down.type != PointerEventType.Press) continue
                    val pressed = down.changes.firstOrNull() ?: continue
                    val start = pressed.position
                    var moved = false
                    var consumed = pressed.isConsumed
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.changes.isEmpty()) break
                        val change = event.changes.firstOrNull() ?: break
                        if ((change.position - start).getDistance() > touchSlop) {
                            moved = true
                        }
                        if (event.type == PointerEventType.Release) {
                            if (change.isConsumed) consumed = true
                            break
                        }
                    }
                    if (!moved && !consumed) dismissSearch()
                }
            }
        }
    } else Modifier

    FullScreenDetailScaffold(
        title = playlistName,
        identityKey = "playlist:${source?.name.orEmpty()}:${playlistId.orEmpty()}",
        coverModel = coverUrl.takeIf { it.isNotEmpty() },
        paletteSeed = paletteSeed,
        resolvedColors = detailColors,
        listState = state,
        entryId = entryId,
        scrimTransition = scrimTransition,
        onBack = if (showBackButton) {
            { if (searchExpanded.value) dismissSearch() else navController.popBackStackSafely() }
        } else null,
        modifier = dismissSearchTapModifier,
        fallbackIconRes = R.drawable.ic_library_link_icon_playlists,
        useTrackGradient = useTrackGradient,
        pageGradient = pageGradient,
        refreshState = refresh,
        rightBarIcon = {
            val sortItems = detailSortMenuItems(
                sortOptions = listOf(
                    SettingsLibrary.PlaylistDetailSortEnum.DEFAULT.ordinal to stringResource(id = R.string.list_sort_default),
                    SettingsLibrary.PlaylistDetailSortEnum.NAME.ordinal to stringResource(id = R.string.normal_button_sort_by_name),
                    SettingsLibrary.PlaylistDetailSortEnum.ARTIST.ordinal to stringResource(id = R.string.normal_button_sort_by_artist),
                ),
                selectedSort = SettingsLibrary.OnlinePlaylistDetailSort,
                onSelectSort = { SettingsLibrary.OnlinePlaylistDetailSort = it },
                descending = SettingsLibrary.OnlinePlaylistDetailDescending,
                onSelectDescending = { SettingsLibrary.OnlinePlaylistDetailDescending = it },
            )
            val items = buildList {
                if (editAllowed) {
                    add(
                        GlassSelectionMenuItem(
                            title = stringResource(id = R.string.online_playlist_add_songs),
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_song_menu_plus_circle),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = LocalGlassColors.current.content,
                                )
                            },
                        ) { showAddDialog.value = true }
                    )
                }
                if (showCollectItem) {
                    add(
                        GlassSelectionMenuItem(
                            title = stringResource(
                                id = if (collected) R.string.playlist_collect_remove
                                else R.string.playlist_collect_add
                            ),
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        id = if (collected) R.drawable.ic_song_menu_star
                                        else R.drawable.ic_song_menu_star_outline
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = LocalGlassColors.current.content,
                                )
                            },
                        ) { toggleCollect() }
                    )
                }
                addAll(sortItems)
            }
            GlassSelectionMenuButton(
                expanded = menuOpen.value,
                onExpand = { menuOpen.value = true },
                onDismiss = { menuOpen.value = false },
                items = items,
            )
        },
        overlayContent = {
            if (showIndexBar) {
                val tracksStartIndex = 1 +
                    (if (!editAllowed && CollectedPlaylistsObject.error.value != null) 1 else 0) +
                    (if (isPendingPlaylist && pendingEntry.value?.isBound != true) 1 else 0) +
                    (if (status.value.startsWith("error:")) 1 else 0) +
                    1 +
                    (if (status.value != "empty" && !(searching && visibleTracks.isEmpty())) 1 else 0) +
                    (if (showSkeleton) 1 else 0)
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
            DetailHeroTitle(title = playlistName)

            Spacer(Modifier.height(6.dp))
            DetailHeroMetaLine(
                text = "$displayCount " +
                    stringResource(id = R.string.online_playlists_song_unit) +
                    " · PLAYLIST",
                colors = colors,
                useTrackGradient = useTrackGradient,
            )

            val pillBg = if (useTrackGradient) contentColor else colors.playPillBg
            val pillFg = if (useTrackGradient) {
                if (isDark) Color(0xFF161616) else Color.White
            } else colors.playPillFg
            val roundBg = if (useTrackGradient) contentColor.copy(alpha = 0.14f) else colors.roundButtonBg
            val roundFg = if (useTrackGradient) contentColor else colors.roundButtonFg
            val roundBorder = if (useTrackGradient) Color.White.copy(alpha = 0.14f) else colors.roundButtonBorder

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
                if (searchEnabled) {
                    PlayActionRowMotion(
                        fraction = searchMorph,
                        foregroundColor = contentColor,
                        playEnabled = displayTracks.isNotEmpty(),
                        onShuffle = {
                            val list = currentQueue()
                            if (list.isNotEmpty()) {
                                MediaController.mediaControl?.shuffleModeEnabled = true
                                playAt(list.indices.random())
                            }
                        },
                        onPlayAll = {
                            MediaController.mediaControl?.shuffleModeEnabled = false
                            playAt(0)
                        },
                        searchQuery = searchQuery.value,
                        onSearchQueryChange = { searchQuery.value = it },
                        onSearchClear = {
                            searchQuery.value = TextFieldValue("")
                            searchKeyword.value = ""
                            runCatching { searchFieldFocus.requestFocus() }
                            keyboardController?.show()
                        },
                        searchFocus = searchFieldFocus,
                        searchExpanded = searchExpanded.value,
                        onOpenSearch = { openSearch() },
                        playPillContainerColor = pillBg,
                        playPillContentColor = pillFg,
                        roundContainerColor = roundBg,
                        roundIconTint = roundFg,
                        roundBorderColor = roundBorder,
                    )
                } else {
                    CompactPlayActionRow(
                        foregroundColor = contentColor,
                        playEnabled = displayTracks.isNotEmpty(),
                        onShuffle = {
                            val list = currentQueue()
                            if (list.isNotEmpty()) {
                                MediaController.mediaControl?.shuffleModeEnabled = true
                                playAt(list.indices.random())
                            }
                        },
                        onPlayAll = {
                            MediaController.mediaControl?.shuffleModeEnabled = false
                            playAt(0)
                        },
                        playPillContainerColor = pillBg,
                        playPillContentColor = pillFg,
                        roundContainerColor = roundBg,
                        roundIconTint = roundFg,
                        roundBorderColor = roundBorder,
                    )
                }
            }

            playlistIntro?.takeIf { it.isNotBlank() }?.let { text ->
                val lightBg = if (useTrackGradient) !isDark else !colors.isDarkPage
                DetailIntro(
                    text = text,
                    lightBackdrop = lightBg,
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 12.dp)
                )
            }
        },
        listContent = { colors, _ ->
            if (!editAllowed && CollectedPlaylistsObject.error.value != null) {
                item("CollectionRetry") {
                    TextButton(
                        enabled = !CollectedPlaylistsObject.loading.value && !collectionBusy,
                        onClick = { CollectedPlaylistsObject.ensureLoaded(force = true) }
                    ) {
                        Text(
                            stringResource(R.string.playlist_collect_load_failed),
                            color = LocalContentColor.current
                        )
                    }
                }
            }

            if (isPendingPlaylist && pendingEntry.value?.isBound != true) {
                item("PendingBanner") {
                    val entry = pendingEntry.value
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (entry?.failed == true) {
                                stringResource(id = R.string.online_playlist_pending_failed)
                            } else {
                                stringResource(id = R.string.online_playlist_pending_creating)
                            },
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = if (entry?.failed == true) {
                                MaterialTheme.colorScheme.error
                            } else {
                                LocalContentColor.current
                            },
                            modifier = Modifier.alpha(if (entry?.failed == true) 1f else 0.7f)
                        )
                        if (entry?.failed == true) {
                            Text(
                                text = stringResource(id = R.string.online_playlist_pending_retry),
                                fontSize = 14.sp,
                                color = LocalContentColor.current,
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .clickable {
                                        scope.launch {
                                            PendingPlaylistStore.retryCreate(entry.localId)
                                                .onSuccess {
                                                    pendingEntry.value =
                                                        PendingPlaylistStore.get(entry.localId)
                                                }
                                                .onFailure { e ->
                                                    status.value = "error:${e.message}"
                                                }
                                        }
                                    }
                            )
                        }
                    }
                }
            }

            if (status.value.startsWith("error:")) {
                item("TracksRetry") {
                    TextButton(onClick = { loadTracks() }) {
                        Text(stringResource(R.string.artist_detail_retry), color = LocalContentColor.current)
                    }
                }
            }

            item("Status") {
                if (status.value == "empty" && displayTracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillParentMaxWidth()
                            .fillParentMaxHeight(0.32f),
                        contentAlignment = Alignment.Center
                    ) {
                        PlaylistEmptyState(
                            text = stringResource(id = R.string.online_playlist_songs_empty)
                        )
                    }
                } else if (searching && visibleTracks.isEmpty()) {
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
                        loadingText = loadProgress.value.ifEmpty { loadingBaseText },
                        emptyText = stringResource(id = R.string.online_playlist_songs_empty),
                        contentColor = LocalContentColor.current
                    )
                }
            }

            if (status.value != "empty" && !(searching && visibleTracks.isEmpty())) {
                item("TopDivider") {
                    DetailTintedDivider(colors = colors, useTrackGradient = useTrackGradient)
                }
            }

            if (showSkeleton) {
                item("Skeleton") {
                    DetailSongsSkeleton(shimmer = shimmer, rows = 6)
                }
            }

            val effectiveShowFavoriteStar = showFavoriteStar && !isFavoritePlaylist
            val rowSwipeAction: ((KugouPlaylistTrack) -> Unit)? =
                if (isFavoritePlaylist) swipeUnfavoriteTrack else swipeRemoveTrack
            val rowSwipeLeftEnabled = rowSwipeAction != null

            itemsIndexed(
                visibleTracks,
                key = { index, _ -> visibleKeys.getOrElse(index) { "oob_$index" } },
                contentType = { _, _ -> "online_playlist_track" }
            ) { index, pair ->
                val sortedIndex = pair.first
                val originalIndex = pair.second.first
                val track = pair.second.second
                Box(
                    Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = contentAlpha()
                        }
                ) {
                    if (isWideScreen) {
                        DetailSongRowWide(
                            music = remember(track) { KugouRepository.toDisplayMediaItem(track) },
                            onDelete = menuDeleteAt?.let { cb -> { cb(originalIndex) } },
                            enableSwipeRight = true,
                            enableSwipeLeft = rowSwipeLeftEnabled,
                            onSwipeRemove = rowSwipeAction?.let { cb -> { cb(track) } },
                            swipeUnfavoriteRemove = isFavoritePlaylist,
                            showFavoriteStar = effectiveShowFavoriteStar,
                        ) {
                            playAt(sortedIndex)
                        }
                    } else {
                        MusicList(
                            music = remember(track) { KugouRepository.toDisplayMediaItem(track) },
                            itemClick = { playAt(sortedIndex) },
                            onLongClick = longPressAt?.let { cb -> { cb(originalIndex) } },
                            onMenuDelete = menuDeleteAt?.let { cb -> { cb(originalIndex) } },
                            enableSwipeRight = true,
                            enableSwipeLeft = rowSwipeLeftEnabled,
                            onSwipeRemove = rowSwipeAction?.let { cb -> { cb(track) } },
                            swipeUnfavoriteRemove = isFavoritePlaylist,
                            showFavoriteStar = effectiveShowFavoriteStar,
                        )
                    }
                }

                if (index < visibleTracks.size - 1) {
                    DetailTintedDivider(
                        colors = colors,
                        useTrackGradient = useTrackGradient,
                        startPadding = 88.dp,
                        endPadding = 16.dp,
                    )
                }
            }

            if (status.value != "empty" && !(searching && visibleTracks.isEmpty())) {
                item("BottomDivider") {
                    DetailTintedDivider(colors = colors, useTrackGradient = useTrackGradient)
                }
            }

            if (visibleTracks.isNotEmpty()) {
                item("PlaylistOthers") {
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

    // 删歌确认弹层（长按歌曲行触发，仅自有歌单）
    removeTarget.value?.takeIf { editAllowed }?.let { target ->
        SonifyDialog(
            onDismissRequest = { if (!removeBusy.value) removeTarget.value = null },
            title = stringResource(id = R.string.online_playlist_track_remove),
            message = stringResource(id = R.string.online_playlist_track_remove_confirm, target.name),
            positiveContent = stringResource(id = R.string.common_ok),
            onPositive = {
                if (!editAllowed || removeBusy.value || accountUserid != KugouAccountState.userid) return@SonifyDialog
                removeBusy.value = true
                val t = target
                scope.launch {
                    val entry = pendingEntry.value
                    val result = if (entry != null) {
                        PendingPlaylistStore.removeSong(entry.localId, t.hash, t.fileId)
                    } else {
                        KugouRepository.removeTrackFromPlaylist(playlistId.orEmpty(), t.fileId, t.hash)
                    }
                    if (accountUserid != KugouAccountState.userid) return@launch
                    removeBusy.value = false
                    removeTarget.value = null
                    result
                        .onSuccess {
                            if (entry != null) pendingEntry.value = PendingPlaylistStore.get(entry.localId)
                            else {
                                tracks.value = tracks.value.filter { it.hash != t.hash }
                                status.value = if (tracks.value.isEmpty()) "empty" else "ok"
                                // 删歌后异步覆写首屏缓存，避免 12h 内读到旧列表且不阻塞主线程
                                if (tracks.value.isNotEmpty()) {
                                    val snapshotTracks = tracks.value
                                    scope.launch(Dispatchers.IO) {
                                        OnlinePlaylistCache.write(context, pageCacheKey, snapshotTracks)
                                    }
                                }
                                // 歌单内容变了，封面缓存作废；封面随后按剩余曲目就地重算
                                PlaylistCoverCache.invalidate(playlistId.orEmpty())
                                val currentEntry = userEntry.value
                                if (currentEntry == null || (currentEntry.usesTrackCover && !currentEntry.isCustomPic)) {
                                    coverState.value = PlaylistTrackOrder.newestCover(tracks.value).orEmpty()
                                }
                            }
                            KugouSyncCoordinator.notifyPlaylistsChanged()
                        }
                        .onFailure { e -> status.value = "error:${e.message}" }
                }
            },
            negativeContent = stringResource(id = R.string.common_cancel),
            onNegative = { removeTarget.value = null },
            destructive = true,
            positiveEnabled = !removeBusy.value,
            negativeEnabled = !removeBusy.value,
            dismissEnabled = !removeBusy.value,
            closeOnPositive = false
        )
    }

    // 取消喜爱确认弹层（「我喜欢」页长按歌曲行触发）：立即提交、不给撤销
    unfavoriteTarget.value?.takeIf { isFavoritePlaylist }?.let { target ->
        SonifyDialog(
            onDismissRequest = { if (!unfavoriteBusy.value) unfavoriteTarget.value = null },
            title = stringResource(id = R.string.song_menu_unfavorite),
            message = stringResource(id = R.string.playlist_unfavorite_confirm, target.name),
            positiveContent = stringResource(id = R.string.common_ok),
            onPositive = {
                if (unfavoriteBusy.value || accountUserid != KugouAccountState.userid) return@SonifyDialog
                unfavoriteBusy.value = true
                val t = target
                scope.launch {
                    val result = FavoriteRepository.removeFavorite(KugouRepository.toDisplayMediaItem(t))
                    if (accountUserid != KugouAccountState.userid) return@launch
                    unfavoriteBusy.value = false
                    unfavoriteTarget.value = null
                    result
                        .onSuccess {
                            applyTrackRemovedLocally(t)
                            hiddenSwipeHashes.remove(t.hash)
                        }
                        .onFailure { e ->
                            mochiToast?.show(
                                title = e.message ?: context.getString(R.string.song_menu_favorite_failed),
                                subtitle = t.name,
                            )
                        }
                }
            },
            negativeContent = stringResource(id = R.string.common_cancel),
            onNegative = { unfavoriteTarget.value = null },
            destructive = true,
            positiveEnabled = !unfavoriteBusy.value,
            negativeEnabled = !unfavoriteBusy.value,
            dismissEnabled = !unfavoriteBusy.value,
            closeOnPositive = false
        )
    }

    // 添加歌曲弹层（搜索 → 点按加入歌单；挂起歌单先进同步队列）
    if (showAddDialog.value && editAllowed) {
        AddSongsDialog(
            onDismiss = { showAddDialog.value = false },
            onAdd = add@{ song ->
                if (!editAllowed || accountUserid != KugouAccountState.userid) {
                    return@add Result.failure(IllegalStateException(context.getString(R.string.playlist_read_only)))
                }
                val entry = pendingEntry.value
                val result = if (entry != null) {
                    PendingPlaylistStore.addSong(
                        entry.localId, song.name, song.hash,
                        artist = song.author,
                        coverUrl = song.artworkUrl.orEmpty()
                    )
                } else {
                    KugouRepository.addTracksToPlaylist(
                        playlistId.orEmpty(),
                        song.name,
                        song.hash,
                        artist = song.author
                    )
                }
                if (accountUserid != KugouAccountState.userid) return@add result
                result
                    .onSuccess {
                        if (entry != null) pendingEntry.value = PendingPlaylistStore.get(entry.localId)
                        else {
                            // 加歌后封面要跟着变（新歌成为「最新添加」）；作废缓存再重拉，
                            // 重拉成功的 onSuccess 分支会用新曲目重新定位封面
                            PlaylistCoverCache.invalidate(playlistId.orEmpty())
                            loadTracks()
                        }
                        // 通知歌单列表等页面同步（歌曲数/封面变化）
                        KugouSyncCoordinator.notifyPlaylistsChanged()
                    }
                result
            }
        )
    }
}

/**
 * 封面共享元素 key（入口卡片与详情页封面配对）。
 */
internal fun validPlaylistCollectionGid(value: String?): String? =
    value?.takeIf { playlistSourceIdentity(it) != null }

internal fun sharedPlaylistCoverKey(
    source: PlaylistSelection.Source?,
    id: String?
): String? = if (source != null && !id.isNullOrEmpty()) {
    "playlist/${source.name}/$id"
} else null

/**
 * 详情页横向分割线（对齐专辑页 OnlineAlbumDivider 规范）。
 */
@Composable
internal fun OnlineDetailDivider(modifier: Modifier = Modifier) =
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 16.dp)
            .height(0.5.dp)
            .background(LocalContentColor.current.copy(alpha = 0.2f))
    )

/**
 * 添加歌曲弹层：关键词搜索在线歌曲 → 点按加入歌单。
 * 挂起歌单（未绑定真实 listid）由调用方入同步队列，此处只消费 [onAdd] 的结果。
 */
@Composable
private fun AddSongsDialog(
    onDismiss: () -> Unit,
    onAdd: suspend (KugouSearchSong) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val keyword = remember { mutableStateOf("") }
    val results = remember { mutableStateOf<List<KugouSearchSong>>(emptyList()) }
    val searching = remember { mutableStateOf(false) }
    val searched = remember { mutableStateOf(false) }
    val addedHashes = remember { mutableStateOf<Set<String>>(emptySet()) }
    val error = remember { mutableStateOf<String?>(null) }
    val addingHash = remember { mutableStateOf<String?>(null) }

    fun search() {
        val kw = keyword.value.trim()
        if (kw.isEmpty() || searching.value) return
        searching.value = true
        error.value = null
        scope.launch {
            KugouRepository.searchSongs(kw)
                .onSuccess {
                    results.value = it
                    searched.value = true
                }
                .onFailure { e -> error.value = e.message ?: e.javaClass.simpleName }
            searching.value = false
        }
    }

    SonifyDialog(
        onDismissRequest = onDismiss,
        title = stringResource(id = R.string.online_playlist_add_songs),
        content = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonifyDialogTextField(
                        value = keyword.value,
                        onValueChange = { keyword.value = it },
                        placeholder = stringResource(id = R.string.online_playlist_add_search_hint),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { search() }, enabled = !searching.value) {
                        Text(text = stringResource(id = R.string.common_search))
                    }
                }
                error.value?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                if (searching.value) {
                    Text(
                        text = stringResource(id = R.string.online_playlists_loading),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 8.dp).alpha(0.6f)
                    )
                } else if (searched.value && results.value.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.search_no_result),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 8.dp).alpha(0.6f)
                    )
                } else {
                    results.value.take(10).forEach { song ->
                        val added = song.hash in addedHashes.value
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clickable(enabled = !added && addingHash.value == null) {
                                    addingHash.value = song.hash
                                    scope.launch {
                                        onAdd(song)
                                            .onSuccess { addedHashes.value = addedHashes.value + song.hash }
                                            .onFailure { e -> error.value = e.message ?: e.javaClass.simpleName }
                                        addingHash.value = null
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = song.name,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = " - ${song.author}",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).alpha(0.5f)
                            )
                            Text(
                                text = if (added) stringResource(id = R.string.online_playlist_add_added) else "",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        positiveContent = stringResource(id = R.string.common_ok),
        onPositive = onDismiss,
        wide = true
    )
}

